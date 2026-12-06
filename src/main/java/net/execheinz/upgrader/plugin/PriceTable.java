package net.execheinz.upgrader.plugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Цены в рилликах.
 *  - prices.yml: обычные предметы по материалу (МАТЕРИАЛ: цена) + named-prices (цены кастомных по названию,
 *    используются только как подсказка при /upgrader register).
 *  - items.yml: зарегистрированные кастомные предметы целиком (со всеми чарами/лором) + цена.
 */
final class PriceTable {
    /** Предмет, участвующий в апгрейде. unit — цена за 1 шт. с учётом множителей. */
    record Entry(String id, ItemStack template, double unit, String label) {}

    private final UpgraderPlugin plugin;
    private final Map<Material, Double> prices = new EnumMap<>(Material.class);
    private final Map<Material, Double> multipliers = new EnumMap<>(Material.class);
    private final Map<String, Double> idMultipliers = new HashMap<>();
    private final Set<Material> blacklist = EnumSet.noneOf(Material.class);
    private final Map<String, Double> named = new LinkedHashMap<>();
    private final Map<String, ItemStack> customItem = new LinkedHashMap<>();
    private final Map<String, Double> customPrice = new LinkedHashMap<>();
    private final Map<String, Entry> custom = new LinkedHashMap<>();
    private double global = 1.0;

    PriceTable(UpgraderPlugin plugin) {
        this.plugin = plugin;
    }

    private File pricesFile() { return new File(plugin.getDataFolder(), "prices.yml"); }
    private File itemsFile() { return new File(plugin.getDataFolder(), "items.yml"); }

    // ---------- вспомогательное ----------

    static String plainName(ItemStack s) {
        ItemMeta m = s.getItemMeta();
        if (m == null || !m.hasDisplayName()) return null;
        Component d = m.displayName();
        if (d == null) return null;
        String t = PlainTextComponentSerializer.plainText().serialize(d).trim();
        return t.isEmpty() ? null : t;
    }

    static String slug(String name) {
        String s = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}_-]+", "_");
        s = s.replaceAll("^_+|_+$", "");
        return s.isEmpty() ? "item" : s;
    }

    private static ItemStack one(ItemStack s) {
        ItemStack c = s.clone();
        c.setAmount(1);
        return c;
    }

    // ---------- загрузка / сохранение ----------

    void load() {
        prices.clear();
        multipliers.clear();
        idMultipliers.clear();
        blacklist.clear();
        named.clear();
        customItem.clear();
        customPrice.clear();
        custom.clear();

        FileConfiguration cfg = plugin.getConfig();
        global = Math.max(0.0001, cfg.getDouble("global-value-multiplier", 1.0));

        for (String s : cfg.getStringList("blacklist")) {
            Material m = Material.matchMaterial(s);
            if (m != null) blacklist.add(m);
            else plugin.getLogger().warning("blacklist: неизвестный предмет " + s);
        }

        ConfigurationSection ms = cfg.getConfigurationSection("multipliers");
        if (ms != null) {
            for (String k : ms.getKeys(false)) {
                Material m = Material.matchMaterial(k);
                if (m != null) multipliers.put(m, ms.getDouble(k, 1.0));
                else idMultipliers.put(k, ms.getDouble(k, 1.0)); // id зарегистрированного предмета
            }
        }

        YamlConfiguration y = YamlConfiguration.loadConfiguration(pricesFile());
        ConfigurationSection ps = y.getConfigurationSection("prices");
        if (ps != null) {
            for (String k : ps.getKeys(false)) {
                Material m = Material.matchMaterial(k);
                double v = ps.getDouble(k, 0.0);
                if (m == null) plugin.getLogger().warning("prices.yml: неизвестный предмет " + k);
                else if (v > 0 && !Double.isNaN(v) && !Double.isInfinite(v)) prices.put(m, v);
            }
        }
        ConfigurationSection ns = y.getConfigurationSection("named-prices");
        if (ns != null) {
            for (String k : ns.getKeys(false)) {
                double v = ns.getDouble(k, 0.0);
                if (v > 0) named.put(k, v);
            }
        }

        YamlConfiguration iy = YamlConfiguration.loadConfiguration(itemsFile());
        ConfigurationSection is = iy.getConfigurationSection("items");
        if (is != null) {
            for (String id : is.getKeys(false)) {
                double price = is.getDouble(id + ".price", 0.0);
                ItemStack st = is.getItemStack(id + ".item");
                if (st == null || price <= 0) {
                    plugin.getLogger().warning("items.yml: пропущен битый предмет " + id);
                    continue;
                }
                putCustom(id, one(st), price);
            }
        }
        plugin.getLogger().info("Цен по материалам: " + prices.size() + ", кастомных предметов: " + custom.size());
    }

    private void putCustom(String id, ItemStack template, double price) {
        customItem.put(id, template);
        customPrice.put(id, price);
        String name = plainName(template);
        String label = name != null ? name : template.getType().name();
        double unit = price * idMultipliers.getOrDefault(id, 1.0) * global;
        custom.put(id, new Entry(id, template, unit, label));
    }

    void savePrices() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of(
                "Цены за 1 штуку в рилликах. Формат: МАТЕРИАЛ: цена",
                "named-prices: цены кастомных предметов по названию — подсказка для /upgrader register.",
                "После ручной правки: /upgrader reload"));
        List<Material> keys = new ArrayList<>(prices.keySet());
        keys.sort(Comparator.comparing(Material::name));
        for (Material m : keys) y.set("prices." + m.name(), prices.get(m));
        for (Map.Entry<String, Double> e : named.entrySet()) y.set("named-prices." + e.getKey(), e.getValue());
        try {
            y.save(pricesFile());
        } catch (IOException e) {
            plugin.getLogger().severe("Не удалось сохранить prices.yml: " + e.getMessage());
        }
    }

    private void saveItems() {
        YamlConfiguration y = new YamlConfiguration();
        for (String id : customItem.keySet()) {
            y.set("items." + id + ".price", customPrice.get(id));
            y.set("items." + id + ".item", customItem.get(id));
        }
        try {
            y.save(itemsFile());
        } catch (IOException e) {
            plugin.getLogger().severe("Не удалось сохранить items.yml: " + e.getMessage());
        }
    }

    // ---------- обычные предметы ----------

    void setPrice(Material m, double price) {
        prices.put(m, price);
        savePrices();
    }

    boolean removePrice(Material m) {
        boolean had = prices.remove(m) != null;
        if (had) savePrices();
        return had;
    }

    double unit(Material m) {
        Double p = prices.get(m);
        if (p == null || p <= 0) return 0;
        return p * multipliers.getOrDefault(m, 1.0) * global;
    }

    boolean isTradable(Material m) {
        return m.isItem() && !m.isAir() && !blacklist.contains(m) && unit(m) > 0;
    }

    // ---------- кастомные предметы ----------

    Double namedPrice(String plainName) {
        return plainName == null ? null : named.get(plainName);
    }

    /** Регистрирует предмет из руки как кастомный. Возвращает id. */
    String register(ItemStack held, double price) {
        String name = plainName(held);
        String id = slug(name != null ? name : held.getType().name());
        ItemStack tpl = one(held);
        putCustom(id, tpl, price);
        saveItems();
        return id;
    }

    boolean unregister(String id) {
        if (customItem.remove(id) == null) return false;
        customPrice.remove(id);
        custom.remove(id);
        saveItems();
        return true;
    }

    List<String> customIds() {
        return new ArrayList<>(custom.keySet());
    }

    // ---------- единая точка доступа ----------

    /** Запись для предмета в руке/инвентаре, либо null, если предмет в апгрейдере не участвует. */
    Entry entryFor(ItemStack s) {
        if (s == null || s.getType().isAir()) return null;
        ItemStack probe = one(s);
        for (Entry e : custom.values()) {
            if (e.template().isSimilar(probe)) return e;
        }
        Material m = s.getType();
        if (!isTradable(m)) return null;
        if (s.hasItemMeta() && !plugin.getConfig().getBoolean("allow-meta-items", false)) return null;
        return new Entry("m:" + m.name(), new ItemStack(m), unit(m), m.name());
    }

    /** Все допустимые цели, по возрастанию цены. */
    List<Entry> all() {
        List<Entry> out = new ArrayList<>(custom.values());
        for (Material m : prices.keySet()) {
            if (isTradable(m)) out.add(new Entry("m:" + m.name(), new ItemStack(m), unit(m), m.name()));
        }
        out.removeIf(e -> e.unit() <= 0);
        out.sort(Comparator.comparingDouble(Entry::unit).thenComparing(Entry::label));
        return out;
    }
}

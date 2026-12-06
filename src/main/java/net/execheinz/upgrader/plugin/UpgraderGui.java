package net.execheinz.upgrader.plugin;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Апгрейдер: вкладываешь предмет из основной руки, выбираешь цель и количество,
 * шанс = цена_вложенного / цена_цели * (1 - house-edge), зажатый в [min; max].
 */
final class UpgraderGui implements InventoryHolder {
    private static final int PAGE = 45;
    private static final Material[] PANES = {
            Material.WHITE_STAINED_GLASS_PANE, Material.ORANGE_STAINED_GLASS_PANE,
            Material.MAGENTA_STAINED_GLASS_PANE, Material.LIGHT_BLUE_STAINED_GLASS_PANE,
            Material.YELLOW_STAINED_GLASS_PANE, Material.LIME_STAINED_GLASS_PANE,
            Material.PINK_STAINED_GLASS_PANE, Material.CYAN_STAINED_GLASS_PANE,
            Material.PURPLE_STAINED_GLASS_PANE, Material.BLUE_STAINED_GLASS_PANE
    };

    private final UpgraderPlugin plugin;
    private final Player player;
    private final Inventory inv;

    private PriceTable.Entry target;
    private int count = 1;
    private int page = 0;
    private boolean spinning;

    // снимок вложенного предмета на момент последней отрисовки
    private PriceTable.Entry inEntry;
    private int inAmount;
    private double inValue;
    private List<PriceTable.Entry> catalog = List.of();

    UpgraderGui(UpgraderPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inv = Bukkit.createInventory(this, 54, Text.c("&8Апгрейдер"));
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    void open() {
        refresh();
        player.openInventory(inv);
    }

    // ---------- расчёты ----------

    private int maxCount() {
        return Math.max(1, plugin.getConfig().getInt("max-target-count", 64));
    }

    private double chanceFor(double in, double out) {
        if (in <= 0 || out <= 0) return 0;
        double edge = plugin.getConfig().getDouble("house-edge", 0.05);
        double min = plugin.getConfig().getDouble("min-chance", 0.01);
        double max = plugin.getConfig().getDouble("max-chance", 0.95);
        double c = (in / out) * (1.0 - edge);
        return Math.max(min, Math.min(max, c));
    }

    private void snapshotInput() {
        ItemStack held = player.getInventory().getItemInMainHand();
        PriceTable.Entry e = plugin.prices().entryFor(held);
        if (e != null) {
            inEntry = e;
            inAmount = held.getAmount();
            inValue = e.unit() * inAmount;
        } else {
            inEntry = null;
            inAmount = 0;
            inValue = 0;
        }
    }

    private void rebuildCatalog() {
        List<PriceTable.Entry> list = new ArrayList<>();
        if (inEntry != null) {
            for (PriceTable.Entry e : plugin.prices().all()) {
                if (e.id().equals(inEntry.id())) continue;
                if (e.unit() * count > inValue) list.add(e);
            }
        }
        catalog = list;
        if (target != null) {
            PriceTable.Entry found = null;
            for (PriceTable.Entry e : catalog) if (e.id().equals(target.id())) found = e;
            target = found;
        }
        int pages = Math.max(1, (catalog.size() + PAGE - 1) / PAGE);
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;
    }

    private void refresh() {
        snapshotInput();
        rebuildCatalog();
        render();
    }

    // ---------- отрисовка ----------

    private ItemStack named(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.c(name));
            if (lore.length > 0) {
                List<Component> l = new ArrayList<>();
                for (String s : lore) l.add(Text.c(s));
                meta.lore(l);
            }
            it.setItemMeta(meta);
        }
        return it;
    }

    private ItemStack icon(PriceTable.Entry e, boolean glow, String... extra) {
        ItemStack it = e.template().clone();
        it.setAmount(1);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            List<Component> lore = new ArrayList<>();
            List<Component> old = meta.lore();
            if (old != null) {
                lore.addAll(old);
                lore.add(Component.empty());
            }
            for (String s : extra) lore.add(Text.c(s));
            meta.lore(lore);
            if (glow) meta.setEnchantmentGlintOverride(true);
            it.setItemMeta(meta);
        }
        return it;
    }

    private void render() {
        inv.clear();
        String cur = plugin.currency();

        int from = page * PAGE;
        for (int i = 0; i < PAGE && from + i < catalog.size(); i++) {
            PriceTable.Entry e = catalog.get(from + i);
            double total = e.unit() * count;
            double ch = chanceFor(inValue, total);
            boolean sel = target != null && e.id().equals(target.id());
            inv.setItem(i, icon(e, sel,
                    "&7Цена x" + count + ": &e" + Text.num(total) + " " + cur,
                    "&7Шанс: &a" + Text.pct(ch) + "%",
                    sel ? "&aВыбрано" : "&eНажми, чтобы выбрать"));
        }

        ItemStack filler = named(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 45; i < 54; i++) inv.setItem(i, filler);

        inv.setItem(45, named(Material.ARROW, "&7Назад", "&8Стр. " + (page + 1)));
        inv.setItem(53, named(Material.ARROW, "&7Вперёд", "&8Стр. " + (page + 1)));
        inv.setItem(46, named(Material.RED_STAINED_GLASS_PANE, "&c-1", "&7Shift: -10"));
        inv.setItem(47, named(Material.GOLD_NUGGET, "&eКоличество: &f" + count));
        inv.setItem(48, named(Material.LIME_STAINED_GLASS_PANE, "&a+1", "&7Shift: +10"));

        if (inEntry == null) {
            inv.setItem(49, named(Material.BARRIER, "&cНет предмета",
                    "&7Возьми в основную руку предмет с ценой",
                    "&7и нажми любую кнопку, чтобы обновить."));
        } else {
            Material base = inEntry.template().getType();
            ItemStack info = new ItemStack(base, Math.max(1, Math.min(inAmount, base.getMaxStackSize())));
            ItemMeta meta = info.getItemMeta();
            if (meta != null) {
                meta.displayName(Text.c("&fВложено"));
                List<Component> lore = new ArrayList<>();
                lore.add(Text.c("&7Вкладываешь: &f" + inEntry.label() + " x" + inAmount));
                lore.add(Text.c("&7Стоимость: &e" + Text.num(inValue) + " " + cur));
                if (target != null) {
                    double total = target.unit() * count;
                    lore.add(Text.c("&7Цель: &f" + target.label() + " x" + count));
                    lore.add(Text.c("&7Шанс: &a" + Text.pct(chanceFor(inValue, total)) + "%"));
                } else {
                    lore.add(Text.c("&7Цель не выбрана"));
                }
                meta.lore(lore);
                info.setItemMeta(meta);
            }
            inv.setItem(49, info);
        }

        inv.setItem(51, named(Material.EMERALD, "&aАпгрейд",
                target == null ? "&7Сначала выбери цель" : "&7Предмет из руки будет потрачен!"));
    }

    // ---------- клики ----------

    void click(int slot, ClickType type) {
        if (spinning) return;
        boolean shift = type.isShiftClick();

        if (slot < PAGE) {
            int idx = page * PAGE + slot;
            if (idx < catalog.size()) target = catalog.get(idx);
            snapshotInput();
            rebuildCatalog();
            render();
            return;
        }

        switch (slot) {
            case 45 -> { if (page > 0) page--; }
            case 53 -> { if ((page + 1) * PAGE < catalog.size()) page++; }
            case 46 -> count = Math.max(1, count - (shift ? 10 : 1));
            case 48 -> count = Math.min(maxCount(), count + (shift ? 10 : 1));
            case 51 -> {
                start();
                return;
            }
            default -> { }
        }
        refresh();
    }

    private void start() {
        if (target == null) {
            player.sendMessage(Text.c(plugin.msg("no-target")));
            return;
        }

        ItemStack held = player.getInventory().getItemInMainHand();
        PriceTable.Entry now = plugin.prices().entryFor(held);
        if (inEntry == null || now == null || !now.id().equals(inEntry.id()) || held.getAmount() != inAmount) {
            player.sendMessage(Text.c(inEntry == null ? plugin.msg("nothing-in-hand") : plugin.msg("hand-changed")));
            refresh();
            return;
        }

        double targetTotal = target.unit() * count;
        if (count > maxCount() || targetTotal <= inValue) {
            player.sendMessage(Text.c(plugin.msg("hand-changed")));
            refresh();
            return;
        }

        int wait = plugin.limiter().cooldownRemaining(player);
        if (wait > 0) {
            player.sendMessage(Text.c(plugin.msg("cooldown").replace("{seconds}", String.valueOf(wait))));
            return;
        }
        plugin.limiter().record(player);

        double chance = chanceFor(inValue, targetTotal);
        boolean win = ThreadLocalRandom.current().nextDouble() < chance;

        // предмет списывается и результат выдаётся сразу; анимация чисто визуальная
        player.getInventory().setItemInMainHand(null);
        if (win) give(target, count);

        spinning = true;
        animate(inEntry, target, count, chance, win);
    }

    private void give(PriceTable.Entry e, int amount) {
        int left = amount;
        int max = Math.max(1, e.template().getMaxStackSize());
        while (left > 0) {
            int n = Math.min(max, left);
            ItemStack s = e.template().clone();
            s.setAmount(n);
            Map<Integer, ItemStack> rest = player.getInventory().addItem(s);
            for (ItemStack r : rest.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), r);
            }
            left -= n;
        }
    }

    private void animate(PriceTable.Entry from, PriceTable.Entry to, int cnt, double chance, boolean win) {
        int steps = Math.max(1, plugin.getConfig().getInt("spin-ticks", 40) / 2);
        ItemStack fromIcon = from.template().clone();
        ItemStack toIcon = to.template().clone();
        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                step++;
                if (step < steps) {
                    ItemStack pane = named(PANES[ThreadLocalRandom.current().nextInt(PANES.length)], " ");
                    for (int i = 0; i < PAGE; i++) inv.setItem(i, pane);
                    inv.setItem(22, step % 2 == 0 ? fromIcon : toIcon);
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
                    return;
                }

                cancel();
                ItemStack pane = named(win ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE, " ");
                for (int i = 0; i < PAGE; i++) inv.setItem(i, pane);
                inv.setItem(22, win ? toIcon : named(Material.BARRIER, "&cПроигрыш"));
                spinning = false;

                if (player.isOnline()) {
                    String key = win ? "win" : "lose";
                    player.sendMessage(Text.c(plugin.msg(key)
                            .replace("{chance}", Text.pct(chance))
                            .replace("{item}", to.label())
                            .replace("{count}", String.valueOf(cnt))));
                    player.playSound(player.getLocation(),
                            win ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }
}

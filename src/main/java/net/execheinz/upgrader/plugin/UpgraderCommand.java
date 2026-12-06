package net.execheinz.upgrader.plugin;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class UpgraderCommand implements CommandExecutor, TabCompleter {
    private final UpgraderPlugin plugin;

    UpgraderCommand(UpgraderPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 0) {
            if (!(s instanceof Player p)) {
                s.sendMessage(Text.c(plugin.msg("players-only")));
                return true;
            }
            if (!p.hasPermission("upgrader.use")) {
                p.sendMessage(Text.c(plugin.msg("no-permission")));
                return true;
            }
            new UpgraderGui(plugin, p).open();
            return true;
        }

        String sub = a[0].toLowerCase(Locale.ROOT);

        if (sub.equals("price")) {
            if (!(s instanceof Player p)) {
                s.sendMessage(Text.c(plugin.msg("players-only")));
                return true;
            }
            ItemStack held = p.getInventory().getItemInMainHand();
            if (held.getType().isAir()) {
                p.sendMessage(Text.c(plugin.msg("nothing-in-hand")));
                return true;
            }
            PriceTable.Entry e = plugin.prices().entryFor(held);
            if (e == null) {
                p.sendMessage(Text.c(plugin.msg("price-none").replace("{item}", held.getType().name())));
            } else {
                p.sendMessage(Text.c(plugin.msg("price-show")
                        .replace("{item}", e.label())
                        .replace("{price}", Text.num(e.unit()))
                        .replace("{currency}", plugin.currency())
                        .replace("{stack}", Text.num(e.unit() * held.getAmount()))));
            }
            return true;
        }

        if (!s.hasPermission("upgrader.admin")) {
            s.sendMessage(Text.c(plugin.msg("no-permission")));
            return true;
        }

        switch (sub) {
            case "reload" -> {
                plugin.reloadAll();
                s.sendMessage(Text.c(plugin.msg("reloaded")));
            }
            case "setprice" -> {
                if (a.length < 3) {
                    s.sendMessage(Text.c("&e/upgrader setprice <ПРЕДМЕТ> <цена>"));
                    return true;
                }
                Material m = Material.matchMaterial(a[1]);
                if (m == null || !m.isItem()) {
                    s.sendMessage(Text.c(plugin.msg("unknown-item").replace("{item}", a[1])));
                    return true;
                }
                double price;
                try {
                    price = Double.parseDouble(a[2].replace(',', '.'));
                } catch (NumberFormatException ex) {
                    s.sendMessage(Text.c("&cЦена должна быть числом."));
                    return true;
                }
                if (price <= 0 || Double.isNaN(price) || Double.isInfinite(price)) {
                    s.sendMessage(Text.c("&cЦена должна быть больше нуля."));
                    return true;
                }
                plugin.prices().setPrice(m, price);
                s.sendMessage(Text.c(plugin.msg("price-set")
                        .replace("{item}", m.name())
                        .replace("{price}", Text.num(price))
                        .replace("{currency}", plugin.currency())));
            }
            case "removeprice" -> {
                if (a.length < 2) {
                    s.sendMessage(Text.c("&e/upgrader removeprice <ПРЕДМЕТ>"));
                    return true;
                }
                Material m = Material.matchMaterial(a[1]);
                if (m == null) {
                    s.sendMessage(Text.c(plugin.msg("unknown-item").replace("{item}", a[1])));
                    return true;
                }
                if (plugin.prices().removePrice(m)) {
                    s.sendMessage(Text.c(plugin.msg("price-removed").replace("{item}", m.name())));
                } else {
                    s.sendMessage(Text.c(plugin.msg("price-none").replace("{item}", m.name())));
                }
            }
            case "register" -> {
                if (!(s instanceof Player p)) {
                    s.sendMessage(Text.c(plugin.msg("players-only")));
                    return true;
                }
                ItemStack held = p.getInventory().getItemInMainHand();
                if (held.getType().isAir()) {
                    p.sendMessage(Text.c(plugin.msg("nothing-in-hand")));
                    return true;
                }
                Double price = null;
                if (a.length >= 2) {
                    try {
                        price = Double.parseDouble(a[1].replace(',', '.'));
                    } catch (NumberFormatException ex) {
                        p.sendMessage(Text.c("&cЦена должна быть числом."));
                        return true;
                    }
                } else {
                    price = plugin.prices().namedPrice(PriceTable.plainName(held));
                }
                if (price == null || price <= 0 || Double.isNaN(price) || Double.isInfinite(price)) {
                    p.sendMessage(Text.c(plugin.msg("register-no-price")));
                    return true;
                }
                String id = plugin.prices().register(held, price);
                p.sendMessage(Text.c(plugin.msg("registered")
                        .replace("{id}", id)
                        .replace("{price}", Text.num(price))
                        .replace("{currency}", plugin.currency())));
            }
            case "unregister" -> {
                if (a.length < 2) {
                    s.sendMessage(Text.c("&e/upgrader unregister <id>"));
                    return true;
                }
                String id = String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length));
                if (plugin.prices().unregister(id)) {
                    s.sendMessage(Text.c(plugin.msg("unregistered").replace("{id}", id)));
                } else {
                    s.sendMessage(Text.c(plugin.msg("unknown-item").replace("{item}", id)));
                }
            }
            case "items" -> {
                List<String> ids = plugin.prices().customIds();
                s.sendMessage(Text.c("&7Зарегистрировано: &f" + ids.size()));
                for (String id : ids) s.sendMessage(Text.c("&8- &f" + id));
            }
            default -> s.sendMessage(Text.c("&e/upgrader [reload|price|setprice|removeprice|register|unregister|items]"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            out.add("price");
            if (s.hasPermission("upgrader.admin")) {
                out.add("reload");
                out.add("setprice");
                out.add("removeprice");
                out.add("register");
                out.add("unregister");
                out.add("items");
            }
            return filter(out, a[0]);
        }
        if (a.length == 2 && s.hasPermission("upgrader.admin") && a[0].equalsIgnoreCase("unregister")) {
            return filter(plugin.prices().customIds(), a[1]);
        }
        if (a.length == 2 && s.hasPermission("upgrader.admin")
                && (a[0].equalsIgnoreCase("setprice") || a[0].equalsIgnoreCase("removeprice"))) {
            String pre = a[1].toLowerCase(Locale.ROOT);
            for (Material m : Material.values()) {
                if (m.isItem() && !m.isLegacy() && m.name().toLowerCase(Locale.ROOT).startsWith(pre)) {
                    out.add(m.name());
                    if (out.size() >= 50) break;
                }
            }
        }
        return out;
    }

    private static List<String> filter(List<String> in, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String s : in) if (s.startsWith(p)) out.add(s);
        return out;
    }
}

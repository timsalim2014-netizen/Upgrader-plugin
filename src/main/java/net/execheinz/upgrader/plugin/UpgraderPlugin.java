package net.execheinz.upgrader.plugin;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public final class UpgraderPlugin extends JavaPlugin {
    private PriceTable prices;
    private AttemptLimiter limiter;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "prices.yml").exists()) saveResource("prices.yml", false);

        prices = new PriceTable(this);
        limiter = new AttemptLimiter(this);
        prices.load();

        getServer().getPluginManager().registerEvents(new GuiListener(this), this);

        UpgraderCommand cmd = new UpgraderCommand(this);
        PluginCommand pc = getCommand("upgrader");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }
    }

    void reloadAll() {
        reloadConfig();
        prices.load();
    }

    PriceTable prices() { return prices; }
    AttemptLimiter limiter() { return limiter; }

    String raw(String key) {
        return getConfig().getString("messages." + key, key);
    }

    /** Сообщение с префиксом. */
    String msg(String key) {
        return raw("prefix") + raw(key);
    }

    String currency() {
        return getConfig().getString("currency-name", "рилликов");
    }
}

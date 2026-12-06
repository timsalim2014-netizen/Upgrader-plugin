package net.execheinz.upgrader.plugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Locale;

final class Text {
    private static final LegacyComponentSerializer L = LegacyComponentSerializer.legacyAmpersand();

    private Text() {}

    static Component c(String legacy) {
        return L.deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }

    static String num(double d) {
        if (Math.abs(d - Math.rint(d)) < 1e-9) return String.valueOf((long) Math.rint(d));
        return String.format(Locale.ROOT, "%.2f", d);
    }

    static String pct(double chance) {
        return String.format(Locale.ROOT, "%.2f", chance * 100.0);
    }
}

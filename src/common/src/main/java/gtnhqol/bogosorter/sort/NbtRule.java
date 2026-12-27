package gtnhqol.bogosorter.sort;

import java.util.Locale;

/** GTNH's NBT sort rules that have data here, in the order it registers them. */
public enum NbtRule {
    POTION, ENCHANTMENT, ENCHANTMENT_BOOK;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static NbtRule of(String key) {
        for (NbtRule rule : values()) {
            if (rule.key().equals(key)) return rule;
        }
        return null;
    }
}

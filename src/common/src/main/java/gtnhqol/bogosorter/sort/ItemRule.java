package gtnhqol.bogosorter.sort;

import java.util.Locale;

/**
 * GTNH's item sort rules (common/sort/DefaultRules), in the order it registers them, which is also the order of the
 * add-rule dialog. The GregTech, Thaumcraft, Forestry and ProjectE rules have nothing to compare here.
 */
public enum ItemRule {
    MOD, ID, META, REGISTRY_ORDER, DISPLAY_NAME, NBT_SIZE, NBT_HAS, NBT_RULES, NBT_ALL_VALUES, COUNT, ORE_DICT, MATERIAL,
    ORE_PREFIX, BURN_TIME, BLOCK_TYPE, HUNGER, SATURATION, COLOR;

    /** GTNH's name, in the config file and the language keys. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ItemRule of(String key) {
        for (ItemRule rule : values()) {
            if (rule.key().equals(key)) return rule;
        }
        return null;
    }
}

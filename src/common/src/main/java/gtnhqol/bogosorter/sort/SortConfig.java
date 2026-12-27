package gtnhqol.bogosorter.sort;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gtnhqol.bogosorter.BogoSorterExtras;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.List;

/**
 * The player's sort rules, in config/bogosorter/sortRulesConfig.json with GTNH's layout (common/config/SortRulesConfig).
 * The client keeps them and sends them with every sort.
 */
public final class SortConfig {

    /** A configured rule: ascending, or inverted. */
    public record Ordered<R>(R rule, boolean inverted) {
    }

    public static final List<Ordered<ItemRule>> items = new ArrayList<>();
    public static final List<Ordered<NbtRule>> nbts = new ArrayList<>();
    // GTNH keeps a rule's direction on the rule itself, so a rule taken off a list comes back as it was
    private static final Set<Object> removedInverted = new HashSet<>();
    private static Path file;

    private SortConfig() {
    }

    public static <R> void remove(List<Ordered<R>> rules, int index) {
        Ordered<R> entry = rules.remove(index);
        if (entry.inverted()) removedInverted.add(entry.rule());
    }

    public static <R> void add(List<Ordered<R>> rules, R rule) {
        rules.add(new Ordered<>(rule, removedInverted.remove(rule)));
    }

    public static void load(Path configDir) {
        file = configDir.resolve("bogosorter").resolve("sortRulesConfig.json");
        defaults();
        if (!Files.exists(file)) {
            save();
            return;
        }
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject json = new Gson().fromJson(in, JsonObject.class);
            if (json == null) return;
            read(json.getAsJsonArray("ItemSortRules"), items, ItemRule::of);
            read(json.getAsJsonArray("NbtSortRules"), nbts, NbtRule::of);
        } catch (IOException | RuntimeException e) {
            BogoSorterExtras.LOGGER.warn("Could not read {}; using the defaults", file, e);
            defaults();
        }
    }

    private static void defaults() {
        items.clear();
        nbts.clear();
        for (ItemRule rule : new ItemRule[] {ItemRule.MOD, ItemRule.MATERIAL, ItemRule.ORE_PREFIX, ItemRule.ID,
                ItemRule.META, ItemRule.NBT_HAS, ItemRule.NBT_RULES}) {
            items.add(new Ordered<>(rule, false));
        }
        for (NbtRule rule : new NbtRule[] {NbtRule.ENCHANTMENT, NbtRule.ENCHANTMENT_BOOK, NbtRule.POTION}) {
            nbts.add(new Ordered<>(rule, false));
        }
    }

    /** GTNH reads "name" (or "key") and "inverted" (or "ascending", "asc"), and a bare string; unknown rules are skipped. */
    private static <R> void read(JsonArray array, List<Ordered<R>> into, java.util.function.Function<String, R> of) {
        into.clear();
        if (array == null) return;
        for (JsonElement element : array) {
            String key = "";
            boolean inverted = false;
            if (element.isJsonObject()) {
                JsonObject object = element.getAsJsonObject();
                for (String name : new String[] {"key", "name"}) {
                    if (object.has(name)) {
                        key = object.get(name).getAsString();
                        break;
                    }
                }
                for (String name : new String[] {"inverted", "ascending", "asc"}) {
                    if (object.has(name)) {
                        inverted = object.get(name).getAsBoolean();
                        break;
                    }
                }
            } else {
                key = element.getAsString();
            }
            R rule = of.apply(key);
            if (rule == null) BogoSorterExtras.LOGGER.warn("Unknown sort rule '{}' in {}", key, file);
            else into.add(new Ordered<>(rule, inverted));
        }
    }

    public static synchronized void save() {
        if (file == null) return;
        JsonObject json = new JsonObject();
        JsonArray rules = new JsonArray();
        for (Ordered<ItemRule> entry : items) rules.add(rule(entry.rule().key(), entry.inverted()));
        json.add("ItemSortRules", rules);
        rules = new JsonArray();
        for (Ordered<NbtRule> entry : nbts) rules.add(rule(entry.rule().key(), entry.inverted()));
        json.add("NbtSortRules", rules);
        try {
            Files.createDirectories(file.getParent());
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(json, out);
            }
        } catch (IOException e) {
            BogoSorterExtras.LOGGER.warn("Could not write {}", file, e);
        }
    }

    private static JsonObject rule(String name, boolean inverted) {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("inverted", inverted);
        return json;
    }
}

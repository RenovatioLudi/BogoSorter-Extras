package gtnhqol.bogosorter;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * config/bogosorter.properties, with GTNH's option names. Options GTNH syncs from the server are read on the server.
 * The defaults are what the GTNH 2.9.0 pack ships, which
 * differs from the mod's own defaults for the usage ticker (off) and its arrows (off).
 */
public final class Config {

    public enum RenderStyle { CUBE, BRACE, FILLED, SMALL_CUBE, FILLED_CORE }
    public enum PinStyle { STAR_0, STAR_1, STAR_2, DOT_0, DOT_1, DOT_2, LOCK_0, LOCK_1, LOCK_2 }
    public enum IconOffset { PX_0, PX_1, PX_2 }
    public enum Modifier { CTRL, SHIFT, ALT, NONE }

    public static int dropoffRadius = 4;
    public static boolean enableDropOff = true;
    public static boolean enableHotbarDropOff = false;
    public static boolean dropoffRender = true;
    public static RenderStyle dropoffRenderStyle = RenderStyle.CUBE;
    public static boolean dropoffRenderFadeOut = true;
    public static boolean dropoffChatMessage = true;
    public static int dropoffQuotaInMS = 1;
    public static int dropoffPacketThrottleInMS = 500;
    public static List<String> dropoffTargetNames = new ArrayList<>(Arrays.asList(
            "Chest", "Barrel", "Drawer", "Crate", "Present", "Cabinet", "Counter", "Fridge", "Filing", "Compartment", "Shulker"));
    public static int buttonX = 160;
    public static int buttonY = 5;
    public static boolean showButton = true;
    public static int buttonColor = 0xFFFFFFFF;
    public static PinStyle pinnedSlotStyle = PinStyle.STAR_1;
    public static IconOffset pinnedSlotIconOffset = IconOffset.PX_1;
    public static boolean showPinnedSlotIcon = true;
    public static Modifier pinSlotModifier = Modifier.CTRL;
    public static boolean tickerEnabled = false;
    public static boolean tickerMainHand = true;
    public static boolean tickerOffHand = true;
    public static boolean tickerArmor = true;
    public static boolean tickerArrows = false;
    public static List<String> arrowItems = new ArrayList<>(Arrays.asList("minecraft:tipped_arrow", "minecraft:spectral_arrow"));
    public static List<String> bowItems = new ArrayList<>(Arrays.asList("minecraft:bow", "minecraft:crossbow"));
    public static String sortSound = "minecraft:ui.button.click";
    public static boolean enableHotbarSort = false;
    public static boolean enableAutoRefill = true;
    public static boolean enableAutoRefillServer = true;
    public static boolean autoRefillFromPinnedSlots = false;
    public static boolean autoRefillFromPinnedSlotsServer = true;
    public static int autoRefillDamageThreshold = 1;
    public static boolean preventSplit = true;
    public static boolean buttonEnabled = true;
    public static boolean enableHotbarSwap = true;
    public static boolean enableDropKeyRepeat = true;
    public static boolean enableDebugTools = false;

    /** One option: its name in the file, its label on the settings screen, and its value as text. */
    public static final class Option {
        public final String key;
        public final String label;
        public final Supplier<String> get;
        /** Throws IllegalArgumentException on a value the option cannot take. */
        public final Consumer<String> set;
        /** The values to cycle through on the settings screen, or null for a text box. */
        public final String[] choices;

        private Option(String key, String label, Supplier<String> get, Consumer<String> set, String[] choices) {
            this.key = key;
            this.label = label;
            this.get = get;
            this.set = set;
            this.choices = choices;
        }
    }

    public static final List<Option> OPTIONS = options();
    private static Path file;

    private Config() {
    }

    private static List<Option> options() {
        List<Option> l = new ArrayList<>();
        l.add(new Option("sortSound", "bogosorter.config.sort.sound", () -> sortSound, v -> sortSound = v.trim(), null));
        l.add(bool("enableHotbarSort", "bogosorter.config.hotbarsort.enable", () -> enableHotbarSort, v -> enableHotbarSort = v));
        l.add(bool("enableAutoRefill", "bogosorter.config.autorefill.enable", () -> enableAutoRefill, v -> enableAutoRefill = v));
        l.add(bool("enableAutoRefill_server", "bogosorter.config.autorefill.enable_server", () -> enableAutoRefillServer, v -> enableAutoRefillServer = v));
        l.add(bool("autoRefillFromPinnedSlots", "bogosorter.config.autorefill.from_pinned", () -> autoRefillFromPinnedSlots, v -> autoRefillFromPinnedSlots = v));
        l.add(bool("autoRefillFromPinnedSlots_server", "bogosorter.config.autorefill.from_pinned_server", () -> autoRefillFromPinnedSlotsServer, v -> autoRefillFromPinnedSlotsServer = v));
        l.add(number("autoRefillDamageThreshold", "bogosorter.config.autorefill.damage_threshold", () -> autoRefillDamageThreshold, v -> autoRefillDamageThreshold = Math.max(0, Math.min(32767, v))));
        l.add(bool("preventSplit", "bogosorter.config.preventSplit", () -> preventSplit, v -> preventSplit = v));
        l.add(bool("buttonEnabled", "bogosorter.config.button.enable", () -> buttonEnabled, v -> buttonEnabled = v));
        l.add(bool("enableHotbarSwap", "bogosorter.config.hotbarswap.enable", () -> enableHotbarSwap, v -> enableHotbarSwap = v));
        l.add(bool("enableDropKeyRepeat", "bogosorter.config.dropkeyrepeat.enable", () -> enableDropKeyRepeat, v -> enableDropKeyRepeat = v));
        l.add(bool("enableDebugTools", "bogosorter.config.debug_tools.enable", () -> enableDebugTools, v -> enableDebugTools = v));
        l.add(bool("dropOff.enableDropOff", "bogosorter.config.dropoff.enable", () -> enableDropOff, v -> enableDropOff = v));
        l.add(bool("dropOff.enableHotbarDropOff", "bogosorter.config.dropoff.hotbar_enable", () -> enableHotbarDropOff, v -> enableHotbarDropOff = v));
        l.add(number("dropOff.dropoffRadius", "bogosorter.config.dropoff.scan_radius", () -> dropoffRadius, v -> dropoffRadius = v));
        l.add(bool("dropOff.dropoffRender", "bogosorter.config.dropoff.render", () -> dropoffRender, v -> dropoffRender = v));
        l.add(choice("dropOff.dropoffRenderStyle", "bogosorter.config.dropoff.render_style", RenderStyle.values(), () -> dropoffRenderStyle, v -> dropoffRenderStyle = v));
        l.add(bool("dropOff.dropoffRenderFadeOut", "bogosorter.config.dropoff.render_fade_out", () -> dropoffRenderFadeOut, v -> dropoffRenderFadeOut = v));
        l.add(bool("dropOff.dropoffChatMessage", "bogosorter.config.dropoff.chat_message", () -> dropoffChatMessage, v -> dropoffChatMessage = v));
        l.add(number("dropOff.dropoffQuotaInMS", "bogosorter.config.dropoff.quota", () -> dropoffQuotaInMS, v -> dropoffQuotaInMS = v));
        l.add(number("dropOff.dropoffPacketThrottleInMS", "bogosorter.config.dropoff.throttle", () -> dropoffPacketThrottleInMS, v -> dropoffPacketThrottleInMS = v));
        l.add(list("dropOff.dropoffTargetNames", "bogosorter.config.dropoff.targets", () -> dropoffTargetNames, v -> dropoffTargetNames = v));
        l.add(bool("dropOff.button.showButton", "bogosorter.config.dropoff.button.visible", () -> showButton, v -> showButton = v));
        l.add(number("dropOff.button.buttonX", "bogosorter.config.dropoff.button.x", () -> buttonX, v -> buttonX = v));
        l.add(number("dropOff.button.buttonY", "bogosorter.config.dropoff.button.y", () -> buttonY, v -> buttonY = v));
        l.add(new Option("buttonColor", "bogosorter.config.button.color", () -> String.format(Locale.ROOT, "0x%08X", buttonColor),
                v -> buttonColor = (int) Long.decode(v.trim()).longValue(), null));
        l.add(choice("pinnedSlotStyle", "bogosorter.config.pinned_slots.style", PinStyle.values(), () -> pinnedSlotStyle, v -> pinnedSlotStyle = v));
        l.add(choice("pinnedSlotIconOffset", "bogosorter.config.pinned_slots.icon_offset", IconOffset.values(), () -> pinnedSlotIconOffset, v -> pinnedSlotIconOffset = v));
        l.add(bool("showPinnedSlotIcon", "bogosorter.config.pinned_slots.show_icon", () -> showPinnedSlotIcon, v -> showPinnedSlotIcon = v));
        l.add(choice("pinSlotModifier", "bogosorter.config.pinned_slots.modifier", Modifier.values(), () -> pinSlotModifier, v -> pinSlotModifier = v));
        l.add(bool("usageTicker.enableModule", "bogosorter.config.usage_ticker.enable", () -> tickerEnabled, v -> tickerEnabled = v));
        l.add(bool("usageTicker.enableMainHand", "bogosorter.config.usage_ticker.mainhand", () -> tickerMainHand, v -> tickerMainHand = v));
        l.add(bool("usageTicker.enableOffHand", "bogosorter.config.usage_ticker.offhand", () -> tickerOffHand, v -> tickerOffHand = v));
        l.add(bool("usageTicker.enableArmor", "bogosorter.config.usage_ticker.armor", () -> tickerArmor, v -> tickerArmor = v));
        l.add(bool("usageTicker.arrow.enableArrow", "bogosorter.config.usage_ticker.arrow.enable", () -> tickerArrows, v -> tickerArrows = v));
        l.add(list("usageTicker.arrow.arrowItems", "bogosorter.config.usage_ticker.arrow.arrowItems", () -> arrowItems, v -> arrowItems = v));
        l.add(list("usageTicker.arrow.bowItems", "bogosorter.config.usage_ticker.arrow.bowItems", () -> bowItems, v -> bowItems = v));
        return l;
    }

    private static Option bool(String key, String label, Supplier<Boolean> get, Consumer<Boolean> set) {
        return new Option(key, label, () -> String.valueOf(get.get()), v -> {
            if (!v.equals("true") && !v.equals("false")) throw new IllegalArgumentException(v);
            set.accept(v.equals("true"));
        }, new String[] {"true", "false"});
    }

    private static Option number(String key, String label, Supplier<Integer> get, Consumer<Integer> set) {
        return new Option(key, label, () -> String.valueOf(get.get()), v -> set.accept(Integer.parseInt(v.trim())), null);
    }

    private static <E extends Enum<E>> Option choice(String key, String label, E[] values, Supplier<E> get, Consumer<E> set) {
        String[] names = Arrays.stream(values).map(Enum::name).toArray(String[]::new);
        return new Option(key, label, () -> get.get().name(),
                v -> set.accept(Enum.valueOf(values[0].getDeclaringClass(), v.trim().toUpperCase(Locale.ROOT))), names);
    }

    private static Option list(String key, String label, Supplier<List<String>> get, Consumer<List<String>> set) {
        return new Option(key, label, () -> String.join(",", get.get()), v -> {
            List<String> out = new ArrayList<>();
            for (String part : v.split(",")) {
                if (!part.trim().isEmpty()) out.add(part.trim());
            }
            set.accept(out);
        }, null);
    }

    /** Reads the file (keeping the default for anything missing or bad) and writes it back complete. */
    public static void load(Path configDir) {
        file = configDir.resolve("bogosorter.properties");
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(in);
            } catch (IOException | IllegalArgumentException e) {
                BogoSorterExtras.LOGGER.warn("Could not read {}; using the defaults", file, e);
                return;
            }
        }
        for (Option option : OPTIONS) {
            String value = p.getProperty(option.key);
            if (value == null) continue;
            try {
                option.set.accept(value);
            } catch (IllegalArgumentException e) {
                BogoSorterExtras.LOGGER.warn("Ignoring {}={} in {}", option.key, value, file);
            }
        }
        save();
    }

    public static synchronized void save() {
        if (file == null) return;
        Properties p = new Properties();
        for (Option option : OPTIONS) p.setProperty(option.key, option.get.get());
        try {
            Files.createDirectories(file.getParent());
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                p.store(out, "BogoSorter Extras");
            }
        } catch (IOException e) {
            BogoSorterExtras.LOGGER.warn("Could not write {}", file, e);
        }
    }
}

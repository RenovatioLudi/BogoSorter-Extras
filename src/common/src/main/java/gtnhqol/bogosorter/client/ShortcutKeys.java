package gtnhqol.bogosorter.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.sort.ShortcutKind;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * The keys of the move and throw shortcuts, as GTNH keeps them (client/keybinds, config/bogosorter/keybinds.json): each
 * is a list of keys and mouse buttons that must all be held, here by their Minecraft names. Throws also need the drop
 * key.
 */
public final class ShortcutKeys {

    public static final Map<ShortcutKind, List<String>> keys = new EnumMap<>(ShortcutKind.class);
    /** The mouse buttons held down on screens, which the keyboard state cannot tell. The test driver adds keys too. */
    private static final Set<InputConstants.Key> buttons = new HashSet<>();
    private static Path file;

    private ShortcutKeys() {
    }

    /** Left Ctrl, or left Command on a Mac, where the game turns a Ctrl click into a right click. */
    static String control() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("mac")
                ? "key.keyboard.left.win" : "key.keyboard.left.control";
    }

    public static List<String> defaults(ShortcutKind kind) {
        String control = control();
        return switch (kind) {
            case MOVE_ALL_SAME -> List.of("key.mouse.left", "key.keyboard.left.alt");
            case MOVE_ALL -> List.of("key.mouse.left", "key.keyboard.space");
            case MOVE_SINGLE -> List.of("key.mouse.left", control);
            case MOVE_SINGLE_EMPTY -> List.of("key.mouse.right", control);
            case THROW_ALL_SAME -> List.of("key.keyboard.left.alt");
            case THROW_ALL -> List.of("key.keyboard.space");
        };
    }

    public static void load(Path configDir) {
        file = configDir.resolve("bogosorter").resolve("keybinds.json");
        for (ShortcutKind kind : ShortcutKind.values()) keys.put(kind, new ArrayList<>(defaults(kind)));
        if (!Files.exists(file)) {
            save();
            return;
        }
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject json = new Gson().fromJson(in, JsonObject.class);
            if (json == null) return;
            for (ShortcutKind kind : ShortcutKind.values()) {
                JsonArray array = json.getAsJsonArray(kind.key());
                if (array == null) continue;
                List<String> list = new ArrayList<>();
                for (JsonElement element : array) {
                    String name = element.getAsString();
                    InputConstants.getKey(name); // throws for a name that is no key
                    list.add(name);
                }
                keys.put(kind, list);
            }
        } catch (IOException | RuntimeException e) {
            BogoSorterExtras.LOGGER.warn("Could not read {}; keeping the defaults for the rest", file, e);
        }
    }

    public static void save() {
        if (file == null) return;
        JsonObject json = new JsonObject();
        for (ShortcutKind kind : ShortcutKind.values()) {
            JsonArray array = new JsonArray();
            for (String name : keys.get(kind)) array.add(name);
            json.add(kind.key(), array);
        }
        try {
            Files.createDirectories(file.getParent());
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(json, out);
            }
        } catch (IOException e) {
            BogoSorterExtras.LOGGER.warn("Could not write {}", file, e);
        }
    }

    static void pressed(InputConstants.Key button) {
        buttons.add(button);
    }

    static void released(InputConstants.Key button) {
        buttons.remove(button);
    }

    static void forgetButtons() {
        buttons.clear();
    }

    static boolean held(InputConstants.Key key) {
        if (buttons.contains(key)) return true;
        if (key.getType() == InputConstants.Type.MOUSE) return false;
        //#if <=1.21.1
        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key.getValue());
        //#elif <=26.2
        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key.getValue());
        //#else
        return InputConstants.isKeyDown(key.getValue());
        //#endif
    }

    /** The bound key's name alone: NeoForge 26.4 saves the modifier with it, as "key.mouse.middle:CONTROL". */
    static String keyName(KeyMapping mapping) {
        String saved = mapping.saveString();
        int colon = saved.indexOf(':');
        return colon < 0 ? saved : saved.substring(0, colon);
    }

    /** Whether all the shortcut's keys are down; {@code pressed} counts as down whatever the keyboard says. */
    static boolean active(ShortcutKind kind, InputConstants.Key pressed) {
        List<String> names = keys.get(kind);
        if (names == null || names.isEmpty()) return false;
        for (String name : names) {
            InputConstants.Key key = InputConstants.getKey(name);
            if (!key.equals(pressed) && !held(key)) return false;
        }
        return true;
    }

    /** Whether the key is one of the shortcut's. */
    static boolean uses(ShortcutKind kind, InputConstants.Key key) {
        for (String name : keys.get(kind)) {
            if (InputConstants.getKey(name).equals(key)) return true;
        }
        return false;
    }

    /** GTNH shows LWJGL's names: "LMB + LCONTROL", "NONE". */
    static String display(List<String> names) {
        if (names.isEmpty()) return "NONE";
        List<String> out = new ArrayList<>();
        for (String name : names) out.add(lwjgl(name));
        return String.join(" + ", out);
    }

    private static String lwjgl(String name) {
        if (name.startsWith("key.mouse.")) {
            String button = name.substring("key.mouse.".length());
            return switch (button) {
                case "left" -> "LMB";
                case "right" -> "RMB";
                case "middle" -> "MMB";
                // GTNH counts the buttons from 0, the game's names from 1: the first side button is "Mouse 3"
                default -> "Mouse " + (Integer.parseInt(button) - 1);
            };
        }
        String key = name.startsWith("key.keyboard.") ? name.substring("key.keyboard.".length()) : name;
        String side = key.startsWith("left.") ? "L" : key.startsWith("right.") ? "R" : "";
        if (!side.isEmpty()) key = key.substring(key.indexOf('.') + 1);
        key = switch (key) {
            case "control" -> "CONTROL";
            case "alt" -> "MENU";
            case "shift" -> "SHIFT";
            case "win" -> "META";
            case "bracket" -> "BRACKET";
            case "enter" -> "RETURN";
            case "backspace" -> "BACK";
            case "caps.lock" -> "CAPITAL";
            case "page.up" -> "PRIOR";
            case "page.down" -> "NEXT";
            case "equal" -> "EQUALS";
            case "grave.accent" -> "GRAVE";
            case "scroll.lock" -> "SCROLL";
            case "print.screen" -> "SYSRQ";
            case "menu" -> "APPS";
            case "keypad.add" -> "ADD";
            case "keypad.subtract" -> "SUBTRACT";
            case "keypad.multiply" -> "MULTIPLY";
            case "keypad.divide" -> "DIVIDE";
            // 26.3 names the numeric keypad's dot "period"
            case "keypad.decimal", "keypad.period" -> "DECIMAL";
            case "keypad.equal" -> "NUMPADEQUALS";
            default -> key.startsWith("keypad.") ? "NUMPAD" + key.substring("keypad.".length()) : key;
        };
        return side + key.replace(".", "").toUpperCase(Locale.ROOT);
    }
}

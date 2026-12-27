package gtnhqol.bogosorter.client;

import codechicken.nei.api.API;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;

/**
 * What GTNH asks NEI, asked of NEI Rewrite. GTNH reads its input before NEI does (its reads are on Forge's events, NEI's
 * inside the screen), so the loader modules listen ahead of NEI Rewrite when it is installed, and ask it, as GTNH does
 * (CEH isNeiSearchFocused), whether one of its text boxes has the keyboard. It also says whether one of its windows
 * covers the mouse: GTNH's recipe window is a screen of its own, so there a covered slot cannot be pinned.
 *
 * <p>Both are asked with NEI's API. NEI 1.4.2 as released lacks those calls, so there they are asked by reflection. The
 * API's takesClick is not used: it is also true over any slot in NEI's delete mode, and GTNH pins and sorts before NEI
 * sees the click.
 *
 * <p>Only call this when NEI Rewrite is installed. Whatever it no longer has counts as "no".
 */
final class Nei {

    private static final String PACKAGE = "codechicken.nei.client.";
    /** Set once the NEI that runs turns out to lack the API call. */
    private static boolean noApi;
    /** NEI's API.coversPoint, or null. Found by name, so that the mod also builds against a NEI that lacks it. */
    private static final Method COVERS = coversPoint();

    private Nei() {
    }

    /**
     * Whether one of NEI's text boxes has the keyboard. The item search is asked here too: the viewer only reports it once
     * JEI's plugins have loaded, which NEI does in the background after a world is joined.
     */
    static boolean typing(Screen screen) {
        if (!noApi) {
            try {
                return API.isTyping();
            } catch (LinkageError e) {
                noApi = true;
            }
        }
        try {
            if (!active(screen)) return false;
            Object items = value("NEIClientEvents", "searchBox");
            if (items != null && ((EditBox) items).isFocused()) return true;
            Object recipes = shown("overlay", screen);
            if (recipes != null && (boolean) call(recipes, "searchFocused")) return true;
            Object tree = shown("tree", screen);
            if (tree != null && (boolean) call(tree, "searchFocused")) return true;
            Object window = shown("modalWin", screen);
            if (window != null && call(window, "typingBox") != null) return true;
            if ((boolean) call(value("NEIClientEvents", "QUANTITY"), "focused")) return true;
            // NEI's autofocus: the next typing key goes to the item search
            return (boolean) value("AutoFocus", "active");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static Method coversPoint() {
        try {
            return API.class.getMethod("coversPoint", double.class, double.class);
        } catch (NoSuchMethodException | LinkageError e) {
            return null;
        }
    }

    /** Whether something of NEI's is over that point of the current screen, or NEI is dragging a stack. */
    static boolean covers(Screen screen, double x, double y) {
        try {
            if (COVERS != null) return (boolean) COVERS.invoke(null, x, y);
            if (!active(screen)) return false;
            // The crafting tree and the presets window take every click
            if (shown("tree", screen) != null || shown("modalWin", screen) != null) return true;
            Object recipes = shown("overlay", screen);
            if (recipes != null && (boolean) method(recipes.getClass(), "contains", double.class, double.class)
                    .invoke(recipes, x, y)) {
                return true;
            }
            if ((boolean) value("SubsetMenu", "open")
                    && (boolean) method(type("SubsetMenu"), "contains", double.class, double.class).invoke(null, x, y)) {
                return true;
            }
            return (boolean) method(type("ItemDrag"), "active").invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Whether NEI takes input on this screen: its panel is on and not hidden. */
    private static boolean active(Screen screen) throws ReflectiveOperationException {
        return (boolean) method(type("NEIClientEvents"), "active", Screen.class).invoke(null, screen);
    }

    /** NEI's window of that name if it belongs to the screen, or null. */
    private static Object shown(String name, Screen screen) throws ReflectiveOperationException {
        Object window = value("NEIClientEvents", name);
        return window != null && call(window, "screen") == screen ? window : null;
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(PACKAGE + name);
    }

    private static Object value(String type, String name) throws ReflectiveOperationException {
        Field field = type(type).getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    private static Object call(Object on, String name) throws ReflectiveOperationException {
        return method(on.getClass(), name).invoke(on);
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters) throws ReflectiveOperationException {
        Method method = type.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }
}

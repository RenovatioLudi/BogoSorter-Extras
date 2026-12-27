package gtnhqol.bogosorter.client;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.bogosorter.Net;
import gtnhqol.bogosorter.server.Pins;
import gtnhqol.bogosorter.sort.Groups;
import gtnhqol.bogosorter.sort.ShortcutKind;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/**
 * The move and throw shortcuts on container screens (GTNH ClientEventHandler.handleInput and client/keybinds/KeyBind):
 * a shortcut acts on the press that completes its keys, and move single goes on every further input while held for 15
 * ticks or more. Two actions are at least 50 ms apart.
 */
final class ShortcutInput {

    /** The tick on which each shortcut's keys were all down, or -1. */
    private static final long[] since = new long[ShortcutKind.values().length];
    private static long ticks;
    private static long lastAction;
    private static double mouseX;
    private static double mouseY;

    static {
        Arrays.fill(since, -1);
    }

    private ShortcutInput() {
    }

    static void reset() {
        Arrays.fill(since, -1);
        lastAction = 0;
    }

    /** Once a tick: a mouse that moved counts as an input. */
    static void tick(Screen screen, double x, double y) {
        ticks++;
        boolean moved = x != mouseX || y != mouseY;
        mouseX = x;
        mouseY = y;
        if (moved && screen instanceof AbstractContainerScreen<?>) other(screen);
    }

    /**
     * An input that is not a press: the mouse moved, the wheel turned, or a key or button was let go. GTNH looks at its
     * shortcuts on every one, which is what repeats a held move single. True when a shortcut used it.
     */
    static boolean other(Screen screen) {
        // Keys held while a text box has the keyboard are being typed, not used
        if (screen instanceof AbstractContainerScreen<?> && Client.typing(screen)) {
            Arrays.fill(since, -1);
            return false;
        }
        update(null);
        return run(screen, false);
    }

    /** A key or mouse button went down on a screen; true when a shortcut used it. */
    static boolean press(Screen screen, InputConstants.Key key) {
        InputConstants.Key drop = dropKey();
        for (ShortcutKind kind : ShortcutKind.values()) {
            // The key was just pressed, so a combination it is part of is complete only from now
            if (ShortcutKeys.uses(kind, key) || kind.throwing() && key.equals(drop)) since[kind.ordinal()] = -1;
        }
        update(key);
        return run(screen, true);
    }

    private static InputConstants.Key dropKey() {
        return InputConstants.getKey(ShortcutKeys.keyName(Minecraft.getInstance().options.keyDrop));
    }

    private static void update(InputConstants.Key pressed) {
        InputConstants.Key drop = dropKey();
        for (ShortcutKind kind : ShortcutKind.values()) {
            int i = kind.ordinal();
            boolean down = ShortcutKeys.active(kind, pressed) && (!kind.throwing()
                    || !drop.equals(InputConstants.UNKNOWN) && (drop.equals(pressed) || ShortcutKeys.held(drop)));
            if (!down) since[i] = -1;
            else if (since[i] < 0) since[i] = ticks;
        }
    }

    /** {@code press}: a key or button just went down, rather than some other input having come with them held. */
    private static boolean run(Screen screen, boolean press) {
        if (!(screen instanceof AbstractContainerScreen<?>)) return false;
        Player player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator() || !Client.platform.serverHasMod()) return false;
        long now = System.nanoTime() / 1_000_000;
        if (lastAction != 0 && now - lastAction <= 50) return false;
        if (Client.platform.neiInstalled() && Client.coveredByNei(screen)) return false;
        Slot hovered = Client.slotUnderMouse(screen);
        Slot slot = hovered == null ? null : ClientSort.serverSlot(screen, player, hovered);
        if (slot == null) return false;
        AbstractContainerMenu menu = ClientSort.menu(screen, player);
        // In GTNH's order
        for (ShortcutKind kind : new ShortcutKind[] {ShortcutKind.MOVE_ALL, ShortcutKind.MOVE_ALL_SAME,
                ShortcutKind.MOVE_SINGLE, ShortcutKind.MOVE_SINGLE_EMPTY, ShortcutKind.THROW_ALL,
                ShortcutKind.THROW_ALL_SAME}) {
            if (!fires(kind) || !applies(kind, player, menu, slot, press)) continue;
            FriendlyByteBuf out = Net.message(Net.SHORTCUT);
            out.writeVarInt(menu.containerId);
            out.writeVarInt(menu.slots.indexOf(slot));
            out.writeEnum(kind);
            Client.platform.sendToServer(Net.bytes(out));
            lastAction = now;
            return true;
        }
        return false;
    }

    private static boolean fires(ShortcutKind kind) {
        long start = since[kind.ordinal()];
        if (start < 0) return false;
        long held = ticks - start;
        boolean repeats = kind == ShortcutKind.MOVE_SINGLE || kind == ShortcutKind.MOVE_SINGLE_EMPTY;
        return held == 0 || repeats && held >= 15;
    }

    /** What GTNH asks of the slot on the client before it sends anything (ShortcutHandler). */
    private static boolean applies(ShortcutKind kind, Player player, AbstractContainerMenu menu, Slot slot,
            boolean press) {
        return switch (kind) {
            case MOVE_ALL -> true;
            case MOVE_ALL_SAME -> slot.hasItem();
            // A result that goes to the cursor is only taken by a press: moving over it with the keys held would leave the
            // button's release to place what was just taken
            case MOVE_SINGLE, MOVE_SINGLE_EMPTY -> slot.hasItem()
                    && (press || !Groups.result(slot) || slot.getItem().getCount() == 1);
            case THROW_ALL, THROW_ALL_SAME -> slot.hasItem()
                    // Pins.index also knows a mod's wrapped player slots, as the server does
                    && (Pins.index(player, slot) >= 0 || Groups.sortable(menu, Groups.of(menu, player)));
        };
    }
}

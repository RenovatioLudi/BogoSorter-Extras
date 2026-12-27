package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.server.Pins;
import java.util.Locale;
import net.minecraft.client.Minecraft;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif
import net.minecraft.world.inventory.Slot;

/**
 * The pinned slots as the client draws them (GTNH client/PinnedSlotClient): the outline under the item, the icon over
 * the item but under its count.
 */
public final class PinSlots {

    /** The server's pins, one bit per main inventory slot. */
    static int mask;

    /** The slot being drawn that still needs its icon, and where its item goes. */
    private static Slot drawing;
    private static int drawX;
    private static int drawY;

    /**
     * GTNH draws the outline and icon while 1.7.10's item lighting is still on, which leaves them at about 40%
     * brightness (client/PinnedSlotClient.draw; see acceptance/ref/g2/pins2.png).
     */
    private static final int LIT = 0xFF676767;

    private PinSlots() {
    }

    /** The main inventory index of a slot that can be pinned, or -1. */
    static int pinIndex(Slot slot) {
        var player = Minecraft.getInstance().player;
        if (slot == null || player == null) return -1;
        int index = Pins.index(player, slot);
        return index >= 9 && index <= 35 ? index : -1;
    }

    private static boolean isPinned(Slot slot) {
        if (mask == 0) return false;
        int index = pinIndex(slot);
        return index >= 0 && Pins.isSet(mask, index);
    }

    /** Before a slot draws its item; (x, y) is where the item goes. */
    //#if <=1.21.1
    public static void begin(GuiGraphics g, Slot slot, int x, int y) {
    //#else
    public static void begin(GuiGraphicsExtractor g, Slot slot, int x, int y) {
    //#endif
        drawing = null;
        if (!isPinned(slot)) return;
        Draw.texture(g, Draw.gui("pins/" + shape() + "/" + shape() + "_outline"), x - 1, y - 1, 18, 18, 0, 0, 18, 18, 18, 18, LIT);
        if (!Config.showPinnedSlotIcon) return;
        drawing = slot;
        drawX = x;
        drawY = y;
    }

    /** Before an item's count and durability bar are drawn. */
    //#if <=1.21.1
    public static void decorations(GuiGraphics g, int x, int y) {
        if (drawing == null || x != drawX || y != drawY) return;
        icon(g, 175);
    }
    //#else
    public static void decorations(GuiGraphicsExtractor g, int x, int y) {
        if (drawing == null || x != drawX || y != drawY) return;
        icon(g, 0);
    }
    //#endif

    /** After a slot has drawn: the icon, if no item drew it (an empty slot). */
    //#if <=1.21.1
    public static void end(GuiGraphics g, Slot slot) {
        if (drawing != slot) return;
        icon(g, 275);
    }
    //#else
    public static void end(GuiGraphicsExtractor g, Slot slot) {
        if (drawing != slot) return;
        icon(g, 0);
    }
    //#endif

    //#if <=1.21.1
    private static void icon(GuiGraphics g, int z) {
    //#else
    private static void icon(GuiGraphicsExtractor g, int z) {
    //#endif
        drawing = null;
        int offset = Config.pinnedSlotIconOffset.ordinal() - 1;
        int variant = Config.pinnedSlotStyle.ordinal() % 3;
        //#if <=1.21.1
        g.pose().pushPose();
        g.pose().translate(0f, 0f, z);
        //#endif
        Draw.texture(g, Draw.gui("pins/" + shape() + "/" + shape() + "_" + variant), drawX + offset, drawY + offset,
                16, 16, 0, 0, 16, 16, 16, 16, LIT);
        //#if <=1.21.1
        g.pose().popPose();
        //#endif
    }

    /** "star", "dot" or "lock". */
    private static String shape() {
        String name = Config.pinnedSlotStyle.name();
        return name.substring(0, name.indexOf('_')).toLowerCase(Locale.ROOT);
    }
}

package gtnhqol.bogosorter.client;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
//#if 1.20.1
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
//#elif 1.21.1
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
//#elif <=26.3
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
//#endif

/**
 * The hotbar column swap (GTNH common/HotbarSwap): while Alt is held the three slots above the held one are shown,
 * scrolling picks one, and letting go of Alt swaps it with the held slot.
 */
public final class HotbarSwap {

    private static boolean showing;
    /** 0 for none, else 1 (bottom) to 3 (top). */
    private static int index;

    private HotbarSwap() {
    }

    static void reset() {
        showing = false;
        index = 0;
    }

    private static int selected(Inventory inventory) {
        //#if <=1.21.1
        return inventory.selected;
        //#else
        return inventory.getSelectedSlot();
        //#endif
    }

    private static boolean alt() {
        return ShortcutKeys.held(InputConstants.getKey("key.keyboard.left.alt"))
                || ShortcutKeys.held(InputConstants.getKey("key.keyboard.right.alt"));
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!Config.enableHotbarSwap || mc.player == null || mc.player.isSpectator() || !Client.platform.serverHasMod()) {
            reset();
            return;
        }
        // GTNH reads the keys only in the world: a screen leaves the column as it was
        if (Draw.screen() != null) return;
        if (showing && !alt()) {
            int held = selected(mc.player.getInventory());
            if (index != 0 && held <= 8) {
                FriendlyByteBuf out = Net.message(Net.HOTBAR_SWAP);
                out.writeVarInt(held);
                out.writeVarInt(held + (4 - index) * 9);
                Client.platform.sendToServer(Net.bytes(out));
            }
            reset();
        } else if (!showing && alt()) {
            showing = true;
            index = 0;
        }
    }

    /** A scroll in the world; true when the column takes it, so the held slot stays. */
    public static boolean scroll(double amount) {
        if (!showing || Draw.screen() != null || amount == 0) return false;
        index = Math.floorMod(index + (amount > 0 ? 1 : -1), 4);
        return true;
    }

    //#if <=1.21.1
    public static void render(GuiGraphics g) {
    //#else
    public static void render(GuiGraphicsExtractor g) {
    //#endif
        Minecraft mc = Minecraft.getInstance();
        if (!showing || !Config.enableHotbarSwap || mc.player == null) return;
        Inventory inventory = mc.player.getInventory();
        int held = selected(inventory);
        if (held > 8) return;
        int middle = g.guiWidth() / 2;
        int height = g.guiHeight();
        if (index != 0) frame(g, middle - 92 + held * 20, height - 39 - 18 * index);
        int x = middle - 90 + held * 20 + 2;
        int y = height - 89;
        for (int row = 1; row < 4; row++) {
            ItemStack stack = inventory.getItem(held + row * 9);
            if (!stack.isEmpty()) {
                //#if <=1.21.1
                g.renderItem(stack, x, y);
                g.renderItemDecorations(mc.font, stack, x, y);
                //#else
                g.item(stack, x, y);
                g.itemDecorations(mc.font, stack, x, y);
                //#endif
            }
            y += 18;
        }
    }

    /** The vanilla frame around the held hotbar slot. */
    //#if 1.20.1
    private static void frame(GuiGraphics g, int x, int y) {
        g.blit(new ResourceLocation("textures/gui/widgets.png"), x, y, 0, 22, 24, 24);
    }
    //#elif 1.21.1
    private static void frame(GuiGraphics g, int x, int y) {
        g.blitSprite(ResourceLocation.withDefaultNamespace("hud/hotbar_selection"), x, y, 24, 23);
    }
    //#elif <=26.3
    private static void frame(GuiGraphicsExtractor g, int x, int y) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/hotbar_selection"), x, y, 24, 23);
    }
    //#else
    private static void frame(GuiGraphicsExtractor g, int x, int y) {
        g.blitSprite(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("hud/hotbar_selection"), x, y, 24, 23);
    }
    //#endif
}

package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.BogoSorterExtras;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
//#if <=1.21.1
import com.mojang.blaze3d.systems.RenderSystem;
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

/** The few things that are spelled differently on each version. */
final class Draw {

    private Draw() {
    }

    static Screen screen() {
        //#if <=26.1.2
        return Minecraft.getInstance().screen;
        //#else
        return Minecraft.getInstance().gui.screen();
        //#endif
    }

    /** A part (u, v, uw, vh) of a texture, stretched to w by h and multiplied by an ARGB colour. */
    //#if <=1.21.1
    static void texture(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int u, int v, int uw, int vh,
            int texW, int texH, int argb) {
        RenderSystem.enableBlend();
        g.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
        g.blit(tex, x, y, w, h, u, v, uw, vh, texW, texH);
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }
    //#elif <=26.3
    static void texture(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int u, int v, int uw, int vh,
            int texW, int texH, int argb) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, uw, vh, texW, texH, argb);
    }
    //#else
    static void texture(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int u, int v, int uw, int vh,
            int texW, int texH, int argb) {
        g.blit(GuiPipeline.TEXTURED, tex, x, y, u, v, w, h, uw, vh, texW, texH, argb);
    }
    //#endif

    /** GTNH's button background (base_button.png, 18 by 18) stretched with a 1 pixel border, tinted. */
    //#if <=1.21.1
    static void button(GuiGraphics g, int x, int y, int width, int height, int argb) {
    //#else
    static void button(GuiGraphicsExtractor g, int x, int y, int width, int height, int argb) {
    //#endif
        int[] from = {0, 1, 17, 18};
        int[] atX = {x, x + 1, x + width - 1, x + width};
        int[] atY = {y, y + 1, y + height - 1, y + height};
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                texture(g, gui("base_button"), atX[i], atY[j], atX[i + 1] - atX[i], atY[j + 1] - atY[j],
                        from[i], from[j], from[i + 1] - from[i], from[j + 1] - from[j], 18, 18, argb);
            }
        }
    }

    //#if <=1.21.1
    static ResourceLocation gui(String name) {
    //#else
    static Identifier gui(String name) {
    //#endif
        return BogoSorterExtras.id("textures/gui/" + name + ".png");
    }
}

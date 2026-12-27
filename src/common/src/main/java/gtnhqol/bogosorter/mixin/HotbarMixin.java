package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.client.HotbarSwap;
import gtnhqol.bogosorter.client.Ticker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if 1.20.1
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
//#elif 1.21.1
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
//#elif 26.1.2
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#elif <=26.3
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
//#else
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
//#endif

/** The usage ticker and the hotbar column swap are drawn after the hotbar's items. */
//#if <=26.1.2
@Mixin(Gui.class)
//#else
@Mixin(Hud.class)
//#endif
public abstract class HotbarMixin {

    //#if 1.20.1
    @Inject(method = "renderHotbar", at = @At("TAIL"))
    private void bogosorter$ticker(float partial, GuiGraphics g, CallbackInfo ci) {
        Ticker.render(g, partial);
        HotbarSwap.render(g);
    }
    //#elif 1.21.1
    @Inject(method = "renderItemHotbar", at = @At("TAIL"))
    private void bogosorter$ticker(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
        Ticker.render(g, delta.getGameTimeDeltaPartialTick(false));
        HotbarSwap.render(g);
    }
    //#elif <=26.3
    @Inject(method = "extractItemHotbar", at = @At("TAIL"))
    private void bogosorter$ticker(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        Ticker.render(g, delta.getGameTimeDeltaPartialTick(false));
        HotbarSwap.render(g);
    }
    //#else
    @Inject(method = "extractItemHotbar", at = @At("TAIL"))
    private void bogosorter$ticker(GuiGraphicsExtractor g, CallbackInfo ci) {
        Ticker.render(g, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        HotbarSwap.render(g);
    }
    //#endif
}

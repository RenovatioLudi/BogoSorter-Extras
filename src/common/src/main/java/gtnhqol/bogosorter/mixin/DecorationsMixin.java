package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.client.PinSlots;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif

/** A pinned slot's icon goes over the item and under its count and durability bar. */
//#if <=1.21.1
@Mixin(GuiGraphics.class)
//#else
@Mixin(GuiGraphicsExtractor.class)
//#endif
public abstract class DecorationsMixin {

    //#if <=1.21.1
    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
            at = @At("HEAD"))
    private void bogosorter$icon(Font font, ItemStack stack, int x, int y, String count, CallbackInfo ci) {
        PinSlots.decorations((GuiGraphics) (Object) this, x, y);
    }
    //#else
    @Inject(method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
            at = @At("HEAD"))
    private void bogosorter$icon(Font font, ItemStack stack, int x, int y, String count, CallbackInfo ci) {
        PinSlots.decorations((GuiGraphicsExtractor) (Object) this, x, y);
    }
    //#endif
}

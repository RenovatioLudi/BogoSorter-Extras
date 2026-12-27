package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.client.PinSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
//#elif <=26.3
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
//#endif

/** Pinned slots: the outline before a slot draws its item, the icon (if no item drew it) after. */
//#if <=26.3
@Mixin(AbstractContainerScreen.class)
//#else
@Mixin(SlotWidget.class)
//#endif
public abstract class ContainerScreenMixin {

    //#if <=1.21.1
    @Inject(method = "renderSlot", at = @At("HEAD"))
    private void bogosorter$before(GuiGraphics g, Slot slot, CallbackInfo ci) {
        PinSlots.begin(g, slot, slot.x, slot.y);
    }

    @Inject(method = "renderSlot", at = @At("RETURN"))
    private void bogosorter$after(GuiGraphics g, Slot slot, CallbackInfo ci) {
        PinSlots.end(g, slot);
    }
    //#elif <=26.3
    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void bogosorter$before(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        PinSlots.begin(g, slot, slot.x, slot.y);
    }

    @Inject(method = "extractSlot", at = @At("RETURN"))
    private void bogosorter$after(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        PinSlots.end(g, slot);
    }
    //#else
    // 26.4 draws every slot as its own widget, at screen coordinates, with the item 1 pixel inside
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void bogosorter$before(GuiGraphicsExtractor g, CallbackInfo ci) {
        SlotWidget widget = (SlotWidget) (Object) this;
        if (widget.slot().isActive()) PinSlots.begin(g, widget.slot(), widget.getX() + 1, widget.getY() + 1);
    }

    @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
    private void bogosorter$after(GuiGraphicsExtractor g, CallbackInfo ci) {
        PinSlots.end(g, ((SlotWidget) (Object) this).slot());
    }
    //#endif

    //#if 26.2 26.3
    @Inject(method = "extractContents", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target =
            "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractLabels(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    private void bogosorter$buttons(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
        gtnhqol.bogosorter.client.SortButton.paintOverLabels((AbstractContainerScreen<?>) (Object) this, g);
    }
    //#endif
}

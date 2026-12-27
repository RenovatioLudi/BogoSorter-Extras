package gtnhqol.bogosorter.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
//#if <=26.3
import net.minecraft.world.inventory.Slot;
//#else
import net.minecraft.client.gui.components.inventory.SlotWidget;
//#endif

/** The window's corner and the slot under the mouse. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {

    @Accessor("leftPos")
    int bogosorter$leftPos();

    @Accessor("topPos")
    int bogosorter$topPos();

    //#if <=1.21.1
    /** The slot a click there would hit. */
    @Invoker("findSlot")
    Slot bogosorter$findSlot(double x, double y);
    //#endif

    //#if <=26.3
    @Accessor("hoveredSlot")
    Slot bogosorter$hoveredSlot();
    //#else
    @Invoker("getHoveredSlot")
    SlotWidget bogosorter$hoveredSlotWidget();
    //#endif
}

package gtnhqol.bogosorter.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
//#if <=1.21.1
import net.minecraft.world.inventory.ClickType;
//#else
import net.minecraft.world.inventory.ContainerInput;
//#endif

/** Clicks on the open screen's slots, handled by the screen exactly as the player's own are. */
final class Clicks {

    private Clicks() {
    }

    /** A click with mouse button {@code button}: 0 takes or puts a whole stack, 1 puts one item. */
    static void click(ServerPlayer player, AbstractContainerMenu menu, Slot slot, int button) {
        //#if <=1.21.1
        menu.clicked(menu.slots.indexOf(slot), button, ClickType.PICKUP, player);
        //#else
        menu.clicked(menu.slots.indexOf(slot), button, ContainerInput.PICKUP, player);
        //#endif
    }

    static void shiftClick(ServerPlayer player, AbstractContainerMenu menu, Slot slot) {
        //#if <=1.21.1
        menu.clicked(menu.slots.indexOf(slot), 0, ClickType.QUICK_MOVE, player);
        //#else
        menu.clicked(menu.slots.indexOf(slot), 0, ContainerInput.QUICK_MOVE, player);
        //#endif
    }
}

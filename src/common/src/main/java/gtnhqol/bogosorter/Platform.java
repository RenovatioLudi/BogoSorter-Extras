package gtnhqol.bogosorter;

import gtnhqol.bogosorter.server.Slots;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** What the shared code needs from the loader, on both sides. */
public interface Platform {

    Path configDir();

    /** Sends to one player; does nothing when their client does not have this mod. */
    void sendToPlayer(ServerPlayer player, byte[] data);

    /** The item slots of a block entity that is not a vanilla container (a drawer, a mod's barrel), or null. */
    Slots itemSlots(ServerLevel level, BlockPos pos, BlockEntity blockEntity);

    /** False when something (a claim mod, a protection plugin) cancels this player's right click on the block. */
    boolean canUseBlock(ServerPlayer player, BlockPos pos);

    /**
     * Ticks the stack burns in a furnace, for loaders that keep other mods' fuels outside vanilla's table (up to 1.21.1);
     * -1 to read vanilla's.
     */
    default int burnTime(ItemStack stack) {
        return -1;
    }

    /**
     * The inventory index of a slot that shows a player's main inventory through the loader's item handlers instead of
     * through the inventory itself, or -1.
     */
    default int playerSlot(Player player, Slot slot) {
        return -1;
    }
}

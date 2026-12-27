package gtnhqol.bogosorter.server;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** A container seen as numbered slots: vanilla containers here, the loaders' item handlers in their modules. */
public interface Slots {

    /** The first slot drop-off may use. */
    default int first() {
        return 0;
    }

    /** One past the last slot drop-off may use. */
    int end();

    ItemStack get(int slot);

    /** Puts as much of {@code stack} into the slot as it takes, without changing {@code stack}; returns how many. */
    int insert(int slot, ItemStack stack);

    static Slots of(Container container, int first, int end) {
        return new Slots() {
            @Override
            public int first() {
                return first;
            }

            @Override
            public int end() {
                return Math.min(end, container.getContainerSize());
            }

            @Override
            public ItemStack get(int slot) {
                return container.getItem(slot);
            }

            @Override
            public int insert(int slot, ItemStack stack) {
                ItemStack there = container.getItem(slot);
                int limit = Math.min(container.getMaxStackSize(), stack.getMaxStackSize());
                int moved = Math.min(stack.getCount(), limit - there.getCount());
                if (moved <= 0) return 0;
                if (there.isEmpty()) {
                    if (!container.canPlaceItem(slot, stack)) return 0;
                    container.setItem(slot, stack.copyWithCount(moved));
                } else {
                    there.grow(moved);
                }
                return moved;
            }
        };
    }
}

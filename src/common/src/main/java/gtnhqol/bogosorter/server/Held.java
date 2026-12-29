package gtnhqol.bogosorter.server;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The items of the player's that the open screen keeps where they are: the backpack or crate it was opened from, and the
 * like. Moving one would close the screen, leave it writing into a stack that is no longer there, or put it into itself.
 * No mod is named: a stack stays when the screen holds that very stack, or when a click could not lift it either.
 */
final class Held {

    private Held() {
    }

    /** Whether nothing here may move this stack of the player's inventory. */
    static boolean is(ServerPlayer player, ItemStack stack) {
        AbstractContainerMenu menu = player.containerMenu;
        if (stack.isEmpty() || menu == player.inventoryMenu || !owns(player.getInventory(), stack) || !modded(menu)) {
            return false;
        }
        if (keeps(menu, stack)) return true;
        for (Slot slot : menu.slots) {
            if (Pins.index(player, slot) >= 0 && slot.getItem() == stack) {
                return !slot.mayPickup(player) || !lifts(player, menu, slot);
            }
        }
        return false;
    }

    /** Whether another mod has a hand in the screen: its menu, or what one of its slots belongs to. */
    static boolean modded(AbstractContainerMenu menu) {
        if (!system(menu.getClass())) return true;
        for (Slot slot : menu.slots) {
            if (!system(slot.container.getClass())) return true;
        }
        return false;
    }

    private static boolean owns(Inventory inventory, ItemStack stack) {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i) == stack) return true;
        }
        return false;
    }

    /** Whether a click picks the slot's stack up. The slot gets that same stack back, so nothing is changed. */
    private static boolean lifts(ServerPlayer player, AbstractContainerMenu menu, Slot slot) {
        ItemStack stack = slot.getItem();
        int count = stack.getCount();
        ItemStack carried = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        Clicks.click(player, menu, slot, 0);
        // A click that closed the screen leaves on its cursor only what the closing did not give back to the player
        boolean lifted = !menu.getCarried().isEmpty();
        boolean closed = player.containerMenu != menu;
        menu.setCarried(closed ? ItemStack.EMPTY : carried);
        if (lifted) {
            stack.setCount(count);
            slot.set(stack);
        }
        // After the slot has its stack back, so that the saved cursor cannot land in it
        if (closed && !carried.isEmpty()) Sorting.give(player, carried);
        return lifted && !closed;
    }

    /** Whether the screen, or what its slots belong to, has this stack in a field of its own, or a step or two further. */
    private static boolean keeps(AbstractContainerMenu menu, ItemStack stack) {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Object> level = new ArrayList<>();
        level.add(menu);
        for (Slot slot : menu.slots) level.add(slot.container);
        for (int depth = 0; depth < 3; depth++) {
            List<Object> next = new ArrayList<>();
            for (Object object : level) {
                if (!seen.add(object)) continue;
                for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
                    if (system(type)) continue;
                    for (Field field : fields(type)) {
                        if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) continue;
                        Object value = read(field, object);
                        if (value == stack) return true;
                        if (value != null && !system(value.getClass())) next.add(value);
                    }
                }
            }
            level = next;
        }
        return false;
    }

    /** Java's own classes and the game's, whose fields hold nothing a mod's screen keeps for itself. */
    private static boolean system(Class<?> type) {
        String name = type.getName();
        return name.startsWith("java.") || name.startsWith("javax.") || name.startsWith("jdk.")
                || name.startsWith("net.minecraft.") || name.startsWith("com.mojang.") || name.startsWith("gtnhqol.");
    }

    private static Field[] fields(Class<?> type) {
        try {
            return type.getDeclaredFields();
        } catch (LinkageError e) {
            return new Field[0]; // one has the type of a mod that is not installed
        }
    }

    private static Object read(Field field, Object object) {
        try {
            field.setAccessible(true);
            return field.get(object);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null; // a class that does not allow it
        }
    }
}

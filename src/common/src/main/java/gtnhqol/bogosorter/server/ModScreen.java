package gtnhqol.bogosorter.server;

import gtnhqol.bogosorter.sort.Groups;
import gtnhqol.bogosorter.sort.ShortcutKind;
import gtnhqol.bogosorter.sort.Stacks;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Move all and move single on another mod's screen that cannot be sorted: backpacks, storage and machines. Nothing is put
 * into its slots from here. Items leave the player by the screen's own shift-click, and come back by clicks, so nothing
 * happens that the player's hand could not do.
 */
final class ModScreen {

    private ModScreen() {
    }

    /**
     * Another mod's screen that cannot be sorted, and on one that can, a slot outside its sorted parts: a ghost, a lock or
     * an output there must not be changed from here (GTNH leaves its own mods' such slots alone).
     */
    static boolean takes(ServerPlayer player, AbstractContainerMenu menu, Slot hovered) {
        return menu != player.inventoryMenu && Held.modded(menu)
                && (!Groups.sortable(menu, Groups.of(menu, player)) || Groups.containing(menu, player, hovered) == null);
    }

    static void run(ServerPlayer player, AbstractContainerMenu menu, Slot source, ShortcutKind kind) {
        switch (kind) {
            case MOVE_SINGLE -> moveSingle(player, menu, source, false);
            case MOVE_SINGLE_EMPTY -> moveSingle(player, menu, source, true);
            case MOVE_ALL -> moveAll(player, menu, source, false);
            case MOVE_ALL_SAME -> moveAll(player, menu, source, true);
            default -> {
            }
        }
    }

    /** Where the screen puts what leaves the player is its own choice, as for a shift-click: an empty slot or not. */
    private static void moveSingle(ServerPlayer player, AbstractContainerMenu menu, Slot source, boolean emptyOnly) {
        if (!source.hasItem() || source instanceof ResultSlot || !source.mayPickup(player)) return;
        if (playerIndex(player, source) >= 0) {
            send(player, menu, source, 1);
            return;
        }
        ItemStack stack = source.getItem();
        // A slot that takes nothing back (an output) only gives up its last item: the rest would have nowhere to go
        if (stack.getCount() > 1 && !source.mayPlace(stack.copy())) return;
        Slot target = target(player, menu, stack, emptyOnly);
        if (target == null) return;
        ItemStack carried = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        Clicks.click(player, menu, source, 0);
        if (player.containerMenu != menu) {
            closeCursor(player, menu, carried);
            return;
        }
        if (!menu.getCarried().isEmpty()) {
            // A lone item goes down with the left button: a right click would take something out of a bundle instead
            Clicks.click(player, menu, target, menu.getCarried().getCount() == 1 ? 0 : 1);
            if (player.containerMenu != menu) {
                closeCursor(player, menu, carried);
                return;
            }
            putBack(player, menu, source);
            if (player.containerMenu != menu) {
                closeCursor(player, menu, carried);
                return;
            }
        }
        menu.setCarried(carried);
    }

    /** Every stack on the hovered slot's side: the main inventory or the hotbar, or the screen's slots like that one. */
    private static void moveAll(ServerPlayer player, AbstractContainerMenu menu, Slot source, boolean sameOnly) {
        if (Groups.result(source) || sameOnly && !source.hasItem()) return;
        ItemStack like = source.getItem().copy();
        int pins = Pins.get(player);
        boolean fromPlayer = playerIndex(player, source) >= 0;
        for (Slot slot : side(player, menu, source)) {
            if (player.containerMenu != menu) return; // a click closed the screen
            if (slot != source && Pins.isSet(pins, Pins.index(player, slot))) continue;
            if (!slot.hasItem() || Groups.result(slot) || !slot.mayPickup(player)) continue;
            if (sameOnly && !Shortcuts.sameItem(slot.getItem(), like)) continue;
            if (Held.is(player, slot.getItem())) continue;
            if (fromPlayer) send(player, menu, slot, slot.getItem().getCount());
            else fetch(player, menu, slot);
        }
    }

    private static int playerIndex(ServerPlayer player, Slot slot) {
        int index = Pins.index(player, slot);
        return index >= 0 && index < 36 ? index : -1;
    }

    private static List<Slot> side(ServerPlayer player, AbstractContainerMenu menu, Slot source) {
        int index = playerIndex(player, source);
        Object backing = backing(source);
        // A mod may hand out a new wrapper each time it is asked: then only the wrappers' classes can be compared
        boolean fresh = backing(source) != backing;
        List<Slot> out = new ArrayList<>();
        for (Slot slot : menu.slots) {
            int other = playerIndex(player, slot);
            if (index >= 0 ? other >= 0 && other < 9 == index < 9
                    : other < 0 && slot.getClass() == source.getClass()
                            && (fresh ? backing(slot).getClass() == backing.getClass() : backing(slot) == backing)) {
                out.add(slot);
            }
        }
        return out;
    }

    /** What a slot's items belong to: the loaders' item handler slots all share one empty vanilla container. */
    private static Object backing(Slot slot) {
        for (String name : new String[] {"getItemHandler", "getResourceHandler"}) {
            try {
                Method get = slot.getClass().getMethod(name);
                get.setAccessible(true);
                return get.invoke(slot);
            } catch (ReflectiveOperationException | RuntimeException e) {
                // not that kind of slot
            }
        }
        return slot.container;
    }

    /**
     * Shift-clicks {@code amount} items of a player's slot into the screen. A screen with no room for them shuffles them
     * between the main inventory and the hotbar instead: what did not leave the player goes back where it was.
     */
    private static void send(ServerPlayer player, AbstractContainerMenu menu, Slot slot, int amount) {
        Inventory inventory = player.getInventory();
        int index = playerIndex(player, slot);
        ItemStack whole = inventory.getItem(index).copy();
        ItemStack part = whole.copy();
        part.setCount(amount);
        inventory.setItem(index, part);
        List<ItemStack> was = new ArrayList<>();
        for (int i = 0; i < inventory.getContainerSize(); i++) was.add(inventory.getItem(i).copy());
        int before = count(inventory, whole);
        Clicks.shiftClick(player, menu, slot);
        int moved = before - count(inventory, whole);
        boolean onlyThese = true;
        for (int i = 0; i < was.size(); i++) {
            ItemStack now = inventory.getItem(i);
            if (ItemStack.matches(now, was.get(i))) continue;
            onlyThese &= (now.isEmpty() || Stacks.same(now, whole))
                    && (was.get(i).isEmpty() || Stacks.same(was.get(i), whole));
        }
        if (onlyThese && moved >= 0 && moved <= amount) {
            for (int i = 0; i < was.size(); i++) {
                if (i != index && !ItemStack.matches(inventory.getItem(i), was.get(i))) inventory.setItem(i, was.get(i));
            }
            ItemStack left = whole.copy();
            left.setCount(whole.getCount() - moved);
            inventory.setItem(index, left.getCount() > 0 ? left : ItemStack.EMPTY);
            return;
        }
        // The screen gave something else in exchange: leave that as it is, and only return what was held back
        ItemStack rest = whole.copy();
        rest.setCount(whole.getCount() - amount);
        if (rest.getCount() <= 0) return;
        ItemStack now = inventory.getItem(index);
        if (now.isEmpty()) inventory.setItem(index, rest);
        else if (Stacks.same(now, rest) && now.getCount() + rest.getCount() <= now.getMaxStackSize()) now.grow(rest.getCount());
        else Sorting.give(player, rest);
    }

    private static int count(Inventory inventory, ItemStack like) {
        int count = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && Stacks.same(stack, like)) count += stack.getCount();
        }
        return count;
    }

    /** Takes a screen's slot into the inventory by clicks, as far as there is room outside the pinned slots. */
    private static void fetch(ServerPlayer player, AbstractContainerMenu menu, Slot source) {
        ItemStack stack = source.getItem();
        if (!source.mayPlace(stack.copy()) && room(player, menu, stack) < stack.getCount()) return;
        // An output that takes nothing back is taken once: it would refill and craft until the ingredients ran out
        boolean once = !source.mayPlace(stack.copy());
        ItemStack carried = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        // A slot holding more than one stack is taken a stack at a time
        while (source.hasItem() && source.mayPickup(player) && target(player, menu, source.getItem(), false) != null) {
            Clicks.click(player, menu, source, 0);
            if (player.containerMenu != menu) {
                closeCursor(player, menu, carried);
                return;
            }
            if (menu.getCarried().isEmpty()) break;
            while (!menu.getCarried().isEmpty()) {
                Slot target = target(player, menu, menu.getCarried(), false);
                if (target == null) break;
                int left = menu.getCarried().getCount();
                Clicks.click(player, menu, target, 0);
                if (player.containerMenu != menu) {
                    closeCursor(player, menu, carried);
                    return;
                }
                if (menu.getCarried().getCount() >= left) break;
            }
            if (!menu.getCarried().isEmpty()) {
                putBack(player, menu, source);
                if (player.containerMenu != menu) {
                    closeCursor(player, menu, carried);
                    return;
                }
                break;
            }
            if (once) break;
        }
        menu.setCarried(carried);
    }

    /** Returns the saved cursor and anything left on a closed menu's cursor to the player. */
    private static void closeCursor(ServerPlayer player, AbstractContainerMenu menu, ItemStack carried) {
        ItemStack left = menu.getCarried();
        if (!left.isEmpty()) {
            menu.setCarried(ItemStack.EMPTY);
            Sorting.give(player, left.copy());
        }
        if (!carried.isEmpty()) {
            Sorting.give(player, carried.copy());
        }
    }

    /** What is left on the cursor goes back where it came from, else into the inventory. */
    private static void putBack(ServerPlayer player, AbstractContainerMenu menu, Slot source) {
        ItemStack left = menu.getCarried();
        if (left.isEmpty()) return;
        if (source.mayPlace(left.copy()) && (!source.hasItem() || Stacks.same(source.getItem(), left))) {
            Clicks.click(player, menu, source, 0);
        }
        if (player.containerMenu != menu) return;
        if (!menu.getCarried().isEmpty()) {
            Sorting.give(player, menu.getCarried().copy());
            menu.setCarried(ItemStack.EMPTY);
        }
    }

    /** The player's slot the next item goes to: a stack of the same first, then an empty one; never a pinned one. */
    private static Slot target(ServerPlayer player, AbstractContainerMenu menu, ItemStack stack, boolean emptyOnly) {
        int pins = Pins.get(player);
        Slot empty = null;
        for (Slot slot : menu.slots) {
            if (playerIndex(player, slot) < 0 || Pins.isSet(pins, Pins.index(player, slot))) continue;
            ItemStack there = slot.getItem();
            if (there.isEmpty()) {
                if (empty == null && slot.mayPlace(stack.copy())) empty = slot;
            } else if (!emptyOnly && Stacks.same(there, stack) && slot.mayPlace(stack.copy())
                    && there.getCount() < Math.min(slot.getMaxStackSize(there), there.getMaxStackSize())) {
                return slot;
            }
        }
        return empty;
    }

    private static int room(ServerPlayer player, AbstractContainerMenu menu, ItemStack stack) {
        int pins = Pins.get(player);
        int room = 0;
        for (Slot slot : menu.slots) {
            if (playerIndex(player, slot) < 0 || Pins.isSet(pins, Pins.index(player, slot))) continue;
            ItemStack there = slot.getItem();
            if (!there.isEmpty() && !Stacks.same(there, stack) || !slot.mayPlace(stack.copy())) continue;
            room += Math.max(0, Math.min(slot.getMaxStackSize(stack), stack.getMaxStackSize()) - there.getCount());
        }
        return room;
    }
}

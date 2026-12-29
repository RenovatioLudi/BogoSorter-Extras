package gtnhqol.bogosorter.server;

import gtnhqol.bogosorter.sort.Groups;
import gtnhqol.bogosorter.sort.ShortcutKind;
import gtnhqol.bogosorter.sort.Stacks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The move and throw shortcuts on the server (GTNH ShortcutHandler). The other side of a slot is the main inventory for
 * a container slot and the container's group for a player slot; moves never go into a pinned slot or a crafting result,
 * and a slot the player cannot take from is never moved from.
 */
final class Shortcuts {

    private Shortcuts() {
    }

    static void run(ServerPlayer player, AbstractContainerMenu menu, Slot hovered, ShortcutKind kind) {
        if (Held.is(player, hovered.getItem())) return;
        // Another mod's screen moves by its own clicks where it cannot be sorted (spec section 8)
        if (!kind.throwing() && ModScreen.takes(player, menu, hovered)) ModScreen.run(player, menu, hovered, kind);
        else switch (kind) {
            case MOVE_SINGLE -> moveSingle(player, menu, hovered, false);
            case MOVE_SINGLE_EMPTY -> moveSingle(player, menu, hovered, true);
            case MOVE_ALL -> moveAll(player, menu, hovered, false);
            case MOVE_ALL_SAME -> moveAll(player, menu, hovered, true);
            case THROW_ALL -> throwAll(player, menu, hovered, false);
            case THROW_ALL_SAME -> throwAll(player, menu, hovered, true);
        }
        Sorting.sync(player, menu);
    }

    private static boolean playerSlot(ServerPlayer player, Slot slot) {
        int index = Pins.index(player, slot);
        return index >= 0 && index < 36;
    }

    /** The other side of a sortable screen's slot, or null. */
    private static List<Slot> target(ServerPlayer player, List<Groups.Group> groups, Slot source) {
        Groups.Group group = Groups.find(groups, playerSlot(player, source) ? Groups.Kind.CONTAINER : Groups.Kind.MAIN);
        return group == null || group.has(source) ? null : group.slots();
    }

    private static List<Slot> withoutPinned(ServerPlayer player, List<Slot> slots) {
        int pins = Pins.get(player);
        return slots.stream().filter(slot -> !Pins.isSet(pins, Pins.index(player, slot))
                && !Held.is(player, slot.getItem())).toList();
    }

    private static void moveSingle(ServerPlayer player, AbstractContainerMenu menu, Slot source, boolean emptyOnly) {
        // Never from a crafting grid's result (GTNH's SlotCrafting)
        if (!source.hasItem() || source instanceof ResultSlot || !source.mayPickup(player)) return;
        // Another result is only taken whole: one item moves and the rest stays on the cursor, which must be free for it
        boolean whole = Groups.result(source) && source.getItem().getCount() > 1;
        if (whole && !menu.getCarried().isEmpty()) return;
        List<Groups.Group> groups = Groups.of(menu, player);
        List<Slot> targets;
        if (Groups.sortable(menu, groups)) {
            targets = target(player, groups, source);
            if (targets == null) return;
        } else {
            boolean fromPlayer = playerSlot(player, source);
            targets = new ArrayList<>();
            for (Slot slot : menu.slots) {
                if (playerSlot(player, slot) != fromPlayer && !Groups.result(slot)) targets.add(slot);
            }
        }
        targets = withoutPinned(player, targets);
        if (player.containerMenu != menu) return; // trying a click on a held stack closed the screen
        // Looked at first: taking out and putting back would restart a furnace and count a trade as made
        if (!fits(targets, source.getItem().copyWithCount(1), emptyOnly)) return;
        int ask = whole ? source.getItem().getCount() : 1;
        ItemStack taken = source.remove(ask);
        if (taken.isEmpty()) return;
        // Taken before it is moved: a cartography table only then scales or locks its map
        source.onTake(player, taken);
        ItemStack one = taken.copyWithCount(1);
        if (emptyOnly) insert(targets, one, true);
        else insertAll(targets, one);
        // The finished item may no longer stack with what was there
        if (!one.isEmpty()) Sorting.give(player, one);
        if (taken.getCount() > 1) {
            ItemStack rest = taken.copyWithCount(taken.getCount() - 1);
            if (whole) menu.setCarried(rest);
            // A mod's slot may hand out more than it was asked for: the rest stays with the player
            else Sorting.give(player, rest);
        }
    }

    private static void moveAll(ServerPlayer player, AbstractContainerMenu menu, Slot source, boolean sameOnly) {
        List<Groups.Group> groups = Groups.of(menu, player);
        if (!Groups.sortable(menu, groups) || Groups.result(source) || !source.hasItem()) return;
        ItemStack like = source.getItem().copy();
        Groups.Group from = null;
        for (Groups.Group group : groups) {
            if (group.has(source)) from = group;
        }
        List<Slot> targets = target(player, groups, source);
        if (from == null || targets == null) return;
        targets = withoutPinned(player, targets);
        int pins = Pins.get(player);
        for (Slot slot : from.slots()) {
            if (player.containerMenu != menu) return; // trying a click on a held stack closed the screen
            if (slot != source && Pins.isSet(pins, Pins.index(player, slot))) continue;
            if (!slot.hasItem() || Groups.result(slot) || !slot.mayPickup(player)) continue;
            if (Held.is(player, slot.getItem())) continue;
            ItemStack stack = slot.getItem();
            if (sameOnly && !sameItem(stack, like)) continue;
            if (!fits(targets, stack.copyWithCount(1), false)) continue;
            ItemStack taken = slot.remove(stack.getCount());
            if (taken.isEmpty()) continue;
            slot.setChanged(); // as after a click: not every container marks itself when it gives up a stack
            ItemStack rest = taken.copy();
            insertAll(targets, rest);
            if (!rest.isEmpty()) rollback(player, slot, rest);
        }
    }

    /** Returns what did not fit to its source slot, or to the player if something else is there now. */
    private static void rollback(ServerPlayer player, Slot slot, ItemStack stack) {
        if (!slot.hasItem()) {
            slot.set(stack);
        } else if (Stacks.same(slot.getItem(), stack)) {
            slot.set(slot.getItem().copyWithCount(slot.getItem().getCount() + stack.getCount()));
        } else {
            Sorting.give(player, stack);
        }
    }

    private static void throwAll(ServerPlayer player, AbstractContainerMenu menu, Slot source, boolean sameOnly) {
        List<Groups.Group> groups = Groups.of(menu, player);
        if (!playerSlot(player, source) && !Groups.sortable(menu, groups)) return;
        if (Groups.result(source) || sameOnly && !source.hasItem()) return;
        ItemStack like = source.getItem().copy();
        Groups.Group from = null;
        for (Groups.Group group : groups) {
            if (group.has(source)) from = group;
        }
        if (from == null) return;
        int pins = Pins.get(player);
        for (Slot slot : from.slots()) {
            if (player.containerMenu != menu) return; // trying a click on a held stack closed the screen
            if (slot != source && Pins.isSet(pins, Pins.index(player, slot))) continue;
            if (!slot.hasItem() || Groups.result(slot) || !slot.mayPickup(player)) continue;
            if (Held.is(player, slot.getItem())) continue;
            if (sameOnly && !sameItem(slot.getItem(), like)) continue;
            ItemStack stack = slot.getItem().copy();
            slot.set(ItemStack.EMPTY);
            //#if <=26.2
            if (!slot.hasItem()) player.drop(stack, true);
            //#else
            if (!slot.hasItem()) player.drop(stack, true, net.minecraft.util.Prediction.SERVER_ONLY);
            //#endif
        }
    }

    /** GTNH's isItemEqual: the same item and damage, whatever the data. */
    static boolean sameItem(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getDamageValue() == b.getDamageValue();
    }

    /** Whether at least one item would fit, changing nothing. */
    private static boolean fits(List<Slot> slots, ItemStack one, boolean emptyOnly) {
        for (Slot slot : slots) {
            ItemStack there = slot.getItem();
            if (!there.isEmpty() && (emptyOnly || !Stacks.same(there, one)) || !slot.mayPlace(one)) continue;
            if (there.getCount() < Math.min(slot.getMaxStackSize(one), one.getMaxStackSize())) return true;
        }
        return false;
    }

    /** Partial stacks of the same thing first, then empty slots; {@code stack} keeps what did not fit. */
    private static void insertAll(List<Slot> slots, ItemStack stack) {
        if (stack.isStackable()) insert(slots, stack, false);
        if (!stack.isEmpty()) insert(slots, stack, true);
    }

    private static void insert(List<Slot> slots, ItemStack stack, boolean empty) {
        for (Slot slot : slots) {
            if (stack.isEmpty()) return;
            ItemStack there = slot.getItem();
            if (empty != there.isEmpty() || !empty && !Stacks.same(there, stack) || !slot.mayPlace(stack)) continue;
            int limit = Math.min(slot.getMaxStackSize(stack), stack.getMaxStackSize());
            int moved = Math.min(stack.getCount(), limit - there.getCount());
            if (moved <= 0) continue;
            ItemStack now = empty ? stack.copy() : there.copy();
            now.setCount(there.getCount() + moved);
            stack.shrink(moved);
            slot.set(now);
        }
    }
}

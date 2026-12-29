package gtnhqol.bogosorter.server;

import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.sort.Groups;
import gtnhqol.bogosorter.sort.SortOrder;
import gtnhqol.bogosorter.sort.Stacks;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
//#if <=1.21.1
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
//#endif
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A sort of one slot group (GTNH common/sort/SortHandler). */
public final class Sorting {

    private Sorting() {
    }

    static void sort(ServerPlayer player, AbstractContainerMenu menu, Slot hovered,
            SortOrder order, Map<Integer, SortOrder.ClientData> client) {
        Groups.Group group = Groups.containing(menu, player, hovered);
        if (group == null) return;
        List<Slot> slots = sortable(player, group);
        if (player.containerMenu != menu) return; // trying a click on a held stack closed the screen
        if (aprilFools() && player.getRandom().nextFloat() < 0.01f) {
            shuffle(slots);
            player.sendSystemMessage(Component.literal("Get Bogo'd!"));
        } else {
            sort(player, group.slots(), slots, order, client);
        }
        sync(player, menu);
    }

    /** Sends what a sort, a shortcut, a drop-off or a swap changed. */
    static void sync(ServerPlayer player, AbstractContainerMenu menu) {
        menu.broadcastChanges();
        //#if <=1.21.1
        // The creative screen drops those updates of the main inventory unless its inventory tab is open. Container -2
        // goes straight into the client's inventory, and leaves what is on the creative cursor alone.
        if (menu != player.inventoryMenu || !player.isCreative()) return;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < 36; i++) {
            player.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, i, inventory.getItem(i)));
        }
        //#endif
    }

    static boolean aprilFools() {
        LocalDate today = LocalDate.now();
        return today.getMonth() == Month.APRIL && today.getDayOfMonth() == 1;
    }

    /**
     * The group's slots without pinned ones, and only those the player can change (spec 5.4, GTNH's filter). The slots are
     * then set directly, so a server menu that guards its items only against clicks does not stop a sort or a move.
     */
    static List<Slot> sortable(ServerPlayer player, Groups.Group group) {
        int pins = Pins.get(player);
        List<Slot> out = new ArrayList<>();
        for (Slot slot : group.slots()) {
            if (Pins.isSet(pins, Pins.index(player, slot))) continue;
            ItemStack stack = slot.getItem();
            if (Held.is(player, stack)) continue;
            if (stack.isEmpty() || slot.mayPickup(player) || slot.mayPlace(stack.copy())) out.add(slot);
        }
        return out;
    }

    private static void sort(ServerPlayer player, List<Slot> group, List<Slot> slots, SortOrder order,
            Map<Integer, SortOrder.ClientData> client) {
        List<SortOrder.Pile> piles = gather(group, slots, client);
        if (piles.isEmpty()) return;
        piles.sort(order.comparator());
        int next = 0;
        ItemStack pile = piles.get(0).stack;
        for (Slot slot : slots) {
            if (pile == null) {
                slot.set(ItemStack.EMPTY);
                continue;
            }
            int max = Math.min(slot.getMaxStackSize(pile), pile.getMaxStackSize());
            if (max <= 0) {
                slot.set(ItemStack.EMPTY); // its stack is already among the piles: keeping it would double it
                continue;
            }
            if (Config.preventSplit && pile.getMaxStackSize() == 1) {
                slot.set(pile);
                pile = null;
            } else {
                slot.set(pile.split(max));
                if (pile.isEmpty()) pile = null;
            }
            if (pile == null && ++next < piles.size()) pile = piles.get(next).stack;
        }
        // What does not fit goes back to the player
        if (pile != null) give(player, pile);
        for (next++; next < piles.size(); next++) give(player, piles.get(next).stack);
    }

    /** The slots' stacks, merged where item, damage and data agree. The client's data goes by place in the group. */
    private static List<SortOrder.Pile> gather(List<Slot> group, List<Slot> slots,
            Map<Integer, SortOrder.ClientData> client) {
        List<SortOrder.Pile> piles = new ArrayList<>();
        for (Slot slot : slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            SortOrder.Pile same = null;
            if (!(Config.preventSplit && stack.getMaxStackSize() == 1)) {
                for (SortOrder.Pile pile : piles) {
                    if (Stacks.same(pile.stack, stack)) {
                        same = pile;
                        break;
                    }
                }
            }
            if (same != null) same.stack.grow(stack.getCount());
            else piles.add(new SortOrder.Pile(stack.copy(), client.get(group.indexOf(slot))));
        }
        return piles;
    }

    static void give(ServerPlayer player, ItemStack stack) {
        while (!stack.isEmpty()) {
            ItemStack part = stack.split(stack.getMaxStackSize());
            player.getInventory().add(part);
            //#if <=26.2
            if (!part.isEmpty()) player.drop(part, false);
            //#else
            if (!part.isEmpty()) player.drop(part, false, net.minecraft.util.Prediction.SERVER_ONLY);
            //#endif
        }
    }

    private static void shuffle(List<Slot> slots) {
        List<ItemStack> items = new ArrayList<>();
        for (Slot slot : slots) items.add(slot.getItem().copy());
        Collections.shuffle(items);
        for (int i = 0; i < slots.size(); i++) slots.get(i).set(items.get(i));
    }

    /** For the clear and randomize debug tools: operators, when the server allows them. */
    static void debug(ServerPlayer player, AbstractContainerMenu menu, Slot hovered, boolean randomize) {
        if (!Config.enableDebugTools || !operator(player)) return;
        Groups.Group group = Groups.containing(menu, player, hovered);
        if (group == null) return;
        List<Item> all = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item != Items.AIR) all.add(item);
        }
        for (Slot slot : sortable(player, group)) {
            if (!randomize) {
                slot.set(ItemStack.EMPTY);
            } else if (player.getRandom().nextFloat() < 0.3f) {
                slot.set(new ItemStack(all.get(player.getRandom().nextInt(all.size()))));
            }
        }
        sync(player, menu);
    }

    private static boolean operator(ServerPlayer player) {
        MinecraftServer server = ((ServerLevel) player.level()).getServer();
        //#if <=1.21.1
        return server.getPlayerList().isOp(player.getGameProfile());
        //#else
        return server.getPlayerList().isOp(player.nameAndId());
        //#endif
    }
}

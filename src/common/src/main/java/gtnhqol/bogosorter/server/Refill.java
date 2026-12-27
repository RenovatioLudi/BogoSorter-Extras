package gtnhqol.bogosorter.server;

import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.Net;
import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.sort.Stacks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//#if <=1.21.1
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ElytraItem;
//#else
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.Equippable;
//#endif

/**
 * Auto refill (GTNH common/refill/RefillHandler and DamageHelper): a replacement moves into the hand when the held stack
 * is used up, or when a tool is about to break. The server watches every way an item is used (the mixins call
 * {@link #before} and {@link #after} around them).
 */
public final class Refill {

    /** A player's own settings, as the client told them. */
    record Settings(boolean enabled, boolean fromPinned, int threshold) {
    }

    /** The held stack before a use. */
    public record Held(int slot, ItemStack stack) {
    }

    /** The inventory slots to search for each hotbar slot: the hotbar outwards from it, then the columns above. */
    private static final int[][] PROXIMITY = {
            {1, 2, 3, 4, 5, 6, 7, 8, 27, 18, 9, 28, 19, 10, 29, 20, 11, 30, 21, 12, 31, 22, 13, 32, 23, 14, 33, 24, 15, 34, 25, 16, 35, 26, 17},
            {0, 2, 3, 4, 5, 6, 7, 8, 28, 19, 10, 27, 18, 9, 29, 20, 11, 30, 21, 12, 31, 22, 13, 32, 23, 14, 33, 24, 15, 34, 25, 16, 35, 26, 17},
            {1, 3, 0, 4, 5, 6, 7, 8, 29, 20, 11, 28, 19, 10, 30, 21, 12, 27, 18, 9, 31, 22, 13, 32, 23, 14, 33, 24, 15, 34, 25, 16, 35, 26, 17},
            {2, 4, 1, 5, 0, 6, 7, 8, 30, 21, 12, 29, 20, 11, 31, 22, 13, 28, 19, 10, 32, 23, 14, 27, 18, 9, 33, 24, 15, 34, 25, 16, 35, 26, 17},
            {3, 5, 2, 6, 1, 7, 0, 8, 31, 22, 13, 30, 21, 12, 32, 23, 14, 29, 20, 11, 33, 24, 15, 28, 19, 10, 34, 25, 16, 27, 18, 9, 35, 26, 17},
            {4, 6, 3, 7, 2, 8, 1, 0, 32, 23, 14, 31, 22, 13, 33, 24, 15, 30, 21, 12, 34, 25, 16, 29, 20, 11, 35, 26, 17, 28, 19, 10, 27, 18, 9},
            {5, 7, 4, 8, 3, 2, 1, 0, 33, 24, 15, 32, 23, 14, 34, 25, 16, 31, 22, 13, 35, 26, 17, 30, 21, 12, 29, 20, 11, 28, 19, 10, 27, 18, 9},
            {6, 8, 5, 4, 3, 2, 1, 0, 34, 25, 16, 33, 24, 15, 35, 26, 17, 32, 23, 14, 31, 22, 13, 30, 21, 12, 29, 20, 11, 28, 19, 10, 27, 18, 9},
            {7, 6, 5, 4, 3, 2, 1, 0, 35, 26, 17, 34, 25, 16, 33, 24, 15, 32, 23, 14, 31, 22, 13, 30, 21, 12, 29, 20, 11, 28, 19, 10, 27, 18, 9},
    };

    private static final Map<UUID, Settings> SETTINGS = new HashMap<>();

    private Refill() {
    }

    static void settings(ServerPlayer player, boolean enabled, boolean fromPinned, int threshold) {
        SETTINGS.put(player.getUUID(), new Settings(enabled, fromPinned, Math.max(0, Math.min(32767, threshold))));
    }

    static void forget(UUID player) {
        SETTINGS.remove(player);
    }

    static void clear() {
        SETTINGS.clear();
    }

    private static int selected(Inventory inventory) {
        //#if <=1.21.1
        return inventory.selected;
        //#else
        return inventory.getSelectedSlot();
        //#endif
    }

    /** The held stack before a use, or null when nothing would be refilled. */
    public static Held before(ServerPlayer player) {
        Settings settings = SETTINGS.get(player.getUUID());
        if (settings == null || !settings.enabled || !Config.enableAutoRefillServer) return null;
        if (player.containerMenu != player.inventoryMenu) return null;
        int slot = selected(player.getInventory());
        ItemStack stack = player.getInventory().getItem(slot);
        return slot > 8 || stack.isEmpty() ? null : new Held(slot, stack.copy());
    }

    public static void after(ServerPlayer player, Held held) {
        if (held == null || player.containerMenu != player.inventoryMenu) return;
        Settings settings = SETTINGS.get(player.getUUID());
        Inventory inventory = player.getInventory();
        if (settings == null || selected(inventory) != held.slot) return;
        ItemStack before = held.stack;
        ItemStack now = inventory.getItem(held.slot);
        if (now.isEmpty() || leftover(before, now)) {
            refill(player, held.slot, before, false, settings);
        } else if (now.getItem() == before.getItem() && now.isDamageableItem() && now.getDamageValue() > before.getDamageValue()
                && settings.threshold > 0 && !armor(now) && usesLeft(now) <= settings.threshold) {
            refill(player, held.slot, now.copy(), true, settings);
        }
    }

    /** What using up an item leaves in its place: an empty bucket, bowl or bottle. */
    private static boolean leftover(ItemStack before, ItemStack now) {
        return now.getItem() != before.getItem()
                && (now.getItem() == Items.BUCKET || now.getItem() == Items.BOWL || now.getItem() == Items.GLASS_BOTTLE);
    }

    private static void refill(ServerPlayer player, int hot, ItemStack used, boolean swap, Settings settings) {
        List<Integer> slots = new ArrayList<>(36);
        for (int slot : PROXIMITY[hot]) slots.add(slot);
        boolean pinned = settings.fromPinned && Config.autoRefillFromPinnedSlotsServer;
        int found = find(player, slots, used, swap, pinned, settings.threshold);
        if (found < 0) return;
        Inventory inventory = player.getInventory();
        ItemStack replacement = inventory.getItem(found).copy();
        ItemStack left = swap ? ItemStack.EMPTY : inventory.getItem(hot).copy();
        inventory.setItem(hot, replacement);
        inventory.setItem(found, swap ? used.copy() : ItemStack.EMPTY);
        if (!left.isEmpty()) {
            inventory.add(left);
            //#if <=26.2
            if (!left.isEmpty()) player.drop(left, false);
            //#else
            if (!left.isEmpty()) player.drop(left, false, net.minecraft.util.Prediction.SERVER_ONLY);
            //#endif
        }
        // The client predicted the use: send it the inventory again, even where the server sees no change
        player.inventoryMenu.sendAllDataToRemote();
        BogoSorterExtras.platform.sendToPlayer(player, Net.bytes(Net.message(Net.REFILL_SOUND)));
    }

    /** The slot to take the replacement from, or -1 (GTNH handleRefill). */
    private static int find(ServerPlayer player, List<Integer> slots, ItemStack used, boolean swap, boolean pinned,
            int threshold) {
        ServerLevel level = (ServerLevel) player.level();
        boolean damageable = !(used.getItem() instanceof BlockItem) && durable(used);
        boolean exactOnly = !(used.getItem() instanceof BlockItem) && !damageable;
        Inventory inventory = player.getInventory();
        int pins = Pins.get(player);
        int first = -1;
        for (var iterator = slots.iterator(); iterator.hasNext();) {
            int slot = iterator.next();
            ItemStack stack = inventory.getItem(slot);
            if (!pinned && Pins.isSet(pins, slot) || stack.isEmpty()
                    || swap && damageable && (!durable(stack) || usesLeft(stack) <= threshold)) {
                iterator.remove();
                continue;
            }
            if (stack.getItem() != used.getItem() || !damageable && stack.getDamageValue() != used.getDamageValue()) continue;
            if (sameData(level, used, stack)) return slot;
            if (first < 0) first = slot;
        }
        if (first >= 0 && !exactOnly) return first;
        if (!damageable) return -1;
        // A tool of the same kinds, else one with all of these kinds or only some of them
        Set<String> kinds = kinds(used);
        if (kinds.isEmpty()) return -1;
        for (int slot : slots) {
            if (kinds(inventory.getItem(slot)).equals(kinds)) return slot;
        }
        for (int slot : slots) {
            Set<String> other = kinds(inventory.getItem(slot));
            if (other.isEmpty() || other.size() == kinds.size()) continue;
            if (other.size() > kinds.size() ? other.containsAll(kinds) : kinds.containsAll(other)) return slot;
        }
        return -1;
    }

    private static boolean sameData(ServerLevel level, ItemStack a, ItemStack b) {
        var left = Stacks.data(a, level);
        var right = Stacks.data(b, level);
        return left == null ? right == null : left.equals(right);
    }

    /** A damageable item, also one made unbreakable (which vanilla no longer calls damageable). */
    private static boolean durable(ItemStack stack) {
        return stack.getMaxDamage() > 0;
    }

    private static int usesLeft(ItemStack stack) {
        if (!stack.isDamageableItem()) return stack.getMaxDamage() > 0 ? Integer.MAX_VALUE : 0;
        return stack.getMaxDamage() - stack.getDamageValue();
    }

    private static boolean armor(ItemStack stack) {
        //#if <=1.21.1
        return stack.getItem() instanceof ArmorItem || stack.getItem() instanceof ElytraItem;
        //#else
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        return equippable != null && equippable.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
        //#endif
    }

    /** The tool kinds 1.7.10 Forge gives a tool: hoes and swords have none, so only the same item replaces one. */
    private static Set<String> kinds(ItemStack stack) {
        Map<String, Boolean> kinds = Map.of(
                "pickaxe", stack.is(ItemTags.PICKAXES),
                "axe", stack.is(ItemTags.AXES),
                "shovel", stack.is(ItemTags.SHOVELS));
        return kinds.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).collect(Collectors.toSet());
    }
}

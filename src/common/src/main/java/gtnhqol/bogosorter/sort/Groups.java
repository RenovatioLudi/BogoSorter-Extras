package gtnhqol.bogosorter.sort;

import gtnhqol.bogosorter.server.Pins;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MerchantResultSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
//#if <=1.21.1
import net.minecraft.world.inventory.HorseInventoryMenu;
//#else
import net.minecraft.world.inventory.AbstractMountInventoryMenu;
//#endif

/**
 * The parts of a screen that are sorted on their own (GTNH common/sort/GuiSortingContext, compat/DefaultCompat): the
 * player's main inventory and hotbar on every container screen, and the container's own slots for the containers GTNH
 * knows. Both sides build the same groups from the same menu.
 */
public final class Groups {

    public enum Kind { MAIN, HOTBAR, CONTAINER }

    public record Group(Kind kind, List<Slot> slots, int rowSize) {

        public boolean has(Slot slot) {
            return slots.contains(slot);
        }

        /** The rightmost slot of the top row, where the buttons go. */
        public Slot topRight() {
            Slot best = slots.get(0);
            for (Slot slot : slots) {
                if (slot.y < best.y || slot.y == best.y && slot.x > best.x) best = slot;
            }
            return best;
        }
    }

    /**
     * A container's own slots that are sorted: {@code count} of them (all if 0) after the first {@code skip}, in rows of
     * {@code rowSize} (as they are laid out if 0).
     */
    private record Storage(int skip, int count, int rowSize, boolean vertical, boolean playerVertical) {
        static Storage of(int skip, int count, int rowSize) {
            return new Storage(skip, count, rowSize, false, false);
        }

        /** With the buttons of both the container and the inventory in a column. */
        static Storage upright(int skip, int count, int rowSize) {
            return new Storage(skip, count, rowSize, true, true);
        }
    }

    private static final Storage LAID_OUT = Storage.of(0, 0, 0);
    /** Forestry's naturalist chests and backpacks: five pages, one of them on screen. */
    private static final Storage NATURALIST = Storage.upright(0, 0, 5);
    private static final String DRACONIC = "com.brandon3055.draconicevolution.inventory.DraconiumChestMenu";
    private static final String STATION = "slimeknights.tconstruct.tables.menu.CraftingStationContainerMenu";

    /**
     * Other mods' storage that GTNH sorts (compat/DefaultCompat), as it is today: by the menu's class, or by its menu type
     * where the class is shared.
     */
    private static final Map<String, Storage> MODDED = Map.ofEntries(
            // Nuclear Tech Mod's crates and safe, in its Continuum and NEXT ports
            Map.entry("com.hbm.inventory.container.ContainerCrate", LAID_OUT),
            Map.entry("com.hbm.inventory.container.ContainerCrateTungsten", LAID_OUT),
            Map.entry("com.hbm.inventory.container.ContainerCrateTemplate", LAID_OUT),
            Map.entry("com.hbm.inventory.container.ContainerSafe", LAID_OUT),
            Map.entry("com.hbm.inventory.container.MenuCrate", LAID_OUT),
            // NEXT 1.0.4 renamed MenuCrate
            Map.entry("com.hbm.inventory.container.CrateMenu", LAID_OUT),
            // EnderStorage's ender chest and pouch
            Map.entry("codechicken.enderstorage.container.ContainerEnderItemStorage", LAID_OUT),
            // AE2's Sky Stone Chest
            Map.entry("appeng.menu.implementations.SkyChestMenu", Storage.of(0, 0, 9)),
            // Draconic Evolution's chest: its screen places the slots, so the rows cannot be read from them
            Map.entry(DRACONIC, new Storage(0, 260, 26, false, true)),
            // ProjectE's chest, bag and condensers, past the condensers' target slot
            Map.entry("moze_intel.projecte.gameObjs.container.AlchChestContainer", Storage.upright(0, 104, 13)),
            Map.entry("moze_intel.projecte.gameObjs.container.AlchBagContainer", Storage.upright(0, 104, 13)),
            Map.entry("moze_intel.projecte.gameObjs.container.CondenserContainer",
                    new Storage(1, 91, 13, false, true)),
            Map.entry("moze_intel.projecte.gameObjs.container.CondenserMK2Container", Storage.upright(1, 42, 6)),
            // Immersive Engineering's crates
            Map.entry("blusunrize.immersiveengineering.common.gui.CrateMenu", Storage.of(0, 0, 9)),
            // Forestry's backpacks, naturalist chests and worktable
            Map.entry("forestry.storage.gui.ContainerBackpack", LAID_OUT),
            Map.entry("forestry.storage.gui.ContainerNaturalistBackpack", NATURALIST),
            Map.entry("forestry.core.gui.ContainerNaturalistInventory", NATURALIST),
            Map.entry("forestry.worktable.screens.WorktableMenu", Storage.of(0, 18, 9)),
            // Cooking for Blockheads' counter, cabinet and fridge
            Map.entry("net.blay09.mods.cookingforblockheads.menu.CounterMenu", LAID_OUT),
            Map.entry("net.blay09.mods.cookingforblockheads.menu.FridgeMenu", LAID_OUT),
            // Tinkers' Construct's chests (they scroll), and the chest beside a crafting station, past its crafting slots
            Map.entry("slimeknights.tconstruct.tables.menu.TinkerChestContainerMenu", Storage.of(0, 0, 8)),
            Map.entry(STATION, Storage.of(10, 0, 0)),
            // Mekanism's personal chest and barrel, placed or held
            Map.entry("mekanism:personal_storage_block", Storage.of(0, 0, 9)),
            Map.entry("mekanism:personal_storage_item", Storage.of(0, 0, 9)));

    private Groups() {
    }

    public static List<Group> of(AbstractContainerMenu menu, Player player) {
        List<Slot> main = new ArrayList<>();
        List<Slot> hotbar = new ArrayList<>();
        List<Slot> others = new ArrayList<>();
        for (Slot slot : menu.slots) {
            int index = Pins.index(player, slot);
            if (index >= 0 && index < 36) {
                (index < 9 ? hotbar : main).add(slot);
            } else if (slot.container != player.getInventory()) {
                others.add(slot);
            }
        }
        List<Group> groups = new ArrayList<>(3);
        if (!main.isEmpty()) groups.add(new Group(Kind.MAIN, main, Math.min(9, main.size())));
        if (!hotbar.isEmpty()) groups.add(new Group(Kind.HOTBAR, hotbar, Math.min(9, hotbar.size())));
        Storage storage = storage(menu);
        List<Slot> own = containerSlots(menu, others, storage);
        int columns = storage != null && storage.rowSize() > 0 ? storage.rowSize()
                : (int) own.stream().map(slot -> slot.x).distinct().count();
        // A crafting station's side chest is as wide as Tinkers' draws it
        if (menu.getClass().getName().equals(STATION)) columns = Math.max(3, Math.min(6, (own.size() + 8) / 9));
        if (own.size() >= 2 && own.size() >= columns) groups.add(new Group(Kind.CONTAINER, own, columns));
        return groups;
    }

    /** Chests (barrels, ender chests, chest carts and boats), shulker boxes, dispensers, droppers, hoppers, mounts,
     * Iron Chests and the storage in {@link #MODDED}. */
    private static List<Slot> containerSlots(AbstractContainerMenu menu, List<Slot> others, Storage storage) {
        if (menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof DispenserMenu
                || menu instanceof HopperMenu || menu.getClass().getName().contains("ironchest")) {
            return others;
        }
        if (storage == NATURALIST) return allPages(others);
        if (storage != null) {
            int from = Math.min(storage.skip(), others.size());
            int to = storage.count() == 0 ? others.size() : Math.min(from + storage.count(), others.size());
            return others.subList(from, to);
        }
        //#if <=1.21.1
        boolean mount = menu instanceof HorseInventoryMenu;
        //#else
        boolean mount = menu instanceof AbstractMountInventoryMenu;
        //#endif
        if (!mount) return List.of();
        // The chest of a donkey, mule or llama: its plain slots, not the saddle and armour ones
        return others.stream().filter(slot -> slot.getClass() == Slot.class).toList();
    }

    /**
     * GTNH sorts all the pages of a naturalist chest or backpack as one group. The screen has the slots of one page; the
     * rest are made here, on the same inventory, and take and give up what those on screen do.
     */
    private static List<Slot> allPages(List<Slot> page) {
        if (page.isEmpty()) return page;
        Slot shown = page.get(0);
        Map<Integer, Slot> onScreen = new HashMap<>();
        for (Slot slot : page) {
            if (slot.container == shown.container) onScreen.put(slot.getContainerSlot(), slot);
        }
        List<Slot> all = new ArrayList<>();
        for (int i = 0; i < shown.container.getContainerSize(); i++) {
            Slot slot = onScreen.get(i);
            // Far below the screen, so that no button is ever placed by it
            all.add(slot != null ? slot
                    //#if <=26.3
                    : new Slot(shown.container, i, 0, Integer.MAX_VALUE) {
                    //#else
                    : new Slot(shown.container, i, 0, Integer.MAX_VALUE, Slot.Section.CONTAINER) {
                    //#endif
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return shown.mayPlace(stack);
                }

                @Override
                public boolean mayPickup(Player player) {
                    return shown.mayPickup(player);
                }
            });
        }
        return all;
    }

    private static Storage storage(AbstractContainerMenu menu) {
        for (Class<?> type = menu.getClass(); type != AbstractContainerMenu.class; type = type.getSuperclass()) {
            Storage found = MODDED.get(type.getName());
            if (found != null) return found;
        }
        try {
            return MODDED.get(String.valueOf(BuiltInRegistries.MENU.getKey(menu.getType())));
        } catch (UnsupportedOperationException none) {
            return null; // the survival inventory and a mount's have no menu type
        }
    }

    /** How far right of the top right slot a column of buttons stands. */
    public static int columnShift(AbstractContainerMenu menu, Kind kind) {
        // GTNH moves the inventory's pair one pixel in on Draconic Evolution's chest (compat/DefaultCompat:109-115)
        return kind != Kind.CONTAINER && menu.getClass().getName().equals(DRACONIC) ? 17 : 18;
    }

    /** Whether a group's buttons stand in a column (GTNH's TOP_RIGHT_VERTICAL) instead of a row above it. */
    public static boolean vertical(AbstractContainerMenu menu, Kind kind) {
        if (menu instanceof InventoryMenu || menu.getClass().getName().contains("ironchest")) return true;
        if (menu instanceof DispenserMenu) return kind == Kind.CONTAINER;
        Storage storage = storage(menu);
        return storage != null && (kind == Kind.CONTAINER ? storage.vertical() : storage.playerVertical());
    }

    /** The group a slot belongs to, or null. */
    public static Group containing(AbstractContainerMenu menu, Player player, Slot slot) {
        for (Group group : of(menu, player)) {
            if (group.has(slot)) return group;
        }
        return null;
    }

    public static Group find(List<Group> groups, Kind kind) {
        for (Group group : groups) {
            if (group.kind() == kind) return group;
        }
        return null;
    }

    /**
     * A crafted result, a stonecutter's or an anvil's too: taking from one gives its whole stack and uses up the inputs,
     * whatever is asked.
     */
    public static boolean result(Slot slot) {
        return slot instanceof ResultSlot || slot instanceof MerchantResultSlot || slot.container instanceof ResultContainer;
    }

    /** What GTNH's shortcuts treat as a sortable screen: one with its own group, and the survival inventory. */
    public static boolean sortable(AbstractContainerMenu menu, List<Group> groups) {
        return menu instanceof InventoryMenu || find(groups, Kind.CONTAINER) != null;
    }
}

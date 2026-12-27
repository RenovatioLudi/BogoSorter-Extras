package gtnhqol.bogosorter.server;

import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.Net;
import gtnhqol.bogosorter.sort.Groups;
import gtnhqol.bogosorter.sort.ItemRule;
import gtnhqol.bogosorter.sort.NbtRule;
import gtnhqol.bogosorter.sort.ShortcutKind;
import gtnhqol.bogosorter.sort.SortConfig;
import gtnhqol.bogosorter.sort.SortOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The server side's entry points. The loader modules call these on the server thread. */
public final class Server {

    private Server() {
    }

    public static void handle(ServerPlayer player, byte[] data) {
        MinecraftServer server = ((ServerLevel) player.level()).getServer();
        try {
            FriendlyByteBuf in = Net.read(data);
            switch (in.readByte()) {
                case Net.DROPOFF -> DropOff.request(player, server);
                case Net.PIN_GET -> pins(player, false, in);
                case Net.PIN_TOGGLE -> pins(player, true, in);
                case Net.SORT -> sort(player, in);
                case Net.SHORTCUT -> shortcut(player, in);
                case Net.HOTBAR_SWAP -> swap(player, in.readVarInt(), in.readVarInt());
                case Net.REFILL_SETTINGS -> {
                    Refill.settings(player, in.readBoolean(), in.readBoolean(), in.readVarInt());
                    serverSettings(player);
                }
                case Net.DEBUG -> debug(player, in);
                case Net.PAGES_ASK -> pages(player, in);
                default -> BogoSorterExtras.LOGGER.debug("Unknown message from {}", player.getScoreboardName());
            }
        } catch (RuntimeException e) {
            BogoSorterExtras.LOGGER.warn("Bad message from {}", player.getScoreboardName(), e);
        }
    }

    /** The client names a slot of its open screen; only that screen's server side knows which slot it is (GTNH CPlayerPins). */
    private static void pins(ServerPlayer player, boolean toggle, FriendlyByteBuf in) {
        int windowId = in.readInt();
        int number = in.readVarInt();
        AbstractContainerMenu menu = player.containerMenu;
        if (menu.containerId != windowId) return;
        if (toggle && number >= 0 && number < menu.slots.size()) {
            Pins.toggle(player, Pins.index(player, menu.slots.get(number))); // nothing for a slot that cannot be pinned
        }
        FriendlyByteBuf out = Net.message(Net.PINS);
        out.writeInt(windowId);
        out.writeInt(Pins.get(player));
        BogoSorterExtras.platform.sendToPlayer(player, Net.bytes(out));
    }

    /** The slot of the player's open screen that a message names, or null. */
    private static Slot slot(ServerPlayer player, int windowId, int number) {
        AbstractContainerMenu menu = player.containerMenu;
        if (player.isSpectator() || menu.containerId != windowId || !menu.stillValid(player)) return null;
        return number >= 0 && number < menu.slots.size() ? menu.slots.get(number) : null;
    }

    private static void sort(ServerPlayer player, FriendlyByteBuf in) {
        Slot hovered = slot(player, in.readVarInt(), in.readVarInt());
        List<SortConfig.Ordered<ItemRule>> items = new ArrayList<>();
        for (int i = in.readVarInt(); i > 0; i--) {
            ItemRule rule = ItemRule.of(in.readUtf(64));
            boolean inverted = in.readBoolean();
            if (rule != null && items.size() < ItemRule.values().length) items.add(new SortConfig.Ordered<>(rule, inverted));
        }
        List<SortConfig.Ordered<NbtRule>> nbts = new ArrayList<>();
        for (int i = in.readVarInt(); i > 0; i--) {
            NbtRule rule = NbtRule.of(in.readUtf(64));
            boolean inverted = in.readBoolean();
            if (rule != null && nbts.size() < NbtRule.values().length) nbts.add(new SortConfig.Ordered<>(rule, inverted));
        }
        Map<Integer, SortOrder.ClientData> client = new HashMap<>();
        for (int i = in.readVarInt(); i > 0; i--) {
            client.put(in.readVarInt(), new SortOrder.ClientData(in.readUtf(), in.readVarInt()));
        }
        if (hovered == null) return;
        Sorting.sort(player, player.containerMenu, hovered,
                new SortOrder(items, nbts, (ServerLevel) player.level()), client);
    }

    /**
     * The stacks of a sorted part the client has only some of (a naturalist chest's other pages), so that it can tell their
     * names and colours. GTNH's client has every page.
     */
    private static void pages(ServerPlayer player, FriendlyByteBuf in) {
        int windowId = in.readVarInt();
        int number = in.readVarInt();
        Slot hovered = slot(player, windowId, number);
        Groups.Group group = hovered == null ? null : Groups.containing(player.containerMenu, player, hovered);
        if (group == null) return;
        FriendlyByteBuf out = Net.message(Net.PAGES);
        out.writeVarInt(windowId);
        out.writeVarInt(number);
        out.writeVarInt(group.slots().size());
        for (Slot slot : group.slots()) Net.writeStack(out, slot.getItem(), player.level().registryAccess());
        BogoSorterExtras.platform.sendToPlayer(player, Net.bytes(out));
    }

    private static void shortcut(ServerPlayer player, FriendlyByteBuf in) {
        Slot hovered = slot(player, in.readVarInt(), in.readVarInt());
        ShortcutKind kind = in.readEnum(ShortcutKind.class);
        if (hovered != null) Shortcuts.run(player, player.containerMenu, hovered, kind);
    }

    /** Swaps the held slot with one of the three above it (GTNH CHotbarSwap). */
    private static void swap(ServerPlayer player, int held, int other) {
        if (player.isSpectator() || held < 0 || held > 8 || other != held + 9 && other != held + 18 && other != held + 27) return;
        Inventory inventory = player.getInventory();
        ItemStack a = inventory.getItem(held);
        ItemStack b = inventory.getItem(other);
        if (a.isEmpty() || b.isEmpty() || Held.is(player, a) || Held.is(player, b)) return;
        inventory.setItem(held, b);
        inventory.setItem(other, a);
        Sorting.sync(player, player.inventoryMenu);
    }

    private static void debug(ServerPlayer player, FriendlyByteBuf in) {
        Slot hovered = slot(player, in.readVarInt(), in.readVarInt());
        boolean randomize = in.readBoolean();
        if (hovered != null) Sorting.debug(player, player.containerMenu, hovered, randomize);
    }

    private static void serverSettings(ServerPlayer player) {
        FriendlyByteBuf out = Net.message(Net.SERVER_SETTINGS);
        out.writeBoolean(Config.enableAutoRefillServer);
        out.writeBoolean(Config.autoRefillFromPinnedSlotsServer);
        out.writeBoolean(Config.preventSplit);
        out.writeBoolean(Config.enableDebugTools);
        out.writeVarInt(Config.dropoffRadius);
        BogoSorterExtras.platform.sendToPlayer(player, Net.bytes(out));
    }

    public static void leave(ServerPlayer player) {
        DropOff.forget(player.getUUID());
        Refill.forget(player.getUUID());
    }

    public static void tick(MinecraftServer server) {
        DropOff.tick(server);
    }

    public static void stopped() {
        DropOff.clear();
        Pins.unload();
        Refill.clear();
    }
}

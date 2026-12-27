package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.Net;
import gtnhqol.bogosorter.mixin.CreativeSlotAccessor;
import gtnhqol.bogosorter.sort.Groups;
import gtnhqol.bogosorter.sort.ItemRule;
import gtnhqol.bogosorter.sort.NbtRule;
import gtnhqol.bogosorter.sort.SortConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
//#if <=1.21.1
import net.minecraft.resources.ResourceLocation;
//#else
import net.minecraft.resources.Identifier;
//#endif

/** Asking the server to sort (GTNH ClientEventHandler.doSort). */
final class ClientSort {

    /** GTNH's sort keys share one 500 ms throttle (CEH:283, 296). */
    private static final Client.Throttle KEYS = new Client.Throttle();
    /** April 1's sorts since the last odd sound. */
    private static int fools;

    private ClientSort() {
    }

    static void reset() {
        KEYS.reset();
    }

    /** Whether the player may use the sorting at all here. */
    private static Player player() {
        Player player = Minecraft.getInstance().player;
        return player == null || player.isSpectator() || !Client.platform.serverHasMod() ? null : player;
    }

    /** The sort key on a container screen: the hovered slot's group. True when a sort was asked for. */
    static boolean hovered(Screen screen) {
        Player player = player();
        if (player == null || !(screen instanceof AbstractContainerScreen<?> container)) return false;
        Slot slot = Client.slotUnderMouse(screen);
        // Creative: only with nothing held over an empty slot or none, so that picking a block still works
        if (player.getAbilities().instabuild
                && (!container.getMenu().getCarried().isEmpty() || slot != null && slot.hasItem())) {
            return false;
        }
        AbstractContainerMenu menu = menu(screen, player);
        Slot target = slot == null ? null : serverSlot(screen, player, slot);
        if (target == null) return false;
        Groups.Group group = Groups.containing(menu, player, target);
        if (group == null || group.kind() == Groups.Kind.HOTBAR && !Config.enableHotbarSort) return false;
        if (!KEYS.pass(500)) return false;
        send(menu, target, group);
        return true;
    }

    /**
     * The sort key outside a GUI, in the world or on a container screen: the main inventory, then the hotbar if it may be
     * sorted.
     */
    static boolean outside(Screen screen) {
        Player player = player();
        if (player == null) return false;
        // The menu the server has open: it drops a sort for any other
        AbstractContainerMenu menu = screen == null ? player.inventoryMenu : menu(screen, player);
        List<Groups.Group> groups = new ArrayList<>(Groups.of(menu, player));
        groups.removeIf(group -> group.kind() != Groups.Kind.MAIN
                && (group.kind() != Groups.Kind.HOTBAR || !Config.enableHotbarSort));
        if (groups.isEmpty() || !KEYS.pass(500)) return false;
        for (Groups.Group group : groups) send(menu, group.slots().get(0), group);
        return true;
    }

    /** A sort button: its group, from any of its slots. */
    static void group(Screen screen, Groups.Group group) {
        Player player = player();
        if (player == null) return;
        AbstractContainerMenu menu = menu(screen, player);
        // A naturalist chest's group starts on its first page, which need not be the one on screen
        send(menu, group.slots().stream().filter(menu.slots::contains).findFirst().orElse(group.slots().get(0)), group);
    }

    /** The menu the server has for this screen: creative screens have their own on the client only. */
    static AbstractContainerMenu menu(Screen screen, Player player) {
        if (screen instanceof CreativeModeInventoryScreen) return player.inventoryMenu;
        return screen instanceof AbstractContainerScreen<?> container ? container.getMenu() : player.containerMenu;
    }

    /** The server menu's slot for a slot of the screen, or null. */
    static Slot serverSlot(Screen screen, Player player, Slot slot) {
        if (!(screen instanceof CreativeModeInventoryScreen)) return slot;
        if (slot instanceof CreativeSlotAccessor wrapper) return wrapper.bogosorter$target();
        if (slot.container != player.getInventory()) return null;
        for (Slot other : player.inventoryMenu.slots) {
            if (other.container == slot.container && other.getContainerSlot() == slot.getContainerSlot()) return other;
        }
        return null;
    }

    /**
     * Asks for a sort. Where the screen holds only part of the group (a naturalist chest shows one page of five) and a rule
     * needs names or colours, the other stacks are asked for first and the sort follows from {@link #pages}.
     */
    private static void send(AbstractContainerMenu menu, Slot slot, Groups.Group group) {
        boolean needed = SortConfig.items.stream()
                .anyMatch(entry -> entry.rule() == ItemRule.COLOR || entry.rule() == ItemRule.DISPLAY_NAME);
        if (needed && !menu.slots.containsAll(group.slots())) {
            FriendlyByteBuf ask = Net.message(Net.PAGES_ASK);
            ask.writeVarInt(menu.containerId);
            ask.writeVarInt(menu.slots.indexOf(slot));
            Client.platform.sendToServer(Net.bytes(ask));
            return;
        }
        send(menu, slot, group, group.slots().stream().map(Slot::getItem).toList());
    }

    /** The server's answer: the group's stacks in order. */
    static void pages(FriendlyByteBuf in) {
        Player player = player();
        if (player == null) return;
        int windowId = in.readVarInt();
        int number = in.readVarInt();
        AbstractContainerMenu menu = player.containerMenu;
        if (menu.containerId != windowId || number < 0 || number >= menu.slots.size()) return;
        Slot slot = menu.slots.get(number);
        Groups.Group group = Groups.containing(menu, player, slot);
        if (group == null || in.readVarInt() != group.slots().size()) return;
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < group.slots().size(); i++) stacks.add(Net.readStack(in, player.level().registryAccess()));
        send(menu, slot, group, stacks);
    }

    private static void send(AbstractContainerMenu menu, Slot slot, Groups.Group group, List<ItemStack> stacks) {
        FriendlyByteBuf out = Net.message(Net.SORT);
        out.writeVarInt(menu.containerId);
        out.writeVarInt(menu.slots.indexOf(slot));
        out.writeVarInt(SortConfig.items.size());
        boolean color = false;
        boolean name = false;
        for (SortConfig.Ordered<ItemRule> entry : SortConfig.items) {
            out.writeUtf(entry.rule().key(), 64);
            out.writeBoolean(entry.inverted());
            color |= entry.rule() == ItemRule.COLOR;
            name |= entry.rule() == ItemRule.DISPLAY_NAME;
        }
        out.writeVarInt(SortConfig.nbts.size());
        for (SortConfig.Ordered<NbtRule> entry : SortConfig.nbts) {
            out.writeUtf(entry.rule().key(), 64);
            out.writeBoolean(entry.inverted());
        }
        List<Integer> filled = new ArrayList<>();
        if (color || name) {
            for (int i = 0; i < stacks.size(); i++) {
                if (!stacks.get(i).isEmpty()) filled.add(i);
            }
        }
        out.writeVarInt(filled.size());
        for (int i : filled) {
            ItemStack stack = stacks.get(i);
            out.writeVarInt(i);
            out.writeUtf(name ? ChatFormatting.stripFormatting(stack.getHoverName().getString()) : "");
            out.writeVarInt(color ? ItemColor.hue(stack) : 0);
        }
        Client.platform.sendToServer(Net.bytes(out));
        sound();
    }

    /** The sort sound; on April 1 now and then any other sound but music and records (GTNH playSortSound). */
    private static void sound() {
        SoundManager sounds = Minecraft.getInstance().getSoundManager();
        //#if <=1.21.1
        ResourceLocation id = ResourceLocation.tryParse(Config.sortSound);
        //#else
        Identifier id = Identifier.tryParse(Config.sortSound);
        //#endif
        java.time.LocalDate today = java.time.LocalDate.now();
        if (today.getMonth() == java.time.Month.APRIL && today.getDayOfMonth() == 1
                && ++fools >= (int) (Math.random() * 100)) {
            fools = 0;
            var all = sounds.getAvailableSounds().stream()
                    .filter(s -> !s.getPath().contains("music.") && !s.getPath().contains("records.")
                            && !s.getPath().contains("music_disc."))
                    .toList();
            if (!all.isEmpty()) id = all.get((int) (Math.random() * all.size()));
        }
        boolean chosen = id != null && sounds.getAvailableSounds().contains(id);
        //#if <=26.3
        SoundEvent event = chosen ? SoundEvent.createVariableRangeEvent(id) : SoundEvents.UI_BUTTON_CLICK.value();
        sounds.play(SimpleSoundInstance.forUI(event, 1.0f));
        //#else
        var event = chosen ? net.minecraft.core.Holder.direct(SoundEvent.createVariableRangeEvent(id))
                : SoundEvents.UI_BUTTON_CLICK;
        sounds.play(SimpleSoundInstance.forUI(event, 1.0f, 0.25f));
        //#endif
    }
}

package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.Net;
import gtnhqol.bogosorter.mixin.ContainerScreenAccessor;
import gtnhqol.bogosorter.mixin.RecipeBookAccessor;
import gtnhqol.bogosorter.server.Pins;
import gtnhqol.bogosorter.sort.Groups;
import gtnhqol.bogosorter.sort.SortConfig;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
//#if <=1.21.1
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
//#endif
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/** The client side's entry points. The loader modules create the keys and call these. */
public final class Client {

    public static ClientPlatform platform;
    public static KeyMapping dropoffKey;
    public static KeyMapping pinKey;
    public static KeyMapping configKey;
    public static KeyMapping sortKey;
    public static KeyMapping sortOutsideKey;
    /** Never pressed: its row in the controls list opens the shortcut screen (GTNH controls_button). */
    public static KeyMapping controlsKey;
    /** Set by the JEI plugin while a recipe viewer is running. */
    public static Viewer viewer;

    private static Screen lastScreen;
    /** As in GTNH the drop-off key, the drop-off button and the settings key each keep their own time. */
    private static final Throttle DROPOFF_KEY = new Throttle();
    static final Throttle DROPOFF_BUTTON = new Throttle();
    private static final Throttle CONFIG_KEY = new Throttle();
    /** GTNH takes the settings key at most this often (CEH:308-315). */
    private static final int CONFIG_KEY_MILLIS = 500;

    /** The keys and buttons this mod used up, whose release the screen must not see either. */
    private static final Set<InputConstants.Key> swallowed = new HashSet<>();
    private static boolean loaded;
    private static boolean settingsSent;
    /** Set by the keyboard mixin for the key event in hand: a held key repeating, which GTNH's screens never see. */
    private static boolean repeating;
    /** What the server last said of its settings (GTNH syncs the server options). */
    static boolean serverRefill = true;
    static boolean serverRefillFromPins = true;
    static boolean serverPreventSplit = true;
    static boolean serverDebugTools;
    static int serverDropoffRadius = 4;

    private Client() {
    }

    /** The sort rules and the shortcut keys, read once the game is up. */
    private static void load() {
        if (loaded) return;
        loaded = true;
        SortConfig.load(BogoSorterExtras.platform.configDir());
        ShortcutKeys.load(BogoSorterExtras.platform.configDir());
    }

    public static void tick() {
        load();
        syncPinModifier();
        Minecraft mc = Minecraft.getInstance();
        // In screens these keys arrive through keyPressed instead
        while (configKey.consumeClick()) {
            if (Draw.screen() == null && CONFIG_KEY.pass(CONFIG_KEY_MILLIS)) SettingsScreen.open(null);
        }
        while (dropoffKey.consumeClick()) requestDropOff(DROPOFF_KEY);
        while (sortOutsideKey.consumeClick()) {
            if (Draw.screen() == null) ClientSort.outside(null);
        }
        Screen screen = Draw.screen();
        if (screen != lastScreen) {
            lastScreen = screen;
            opened(screen);
        }
        ShortcutInput.tick(screen, mouseX(), mouseY());
        HotbarSwap.tick();
        if (mc.player != null) {
            Ticker.tick(mc.player);
            if (!settingsSent && platform.serverHasMod()) sendSettings();
        }
    }

    /** What pinSlotModifier and the pin key's binding both held at the last tick. */
    private static Config.Modifier pinModifier;

    /**
     * Forge and NeoForge keep a modifier on the binding itself, which the controls list shows and changes, as Controlling
     * does in GTNH. That one and pinSlotModifier are kept the same; at startup the option leads.
     */
    private static void syncPinModifier() {
        Config.Modifier bound = platform.bindingModifier(pinKey);
        if (bound == null) return;
        if (Config.pinSlotModifier != pinModifier) {
            if (bound != Config.pinSlotModifier) platform.setBindingModifier(pinKey, Config.pinSlotModifier);
        } else if (bound != pinModifier) {
            Config.pinSlotModifier = bound;
            Config.save();
        }
        pinModifier = Config.pinSlotModifier;
    }

    /** The refill options live on the client; the server is told on joining and after a change (GTNH CRefill). */
    static void sendSettings() {
        if (!platform.serverHasMod()) return;
        settingsSent = true;
        FriendlyByteBuf out = message(Net.REFILL_SETTINGS);
        out.writeBoolean(Config.enableAutoRefill);
        out.writeBoolean(Config.autoRefillFromPinnedSlots);
        out.writeVarInt(Config.autoRefillDamageThreshold);
        send(out);
    }

    private static void opened(Screen screen) {
        ShortcutInput.reset();
        ShortcutKeys.forgetButtons();
        swallowed.clear();
        if (!(screen instanceof AbstractContainerScreen<?>)) return;
        if (Minecraft.getInstance().level != null && platform.serverHasMod()) {
            sendPins(Net.PIN_GET, ((AbstractContainerScreen<?>) screen).getMenu(), 0);
        }
    }

    /** The buttons this mod adds to a screen: the drop-off button, and GTNH's sort and settings buttons. */
    public static List<AbstractWidget> buttons(Screen screen) {
        load();
        DropOffButton.forget();
        List<AbstractWidget> out = new ArrayList<>();
        if (screen instanceof InventoryScreen inventory && Config.showButton && Config.enableDropOff
                && platform.serverHasMod()) {
            out.add(new DropOffButton(inventory));
        }
        sortButtons(screen, out);
        return out;
    }

    /**
     * A pair for every group but the hotbar on the survival inventory and the containers with a group of their own
     * (GTNH common/sort/ButtonHandler). GTNH puts them beside the group in the survival inventory, on the dispenser and on
     * Iron Chests.
     */
    private static void sortButtons(Screen screen, List<AbstractWidget> out) {
        Player player = Minecraft.getInstance().player;
        if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof CreativeModeInventoryScreen
                || !Config.buttonEnabled || player == null || player.isSpectator() || !platform.serverHasMod()) {
            return;
        }
        AbstractContainerMenu menu = container.getMenu();
        List<Groups.Group> groups = Groups.of(menu, player);
        if (!Groups.sortable(menu, groups)) return;
        for (Groups.Group group : groups) {
            if (group.kind() == Groups.Kind.HOTBAR || group.slots().size() < group.rowSize()) continue;
            boolean vertical = Groups.vertical(menu, group.kind());
            out.add(new SortButton(container, group, false, vertical));
            out.add(new SortButton(container, group, true, vertical));
        }
    }

    //#if <=1.21.1
    /** Before a screen sees a key, where GTNH reads its keys (CEH onGuiKeyInput, Pre); true when it is used up. */
    public static boolean keyPressed(Screen screen, int key, int scan) {
        InputConstants.Key pressed = InputConstants.getKey(key, scan);
        if (pinKeyPressed(screen, key, scan)) return swallow(pressed);
        if (typing(screen)) return false;
        if (input(screen, pressed, sortOutsideKey.matches(key, scan), sortKey.matches(key, scan),
                configKey.matches(key, scan), dropoffKey.matches(key, scan))) {
            return swallow(pressed);
        }
        debug(screen);
        return false;
    }

    /** Before a screen sees a mouse button; true when it is used up. */
    public static boolean mousePressed(Screen screen, int button) {
        InputConstants.Key pressed = InputConstants.Type.MOUSE.getOrCreate(button);
        ShortcutKeys.pressed(pressed);
        if (pinClicked(screen, button)) return true;
        if (typing(screen)) return false;
        return input(screen, pressed, sortOutsideKey.matchesMouse(button), sortKey.matchesMouse(button),
                configKey.matchesMouse(button), dropoffKey.matchesMouse(button)) && swallow(pressed);
    }

    /**
     * The pin key alone. The platforms also ask it ahead of other mods' handlers, so that a sorter on the same button does
     * not take the press first: in GTNH the pin comes before the sort.
     */
    public static boolean pinKeyPressed(Screen screen, int key, int scan) {
        return pinKey.matches(key, scan) && pinByKey(screen);
    }

    /** As {@link #pinKeyPressed}, for a mouse button. */
    public static boolean pinClicked(Screen screen, int button) {
        return pinKey.matchesMouse(button) && pin(screen) && swallow(InputConstants.Type.MOUSE.getOrCreate(button));
    }
    //#else
    /** Before a screen sees a key, where GTNH reads its keys (CEH onGuiKeyInput, Pre); true when it is used up. */
    public static boolean keyPressed(Screen screen, net.minecraft.client.input.KeyEvent event) {
        InputConstants.Key pressed = InputConstants.getKey(event);
        if (pinKeyPressed(screen, event)) return swallow(pressed);
        if (typing(screen)) return false;
        if (input(screen, pressed, sortOutsideKey.matches(event), sortKey.matches(event), configKey.matches(event),
                dropoffKey.matches(event))) {
            return swallow(pressed);
        }
        debug(screen);
        return false;
    }

    /** Before a screen sees a mouse button; true when it is used up. */
    public static boolean mousePressed(Screen screen, net.minecraft.client.input.MouseButtonEvent event) {
        InputConstants.Key pressed = InputConstants.Type.MOUSE.getOrCreate(event.button());
        ShortcutKeys.pressed(pressed);
        if (pinClicked(screen, event)) return true;
        if (typing(screen)) return false;
        return input(screen, pressed, sortOutsideKey.matchesMouse(event), sortKey.matchesMouse(event),
                configKey.matchesMouse(event), dropoffKey.matchesMouse(event)) && swallow(pressed);
    }

    /**
     * The pin key alone. The platforms also ask it ahead of other mods' handlers, so that a sorter on the same button does
     * not take the press first: in GTNH the pin comes before the sort.
     */
    public static boolean pinKeyPressed(Screen screen, net.minecraft.client.input.KeyEvent event) {
        return pinKey.matches(event) && pinByKey(screen);
    }

    /** As {@link #pinKeyPressed}, for a mouse button. */
    public static boolean pinClicked(Screen screen, net.minecraft.client.input.MouseButtonEvent event) {
        return pinKey.matchesMouse(event) && pin(screen)
                && swallow(InputConstants.Type.MOUSE.getOrCreate(event.button()));
    }
    //#endif

    /** After the pin, in GTNH's order: the shortcuts, sort outside, sort, the settings key and drop-off. */
    private static boolean input(Screen screen, InputConstants.Key pressed, boolean outside, boolean sort, boolean config,
            boolean dropoff) {
        load();
        boolean container = screen instanceof AbstractContainerScreen<?>;
        // A mouse button never repeats, so a key that is held down and repeating does not hold back a click
        if (!repeating || pressed.getType() == InputConstants.Type.MOUSE) {
            if (ShortcutInput.press(screen, pressed)) return true;
            boolean clear = !platform.neiInstalled() || !coveredByNei(screen);
            if (outside && container && ClientSort.outside(screen)) return true;
            if (sort && clear && ClientSort.hovered(screen)) return true;
            if (config && config(screen)) return true;
        }
        // Not used up: the screen still gets the key, as in GTNH
        if (container && dropoff) requestDropOff(DROPOFF_KEY);
        return false;
    }

    /** Numpad 1 empties and numpad 2 fills the hovered slot's group, for operators on a server that allows it. */
    private static void debug(Screen screen) {
        if (!serverDebugTools || !platform.serverHasMod()) return;
        boolean clear = ShortcutKeys.held(InputConstants.getKey("key.keyboard.keypad.1"));
        if (!clear && !ShortcutKeys.held(InputConstants.getKey("key.keyboard.keypad.2"))) return;
        Player player = Minecraft.getInstance().player;
        Slot hovered = slotUnderMouse(screen);
        Slot slot = hovered == null || player == null ? null : ClientSort.serverSlot(screen, player, hovered);
        if (slot == null) return;
        AbstractContainerMenu menu = ClientSort.menu(screen, player);
        FriendlyByteBuf out = message(Net.DEBUG);
        out.writeVarInt(menu.containerId);
        out.writeVarInt(menu.slots.indexOf(slot));
        out.writeBoolean(!clear);
        send(out);
    }

    private static boolean swallow(InputConstants.Key key) {
        swallowed.add(key);
        return true;
    }

    /**
     * One of our buttons took a left click: the release is used up too. The sort button over the inventory reaches past
     * the window, where the game would read the release as throwing out the carried stack.
     */
    static void clickedButton() {
        swallow(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_LEFT));
    }

    /**
     * A mouse button pressed on whatever screen is open, taken where the input comes in: with NEI Rewrite installed
     * NeoForge and Forge read clicks there, ahead of NEI. True when it is used up.
     */
    public static boolean rawMousePressed(int button, int modifiers) {
        Screen screen = Draw.screen();
        //#if <=1.21.1
        return screen != null && mousePressed(screen, button);
        //#else
        return screen != null && mousePressed(screen, new net.minecraft.client.input.MouseButtonEvent(0, 0,
                new net.minecraft.client.input.MouseButtonInfo(button, modifiers)));
        //#endif
    }

    /** The pin button alone, taken where clicks come in: NeoForge and Forge read it there, ahead of other mods. */
    public static boolean rawPinPressed(int button, int modifiers) {
        Screen screen = Draw.screen();
        //#if <=1.21.1
        return screen != null && pinClicked(screen, button);
        //#else
        return screen != null && pinClicked(screen, new net.minecraft.client.input.MouseButtonEvent(0, 0,
                new net.minecraft.client.input.MouseButtonInfo(button, modifiers)));
        //#endif
    }

    /** A mouse button was let go on a screen; true when its press was used up, or a held move single used this. */
    public static boolean mouseReleased(int button) {
        DropOffButton.released();
        InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(button);
        ShortcutKeys.released(key);
        boolean used = ShortcutInput.other(Draw.screen());
        if (!swallowed.remove(key)) return used;
        // The screen never hears of this release, so the drag that a click on one of our buttons started is ended here:
        // on Fabric the container screen would otherwise hand the next release to that button instead of the slot
        Screen screen = Draw.screen();
        if (screen != null && button == InputConstants.MOUSE_BUTTON_LEFT) screen.setDragging(false);
        return true;
    }

    /** The wheel turned, on a screen or in the world, ahead of the game. True when it is used up. */
    public static boolean scrolled(double amount) {
        return HotbarSwap.scroll(amount) || ShortcutInput.other(Draw.screen());
    }

    /**
     * Every key event before the game acts on it, from the keyboard mixin. True to drop it: the drop key repeating while
     * "Hold Drop Key To Keep Dropping" is off.
     */
    //#if <=1.21.1
    public static boolean keyEvent(int key, int scan, int action) {
        repeating = action == InputConstants.REPEAT;
        // A key let go is an input too; the game gets it whatever the shortcuts do, or the key would stick
        if (action == InputConstants.RELEASE) ShortcutInput.other(Draw.screen());
        if (!repeating || Config.enableDropKeyRepeat || !Minecraft.getInstance().options.keyDrop.matches(key, scan)) {
            return false;
        }
    //#else
    public static boolean keyEvent(net.minecraft.client.input.KeyEvent event, int action) {
        repeating = action == InputConstants.REPEAT;
        // A key let go is an input too; the game gets it whatever the shortcuts do, or the key would stick
        if (action == InputConstants.RELEASE) ShortcutInput.other(Draw.screen());
        if (!repeating || Config.enableDropKeyRepeat || !Minecraft.getInstance().options.keyDrop.matches(event)) {
            return false;
        }
    //#endif
        Screen screen = Draw.screen();
        return screen == null || !typing(screen);
    }

    /** The settings key: opens the settings over a container screen and closes them; false on any other screen. */
    private static boolean config(Screen screen) {
        // The press is used up: the screen underneath could close the settings with it, and after closing them the
        // game would count it again and reopen them
        boolean open = screen instanceof SettingsScreen;
        if (!open && !(screen instanceof AbstractContainerScreen<?>)) return false;
        // Too soon: nothing happens, and the screen gets the press, as in GTNH
        if (!CONFIG_KEY.pass(CONFIG_KEY_MILLIS)) return false;
        if (open) screen.onClose();
        else SettingsScreen.open(screen);
        return true;
    }

    /** Whether a text box has the keyboard: the recipe viewer's, one on the screen, or the recipe book's. */
    static boolean typing(Screen screen) {
        if (screen instanceof SettingsScreen settings) return settings.typing();
        if (viewer != null && viewer.typing()) return true;
        if (platform.neiInstalled() && Nei.typing(screen)) return true;
        // Each box is asked, because the creative search box has the keyboard without having the screen's focus
        for (GuiEventListener child : screen.children()) {
            if (child instanceof EditBox box && box.canConsumeInput()) return true;
            //#if >1.21.1
            if (child instanceof RecipeBookComponent<?> book && searching(book)) return true;
            //#endif
        }
        //#if <=1.21.1
        // A furnace's recipe book is not one of its widgets
        return screen instanceof RecipeUpdateListener listener && searching(listener.getRecipeBookComponent());
        //#else
        return false;
        //#endif
    }

    //#if <=1.21.1
    private static boolean searching(RecipeBookComponent book) {
    //#else
    private static boolean searching(RecipeBookComponent<?> book) {
    //#endif
        if (!book.isVisible()) return false;
        EditBox box = ((RecipeBookAccessor) book).bogosorter$searchBox();
        return box != null && box.canConsumeInput();
    }

    /**
     * Whether the pin key's modifier is down. The keys themselves are asked: on a Mac the screen's own Ctrl is Command
     * before 26.x, and GTNH's pin chord is Ctrl.
     */
    private static boolean modifier() {
        return switch (Config.pinSlotModifier) {
            case CTRL -> eitherDown("control");
            case SHIFT -> eitherDown("shift");
            case ALT -> eitherDown("alt");
            case NONE -> true;
        };
    }

    private static boolean eitherDown(String key) {
        return ShortcutKeys.held(InputConstants.getKey("key.keyboard.left." + key))
                || ShortcutKeys.held(InputConstants.getKey("key.keyboard.right." + key));
    }

    static Slot slotUnderMouse(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) return null;
        //#if <=1.21.1
        ContainerScreenAccessor window = (ContainerScreenAccessor) container;
        Slot hovered = window.bogosorter$hoveredSlot();
        if (hovered == null) return null;
        // Draconic Evolution's chest leaves hidden slots on top of its first one, and they count as hovered
        Slot clicked = window.bogosorter$findSlot(mouseX(), mouseY());
        return clicked != null ? clicked : hovered;
        //#elif <=26.3
        return ((ContainerScreenAccessor) container).bogosorter$hoveredSlot();
        //#else
        var widget = ((ContainerScreenAccessor) container).bogosorter$hoveredSlotWidget();
        return widget == null ? null : widget.slot();
        //#endif
    }

    /** A held pin key that repeats is used up without toggling the pin again. */
    private static boolean pinByKey(Screen screen) {
        return repeating ? pinTarget(screen) != null : pin(screen);
    }

    /** The hovered slot a pin click or key is for, or null when it is for something else. */
    private static Slot pinTarget(Screen screen) {
        if (!modifier() || !platform.serverHasMod()) return null;
        // Under one of NEI's windows the slot is not the thing pointed at: the click is NEI's
        if (platform.neiInstalled() && coveredByNei(screen)) return null;
        Slot slot = slotUnderMouse(screen);
        return PinSlots.pinIndex(slot) < 0 ? null : slot;
    }

    /** Toggles the pin of the hovered slot; false when the click or key is not for that. */
    private static boolean pin(Screen screen) {
        Slot slot = pinTarget(screen);
        if (slot == null) return false;
        int index = PinSlots.pinIndex(slot);
        PinSlots.mask = Pins.toggled(PinSlots.mask, index);
        AbstractContainerMenu menu = ((AbstractContainerScreen<?>) screen).getMenu();
        sendPins(Net.PIN_TOGGLE, menu, menu.slots.indexOf(slot));
        return true;
    }

    static boolean coveredByNei(Screen screen) {
        return Nei.covers(screen, mouseX(), mouseY());
    }

    private static double mouseX() {
        Minecraft mc = Minecraft.getInstance();
        //#if <=26.3
        return mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
        //#else
        return mc.mouseHandler.getScaledXPos(mc.getWindow());
        //#endif
    }

    private static double mouseY() {
        Minecraft mc = Minecraft.getInstance();
        //#if <=26.3
        return mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
        //#else
        return mc.mouseHandler.getScaledYPos(mc.getWindow());
        //#endif
    }

    private static void sendPins(int type, AbstractContainerMenu menu, int slotNumber) {
        FriendlyByteBuf out = message(type);
        out.writeInt(menu.containerId);
        out.writeVarInt(slotNumber);
        send(out);
    }

    static void requestDropOff(Throttle throttle) {
        if (!Config.enableDropOff || !platform.serverHasMod()) return;
        if (!throttle.pass(Config.dropoffPacketThrottleInMS)) return;
        send(message(Net.DROPOFF));
    }

    private static FriendlyByteBuf message(int type) {
        return Net.message(type);
    }

    private static void send(FriendlyByteBuf out) {
        platform.sendToServer(Net.bytes(out));
    }

    /** A message from the server, on the client thread. */
    public static void receive(byte[] data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        FriendlyByteBuf in = Net.read(data);
        switch (in.readByte()) {
            case Net.DROPOFF_RESULT -> dropOffResult(in);
            case Net.THROTTLED -> chat(prefix().append(
                    Component.translatable("bogosort.message.dropoff.throttled").withStyle(ChatFormatting.RED)));
            case Net.PINS -> {
                in.readInt(); // the window it answers; only GTNH's backpack pins needed it
                PinSlots.mask = in.readInt();
            }
            case Net.SERVER_SETTINGS -> {
                serverRefill = in.readBoolean();
                serverRefillFromPins = in.readBoolean();
                serverPreventSplit = in.readBoolean();
                serverDebugTools = in.readBoolean();
                serverDropoffRadius = in.readVarInt();
            }
            // GTNH's mob.chicken.plop, at full volume (SRefillSound)
            case Net.REFILL_SOUND -> mc.getSoundManager()
                    //#if <=26.3
                    .play(SimpleSoundInstance.forUI(SoundEvents.CHICKEN_EGG, 1.0f, 1.0f));
                    //#else
                    .play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(SoundEvents.CHICKEN_EGG), 1.0f, 1.0f));
                    //#endif
            case Net.PAGES -> ClientSort.pages(in);
            default -> BogoSorterExtras.LOGGER.debug("Unknown message from the server");
        }
    }

    private static void dropOffResult(FriendlyByteBuf in) {
        int items = in.readVarInt();
        int affected = in.readVarInt();
        int total = in.readVarInt();
        int quotaHits = in.readVarInt();
        int count = in.readVarInt();
        List<Highlights.Target> targets = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            BlockPos pos = in.readBlockPos();
            targets.add(new Highlights.Target(pos, in.readBoolean()));
        }
        if (Config.dropoffRender) Highlights.show(targets);
        if (Config.dropoffChatMessage) {
            MutableComponent line = prefix().append(
                    Component.translatable("bogosort.message.dropoff.items_moved", red(items), red(affected), red(total)));
            if (quotaHits > 0) {
                line.append(Component.translatable("bogosort.message.dropoff.quota_reached_times", number(quotaHits))
                        .withStyle(ChatFormatting.RED));
            }
            chat(line);
        }
        //#if <=26.3
        SimpleSoundInstance click = SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 1.0f);
        //#else
        SimpleSoundInstance click = SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f, 1.0f);
        //#endif
        Minecraft.getInstance().getSoundManager().play(click);
    }

    private static MutableComponent prefix() {
        return Component.literal("[").append(Component.literal(BogoSorterExtras.NAME).withStyle(ChatFormatting.BLUE))
                .append("]: ");
    }

    private static Component red(long value) {
        return Component.literal(number(value)).withStyle(ChatFormatting.RED);
    }

    /** Grouped digits; from a trillion, three significant digits and an exponent (GTNHLib formatNumber). */
    static String number(long value) {
        if (value < 1_000_000_000_000L) return String.format(Locale.ROOT, "%,d", value);
        String[] parts = String.format(Locale.ROOT, "%.2e", (double) value).split("e\\+?");
        return parts[0] + "e" + Integer.parseInt(parts[1]);
    }

    private static void chat(Component line) {
        //#if <=1.21.1
        Minecraft.getInstance().player.displayClientMessage(line, false);
        //#else
        Minecraft.getInstance().player.sendSystemMessage(line);
        //#endif
    }

    public static void leftWorld() {
        // Also run on joining: a server switch through a proxy joins a new server without leaving the old one here
        PinSlots.mask = 0;
        Highlights.clear();
        Ticker.reset();
        ClientSort.reset();
        HotbarSwap.reset();
        ShortcutInput.reset();
        ShortcutKeys.forgetButtons();
        ItemColor.reset();
        swallowed.clear();
        settingsSent = false;
        serverDebugTools = false;
        DROPOFF_KEY.reset();
        DROPOFF_BUTTON.reset();
        CONFIG_KEY.reset();
    }

    /** Lets an action through only when more than the given time has passed since it last did. */
    static final class Throttle {

        private long last;

        boolean pass(long millis) {
            long now = System.nanoTime() / 1_000_000;
            if (last != 0 && now - last <= millis) return false;
            last = now;
            return true;
        }

        void reset() {
            last = 0;
        }
    }
}

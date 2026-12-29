package gtnhqol.bogosorter.client;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.sort.ShortcutKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//#endif

/**
 * GTNH's "BogoSorter Shortcut Controls" (client/keybinds/gui/BSGuiControls and BSGuiKeybindList): the move and throw
 * shortcuts, each a list of keys and mouse buttons that must all be held.
 */
public final class ShortcutScreen extends Screen {

    /** GTNH's order (BSKeybinds.ALL_KEYBINDS). */
    private static final ShortcutKind[] ROWS = {ShortcutKind.MOVE_ALL_SAME, ShortcutKind.MOVE_ALL,
            ShortcutKind.MOVE_SINGLE, ShortcutKind.MOVE_SINGLE_EMPTY, ShortcutKind.THROW_ALL_SAME,
            ShortcutKind.THROW_ALL};

    private final Screen parent;
    /**
     * GTNH adds a seventh row, "Pin Hovered Slot", when Controlling is not installed (BSKeybinds.ALL_KEYBINDS_WITH_PIN).
     * Here it edits the pin key and the pinSlotModifier option.
     */
    private final int count = Client.platform.controllingInstalled() ? ROWS.length : ROWS.length + 1;
    /** The row being edited, or -1. */
    private int editing = -1;
    /** The keys of the row being edited, as they were. */
    private List<String> before;
    /** The pin row's keys: the pin key and its modifier, written back when editing ends. */
    private List<String> pin;
    private final Button[] edit = new Button[count];
    private final Button[] reset = new Button[count];

    private ShortcutScreen(Screen parent) {
        super(Component.translatable("bogosorter.controls.title"));
        this.parent = parent;
    }

    static void open() {
        //#if <=26.1.2
        Minecraft.getInstance().setScreen(new ShortcutScreen(Minecraft.getInstance().screen));
        //#else
        Minecraft.getInstance().gui.setScreen(new ShortcutScreen(Minecraft.getInstance().gui.screen()));
        //#endif
    }

    @Override
    public void onClose() {
        //#if <=26.1.2
        Minecraft.getInstance().setScreen(parent);
        //#else
        Minecraft.getInstance().gui.setScreen(parent);
        //#endif
    }

    /** Closed by Esc, by death or by a disconnect: an unfinished edit is dropped, and the resets are kept. */
    @Override
    public void removed() {
        if (editing >= 0 && editing < ROWS.length) ShortcutKeys.keys.put(ROWS[editing], before);
        editing = -1;
        ShortcutKeys.save();
    }

    /** The left edge of a row, where 1.7.10's list puts it. */
    private int rowX() {
        return width / 2 - 124;
    }

    /** The top of a row. Like 1.7.10's list, a list shorter than its space (30 down to 62 off the bottom) is centred. */
    private int rowY(int row) {
        return 34 + Math.max(0, (height - 96 - 20 * count) / 2) + 20 * row;
    }

    @Override
    protected void init() {
        if (pin == null) pin = pinNames();
        for (int i = 0; i < count; i++) {
            int row = i;
            int y = rowY(i);
            edit[i] = addRenderableWidget(Button.builder(Component.empty(), button -> press(row))
                    .bounds(rowX() + 180, y, 50, 20).build());
            reset[i] = addRenderableWidget(Button.builder(Component.translatable("controls.reset"), button -> {
                reset(row);
                if (editing == row) editing = -1;
                update();
            }).bounds(rowX() + 235, y, 50, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> {
            stop();
            ShortcutKeys.save();
            onClose();
        }).bounds(width / 2 - 100, height - 29, 200, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("controls.resetAll"), button -> {
            for (int row = 0; row < count; row++) reset(row);
            update();
        }).bounds(width / 2 - 100, height - 52, 200, 20).build());
        update();
    }

    /** "Edit" starts taking keys into an emptied list; "Done" on the same row keeps them. */
    private void press(int row) {
        if (editing == row) {
            stop();
            ShortcutKeys.save();
        } else {
            // GTNH puts the row being edited back to its default
            if (editing >= 0) reset(editing);
            editing = row;
            before = new ArrayList<>(names(row));
            names(row).clear();
        }
        update();
    }

    private void stop() {
        if (editing == ROWS.length) savePin();
        editing = -1;
    }

    private List<String> names(int row) {
        return row < ROWS.length ? ShortcutKeys.keys.get(ROWS[row]) : pin;
    }

    private static List<String> defaults(int row) {
        return row < ROWS.length ? ShortcutKeys.defaults(ROWS[row])
                : List.of(Client.pinKey.getDefaultKey().getName(), "key.keyboard.left.control");
    }

    private void reset(int row) {
        if (row < ROWS.length) {
            ShortcutKeys.keys.put(ROWS[row], new ArrayList<>(defaults(row)));
        } else {
            pin = new ArrayList<>(defaults(row));
            savePin();
        }
    }

    /** The pin key and its modifier as GTNH keeps them: "MMB + LCONTROL". */
    private static List<String> pinNames() {
        List<String> names = new ArrayList<>();
        if (Client.pinKey.isUnbound()) return names;
        names.add(ShortcutKeys.keyName(Client.pinKey));
        switch (Config.pinSlotModifier) {
            case CTRL -> names.add("key.keyboard.left.control");
            case SHIFT -> names.add("key.keyboard.left.shift");
            case ALT -> names.add("key.keyboard.left.alt");
            case NONE -> {
            }
        }
        return names;
    }

    /**
     * The pin key is a mouse button if there is one, else the first key that is not a Ctrl, Shift or Alt, else the first
     * key. The first Ctrl, Shift or Alt beside it is the modifier; vanilla keys hold one key, so the rest is dropped.
     */
    private void savePin() {
        String main = pin.stream().filter(name -> name.startsWith("key.mouse.")).findFirst()
                .or(() -> pin.stream().filter(name -> modifierOf(name) == Config.Modifier.NONE).findFirst())
                .orElse(pin.isEmpty() ? null : pin.get(0));
        if (main != null) {
            Config.pinSlotModifier = pin.stream().filter(name -> !name.equals(main))
                    .map(ShortcutScreen::modifierOf).filter(modifier -> modifier != Config.Modifier.NONE)
                    .findFirst().orElse(Config.Modifier.NONE);
        }
        InputConstants.Key key = main == null ? InputConstants.UNKNOWN : InputConstants.getKey(main);
        Client.pinKey.setKey(key);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        Config.save();
        pin = pinNames();
    }

    private static Config.Modifier modifierOf(String name) {
        return name.endsWith(".control") ? Config.Modifier.CTRL
                : name.endsWith(".shift") ? Config.Modifier.SHIFT
                : name.endsWith(".alt") ? Config.Modifier.ALT : Config.Modifier.NONE;
    }

    private void update() {
        for (int i = 0; i < count; i++) {
            edit[i].setMessage(Component.translatable(editing == i ? "gui.done" : "bogosorter.controls.edit"));
            reset[i].active = !names(i).equals(defaults(i));
        }
    }

    private void add(InputConstants.Key key) {
        List<String> names = names(editing);
        if (!names.contains(key.getName())) names.add(key.getName());
        update();
    }

    private boolean keyWhileEditing(int code, InputConstants.Key key) {
        if (code == InputConstants.KEY_ESCAPE) {
            reset(editing);
            editing = -1;
            update();
        } else if (code == InputConstants.KEY_BACKSPACE) {
            List<String> names = names(editing);
            if (!names.isEmpty()) names.remove(names.size() - 1);
            update();
        } else if (!key.equals(InputConstants.UNKNOWN)) {
            add(key);
        }
        return true;
    }

    //#if <=1.21.1
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (editing >= 0) return keyWhileEditing(key, InputConstants.getKey(key, scan));
        return super.keyPressed(key, scan, modifiers);
    }

    /** A click on none of the buttons is one of the shortcut's buttons while editing. */
    @Override
    public boolean mouseClicked(double x, double y, int button) {
        boolean taken = super.mouseClicked(x, y, button);
        if (taken || editing < 0) return taken;
        add(InputConstants.Type.MOUSE.getOrCreate(button));
        return true;
    }
    //#else
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (editing >= 0) return keyWhileEditing(event.key(), InputConstants.getKey(event));
        return super.keyPressed(event);
    }

    /** A click on none of the buttons is one of the shortcut's buttons while editing. */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean taken = super.mouseClicked(event, doubleClick);
        if (taken || editing < 0) return taken;
        add(InputConstants.Type.MOUSE.getOrCreate(event.button()));
        return true;
    }
    //#endif

    //#if 1.20.1
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        rows(g);
    }
    //#elif <=1.21.1
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        rows(g);
    }
    //#elif <=26.3
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        rows(g);
    }
    //#else
    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        rows(g);
    }
    //#endif

    /** The title, and each row's name and keys. */
    //#if <=1.21.1
    private void rows(GuiGraphics g) {
    //#else
    private void rows(GuiGraphicsExtractor g) {
    //#endif
        int widest = 0;
        for (int i = 0; i < count; i++) widest = Math.max(widest, font.width(name(i)));
        text(g, title.getString(), width / 2 - font.width(title) / 2, 8, true);
        for (int i = 0; i < count; i++) {
            int y = rowY(i) + 4;
            text(g, name(i).getString(), rowX() + 70 - widest, y, false);
            String keys = ShortcutKeys.display(names(i));
            text(g, keys, width / 2 - font.width(keys) / 2, y, false);
        }
    }

    private static Component name(int row) {
        return Component.translatable("key.bogosorter."
                + (row < ROWS.length ? ROWS[row].name().toLowerCase(Locale.ROOT) : "pin_slot"));
    }

    /** GTNH shadows the title only (BSGuiControls, BSGuiKeybindList). */
    //#if <=1.21.1
    private void text(GuiGraphics g, String text, int x, int y, boolean shadow) {
        g.drawString(font, text, x, y, 0xFFFFFFFF, shadow);
    }
    //#else
    private void text(GuiGraphicsExtractor g, String text, int x, int y, boolean shadow) {
        g.text(font, text, x, y, 0xFFFFFFFF, shadow);
    }
    //#endif

    /**
     * The button in the controls list's "A Shortcuts Settings" row that opens this screen (GTNH BSButtonEntry), in place
     * of the row's key button.
     */
    public static Button button(int width) {
        return new ControlsButton(width);
    }

    private static final class ControlsButton extends
            //#if <=1.21.1
            Button
            //#else
            Button.Plain
            //#endif
    {

        private static final Component LABEL = Component.translatable("bogosorter.controls.configure");

        ControlsButton(int width) {
            super(0, 0, width, 20, LABEL, button -> open(), DEFAULT_NARRATION);
        }

        /** The list gives every key button the key's name each frame; this one keeps its own. */
        @Override
        public Component getMessage() {
            return LABEL;
        }

        /*
         * Lists that place the key button by its width put its right edge where the narrow one's was: it starts where the
         * key button starts, as in GTNH, and runs on over the reset button. On 1.21.1 Controlling sets x and y apart, and
         * 1.20.1 places the button by a fixed x.
         */
        //#if 1.21.1
        @Override
        public void setX(int x) {
            super.setX(x + getWidth() - 75);
        }
        //#elif >1.21.1
        @Override
        public void setPosition(int x, int y) {
            super.setPosition(x + getWidth() - 75, y);
        }
        //#endif
    }
}

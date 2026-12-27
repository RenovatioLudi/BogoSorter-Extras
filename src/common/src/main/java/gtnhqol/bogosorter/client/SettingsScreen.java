package gtnhqol.bogosorter.client;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.sort.ItemRule;
import gtnhqol.bogosorter.sort.NbtRule;
import gtnhqol.bogosorter.sort.SortConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//#endif

/**
 * GTNH's "Sort Config" screen (common/config/ConfigGui), which GTNH builds with ModularUI2. Positions, sizes, colours,
 * textures and widget behaviour are from that code and ModularUI2's vanilla theme; ModularUI2 is not used here.
 */
public final class SettingsScreen extends Screen {

    private static final int PANEL_W = 300;
    private static final int PANEL_H = 250;
    private static final int DARK = 0xFF404040;
    private static final int WHITE = 0xFFFFFFFF;
    /** ModularUI2 darkens everything behind a dialog. */
    private static final int DIALOG_SHADE = 0x7D101010;
    /** Pixels the lists move for one notch of the wheel. */
    private static final int SCROLL_SPEED = 30;
    private static final int ROW_GAP = 4;

    /** The screen the settings were opened over, which closing them goes back to. */
    private final Screen parent;

    //#if <=1.21.1
    private GuiGraphics g;
    //#else
    private GuiGraphicsExtractor g;
    //#endif

    private int page;
    private int rulePage;
    private final Scroll general = new Scroll();
    private final Scroll[] ruleScroll = {new Scroll(), new Scroll()};

    /** What can be clicked, in the order drawn: the last one under the mouse gets the click. */
    private final List<Hit> hits = new ArrayList<>();
    private Popup popup;
    private Menu menu;
    private TextBox focus;
    /** What follows the mouse while the left button is held. */
    private Drag drag;

    private int mouseX;
    private int mouseY;
    /** Whether the layer being drawn has the mouse: not while a dialog or a menu is above it. */
    private boolean live;
    private int[] clip;
    private int ticks;

    private Object tipOwner;
    private Object shownTipOwner;
    private int tipTicks;
    private int tipDelay;
    private List<Component> tipLines;

    private SettingsScreen(Screen parent) {
        super(Component.translatable("bogosort.gui.title"));
        this.parent = parent;
    }

    static void open(Screen parent) {
        //#if <=26.1.2
        Minecraft.getInstance().setScreen(new SettingsScreen(parent));
        //#else
        Minecraft.getInstance().gui.setScreen(new SettingsScreen(parent));
        //#endif
    }

    /** Whether one of the screen's text boxes has the keyboard. */
    boolean typing() {
        return focus != null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        //#if <=26.1.2
        Minecraft.getInstance().setScreen(parent);
        //#else
        Minecraft.getInstance().gui.setScreen(parent);
        //#endif
    }

    /** GTNH saves the options and the rules when the screen goes, however it goes. */
    @Override
    public void removed() {
        unfocus();
        Config.save();
        SortConfig.save();
        Client.sendSettings();
    }

    @Override
    public void tick() {
        ticks++;
        if (tipOwner != null && tipOwner.equals(shownTipOwner)) tipTicks++;
        else tipTicks = 0;
        shownTipOwner = tipOwner;
    }

    // ---- input ----

    private boolean press(double x, double y, int button) {
        int mx = (int) x;
        int my = (int) y;
        TextBox was = focus;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (mx >= hit.x && my >= hit.y && mx < hit.x + hit.w && my < hit.y + hit.h) {
                if (was != null && hit.box != was) unfocus();
                if (hit.press != null) hit.press.press(mx, my, button == InputConstants.MOUSE_BUTTON_LEFT);
                return true;
            }
        }
        unfocus();
        return true;
    }

    private void release() {
        drag = null;
    }

    private boolean wheel(double x, double y, double amount) {
        int mx = (int) x;
        int my = (int) y;
        if (popup != null) {
            popup.wheel(amount);
            return true;
        }
        if (menu != null) {
            if (menu.contains(mx, my)) {
                menu.scroll.by(amount);
                return true;
            }
            menu = null;
        }
        if (mx >= panelX() && mx < panelX() + PANEL_W && my >= panelY() && my < panelY() + PANEL_H) {
            if (page == 0) general.by(amount);
            else ruleScroll[rulePage].by(amount);
        }
        return true;
    }

    /** A key pressed; {@code inventory} says it is the inventory key, which closes what is on top, as in ModularUI2. */
    private boolean key(int key, boolean inventory, boolean control, boolean shift) {
        if (focus != null) {
            if (key == InputConstants.KEY_ESCAPE || key == InputConstants.KEY_RETURN
                    || key == InputConstants.KEY_NUMPADENTER) {
                unfocus();
            } else {
                focus.key(key, control, shift);
            }
            return true;
        }
        if (key == InputConstants.KEY_ESCAPE) {
            onClose();
        } else if (inventory) {
            if (popup != null) popup = null;
            else if (menu != null) menu = null;
            else onClose();
        } else {
            return false;
        }
        return true;
    }

    private boolean type(int codePoint) {
        if (focus == null) return false;
        focus.type(codePoint);
        return true;
    }

    //#if <=1.21.1
    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return press(x, y, button);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        release();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        boolean inventory = Minecraft.getInstance().options.keyInventory.matches(key, scan);
        return key(key, inventory, Screen.hasControlDown(), Screen.hasShiftDown()) || super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        return type(character) || super.charTyped(character, modifiers);
    }
    //#else
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return press(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        release();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean inventory = Minecraft.getInstance().options.keyInventory.matches(event);
        return key(event.key(), inventory, event.hasControlDownWithQuirk(), event.hasShiftDown()) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return type(event.codepoint()) || super.charTyped(event);
    }
    //#endif

    //#if 1.20.1
    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        return wheel(x, y, amount);
    }
    //#else
    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return wheel(x, y, scrollY);
    }
    //#endif

    // ---- drawing ----

    //#if <=1.21.1
    @Override
    public void render(GuiGraphics graphics, int x, int y, float partialTick) {
        g = graphics;
        draw(x, y);
    }
    //#elif <=26.3
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float partialTick) {
        g = graphics;
        draw(x, y);
    }

    /** GTNH leaves the world behind the screen as it is. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int x, int y, float partialTick) {
    }
    //#else
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        g = graphics;
        draw(graphics.mouseX(), graphics.mouseY());
    }

    /** GTNH leaves the world behind the screen as it is. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
    }
    //#endif

    private int panelX() {
        return (width - PANEL_W) / 2;
    }

    private int panelY() {
        return (height - PANEL_H) / 2;
    }

    private void draw(int x, int y) {
        mouseX = x;
        mouseY = y;
        if (drag != null) drag.move(x, y);
        hits.clear();
        tipOwner = null;
        clip = null;
        live = popup == null && (menu == null || !menu.contains(x, y));

        int left = panelX();
        int top = panelY();
        stretched("mui/vanilla_background", 195, 136, 4, left, top, PANEL_W, PANEL_H);
        String title = Component.translatable("bogosort.gui.title").getString();
        text(title, left + (int) (PANEL_W * 0.5F - font.width(title) * 0.5F), top + 6, DARK, false);
        fill(left + 4, top + 16, PANEL_W - 8, 1, DARK);
        pageButton(left + 4, top + 18, 146, 16, "bogosort.gui.tab.general.name", page == 0, false, () -> page = 0);
        pageButton(left + 150, top + 18, 146, 16, "bogosort.gui.tab.profiles.name", page == 1, false, () -> page = 1);
        if (page == 0) general(left + 4, top + 35, 292, 211);
        else profiles(left + 4, top + 37);

        if (menu != null) {
            live = true;
            layer();
            menu.draw();
            endLayer();
        }
        if (popup != null) {
            live = true;
            layer();
            fill(0, 0, width, height, DIALOG_SHADE);
            popup.draw();
            endLayer();
        }
        if (tipOwner != null && tipOwner.equals(shownTipOwner) && tipTicks >= tipDelay) {
            layer();
            tooltip(tipLines);
            endLayer();
        }
    }

    /** Puts what is drawn next above what is drawn so far. */
    private void layer() {
        //#if <=1.21.1
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 200f);
        //#else
        g.nextStratum();
        //#endif
    }

    private void endLayer() {
        //#if <=1.21.1
        g.pose().popPose();
        //#endif
    }

    // ---- the General page ----

    private void general(int x, int y, int w, int h) {
        // The list scrolls, so its rows are the panel's width less the padding and the scroll bar
        int content = 394;
        general.clamp(content, h);
        int scroll = general.offset();
        clip(x, y, w, h);
        int rowX = x + 5;
        int rowW = w - 10 - (content > h ? 4 : 0);
        fill(x + 32, y + 3 - scroll, 1, 247, 0xFF606060);
        int rowY = y + 2 + 2 - scroll;

        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.enable_hotbarSort", () -> Config.enableHotbarSort,
                v -> Config.enableHotbarSort = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.enable_refill", () -> Config.enableAutoRefill,
                v -> Config.enableAutoRefill = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosorter.config.autorefill.from_pinned",
                () -> Config.autoRefillFromPinnedSlots, v -> Config.autoRefillFromPinnedSlots = v, null);
        rowY = styleRow(rowX, rowY, rowW);
        rowY = offsetRow(rowX, rowY, rowW);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.pinned_slots.show_icon", () -> Config.showPinnedSlotIcon,
                v -> Config.showPinnedSlotIcon = v, null);
        rowY = thresholdRow(rowX, rowY);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.hotbar_scrolling", () -> Config.enableHotbarSwap,
                v -> Config.enableHotbarSwap = v, "bogosort.gui.hotbar_scrolling.tooltip");
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.button.enabled", () -> Config.buttonEnabled,
                v -> Config.buttonEnabled = v, "bogosort.gui.button.enabled");
        rowY = colorRow(rowX, rowY);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.dropoff_enable", () -> Config.enableDropOff,
                v -> Config.enableDropOff = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.dropoff_hotbar_enable", () -> Config.enableHotbarDropOff,
                v -> Config.enableHotbarDropOff = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.dropoffbutton_enable", () -> Config.showButton,
                v -> Config.showButton = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.dropoff_render", () -> Config.dropoffRender,
                v -> Config.dropoffRender = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.dropoff_chatmessage", () -> Config.dropoffChatMessage,
                v -> Config.dropoffChatMessage = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.dropkeyrepeat_enable", () -> Config.enableDropKeyRepeat,
                v -> Config.enableDropKeyRepeat = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.usageticker_enable", () -> Config.tickerEnabled,
                v -> Config.tickerEnabled = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.usageticker_mainhand", () -> Config.tickerMainHand,
                v -> Config.tickerMainHand = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.usageticker_offhand", () -> Config.tickerOffHand,
                v -> Config.tickerOffHand = v, null);
        rowY = toggle(rowX, rowY, rowW, "bogosort.gui.usageticker_armor", () -> Config.tickerArmor,
                v -> Config.tickerArmor = v, null);
        toggle(rowX, rowY, rowW, "bogosort.gui.usageticker_arrow", () -> Config.tickerArrows,
                v -> Config.tickerArrows = v, null);
        scissorOff();
        scrollDecorations(general, x, y, w, h, content);
    }

    /** A 14 by 14 toggle 8 pixels in, and its label 10 pixels past it (with the toggle's 8 pixel margin). */
    private int toggle(int x, int y, int w, String key, BooleanSupplier get, Consumer<Boolean> set, String tip) {
        texture("toggle_config", x + 8, y, 14, 14, 0, get.getAsBoolean() ? 14 : 0, 14, 14, 14, 28, WHITE);
        hit(x + 8, y, 14, 14, (mx, my, left) -> {
            set.accept(!get.getAsBoolean());
            click();
        });
        String name = Component.translatable(key).getString();
        label(name, x + 40, y, w - 40, 14);
        if (tip != null) {
            tip(key + "#toggle", x + 8, y, 14, 14, 10, tip);
            // GTNH's label with a tooltip is as wide as its text
            tip(key + "#label", x + 40, y, Math.min(font.width(name), w - 40), 14, 10, tip);
        }
        return y + 14 + ROW_GAP;
    }

    private int styleRow(int x, int y, int w) {
        int dropdown = x + w - 100;
        label(Component.translatable("bogosort.gui.pinned_slots.style").getString(), x + 40, y + 1, w - 162, 18);
        preview(dropdown - 22, y + 1, Config.pinnedSlotStyle);
        dropdown(dropdown, y + 1, styleName(Config.pinnedSlotStyle), () -> new Menu(dropdown, y + 19, 108,
                Config.PinStyle.values().length, (index, ox, oy) -> {
                    Config.PinStyle style = Config.PinStyle.values()[index];
                    preview(ox, oy, style);
                    label(styleName(style), ox + 21, oy, 100 - 21, 18);
                }, index -> Config.pinnedSlotStyle = Config.PinStyle.values()[index]));
        return y + 20 + ROW_GAP;
    }

    private int offsetRow(int x, int y, int w) {
        int dropdown = x + w - 100;
        label(Component.translatable("bogosort.gui.pinned_slots.icon_offset").getString(), x + 40, y + 1, w - 140, 18);
        dropdown(dropdown, y + 1, offsetName(Config.pinnedSlotIconOffset), () -> new Menu(dropdown, y + 19, 54,
                Config.IconOffset.values().length,
                (index, ox, oy) -> label(offsetName(Config.IconOffset.values()[index]), ox + 4, oy, 96, 18),
                index -> Config.pinnedSlotIconOffset = Config.IconOffset.values()[index]));
        return y + 20 + ROW_GAP;
    }

    private static String styleName(Config.PinStyle style) {
        return Component.translatable("bogosort.gui.pinned_slots.style." + style.name().toLowerCase(Locale.ROOT)).getString();
    }

    private static String offsetName(Config.IconOffset offset) {
        return Component.translatable("bogosort.gui.pinned_slots.icon_offset." + offset.name().toLowerCase(Locale.ROOT))
                .getString();
    }

    /** A slot with the pin style's outline and icon in it. */
    private void preview(int x, int y, Config.PinStyle style) {
        String name = style.name().toLowerCase(Locale.ROOT);
        String shape = name.substring(0, name.indexOf('_'));
        texture("mui/slot", x, y, 18, 18, 0, 0, 18, 18, 18, 18, WHITE);
        texture("pins/" + shape + "/" + shape + "_outline", x, y, 18, 18, 0, 0, 18, 18, 18, 18, WHITE);
        if (Config.showPinnedSlotIcon) {
            int offset = Config.pinnedSlotIconOffset.ordinal();
            texture("pins/" + shape + "/" + name, x + offset, y + offset, 16, 16, 0, 0, 16, 16, 16, 16, WHITE);
        }
    }

    private void dropdown(int x, int y, String value, java.util.function.Supplier<Menu> menuOf) {
        button(x, y, 100, 18, hovered(x, y, 100, 18));
        label(value, x + 4, y, 96, 18);
        hit(x, y, 100, 18, (mx, my, left) -> {
            menu = menuOf.get();
            click();
        });
    }

    private int thresholdRow(int x, int y) {
        fill(x, y, 30, 14, 0xFFB1B1B1);
        TextBox box = threshold;
        box.draw(x, y, 30, 14, true, DARK);
        label(Component.translatable("bogosort.gui.refill_threshold").getString(), x + 40, y, -1, 14);
        return y + 14 + ROW_GAP;
    }

    private int colorRow(int x, int y) {
        fill(x + 8, y, 14, 14, 0xFF000000);
        fill(x + 9, y + 1, 12, 12, Config.buttonColor);
        hit(x + 8, y, 14, 14, (mx, my, left) -> {
            popup = new ColorPopup(Config.buttonColor);
            click();
        });
        String text = Component.translatable("bogosort.gui.button.color").getString();
        label(text, x + 40, y, -1, 14);
        tip("color", x + 40, y, font.width(text), 14, 10, "bogosort.gui.button.color");
        return y + 14 + ROW_GAP;
    }

    // ---- the Profiles page ----

    private void profiles(int x, int y) {
        // A line between the profiles and the rules
        fill(x + 89, y, 1, 205, DARK);
        button(x + 2, y + 2, 81, 16, hovered(x + 2, y + 2, 81, 16));
        centred("Profile 1", x + 2, y + 2, 81, 16, WHITE, true);
        hit(x + 2, y + 2, 81, 16, (mx, my, left) -> click());
        int lineY = y + 23;
        for (String line : wrap("Profiles are not yet implemented. They will come in one of the next versions.", 82)) {
            text(line, x + 2, lineY, DARK, false);
            lineY += 9;
        }
        pageButton(x + 92, y + 2, 99, 16, "bogosort.gui.tab.item_sort_rules.name", rulePage == 0, false,
                () -> rulePage = 0);
        pageButton(x + 191, y + 2, 99, 16, "bogosort.gui.tab.nbt_sort_rules.name", rulePage == 1, false,
                () -> rulePage = 1);
        int pageX = x + 90;
        int pageY = y + 16;
        rules(pageX + 7, pageY + 7, 188, 163);
        int plusX = pageX + 95;
        int plusY = pageY + 174;
        button(plusX, plusY, 12, 12, hovered(plusX, plusY, 12, 12));
        texture("mui/icons", plusX, plusY, 12, 12, 64, 0, 16, 16, 256, 256, WHITE);
        hit(plusX, plusY, 12, 12, (mx, my, left) -> {
            popup = new RulePopup(rulePage == 1);
            click();
        });
    }

    private static String ruleKey(Object rule) {
        return rule instanceof ItemRule item
                ? "bogosort.sortrules.item." + item.key()
                : "bogosort.sortrules.nbt." + ((NbtRule) rule).key();
    }

    /** The configured rules: GTNH's sortable list, dragged by the name. */
    private void rules(int x, int y, int w, int h) {
        List<? extends SortConfig.Ordered<?>> list = rulePage == 0 ? SortConfig.items : SortConfig.nbts;
        Scroll scroll = ruleScroll[rulePage];
        int content = list.size() * 18;
        scroll.clamp(content, h);
        int rowW = w - (content > h ? 4 : 0);
        clip(x, y, w, h);
        RuleDrag dragged = drag instanceof RuleDrag d ? d : null;
        for (int i = 0; i < list.size(); i++) {
            SortConfig.Ordered<?> entry = list.get(i);
            if (dragged != null && dragged.rule == entry.rule()) continue;
            int rowY = y + i * 18 - scroll.offset();
            rowY = slide.getOrDefault(entry.rule(), Slide.NONE).at(rowY);
            ruleRow(x, rowY, rowW, i, entry, y);
        }
        scissorOff();
        scrollDecorations(scroll, x, y, w, h, content);
        if (dragged != null) {
            boolean was = live;
            live = false;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).rule() == dragged.rule) {
                    ruleRow(mouseX - dragged.grabbedX, mouseY - dragged.grabbed, rowW, i, list.get(i), y);
                }
            }
            live = was;
        }
    }

    private void ruleRow(int x, int y, int w, int index, SortConfig.Ordered<?> entry, int listY) {
        Object rule = entry.rule();
        String name = Component.translatable(ruleKey(rule) + ".name").getString();
        int nameW = w - 24;
        boolean dragging = drag instanceof RuleDrag d && d.rule == rule;
        button(x, y, nameW, 18, dragging || hovered(x, y, nameW, 18));
        centred(name, x, y, nameW, 18, WHITE, true);
        hit(x, y, nameW, 18, (mx, my, left) -> {
            if (left) drag = new RuleDrag(rule, mx - x, my - y, listY);
        });
        tip(rule, x, y, nameW, 18, 0, ruleKey(rule) + ".description");

        int arrowX = x + nameW;
        button(arrowX, y, 14, 18, hovered(arrowX, y, 14, 18));
        texture("arrow_down_up", arrowX, y, 14, 18, 0, entry.inverted() ? 20 : 0, 14, 20, 14, 40, WHITE);
        hit(arrowX, y, 14, 18, (mx, my, left) -> {
            invert(index);
            click();
        });
        tip(ruleKey(rule) + "#direction", arrowX, y, 14, 18, 0,
                entry.inverted() ? "bogosort.gui.ascending" : "bogosort.gui.descending");

        int removeX = arrowX + 14;
        button(removeX, y, 10, 18, hovered(removeX, y, 10, 18));
        texture("mui/cross_tiny", removeX, y + 4, 10, 10, 0, 0, 10, 10, 10, 10, WHITE);
        hit(removeX, y, 10, 18, (mx, my, left) -> {
            if (rulePage == 0) SortConfig.remove(SortConfig.items, index);
            else SortConfig.remove(SortConfig.nbts, index);
            // The rows drawn last are out of date now: a second click before the next frame must not reach them
            hits.clear();
            click();
        });
    }

    private void invert(int index) {
        if (rulePage == 0) {
            SortConfig.Ordered<ItemRule> entry = SortConfig.items.get(index);
            SortConfig.items.set(index, new SortConfig.Ordered<>(entry.rule(), !entry.inverted()));
        } else {
            SortConfig.Ordered<NbtRule> entry = SortConfig.nbts.get(index);
            SortConfig.nbts.set(index, new SortConfig.Ordered<>(entry.rule(), !entry.inverted()));
        }
    }

    /** Rows slide to their new places over 150 ms. */
    private record Slide(int from, long start) {
        static final Slide NONE = new Slide(0, 0);

        int at(int to) {
            float done = (System.currentTimeMillis() - start) / 150F;
            return done >= 1 ? to : Math.round(from + (to - from) * done);
        }
    }

    private final Map<Object, Slide> slide = new HashMap<>();

    private final class RuleDrag implements Drag {
        private final Object rule;
        private final int grabbedX;
        private final int grabbed;
        private final int listY;
        private int movedAt = -3;

        RuleDrag(Object rule, int grabbedX, int grabbed, int listY) {
            this.rule = rule;
            this.grabbedX = grabbedX;
            this.grabbed = grabbed;
            this.listY = listY;
        }

        @Override
        public void move(int x, int y) {
            List<? extends SortConfig.Ordered<?>> list = rulePage == 0 ? SortConfig.items : SortConfig.nbts;
            int from = -1;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).rule() == rule) from = i;
            }
            if (from < 0 || ticks - movedAt < 3) return;
            int scrolled = ruleScroll[rulePage].offset();
            int to = Math.floorDiv(y - listY + scrolled, 18);
            if (to == from || to < 0 || to >= list.size() || y < listY || y >= listY + 163) return;
            long now = System.currentTimeMillis();
            for (int i = Math.min(from, to); i <= Math.max(from, to); i++) {
                Object other = list.get(i).rule();
                int place = listY + i * 18 - scrolled;
                slide.put(other, new Slide(slide.getOrDefault(other, Slide.NONE).at(place), now));
            }
            if (rulePage == 0) SortConfig.items.add(to, SortConfig.items.remove(from));
            else SortConfig.nbts.add(to, SortConfig.nbts.remove(from));
            movedAt = ticks;
        }
    }

    // ---- dropdown menu ----

    private interface Option {
        void draw(int index, int x, int y);
    }

    private final class Menu {
        private final int x;
        private final int y;
        private final int height;
        private final int count;
        private final Option option;
        private final Consumer<Integer> choose;
        private final Scroll scroll = new Scroll();

        Menu(int x, int y, int most, int count, Option option, Consumer<Integer> choose) {
            this.x = x;
            this.y = y;
            this.height = Math.min(most, count * 18);
            this.count = count;
            this.option = option;
            this.choose = choose;
        }

        boolean contains(int mx, int my) {
            return mx >= x && my >= y && mx < x + 100 && my < y + height;
        }

        void draw() {
            // A click outside only closes the menu
            hit(0, 0, SettingsScreen.this.width, SettingsScreen.this.height, (mx, my, left) -> menu = null);
            stretched("mui/menu", 18, 18, 1, x, y, 100, height);
            scroll.clamp(count * 18, height);
            clip(x, y, 100, height);
            for (int i = 0; i < count; i++) {
                int rowY = y + i * 18 - scroll.offset();
                int index = i;
                option.draw(i, x, rowY);
                hit(x, rowY, 100, 18, (mx, my, left) -> {
                    choose.accept(index);
                    menu = null;
                    click();
                });
            }
            scissorOff();
            scrollDecorations(scroll, x, y, 100, height, count * 18);
        }
    }

    // ---- dialogs ----

    private abstract class Popup {
        final int w;
        final int h;
        int x;
        int y;

        Popup(int w, int h) {
            this.w = w;
            this.h = h;
            this.x = (SettingsScreen.this.width - w) / 2;
            this.y = (SettingsScreen.this.height - h) / 2;
        }

        /** The dialog's background, which drags it. Nothing under the dialog can be clicked. */
        void frame() {
            hit(0, 0, SettingsScreen.this.width, SettingsScreen.this.height, null);
            stretched("mui/vanilla_background", 195, 136, 4, x, y, w, h);
            hit(x, y, w, h, (mx, my, left) -> {
                if (!left) return;
                int dx = mx - x;
                int dy = my - y;
                drag = (toX, toY) -> {
                    x = toX - dx;
                    y = toY - dy;
                };
            });
        }

        abstract void draw();

        void wheel(double amount) {
        }
    }

    /** The dialog that adds a rule: every rule, two to a row, those already in the list greyed out. */
    private final class RulePopup extends Popup {
        private final boolean nbt;
        private final Scroll scroll = new Scroll();

        RulePopup(boolean nbt) {
            super(200, 140);
            this.nbt = nbt;
        }

        @Override
        void wheel(double amount) {
            scroll.by(amount);
        }

        @Override
        void draw() {
            frame();
            int closeX = x + w - 14;
            button(closeX, y + 4, 10, 10, hovered(closeX, y + 4, 10, 10));
            texture("mui/cross_tiny", closeX, y + 4, 10, 10, 0, 0, 10, 10, 10, 10, WHITE);
            hit(closeX, y + 4, 10, 10, (mx, my, left) -> {
                popup = null;
                click();
            });

            Object[] all = nbt ? NbtRule.values() : ItemRule.values();
            int viewX = x + 7;
            int viewY = y + 7;
            int viewW = 176;
            int viewH = 126;
            int rows = (all.length + 1) / 2;
            int content = 18 * (rows - 1) + 16;
            scroll.clamp(content, viewH);
            clip(viewX, viewY, viewW, viewH);
            for (int i = 0; i < all.length; i++) {
                Object rule = all[i];
                int cellX = viewX + (i % 2 == 0 ? 2 : 86);
                int cellY = viewY + 2 + i / 2 * 18 - scroll.offset();
                boolean used = used(rule);
                if (used) disabled(cellX, cellY, 80, 14);
                else button(cellX, cellY, 80, 14, false);
                centred(Component.translatable(ruleKey(rule) + ".name").getString(), cellX, cellY, 80, 14, WHITE, true);
                hit(cellX, cellY, 80, 14, (mx, my, left) -> {
                    if (!used(rule)) {
                        if (rule instanceof ItemRule item) SortConfig.add(SortConfig.items, item);
                        else SortConfig.add(SortConfig.nbts, (NbtRule) rule);
                    }
                    click();
                });
                tip("add:" + ruleKey(rule), cellX, cellY, 80, 14, 4, ruleKey(rule) + ".description");
            }
            scissorOff();
            scrollDecorations(scroll, viewX, viewY, viewW, viewH, content);
        }

        private boolean used(Object rule) {
            for (SortConfig.Ordered<?> entry : nbt ? SortConfig.nbts : SortConfig.items) {
                if (entry.rule() == rule) return true;
            }
            return false;
        }
    }

    /** ModularUI2's colour picker with an alpha slider; the colour is kept only on Confirm. */
    private final class ColorPopup extends Popup {
        private int red;
        private int green;
        private int blue;
        private int alpha;
        private float hue;
        private float saturation;
        private float value;
        private int color;
        private boolean hsvPage;
        private final TextBox hex = new TextBox(() -> String.format(Locale.ROOT, "#%02X%02X%02X%02X", alpha, red, green, blue),
                this::hex, 64);

        ColorPopup(int start) {
            super(140, 106);
            set(start);
        }

        private void set(int argb) {
            color = argb;
            alpha = argb >>> 24;
            red = argb >> 16 & 255;
            green = argb >> 8 & 255;
            blue = argb & 255;
            hsvFromColor();
        }

        private void hex(String text) {
            String value = text.startsWith("#") ? text
                    : "#" + (text.startsWith("0x") || text.startsWith("0X") ? text.substring(2) : text);
            try {
                set((int) (long) Long.decode(value));
            } catch (NumberFormatException ignored) {
                // not a colour: the old one stays
            }
        }

        private void hsvFromColor() {
            hue = hueOf(color);
            saturation = saturationOf(color);
            value = valueOf(color);
        }

        private void fromRgb() {
            color = alpha << 24 | red << 16 | green << 8 | blue;
            hsvFromColor();
        }

        /** As ModularUI2, which hands the alpha to a 0 to 1 parameter: a touched HSV slider makes the colour opaque. */
        private void fromHsv() {
            color = hsv(hue, saturation, value, Math.min(1, alpha));
            red = color >> 16 & 255;
            green = color >> 8 & 255;
            blue = color & 255;
        }

        @Override
        void draw() {
            frame();
            pageButton(x + 10, y + 5, 60, 14, null, !hsvPage, true, () -> hsvPage = false);
            centred("RGB", x + 10, y + 5, 60, 14, WHITE, true);
            pageButton(x + 70, y + 5, 60, 14, null, hsvPage, true, () -> hsvPage = true);
            centred("HSV", x + 70, y + 5, 60, 14, WHITE, true);

            int hexY = y + 23;
            label("Hex: ", x + 5, hexY, -1, 12);
            int boxX = x + 5 + font.width("Hex: ");
            int boxW = x + 135 - 12 - boxX;
            stretched("mui/display_small", 18, 18, 1, boxX, hexY, boxW, 12);
            hex.draw(boxX, hexY, boxW, 12, false, WHITE);
            checkerboard(x + 124, hexY + 1);
            fill(x + 124, hexY + 1, 10, 10, color);

            int rowY = y + 35;
            if (hsvPage) {
                slider("H: ", rowY, hue, 360, -1, v -> {
                    hue = v;
                    fromHsv();
                });
                slider("S: ", rowY + 12, saturation, 1, 1, v -> {
                    saturation = v;
                    fromHsv();
                });
                slider("V: ", rowY + 24, value, 1, 2, v -> {
                    value = v;
                    fromHsv();
                });
            } else {
                slider("R: ", rowY, red, 255, 3, v -> {
                    red = (int) (float) v;
                    fromRgb();
                });
                slider("G: ", rowY + 12, green, 255, 4, v -> {
                    green = (int) (float) v;
                    fromRgb();
                });
                slider("B: ", rowY + 24, blue, 255, 5, v -> {
                    blue = (int) (float) v;
                    fromRgb();
                });
            }
            slider("A: ", rowY + 36, alpha, 255, 6, v -> {
                alpha = (int) (float) v;
                color = color & 0xFFFFFF | alpha << 24;
            });

            int bottom = y + 87;
            button(x + 15, bottom, 50, 14, hovered(x + 15, bottom, 50, 14));
            centred("Cancel", x + 15, bottom, 50, 14, WHITE, true);
            hit(x + 15, bottom, 50, 14, (mx, my, left) -> {
                popup = null;
                focus(null);
                click();
            });
            button(x + 75, bottom, 50, 14, hovered(x + 75, bottom, 50, 14));
            centred("Confirm", x + 75, bottom, 50, 14, WHITE, true);
            hit(x + 75, bottom, 50, 14, (mx, my, left) -> {
                Config.buttonColor = color;
                popup = null;
                focus(null);
                click();
            });
        }

        /** A 4 pixel bar of the colours the slider runs through, and a 2 by 8 white handle. */
        private void slider(String name, int rowY, float at, float most, int kind, Consumer<Float> set) {
            label(name, x + 10, rowY, -1, 12);
            int barX = x + 10 + font.width(name);
            int barW = x + 130 - barX;
            int opaque = color | 0xFF000000;
            for (int i = 0; i < barW; i++) {
                float f = (i + 0.5F) / barW;
                int argb = switch (kind) {
                    case -1 -> hsv(f * 360, 1, 1, 1);
                    case 1 -> mix(hsv(hueOf(opaque), 0, valueOf(opaque), 1), hsv(hueOf(opaque), 1, valueOf(opaque), 1), f);
                    case 2 -> mix(hsv(hueOf(opaque), saturationOf(opaque), 0, 1),
                            hsv(hueOf(opaque), saturationOf(opaque), 1, 1), f);
                    case 3 -> mix(opaque & 0xFF00FFFF, opaque | 0x00FF0000, f);
                    case 4 -> mix(opaque & 0xFFFF00FF, opaque | 0x0000FF00, f);
                    case 5 -> mix(opaque & 0xFFFFFF00, opaque | 0x000000FF, f);
                    default -> mix(opaque & 0x00FFFFFF, opaque, f);
                };
                fill(barX + i, rowY + 4, 1, 4, argb);
            }
            fill(barX + (int) (at / most * (barW - 2)), rowY + 2, 2, 8, WHITE);
            hit(barX, rowY, barW, 12, (mx, my, left) -> {
                if (!left) return;
                unfocus();
                drag = (toX, toY) -> set.accept(Math.max(0, Math.min(1, (toX - barX - 1F) / (barW - 2))) * most);
                drag.move(mx, my);
            });
        }
    }

    // ---- text boxes ----

    private final TextBox threshold = new TextBox(() -> String.valueOf(Config.autoRefillDamageThreshold), text -> {
        try {
            long number = Long.parseLong(text.trim());
            Config.autoRefillDamageThreshold = (int) Math.max(0, Math.min(Short.MAX_VALUE, number));
        } catch (NumberFormatException ignored) {
            // not a number: the old one stays
        }
    }, 19);

    /** From 26.3 (SDL) the game gets no typed characters until a text field asks for them. */
    private void focus(TextBox box) {
        focus = box;
        //#if >=26.3
        if (box != null) Minecraft.getInstance().textInputManager().startTextInput(this);
        else Minecraft.getInstance().textInputManager().stopTextInput(this);
        //#endif
    }

    private void unfocus() {
        TextBox box = focus;
        focus(null);
        if (box != null) box.commit.accept(box.text);
    }

    /** A text box that shows its value until it is clicked, and takes what was typed when the keyboard leaves it. */
    private final class TextBox {
        private final java.util.function.Supplier<String> value;
        private final Consumer<String> commit;
        private final int most;
        private String text = "";
        private int cursor;
        private int anchor;
        private int blinkFrom;

        TextBox(java.util.function.Supplier<String> value, Consumer<String> commit, int most) {
            this.value = value;
            this.commit = commit;
            this.most = most;
        }

        void draw(int x, int y, int w, int h, boolean centre, int argb) {
            String shown = focus == this ? text : value.get();
            // ModularUI2's padding of 4 pixels on each side
            int textX = centre ? x + 4 + Math.round((w - 8) * 0.5F) - Math.round(font.width(shown) * 0.5F) : x + 4;
            int textY = y + Math.round(h * 0.5F) - 4;
            if (focus == this && cursor != anchor) {
                int from = textX + font.width(shown.substring(0, Math.min(cursor, anchor)));
                int to = textX + font.width(shown.substring(0, Math.max(cursor, anchor)));
                fill(from, textY - 1, to - from, 10, 0xFF2F72A8);
            }
            SettingsScreen.this.text(shown, textX, textY, argb, false);
            if (focus == this && (ticks - blinkFrom) / 10 % 2 == 0) {
                fill(textX + font.width(shown.substring(0, cursor)) - 1, textY - 1, 1, 10, argb);
            }
            Hit hit = hit(x, y, w, h, (mx, my, left) -> {
                if (focus != this) {
                    unfocus();
                    text = value.get();
                    focus(this);
                }
                int at = 0;
                while (at < text.length()
                        && textX + font.width(text.substring(0, at)) + font.width(text.substring(at, at + 1)) / 2 < mx) {
                    at++;
                }
                cursor = anchor = at;
                blinkFrom = ticks;
            });
            if (hit != null) hit.box = this;
        }

        void type(int codePoint) {
            if (codePoint >= ' ' && codePoint != 127) insert(new String(Character.toChars(codePoint)));
        }

        private void insert(String added) {
            int from = Math.min(cursor, anchor);
            String left = text.substring(0, from);
            String right = text.substring(Math.max(cursor, anchor));
            if (left.length() + added.length() + right.length() > most) return;
            if (this == threshold && !added.chars().allMatch(Character::isDigit)) return;
            text = left + added + right;
            cursor = anchor = from + added.length();
            blinkFrom = ticks;
        }

        void key(int key, boolean control, boolean shift) {
            var keyboard = Minecraft.getInstance().keyboardHandler;
            if (control && key == InputConstants.KEY_A) {
                anchor = 0;
                cursor = text.length();
            } else if (control && (key == InputConstants.KEY_C || key == InputConstants.KEY_X)) {
                if (cursor == anchor) return;
                keyboard.setClipboard(text.substring(Math.min(cursor, anchor), Math.max(cursor, anchor)));
                if (key == InputConstants.KEY_X) insert("");
            } else if (control && key == InputConstants.KEY_V) {
                insert(keyboard.getClipboard().replaceAll("[\\r\\n]", ""));
            } else if (key == InputConstants.KEY_BACKSPACE || key == InputConstants.KEY_DELETE) {
                if (cursor == anchor) {
                    anchor = Math.max(0, Math.min(text.length(), cursor + (key == InputConstants.KEY_BACKSPACE ? -1 : 1)));
                }
                insert("");
            } else {
                if (key == InputConstants.KEY_LEFT) cursor = Math.max(0, cursor - 1);
                else if (key == InputConstants.KEY_RIGHT) cursor = Math.min(text.length(), cursor + 1);
                else if (key == InputConstants.KEY_HOME) cursor = 0;
                else if (key == InputConstants.KEY_END) cursor = text.length();
                else return;
                if (!shift) anchor = cursor;
                blinkFrom = ticks;
            }
        }
    }

    // ---- scrolling ----

    private static final class Scroll {
        private double at;
        private int most;

        void clamp(int content, int view) {
            most = Math.max(0, content - view);
            at = Math.max(0, Math.min(most, at));
        }

        void by(double notches) {
            at = Math.max(0, Math.min(most, at - notches * SCROLL_SPEED));
        }

        int offset() {
            return (int) at;
        }
    }

    /** ModularUI2's shadows where a list runs on, and its scroll bar. */
    private void scrollDecorations(Scroll scroll, int x, int y, int w, int h, int content) {
        if (content <= h) return;
        int shadowW = w - 4;
        int at = scroll.offset();
        if (at > 0) {
            float prog = Math.min(1, at / 30F);
            int size = Math.min((int) (prog * 10), h / 3);
            g.fillGradient(x, y, x + shadowW, y + size, (int) (prog * 0.8F * 255) << 24 | 0x282828, 0);
        }
        if (at < scroll.most) {
            float prog = Math.min(1, (scroll.most - at) / 30F);
            int size = Math.min((int) (prog * 10), h / 3);
            g.fillGradient(x, y + h - size, x + shadowW, y + h, 0, (int) (prog * 0.8F * 255) << 24 | 0x282828);
        }
        int barX = x + w - 4;
        fill(barX, y, 4, h, 0x3F000000);
        int length = Math.max(4, (int) (h * (float) h / content));
        int thumb = y + (int) ((h - length) * (float) at / scroll.most);
        fill(barX, thumb, 4, length, 0xFFEEEEEE);
        fill(barX + 1, thumb + 1, 3, length - 1, 0xFF666666);
        fill(barX + 1, thumb + 1, 2, length - 2, 0xFFAAAAAA);
        hit(barX, y, 4, h, (mx, my, left) -> {
            if (!left) return;
            // Dragging the thumb keeps hold of where it was taken; a press on the track takes its middle
            int top = y + (int) ((h - length) * (float) scroll.offset() / scroll.most);
            int grabbed = my >= top && my < top + length ? my - top : length / 2;
            drag = (toX, toY) -> scroll.at = Math.max(0,
                    Math.min(scroll.most, (toY - grabbed - y) * (double) scroll.most / Math.max(1, h - length)));
            drag.move(mx, my);
        });
    }

    // ---- widgets and drawing ----

    private interface Press {
        void press(int x, int y, boolean left);
    }

    private interface Drag {
        void move(int x, int y);
    }

    private static final class Hit {
        private final int x;
        private final int y;
        private final int w;
        private final int h;
        private final Press press;
        private TextBox box;

        Hit(int x, int y, int w, int h, Press press) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.press = press;
        }
    }

    /** Takes clicks in this rectangle, less what a list has cut off; null if nothing of it shows. */
    private Hit hit(int x, int y, int w, int h, Press press) {
        if (clip != null) {
            int right = Math.min(x + w, clip[0] + clip[2]);
            int bottom = Math.min(y + h, clip[1] + clip[3]);
            x = Math.max(x, clip[0]);
            y = Math.max(y, clip[1]);
            w = right - x;
            h = bottom - y;
        }
        if (w <= 0 || h <= 0) return null;
        Hit hit = new Hit(x, y, w, h, press);
        hits.add(hit);
        return hit;
    }

    private boolean hovered(int x, int y, int w, int h) {
        if (!live || drag != null || mouseX < x || mouseY < y || mouseX >= x + w || mouseY >= y + h) return false;
        return clip == null
                || mouseX >= clip[0] && mouseY >= clip[1] && mouseX < clip[0] + clip[2] && mouseY < clip[1] + clip[3];
    }

    private void tip(Object owner, int x, int y, int w, int h, int delay, String key) {
        if (!hovered(x, y, w, h)) return;
        tipOwner = owner;
        tipDelay = delay;
        tipLines = List.of(Component.translatable(key));
    }

    private void clip(int x, int y, int w, int h) {
        clip = new int[] {x, y, w, h};
        g.enableScissor(x, y, x + w, y + h);
    }

    private void scissorOff() {
        clip = null;
        g.disableScissor();
    }

    private void click() {
        //#if <=26.3
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
        //#else
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f, 0.25f));
        //#endif
    }

    private void fill(int x, int y, int w, int h, int argb) {
        g.fill(x, y, x + w, y + h, argb);
    }

    private void texture(String name, int x, int y, int w, int h, int u, int v, int uw, int vh, int texW, int texH,
            int argb) {
        Draw.texture(g, Draw.gui(name), x, y, w, h, u, v, uw, vh, texW, texH, argb);
    }

    /** A 9-patch whose edges and middle stretch. */
    private void stretched(String name, int texW, int texH, int border, int x, int y, int w, int h) {
        int[] from = {0, border, texW - border, texW};
        int[] down = {0, border, texH - border, texH};
        int[] atX = {x, x + border, x + w - border, x + w};
        int[] atY = {y, y + border, y + h - border, y + h};
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                texture(name, atX[i], atY[j], atX[i + 1] - atX[i], atY[j + 1] - atY[j], from[i], down[j],
                        from[i + 1] - from[i], down[j + 1] - down[j], texW, texH, WHITE);
            }
        }
    }

    /** A 9-patch whose edges and middle repeat, the last piece cut short; the picture is size by size in the file. */
    private void tiled(String name, int size, int texH, int border, int x, int y, int w, int h) {
        int inner = size - 2 * border;
        for (int top = 0; top < h; ) {
            int v;
            int tall;
            if (top < border) {
                v = top;
                tall = border - top;
            } else if (top >= h - border) {
                v = size - (h - top);
                tall = h - top;
            } else {
                v = border;
                tall = Math.min(inner, h - border - top);
            }
            for (int left = 0; left < w; ) {
                int u;
                int wide;
                if (left < border) {
                    u = left;
                    wide = border - left;
                } else if (left >= w - border) {
                    u = size - (w - left);
                    wide = w - left;
                } else {
                    u = border;
                    wide = Math.min(inner, w - border - left);
                }
                texture(name, x + left, y + top, wide, tall, u, v, wide, tall, size, texH, WHITE);
                left += wide;
            }
            top += tall;
        }
    }

    private void button(int x, int y, int w, int h, boolean hovered) {
        tiled(hovered ? "mui/mc_button_hovered" : "mui/mc_button", 16, 32, 2, x, y, w, h);
    }

    private void disabled(int x, int y, int w, int h) {
        tiled("mui/mc_button_disabled", 16, 16, 1, x, y, w, h);
    }

    /** A button that shows which of its pages is open. */
    private void pageButton(int x, int y, int w, int h, String key, boolean open, boolean hover, Runnable turn) {
        if (open) disabled(x, y, w, h);
        else button(x, y, w, h, hover && hovered(x, y, w, h));
        if (key != null) centred(Component.translatable(key).getString(), x, y, w, h, WHITE, true);
        hit(x, y, w, h, (mx, my, left) -> {
            if (open) return;
            unfocus();
            menu = null;
            turn.run();
            click();
        });
    }

    private void checkerboard(int x, int y) {
        texture("mui/icons", x, y, 10, 10, 0, 240, 16, 16, 256, 256, WHITE);
    }

    private void text(String text, int x, int y, int argb, boolean shadow) {
        if (SmoothText.draw(g, font, text, x, y, argb, shadow)) return;
        //#if <=1.21.1
        g.drawString(font, text, x, y, argb, shadow);
        //#else
        g.text(font, text, x, y, argb, shadow);
        //#endif
    }

    /** Text in the middle of a widget, or from its left edge if it does not fit. */
    private void centred(String text, int x, int y, int w, int h, int argb, boolean shadow) {
        int textX = Math.max(x, x + Math.round(w * 0.5F) - Math.round(font.width(text) * 0.5F));
        text(text, textX, y + Math.round(h * 0.5F) - 4, argb, shadow);
    }

    /** A dark label, centred on its height and wrapped to its width; a width of -1 does not wrap. */
    private void label(String text, int x, int y, int w, int h) {
        List<String> lines = w < 0 ? List.of(text) : wrap(text, w + 1);
        int lineY = y + Math.round(h * 0.5F) - Math.round((9 * lines.size() - 1) * 0.5F);
        for (String line : lines) {
            text(line, x, lineY, DARK, false);
            lineY += 9;
        }
    }

    private List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        //#if <=26.3
        for (FormattedText line : font.getSplitter().splitLines(text, width, Style.EMPTY)) lines.add(line.getString());
        //#else
        for (FormattedText line : font.getSplitter().splitLines(text, width, Style.EMPTY)) lines.add(line.getString(Integer.MAX_VALUE));
        //#endif
        return lines;
    }

    /** ModularUI2's tooltip: 1.7.10's frame beside the mouse, white text without shadow. */
    private void tooltip(List<Component> content) {
        int x = mouseX + 12;
        int y = mouseY - 12;
        List<String> lines = new ArrayList<>();
        for (Component line : content) lines.addAll(wrap(line.getString(), width - 14));
        int w = widest(lines) - 1;
        if (x + w + 8 > width) {
            int room;
            if (width - mouseX < mouseX) {
                x = Math.max(8, x - 24 - w);
                room = mouseX - 12 - 8;
            } else {
                room = width - 8 - x;
            }
            lines.clear();
            for (Component line : content) lines.addAll(wrap(line.getString(), room));
            w = widest(lines) - 1;
        }
        int h = 9 * lines.size() - 1;
        y = Math.max(8, Math.min(height - 8 - h, y));

        int back = 0xF0100010;
        int from = 0x505000FF;
        int to = 0x5028007F;
        fill(x - 3, y - 4, w + 6, 1, back);
        fill(x - 3, y + h + 3, w + 6, 1, back);
        fill(x - 3, y - 3, w + 6, h + 6, back);
        fill(x - 4, y - 3, 1, h + 6, back);
        fill(x + w + 3, y - 3, 1, h + 6, back);
        g.fillGradient(x - 3, y - 2, x - 2, y + h + 2, from, to);
        g.fillGradient(x + w + 2, y - 2, x + w + 3, y + h + 2, from, to);
        fill(x - 3, y - 3, w + 6, 1, from);
        fill(x - 3, y + h + 2, w + 6, 1, to);
        for (int i = 0; i < lines.size(); i++) text(lines.get(i), x, y + 9 * i, WHITE, false);
    }

    private int widest(List<String> lines) {
        int widest = 0;
        for (String line : lines) widest = Math.max(widest, font.width(line));
        return widest;
    }

    // ---- colours, as ModularUI2's Color works them out ----

    private static int hsv(float hue, float saturation, float value, float alpha) {
        hue %= 360;
        if (hue < 0) hue += 360;
        saturation = Math.max(0, Math.min(1, saturation));
        value = Math.max(0, Math.min(1, value));
        float c = value * saturation;
        float x = c * (1 - Math.abs(hue / 60F % 2 - 1));
        float m = value - c;
        float r = 0;
        float green = 0;
        float b = 0;
        if (hue < 60) {
            r = c;
            green = x;
        } else if (hue < 120) {
            r = x;
            green = c;
        } else if (hue < 180) {
            green = c;
            b = x;
        } else if (hue < 240) {
            green = x;
            b = c;
        } else if (hue < 300) {
            r = x;
            b = c;
        } else {
            r = c;
            b = x;
        }
        return (int) (alpha * 255) << 24 | (int) ((r + m) * 255) << 16 | (int) ((green + m) * 255) << 8
                | (int) ((b + m) * 255);
    }

    private static float hueOf(int argb) {
        float r = (argb >> 16 & 255) / 255F;
        float green = (argb >> 8 & 255) / 255F;
        float b = (argb & 255) / 255F;
        if (r == green && r == b) return 0;
        float min = Math.min(r, Math.min(green, b));
        float hue;
        if (r >= green && r >= b) hue = (green - b) / (r - min) % 6;
        else if (green >= r && green >= b) hue = (b - r) / (green - min) + 2;
        else hue = (r - green) / (b - min) + 4;
        hue *= 60;
        return hue < 0 ? hue + 360 : hue;
    }

    private static float valueOf(int argb) {
        return Math.max(argb >> 16 & 255, Math.max(argb >> 8 & 255, argb & 255)) / 255F;
    }

    private static float saturationOf(int argb) {
        float max = valueOf(argb);
        float min = Math.min(argb >> 16 & 255, Math.min(argb >> 8 & 255, argb & 255)) / 255F;
        return max == 0 ? 0 : (max - min) / max;
    }

    private static int mix(int from, int to, float f) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = from >>> shift & 255;
            int b = to >>> shift & 255;
            out |= Math.round(a + (b - a) * f) << shift;
        }
        return out;
    }
}

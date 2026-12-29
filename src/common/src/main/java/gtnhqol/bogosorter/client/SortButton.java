package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.mixin.ContainerScreenAccessor;
import gtnhqol.bogosorter.sort.Groups;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
//#endif

/** The 10 by 10 sort and settings buttons at a group's top right (GTNH common/sort/ButtonHandler). */
public final class SortButton extends AbstractWidget {

    private final AbstractContainerScreen<?> screen;
    private final Groups.Group group;
    private final boolean settings;
    private final boolean vertical;

    SortButton(AbstractContainerScreen<?> screen, Groups.Group group, boolean settings, boolean vertical) {
        super(0, 0, 10, 10, Component.translatable(settings ? "key.sort_config" : "key.sort_gui"));
        this.screen = screen;
        this.group = group;
        this.settings = settings;
        this.vertical = vertical;
        place();
    }

    /** Where GTNH's TOP_RIGHT_HORIZONTAL and TOP_RIGHT_VERTICAL put the pair, following the window every frame. */
    private void place() {
        ContainerScreenAccessor window = (ContainerScreenAccessor) screen;
        var slot = group.topRight();
        int x = window.bogosorter$leftPos() + slot.x;
        int y = window.bogosorter$topPos() + slot.y;
        if (vertical) {
            setX(x + Groups.columnShift(screen.getMenu(), group.kind()));
            setY(y - 1 + (settings ? 10 : 0));
        } else {
            setX(x + 17 - (settings ? 10 : 20));
            setY(y - 2 - 10);
        }
    }

    private void press() {
        Client.clickedButton();
        if (settings) {
            SoundManager sounds = Minecraft.getInstance().getSoundManager();
            //#if <=26.3
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
            //#else
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f, 0.25f));
            //#endif
            SettingsScreen.open(screen);
        } else {
            ClientSort.group(screen, group);
        }
    }

    //#if <=1.21.1
    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        place();
        isHovered = mouseX >= getX() && mouseY >= getY() && mouseX < getX() + width && mouseY < getY() + height;
        paint(g);
        if (isHovered) screen.setTooltipForNextRenderPass(tooltip().stream().map(Component::getVisualOrderText).toList());
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        press();
    }
    //#elif <=26.3
    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        frame(g, mouseX, mouseY);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        press();
    }
    //#else
    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        frame(g, g.mouseX(), g.mouseY());
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        press();
    }
    //#endif

    //#if >1.21.1
    private void frame(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        place();
        isHovered = mouseX >= getX() && mouseY >= getY() && mouseX < getX() + width && mouseY < getY() + height;
        paint(g);
        if (isHovered) g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, tooltip(), mouseX, mouseY);
    }
    //#endif

    //#if 26.2 26.3
    /**
     * Nuclear Tech Mod NEXT's crate screen draws its background with the labels, over the widgets, so the buttons are
     * drawn once more after them. The pose there is at the window's corner.
     */
    public static void paintOverLabels(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        String name = screen.getClass().getName();
        // ScreenCrate up to NEXT 1.0.3, CrateScreen since
        if (!name.equals("com.hbm.client.gui.ScreenCrate") && !name.equals("com.hbm.client.gui.CrateScreen")) return;
        ContainerScreenAccessor window = (ContainerScreenAccessor) screen;
        g.pose().pushMatrix();
        g.pose().translate(-window.bogosorter$leftPos(), -window.bogosorter$topPos());
        for (var child : screen.children()) {
            if (child instanceof SortButton button) button.paint(g);
        }
        g.pose().popMatrix();
    }
    //#endif

    //#if <=1.21.1
    private void paint(GuiGraphics g) {
    //#else
    private void paint(GuiGraphicsExtractor g) {
    //#endif
        Draw.button(g, getX(), getY(), width, height, Config.buttonColor);
        Draw.texture(g, Draw.gui(settings ? "settings" : "sort"), getX(), getY(), 10, 10, 0, 0, 10, 10, 10, 10,
                isHovered ? 0xFFFFFFA0 : 0xFFE0E0E0);
    }

    private List<Component> tooltip() {
        var key = settings ? Client.configKey : Client.sortKey;
        String bound = key.isUnbound() ? "NONE" : key.getTranslatedKeyMessage().getString();
        return List.of(
                getMessage(),
                Component.translatable("key.tooltip.keybind").append(" : " + bound).withStyle(ChatFormatting.DARK_GRAY));
    }

    /** The settings button plays its sound when pressed; the sort button's sound is the sort's. */
    @Override
    public void playDownSound(SoundManager sounds) {
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}

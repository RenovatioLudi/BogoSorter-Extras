package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.mixin.ContainerScreenAccessor;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
//#if <=1.21.1
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
//#else
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
//#endif

/**
 * The drop-off button on the player inventory (GTNH common/dropoff/DropOffInvButton): 10 by 10, no click sound,
 * moved by holding Ctrl and dragging.
 */
public final class DropOffButton extends AbstractWidget {

    /** The button being moved; the loader reports the release of the mouse. */
    private static DropOffButton dragged;

    private final AbstractContainerScreen<?> screen;
    private boolean dragging;

    DropOffButton(AbstractContainerScreen<?> screen) {
        super(0, 0, 10, 10, Component.translatable("key.dropoff.tooltip1"));
        this.screen = screen;
        place();
    }

    /** The recipe book moves the window, so the button follows it every frame. */
    private void place() {
        ContainerScreenAccessor window = (ContainerScreenAccessor) screen;
        setX(window.bogosorter$leftPos() + Config.buttonX);
        setY(window.bogosorter$topPos() + Config.buttonY);
    }

    private void drop() {
        ContainerScreenAccessor window = (ContainerScreenAccessor) screen;
        dragging = false;
        dragged = null;
        Config.buttonX = getX() - window.bogosorter$leftPos();
        Config.buttonY = getY() - window.bogosorter$topPos();
        Config.save();
    }

    /** A drag ends with its button: GTNH's is gone when the screen closes or is laid out again. */
    static void forget() {
        dragged = null;
    }

    /** The screen does not pass the release on to its widgets, so the loader tells us. */
    static void released() {
        if (dragged != null) dragged.drop();
    }

    private void follow(int mouseX, int mouseY) {
        if (dragging) {
            setX(mouseX - width / 2);
            setY(mouseY - height / 2);
        } else {
            place();
        }
    }

    private void press(boolean control) {
        Client.clickedButton();
        if (control) {
            dragging = true;
            dragged = this;
        } else {
            Client.requestDropOff(Client.DROPOFF_BUTTON);
        }
    }

    //#if <=1.21.1
    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        follow(mouseX, mouseY);
        isHovered = mouseX >= getX() && mouseY >= getY() && mouseX < getX() + width && mouseY < getY() + height;
        paint(g);
        if (isHovered) screen.setTooltipForNextRenderPass(tooltip().stream().map(Component::getVisualOrderText).toList());
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        press(Screen.hasControlDown());
    }
    //#elif <=26.3
    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        frame(g, mouseX, mouseY);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        press(event.hasControlDownWithQuirk());
    }
    //#else
    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
        frame(g, g.mouseX(), g.mouseY());
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        press(event.hasControlDownWithQuirk());
    }
    //#endif

    //#if >1.21.1
    private void frame(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        follow(mouseX, mouseY);
        isHovered = mouseX >= getX() && mouseY >= getY() && mouseX < getX() + width && mouseY < getY() + height;
        paint(g);
        if (isHovered) g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, tooltip(), mouseX, mouseY);
    }
    //#endif

    /** The stretched background (a 1 pixel border), then the icon. */
    //#if <=1.21.1
    private void paint(GuiGraphics g) {
    //#else
    private void paint(GuiGraphicsExtractor g) {
    //#endif
        int x = getX();
        int y = getY();
        Draw.button(g, x, y, width, height, Config.buttonColor);
        Draw.texture(g, Draw.gui("dropoff"), x, y, 10, 10, 0, 0, 10, 10, 10, 10, isHovered ? 0xFFFFFFA0 : 0xFFE0E0E0);
    }

    private List<Component> tooltip() {
        String key = Client.dropoffKey.isUnbound() ? "NONE" : Client.dropoffKey.getTranslatedKeyMessage().getString();
        return List.of(
                Component.translatable("key.dropoff.tooltip1"),
                Component.translatable("key.dropoff.tooltip2").withStyle(ChatFormatting.GRAY),
                Component.translatable("key.tooltip.keybind").append(" : " + key).withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        // GTNH: no click sound
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}

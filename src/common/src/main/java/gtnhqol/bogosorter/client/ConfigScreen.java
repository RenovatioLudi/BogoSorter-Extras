package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.Config;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Every option, on pages of vanilla widgets: a button to cycle a value, a text box for numbers and lists. It opens from
 * the loader's mod list, as GTNH's Forge config screen does.
 */
public final class ConfigScreen extends Screen {

    private static final int ROW = 22;
    private static final int LABEL_WIDTH = 190;
    private static final int VALUE_WIDTH = 150;

    /** The screen the settings were opened over, which closing them goes back to. */
    private final Screen parent;
    private int page;

    ConfigScreen(Screen parent) {
        super(Component.translatable("bogosorter.config.title"));
        this.parent = parent;
    }

    @Override
    public void onClose() {
        //#if <=26.1.2
        Minecraft.getInstance().setScreen(parent);
        //#else
        Minecraft.getInstance().gui.setScreen(parent);
        //#endif
    }

    @Override
    protected void init() {
        List<Config.Option> options = Config.OPTIONS;
        int rows = Math.max(1, (height - 64) / ROW);
        int pages = (options.size() + rows - 1) / rows;
        page = Math.min(page, pages - 1);
        // Wider for a translation with longer names, so that none runs under its value
        int longest = options.stream().mapToInt(option -> font.width(Component.translatable(option.label))).max().orElse(0);
        int labelWidth = Math.max(LABEL_WIDTH, Math.min(longest, width - VALUE_WIDTH - 12));
        int left = width / 2 - (labelWidth + VALUE_WIDTH + 4) / 2;

        addRenderableWidget(text((width - font.width(title)) / 2, 8, font.width(title), title));
        for (int i = page * rows, y = 24; i < Math.min(options.size(), (page + 1) * rows); i++, y += ROW) {
            Config.Option option = options.get(i);
            addRenderableWidget(text(left, y + 6, labelWidth, Component.translatable(option.label)));
            int x = left + labelWidth + 4;
            if (option.choices != null) {
                addRenderableWidget(Button.builder(shown(option), button -> {
                    int next = (Arrays.asList(option.choices).indexOf(option.get.get()) + 1) % option.choices.length;
                    option.set.accept(option.choices[next]);
                    button.setMessage(shown(option));
                }).bounds(x, y, VALUE_WIDTH, 20).build());
            } else {
                EditBox box = new EditBox(font, x, y, VALUE_WIDTH, 20, Component.translatable(option.label));
                box.setMaxLength(1024);
                box.setValue(option.get.get());
                box.setResponder(value -> {
                    try {
                        option.set.accept(value);
                    } catch (IllegalArgumentException ignored) {
                        // half typed: the old value stays until the text is a value
                    }
                });
                addRenderableWidget(box);
            }
        }

        int bottom = height - 28;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(pages - 1, pages))
                .bounds(width / 2 - 124, bottom, 20, 20).build()).active = pages > 1;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 100, bottom, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1, pages))
                .bounds(width / 2 + 104, bottom, 20, 20).build()).active = pages > 1;
    }

    //#if 1.20.1
    /** 1.20.1 leaves the background to the screen: without it chat and the HUD show through the options. */
    @Override
    public void render(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
    //#endif

    /** A line of text from the widget's left edge, which 1.20.1 and 1.21.1 would centre. */
    private StringWidget text(int x, int y, int textWidth, Component text) {
        StringWidget line = new StringWidget(x, y, textWidth, 9, text, font);
        //#if <=1.21.1
        line.alignLeft();
        //#endif
        return line;
    }

    /** A choice as its button names it: GTNH has names for the pin styles and offsets. */
    private static Component shown(Config.Option option) {
        String value = option.get.get();
        String names = switch (option.key) {
            case "pinnedSlotStyle" -> "bogosort.gui.pinned_slots.style.";
            case "pinnedSlotIconOffset" -> "bogosort.gui.pinned_slots.icon_offset.";
            default -> null;
        };
        return names == null ? Component.literal(value) : Component.translatable(names + value.toLowerCase(Locale.ROOT));
    }

    private void turn(int by, int pages) {
        page = (page + by) % pages;
        rebuildWidgets();
    }

    @Override
    public void removed() {
        Config.save();
        Client.sendSettings();
    }

    public static Screen create(Screen parent) {
        return new ConfigScreen(parent);
    }
}

package gtnhqol.bogosorter.forge;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.client.Client;
import gtnhqol.bogosorter.client.ClientPlatform;
import gtnhqol.bogosorter.client.ConfigScreen;
import gtnhqol.bogosorter.client.Highlights;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;

/** The client half of the entry point; only {@link ForgeEntry} calls it, and only on the client. */
final class ForgeClient implements ClientPlatform {

    private static final String CATEGORY = "key.categories.bogosorter";

    private ForgeClient() {
    }

    static void init(IEventBus modBus) {
        Client.platform = new ForgeClient();
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> ConfigScreen.create(parent)));
        InputConstants.Key none = InputConstants.UNKNOWN;
        Client.dropoffKey = new KeyMapping("key.dropoff", KeyConflictContext.UNIVERSAL, none.getType(),
                none.getValue(), CATEGORY);
        Client.configKey = new KeyMapping("key.sort_config", KeyConflictContext.UNIVERSAL, none.getType(),
                none.getValue(), CATEGORY);
        // GUI context: pinning only acts in screens and never takes middle click from the game
        Client.pinKey = new KeyMapping("key.bogosorter.pin_slot", KeyConflictContext.GUI, KeyModifier.CONTROL,
                InputConstants.Type.MOUSE, 2, CATEGORY);
        Client.sortKey = new KeyMapping("key.sort_gui", KeyConflictContext.GUI, InputConstants.Type.MOUSE, 2,
                CATEGORY);
        Client.sortOutsideKey = new KeyMapping("key.sort_nogui", KeyConflictContext.UNIVERSAL, none.getType(),
                none.getValue(), CATEGORY);
        Client.controlsKey = new KeyMapping("key.bogosorter.controls_button", KeyConflictContext.UNIVERSAL,
                none.getType(), none.getValue(), CATEGORY);
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(Client.dropoffKey);
            e.register(Client.pinKey);
            e.register(Client.configKey);
            e.register(Client.sortKey);
            e.register(Client.sortOutsideKey);
            e.register(Client.controlsKey);
        });

        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) Client.tick();
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> Client.leftWorld());
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> Client.leftWorld());
        bus.addListener((ScreenEvent.Init.Post e) -> {
            for (AbstractWidget button : Client.buttons(e.getScreen())) e.addListener(button);
        });
        // GTNH reads its input at low priority, before NEI, which is inside the screen. NEI Rewrite reads these events
        // first, so with it installed this mod goes first too and asks NEI about its text boxes (client/Nei). Without it,
        // a key or click another mod has already used never gets here.
        boolean nei = ModList.get().isLoaded(BogoSorterExtras.NEI);
        bus.addListener(nei ? EventPriority.HIGHEST : EventPriority.LOW, nei, (ScreenEvent.KeyPressed.Pre e) -> {
            if (Client.keyPressed(e.getScreen(), e.getKeyCode(), e.getScanCode())) e.setCanceled(true);
        });
        if (nei) {
            // Where clicks come in, before NEI's own screen listeners whatever order the two mods loaded in
            bus.addListener((InputEvent.MouseButton.Pre e) -> {
                if (e.getAction() == InputConstants.PRESS && Client.rawMousePressed(e.getButton(), e.getModifiers())) {
                    e.setCanceled(true);
                }
            });
        } else {
            // The pin goes first: a sorter on the middle button (Inventory Essentials) would otherwise take the click
            bus.addListener(EventPriority.HIGHEST, (InputEvent.MouseButton.Pre e) -> {
                if (e.getAction() == InputConstants.PRESS && Client.rawPinPressed(e.getButton(), e.getModifiers())) {
                    e.setCanceled(true);
                }
            });
            bus.addListener(EventPriority.HIGHEST, (ScreenEvent.KeyPressed.Pre e) -> {
                if (Client.pinKeyPressed(e.getScreen(), e.getKeyCode(), e.getScanCode())) e.setCanceled(true);
            });
            bus.addListener(EventPriority.LOW, (ScreenEvent.MouseButtonPressed.Pre e) -> {
                if (Client.mousePressed(e.getScreen(), e.getButton())) e.setCanceled(true);
            });
        }
        // First: a release another mod uses up (NEI's on its panel) would otherwise leave the button counted as held
        bus.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonReleased.Pre e) -> {
            if (Client.mouseReleased(e.getButton())) e.setCanceled(true);
        });
        bus.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
                Highlights.render(e.getPoseStack(), e.getCamera().getPosition());
            }
        });
    }

    @Override
    public boolean neiInstalled() {
        return ModList.get().isLoaded(BogoSorterExtras.NEI);
    }

    @Override
    public Config.Modifier bindingModifier(KeyMapping key) {
        return switch (key.getKeyModifier()) {
            case CONTROL -> Config.Modifier.CTRL;
            case SHIFT -> Config.Modifier.SHIFT;
            case ALT -> Config.Modifier.ALT;
            default -> Config.Modifier.NONE;
        };
    }

    @Override
    public void setBindingModifier(KeyMapping key, Config.Modifier modifier) {
        key.setKeyModifierAndCode(switch (modifier) {
            case CTRL -> KeyModifier.CONTROL;
            case SHIFT -> KeyModifier.SHIFT;
            case ALT -> KeyModifier.ALT;
            case NONE -> KeyModifier.NONE;
        }, key.getKey());
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }

    @Override
    public boolean controllingInstalled() {
        return ModList.get().isLoaded("controlling");
    }

    @Override
    public boolean serverHasMod() {
        return ForgeNet.serverHasChannel();
    }

    @Override
    public void sendToServer(byte[] data) {
        ForgeNet.sendToServer(data);
    }
}

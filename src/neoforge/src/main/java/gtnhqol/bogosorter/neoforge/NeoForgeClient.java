package gtnhqol.bogosorter.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.Payloads;
import gtnhqol.bogosorter.client.Client;
import gtnhqol.bogosorter.client.ClientPlatform;
import gtnhqol.bogosorter.client.ConfigScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyModifier;
//#if >=26.1.2
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
//#else
import gtnhqol.bogosorter.client.Highlights;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
//#endif
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

/** The NeoForge client entry point: keys and screen events. */
@Mod(value = BogoSorterExtras.MODID, dist = Dist.CLIENT)
public final class NeoForgeClient implements ClientPlatform {

    //#if >=26.1.2
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(BogoSorterExtras.id("main"));
    //#else
    private static final String CATEGORY = "key.categories.bogosorter";
    //#endif

    public NeoForgeClient(IEventBus modBus, ModContainer container) {
        Client.platform = this;
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> ConfigScreen.create(parent));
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
            //#if >=26.1.2
            e.registerCategory(CATEGORY);
            //#endif
            e.register(Client.dropoffKey);
            e.register(Client.pinKey);
            e.register(Client.configKey);
            e.register(Client.sortKey);
            e.register(Client.sortOutsideKey);
            e.register(Client.controlsKey);
        });

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Client.tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> Client.leftWorld());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> Client.leftWorld());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> {
            for (AbstractWidget button : Client.buttons(e.getScreen())) e.addListener(button);
        });
        input();
        //#if <=1.21.1
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
                Highlights.render(e.getPoseStack(), e.getCamera().getPosition());
            }
        });
        //#endif
    }

    private static void input() {
        // GTNH reads its input at low priority, before NEI, which is inside the screen. NEI Rewrite reads these events
        // first, so with it installed this mod goes first too and asks NEI about its text boxes (client/Nei). Without it,
        // a key or click another mod has already used never gets here.
        boolean nei = ModList.get().isLoaded(BogoSorterExtras.NEI);
        NeoForge.EVENT_BUS.addListener(nei ? EventPriority.HIGHEST : EventPriority.LOW, nei, (ScreenEvent.KeyPressed.Pre e) -> {
            //#if >=26.1.2
            if (Client.keyPressed(e.getScreen(), e.getKeyEvent())) e.setCanceled(true);
            //#else
            if (Client.keyPressed(e.getScreen(), e.getKeyCode(), e.getScanCode())) e.setCanceled(true);
            //#endif
        });
        // First: a release another mod uses up (NEI's on its panel) would otherwise leave the button counted as held
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonReleased.Pre e) -> {
            if (Client.mouseReleased(e.getButton())) e.setCanceled(true);
        });
        if (nei) {
            // Where clicks come in, before NEI's own screen listeners whatever order the two mods loaded in
            NeoForge.EVENT_BUS.addListener((InputEvent.MouseButton.Pre e) -> {
                if (e.getAction() == InputConstants.PRESS && Client.rawMousePressed(e.getButton(), e.getModifiers())) {
                    e.setCanceled(true);
                }
            });
        } else {
            // The pin goes first: a sorter on the middle button (Inventory Essentials) would otherwise take the click
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (InputEvent.MouseButton.Pre e) -> {
                if (e.getAction() == InputConstants.PRESS && Client.rawPinPressed(e.getButton(), e.getModifiers())) {
                    e.setCanceled(true);
                }
            });
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.KeyPressed.Pre e) -> {
                //#if >=26.1.2
                if (Client.pinKeyPressed(e.getScreen(), e.getKeyEvent())) e.setCanceled(true);
                //#else
                if (Client.pinKeyPressed(e.getScreen(), e.getKeyCode(), e.getScanCode())) e.setCanceled(true);
                //#endif
            });
            NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (ScreenEvent.MouseButtonPressed.Pre e) -> {
                //#if >=26.1.2
                if (Client.mousePressed(e.getScreen(), e.getMouseButtonEvent())) e.setCanceled(true);
                //#else
                if (Client.mousePressed(e.getScreen(), e.getButton())) e.setCanceled(true);
                //#endif
            });
        }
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
        var connection = Minecraft.getInstance().getConnection();
        //#if >=26.1.2
        return connection != null && connection.hasChannel(Payloads.ToServer.TYPE);
        //#else
        return connection != null && connection.hasChannel(Payloads.ToServer.TYPE.id());
        //#endif
    }

    @Override
    public void sendToServer(byte[] data) {
        //#if >=26.1.2
        ClientPacketDistributor.sendToServer(new Payloads.ToServer(data));
        //#else
        PacketDistributor.sendToServer(new Payloads.ToServer(data));
        //#endif
    }
}

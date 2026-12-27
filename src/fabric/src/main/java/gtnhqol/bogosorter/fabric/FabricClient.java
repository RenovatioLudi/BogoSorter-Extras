package gtnhqol.bogosorter.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.client.Client;
import gtnhqol.bogosorter.client.ClientPlatform;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
//#if <=1.21.1
import net.minecraft.resources.ResourceLocation;
import gtnhqol.bogosorter.client.Highlights;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
//#else
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//#endif
//#if >=1.21.1
import gtnhqol.bogosorter.Payloads;
//#else
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
//#endif
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

/** The Fabric client entry point: keys and screen events. */
public final class FabricClient implements ClientModInitializer, ClientPlatform {

    /** How many times each screen was initialised: only the registration of the newest init does anything. */
    private static final Map<Screen, Integer> INITS = new WeakHashMap<>();

    //#if <=1.21.1
    private static final String CATEGORY = "key.categories.bogosorter";
    //#else
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(BogoSorterExtras.id("main"));
    //#endif

    @Override
    public void onInitializeClient() {
        Client.platform = this;
        keys();
        network();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            // Rebinding any key rebuilds vanilla's key table with the screen-only keys back in it
            KeyTable.fix();
            Client.tick();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(Client::leftWorld));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> Client.leftWorld());
        //#if <=1.21.1
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
            if (context.matrixStack() != null) {
                Highlights.render(context.matrixStack(), context.camera().getPosition());
            }
        });
        //#endif
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> screen(screen));
    }

    private static void keys() {
        int none = InputConstants.UNKNOWN.getValue();
        Client.dropoffKey = register(keyboard("key.dropoff", none));
        Client.configKey = register(keyboard("key.sort_config", none));
        // Pinning only acts in screens: keep it out of the game's own key table, or middle click is lost in the world
        Client.pinKey = new KeyMapping("key.bogosorter.pin_slot", InputConstants.Type.MOUSE, 2, CATEGORY);
        KeyTable.register(Client.pinKey);
        register(Client.pinKey);
        Client.sortKey = new KeyMapping("key.sort_gui", InputConstants.Type.MOUSE, 2, CATEGORY);
        KeyTable.register(Client.sortKey);
        register(Client.sortKey);
        Client.sortOutsideKey = register(keyboard("key.sort_nogui", none));
        Client.controlsKey = register(keyboard("key.bogosorter.controls_button", none));
        KeyTable.fix();
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> KeyTable.fix());
    }

    private static KeyMapping keyboard(String name, int key) {
        //#if <=26.2
        return new KeyMapping(name, InputConstants.Type.KEYSYM, key, CATEGORY);
        //#else
        return new KeyMapping(name, InputConstants.Type.KEYBOARD, key, CATEGORY);
        //#endif
    }

    private static KeyMapping register(KeyMapping mapping) {
        //#if <=1.21.1
        return KeyBindingHelper.registerKeyBinding(mapping);
        //#else
        return KeyMappingHelper.registerKeyMapping(mapping);
        //#endif
    }

    private static void network() {
        //#if >=1.21.1
        ClientPlayNetworking.registerGlobalReceiver(Payloads.ToClient.TYPE,
                (payload, context) -> Client.receive(payload.data()));
        //#else
        ClientPlayNetworking.registerGlobalReceiver(FabricEntry.TO_CLIENT, (mc, handler, buf, sender) -> {
            byte[] data = buf.readByteArray(FabricEntry.MAX_BYTES);
            mc.execute(() -> Client.receive(data));
        });
        //#endif
    }

    private static void screen(Screen screen) {
        for (AbstractWidget widget : Client.buttons(screen)) {
            //#if <=1.21.1
            Screens.getButtons(screen).add(widget);
            //#else
            Screens.getWidgets(screen).add(widget);
            //#endif
        }
        // Fabric may keep the events of a screen when it is laid out again: only the newest registration acts
        int mine = INITS.merge(screen, 1, Integer::sum);
        // GTNH reads its input at low priority, before NEI, which is inside the screen. NEI Rewrite reads these events,
        // so with it installed this mod goes first and asks NEI about its text boxes (client/Nei). Without it, it goes
        // after the default phase, and a key or click another mod has used never gets here.
        boolean nei = FabricLoader.getInstance().isModLoaded(BogoSorterExtras.NEI);
        var phase = BogoSorterExtras.id(nei ? "first" : "late");
        var keys = ScreenKeyboardEvents.allowKeyPress(screen);
        var clicks = ScreenMouseEvents.allowMouseClick(screen);
        // Without NEI the pin still goes first: a sorter on the middle button would otherwise take the click
        var pins = BogoSorterExtras.id("pins");
        for (Event<?> input : new Event<?>[] {keys, clicks}) {
            if (!nei) {
                input.addPhaseOrdering(Event.DEFAULT_PHASE, phase);
                input.addPhaseOrdering(pins, Event.DEFAULT_PHASE);
                continue;
            }
            input.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
            //#if <=1.21.1
            // NEI Rewrite's own early phase
            input.addPhaseOrdering(phase, ResourceLocation.tryParse(BogoSorterExtras.NEI + ":early"));
            //#endif
        }
        // The release is heard first: one another mod uses up (NEI's on its panel) would otherwise leave the button
        // counted as held
        var releases = ScreenMouseEvents.allowMouseRelease(screen);
        releases.addPhaseOrdering(pins, Event.DEFAULT_PHASE);
        //#if <=1.21.1
        if (nei) releases.addPhaseOrdering(pins, ResourceLocation.tryParse(BogoSorterExtras.NEI + ":early"));
        //#endif
        //#if <=1.21.1
        if (!nei) {
            keys.register(pins, (s, key, scan, modifiers) -> !newest(s, mine) || !Client.pinKeyPressed(s, key, scan));
            clicks.register(pins, (s, x, y, button) -> !newest(s, mine) || !Client.pinClicked(s, button));
        }
        keys.register(phase, (s, key, scan, modifiers) -> !newest(s, mine) || !Client.keyPressed(s, key, scan));
        clicks.register(phase, (s, x, y, button) -> !newest(s, mine) || !Client.mousePressed(s, button));
        releases.register(pins, (s, x, y, button) -> !newest(s, mine) || !Client.mouseReleased(button));
        //#else
        if (!nei) {
            keys.register(pins, (s, event) -> !newest(s, mine) || !Client.pinKeyPressed(s, event));
            clicks.register(pins, (s, event) -> !newest(s, mine) || !Client.pinClicked(s, event));
        }
        keys.register(phase, (s, event) -> !newest(s, mine) || !Client.keyPressed(s, event));
        clicks.register(phase, (s, event) -> !newest(s, mine) || !Client.mousePressed(s, event));
        releases.register(pins, (s, event) -> !newest(s, mine) || !Client.mouseReleased(event.button()));
        //#endif
    }

    private static boolean newest(Screen screen, int registration) {
        return INITS.getOrDefault(screen, 0) == registration;
    }

    @Override
    public boolean neiInstalled() {
        return FabricLoader.getInstance().isModLoaded(BogoSorterExtras.NEI);
    }

    @Override
    public boolean controllingInstalled() {
        return FabricLoader.getInstance().isModLoaded("controlling");
    }

    @Override
    public boolean serverHasMod() {
        if (Minecraft.getInstance().getConnection() == null) return false;
        //#if >=1.21.1
        return ClientPlayNetworking.canSend(Payloads.ToServer.TYPE);
        //#else
        return ClientPlayNetworking.canSend(FabricEntry.TO_SERVER);
        //#endif
    }

    @Override
    public void sendToServer(byte[] data) {
        //#if >=1.21.1
        ClientPlayNetworking.send(new Payloads.ToServer(data));
        //#else
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeByteArray(data);
        ClientPlayNetworking.send(FabricEntry.TO_SERVER, buf);
        //#endif
    }
}

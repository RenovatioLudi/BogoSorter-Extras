package gtnhqol.bogosorter.server;

import gtnhqol.bogosorter.BogoSorterExtras;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Each player's pinned slots, kept with the world (data/bogosorter_pins.properties) so they survive death and relog.
 * A mask has one bit per main inventory slot, 9 to 35.
 */
public final class Pins {

    private static final int FIRST = 9;
    private static final int LAST = 35;

    private static MinecraftServer loadedFor;
    private static Properties data;

    private Pins() {
    }

    public static boolean isSet(int mask, int inventoryIndex) {
        return inventoryIndex >= FIRST && inventoryIndex <= LAST && (mask & 1 << (inventoryIndex - FIRST)) != 0;
    }

    public static int toggled(int mask, int inventoryIndex) {
        return inventoryIndex >= FIRST && inventoryIndex <= LAST ? mask ^ 1 << (inventoryIndex - FIRST) : mask;
    }

    /** The inventory index this player's slot shows, or -1 for a slot of something else. */
    public static int index(Player player, Slot slot) {
        return slot.container == player.getInventory() ? slot.getContainerSlot() : BogoSorterExtras.platform.playerSlot(player, slot);
    }

    static int get(ServerPlayer player) {
        load(server(player));
        try {
            return Integer.parseInt(data.getProperty(player.getStringUUID(), "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static int toggle(ServerPlayer player, int inventoryIndex) {
        int mask = toggled(get(player), inventoryIndex);
        data.setProperty(player.getStringUUID(), Integer.toString(mask));
        save(server(player));
        return mask;
    }

    static void unload() {
        loadedFor = null;
        data = null;
    }

    private static MinecraftServer server(ServerPlayer player) {
        return ((ServerLevel) player.level()).getServer();
    }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("bogosorter_pins.properties");
    }

    private static void load(MinecraftServer server) {
        if (loadedFor == server) return;
        data = new Properties();
        loadedFor = server;
        Path file = file(server);
        if (!Files.exists(file)) return;
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            data.load(in);
        } catch (IOException | IllegalArgumentException e) {
            BogoSorterExtras.LOGGER.warn("Could not read {}", file, e);
        }
    }

    private static void save(MinecraftServer server) {
        Path file = file(server);
        try {
            Files.createDirectories(file.getParent());
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                data.store(out, null);
            }
        } catch (IOException e) {
            BogoSorterExtras.LOGGER.warn("Could not write {}", file, e);
        }
    }
}

package gtnhqol.bogosorter.server;

import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.Config;
import gtnhqol.bogosorter.Net;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Moves the player's items into nearby containers that already hold them (GTNH common/dropoff). The work is done in
 * slices of at most the configured milliseconds per tick.
 */
final class DropOff {

    /** One container: one block, or both halves of a double chest. */
    private static final class Box {
        final List<BlockPos> positions = new ArrayList<>(2);
        /** What the slots belong to: both halves of a double chest. */
        final List<BlockEntity> parts = new ArrayList<>(2);
        final Slots slots;
        /** A shulker box refuses items that cannot go inside containers. */
        final boolean shulker;
        /** Marks what the slots belong to as changed. */
        Runnable changed;

        Box(BlockEntity blockEntity, Slots slots) {
            this.changed = blockEntity::setChanged;
            this.slots = slots;
            this.shulker = blockEntity instanceof ShulkerBoxBlockEntity;
            positions.add(blockEntity.getBlockPos());
            parts.add(blockEntity);
        }
    }

    private static final class Job {
        final ServerPlayer player;
        final List<Box> boxes;
        final List<BlockPos> outlined = new ArrayList<>();
        final List<Boolean> success = new ArrayList<>();
        int index;
        int moved;
        int affected;
        int quotaHits;

        Job(ServerPlayer player, List<Box> boxes) {
            this.player = player;
            this.boxes = boxes;
        }

        /** Works through containers until done or out of time; true when the result has been sent. */
        boolean run() {
            long start = System.nanoTime();
            long quota = Config.dropoffQuotaInMS * 1_000_000L;
            while (index < boxes.size()) {
                Box box = boxes.get(index++);
                // Broken since the scan, either half of a double chest: nothing goes in, and it is outlined red
                int n = box.parts.stream().anyMatch(BlockEntity::isRemoved) ? 0 : fill(player, box);
                moved += n;
                if (n > 0) affected++;
                for (BlockPos pos : box.positions) {
                    outlined.add(pos);
                    success.add(n > 0);
                }
                if (System.nanoTime() - start >= quota) {
                    quotaHits++;
                    return false;
                }
            }
            finish();
            return true;
        }

        private void finish() {
            Sorting.sync(player, player.containerMenu);
            FriendlyByteBuf out = Net.message(Net.DROPOFF_RESULT);
            out.writeVarInt(moved);
            out.writeVarInt(affected);
            out.writeVarInt(boxes.size());
            out.writeVarInt(quotaHits);
            out.writeVarInt(outlined.size());
            for (int i = 0; i < outlined.size(); i++) {
                out.writeBlockPos(outlined.get(i));
                out.writeBoolean(success.get(i));
            }
            BogoSorterExtras.platform.sendToPlayer(player, Net.bytes(out));
        }
    }

    private static final Map<UUID, Job> JOBS = new LinkedHashMap<>();
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();

    private DropOff() {
    }

    static void request(ServerPlayer player, MinecraftServer server) {
        if (player.isSpectator() || !player.isAlive()) return;
        UUID id = player.getUUID();
        if (server.isDedicatedServer()) {
            long now = System.nanoTime();
            Long last = LAST_REQUEST.get(id);
            if (last != null && now - last < Config.dropoffPacketThrottleInMS * 1_000_000L) {
                throttled(player);
                return;
            }
            LAST_REQUEST.put(id, now);
        }
        if (JOBS.containsKey(id)) {
            throttled(player);
            return;
        }
        Job job = new Job(player, find(player));
        if (!job.run()) JOBS.put(id, job);
    }

    private static void throttled(ServerPlayer player) {
        BogoSorterExtras.platform.sendToPlayer(player, Net.bytes(Net.message(Net.THROTTLED)));
    }

    static void tick(MinecraftServer server) {
        for (Iterator<Job> it = JOBS.values().iterator(); it.hasNext(); ) {
            Job job = it.next();
            // A player who left or respawned takes their job with them
            if (server.getPlayerList().getPlayer(job.player.getUUID()) != job.player || job.run()) it.remove();
        }
    }

    static void forget(UUID id) {
        JOBS.remove(id);
        LAST_REQUEST.remove(id);
    }

    static void clear() {
        JOBS.clear();
        LAST_REQUEST.clear();
    }

    /** The containers in reach, nearest first. */
    private static List<Box> find(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        int radius = Config.dropoffRadius;
        double radiusSq = (double) radius * radius;
        int chunkRadius = Math.max((radius - 1) / 16, 0) + 1;
        int px = player.getBlockX() >> 4;
        int pz = player.getBlockZ() >> 4;

        List<BlockEntity> near = new ArrayList<>();
        for (int cx = px - chunkRadius; cx <= px + chunkRadius; cx++) {
            for (int cz = pz - chunkRadius; cz <= pz + chunkRadius; cz++) {
                if (!level.getChunkSource().hasChunk(cx, cz)) continue;
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (!be.isRemoved() && distanceSq(player, be.getBlockPos()) <= radiusSq) near.add(be);
                }
            }
        }
        near.sort(Comparator.comparingDouble(be -> distanceSq(player, be.getBlockPos())));

        List<Box> boxes = new ArrayList<>();
        Set<BlockPos> taken = new HashSet<>();
        for (BlockEntity be : near) {
            if (taken.contains(be.getBlockPos()) || !named(be)) continue;
            Box box = box(player, level, be);
            if (box == null) continue;
            taken.addAll(box.positions);
            if (!allowed(player, level, box)) continue;
            // Loot not made yet is made for this player, as when they open the chest
            for (BlockPos pos : box.positions) {
                if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity loot) loot.unpackLootTable(player);
            }
            boxes.add(box);
        }
        return boxes;
    }

    private static double distanceSq(ServerPlayer player, BlockPos pos) {
        double dx = pos.getX() - player.getX();
        double dy = pos.getY() - player.getY();
        double dz = pos.getZ() - player.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    /** False when any block of the container, so either half of a double chest, may not be used. */
    private static boolean allowed(ServerPlayer player, ServerLevel level, Box box) {
        for (BlockPos pos : box.positions) {
            if (!level.mayInteract(player, pos) || !BogoSorterExtras.platform.canUseBlock(player, pos)) return false;
            if (level.getBlockEntity(pos) instanceof BaseContainerBlockEntity container && !container.canOpen(player)) {
                return false;
            }
        }
        return true;
    }

    private static Box box(ServerPlayer player, ServerLevel level, BlockEntity be) {
        BlockPos pos = be.getBlockPos();
        BlockState state = be.getBlockState();
        if (be instanceof EnderChestBlockEntity) {
            return new Box(be, Slots.of(player.getEnderChestInventory(), 0, Integer.MAX_VALUE));
        }
        if (state.getBlock() instanceof ChestBlock chest && be instanceof ChestBlockEntity) {
            Container both = ChestBlock.getContainer(chest, state, level, pos, true);
            if (both == null) return null;
            Box box = new Box(be, Slots.of(both, 0, Integer.MAX_VALUE));
            box.changed = both::setChanged; // both halves
            if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                BlockPos half = pos.relative(ChestBlock.getConnectedDirection(state));
                box.positions.add(half);
                BlockEntity other = level.getBlockEntity(half);
                if (other != null) box.parts.add(other);
            }
            return box;
        }
        if (be instanceof AbstractFurnaceBlockEntity furnace) {
            // Never the output; with nothing being smelted, only the fuel slot
            return new Box(be, Slots.of(furnace, furnace.getItem(0).isEmpty() ? 1 : 0, 2));
        }
        if (be instanceof Container container) {
            return new Box(be, Slots.of(container, 0, Integer.MAX_VALUE));
        }
        Slots slots = BogoSorterExtras.platform.itemSlots(level, pos, be);
        return slots == null ? null : new Box(be, slots);
    }

    /** A chest, or a block whose name or inventory name has one of the target words. */
    private static boolean named(BlockEntity be) {
        if (be instanceof ChestBlockEntity) return true;
        Block block = be.getBlockState().getBlock();
        String id = BuiltInRegistries.BLOCK.getKey(block).getPath().replace('_', ' ');
        String name = block.getName().getString().toLowerCase(Locale.ROOT);
        String own = be instanceof BaseContainerBlockEntity container
                ? container.getDisplayName().getString().toLowerCase(Locale.ROOT) : "";
        for (String target : Config.dropoffTargetNames) {
            String word = target.toLowerCase(Locale.ROOT);
            if (id.contains(word) || name.contains(word) || own.contains(word)) return true;
        }
        return false;
    }

    private static int fill(ServerPlayer player, Box box) {
        Inventory inventory = player.getInventory();
        int pins = Pins.get(player);
        int moved = 0;
        for (int i = Config.enableHotbarDropOff ? 0 : 9; i < 36; i++) {
            if (Pins.isSet(pins, i)) continue;
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty() || Held.is(player, stack)) continue;
            if (box.shulker && !stack.getItem().canFitInsideContainerItems()) continue;
            int before = stack.getCount();
            stackInto(box.slots, stack);
            moved += before - stack.getCount();
            if (stack.isEmpty()) inventory.setItem(i, ItemStack.EMPTY);
        }
        if (moved > 0) inventory.setChanged();
        box.changed.run();
        return moved;
    }

    /** Fills the stacks of the same item first; if there was one, the rest may take one empty slot. */
    private static void stackInto(Slots slots, ItemStack stack) {
        int empty = -1;
        boolean same = false;
        for (int i = slots.first(); i < slots.end() && !stack.isEmpty(); i++) {
            ItemStack there = slots.get(i);
            if (there.isEmpty()) {
                if (empty < 0) empty = i;
                continue;
            }
            if (sameItem(there, stack)) {
                same = true;
                stack.shrink(slots.insert(i, stack));
            }
        }
        if (same && empty >= 0 && !stack.isEmpty()) stack.shrink(slots.insert(empty, stack));
    }

    private static boolean sameItem(ItemStack a, ItemStack b) {
        //#if 1.20.1
        return ItemStack.isSameItemSameTags(a, b);
        //#else
        return ItemStack.isSameItemSameComponents(a, b);
        //#endif
    }
}

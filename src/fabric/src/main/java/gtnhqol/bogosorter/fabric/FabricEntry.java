package gtnhqol.bogosorter.fabric;

import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.Platform;
import gtnhqol.bogosorter.server.Server;
import gtnhqol.bogosorter.server.Slots;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
//#if >=1.21.1
import gtnhqol.bogosorter.Payloads;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//#else
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
//#endif
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The entry point on both sides. The channel is optional: a server without the mod is never sent to (the client checks
 * {@code canSend}) and a client without it gets nothing (the server checks the same).
 */
public final class FabricEntry implements ModInitializer, Platform {

    //#if 1.20.1
    static final ResourceLocation TO_SERVER = BogoSorterExtras.id("c2s");
    static final ResourceLocation TO_CLIENT = BogoSorterExtras.id("s2c");
    static final int MAX_BYTES = 1 << 20;
    //#endif

    @Override
    public void onInitialize() {
        BogoSorterExtras.init(this);
        network();
        ServerTickEvents.END_SERVER_TICK.register(Server::tick);
        // A disconnect can be reported from the network thread
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                server.execute(() -> Server.leave(handler.player)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Server.stopped());
    }

    private static void network() {
        //#if >=26.1.2
        PayloadTypeRegistry.serverboundPlay().register(Payloads.ToServer.TYPE, Payloads.ToServer.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Payloads.ToClient.TYPE, Payloads.ToClient.CODEC);
        //#elif 1.21.1
        PayloadTypeRegistry.playC2S().register(Payloads.ToServer.TYPE, Payloads.ToServer.CODEC);
        PayloadTypeRegistry.playS2C().register(Payloads.ToClient.TYPE, Payloads.ToClient.CODEC);
        //#endif
        //#if >=1.21.1
        ServerPlayNetworking.registerGlobalReceiver(Payloads.ToServer.TYPE,
                (payload, context) -> Server.handle(context.player(), payload.data()));
        //#else
        ServerPlayNetworking.registerGlobalReceiver(TO_SERVER, (server, player, handler, buf, sender) -> {
            byte[] data = buf.readByteArray(MAX_BYTES); // read now: the buffer is released after this call
            server.execute(() -> Server.handle(player, data));
        });
        //#endif
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public void sendToPlayer(ServerPlayer player, byte[] data) {
        //#if >=1.21.1
        if (ServerPlayNetworking.canSend(player, Payloads.ToClient.TYPE)) {
            ServerPlayNetworking.send(player, new Payloads.ToClient(data));
        }
        //#else
        if (!ServerPlayNetworking.canSend(player, TO_CLIENT)) return;
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeByteArray(data);
        ServerPlayNetworking.send(player, TO_CLIENT, buf);
        //#endif
    }

    @Override
    public boolean canUseBlock(ServerPlayer player, BlockPos pos) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, hit)
                != InteractionResult.FAIL;
    }

    @Override
    public Slots itemSlots(ServerLevel level, BlockPos pos, BlockEntity be) {
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, be.getBlockState(), be, null);
        if (storage == null || !storage.supportsInsertion()) return null;
        return storage instanceof SlottedStorage<ItemVariant> slotted ? slots(slotted) : views(storage);
    }

    private static Slots slots(SlottedStorage<ItemVariant> storage) {
        return new Slots() {
            @Override
            public int end() {
                return storage.getSlotCount();
            }

            @Override
            public ItemStack get(int slot) {
                SingleSlotStorage<ItemVariant> one = storage.getSlot(slot);
                return stack(one.getResource(), one.getAmount());
            }

            @Override
            public int insert(int slot, ItemStack stack) {
                return put(storage.getSlot(slot), stack);
            }
        };
    }

    /** A storage without numbered slots: what it holds, then one slot standing for "anywhere else". */
    private static Slots views(Storage<ItemVariant> storage) {
        List<ItemStack> held = new ArrayList<>();
        for (StorageView<ItemVariant> view : storage) {
            if (!view.isResourceBlank() && view.getAmount() > 0) held.add(stack(view.getResource(), view.getAmount()));
        }
        return new Slots() {
            @Override
            public int end() {
                return held.size() + 1;
            }

            @Override
            public ItemStack get(int slot) {
                return slot < held.size() ? held.get(slot) : ItemStack.EMPTY;
            }

            @Override
            public int insert(int slot, ItemStack stack) {
                return put(storage, stack);
            }
        };
    }

    private static ItemStack stack(ItemVariant variant, long amount) {
        if (variant.isBlank() || amount <= 0) return ItemStack.EMPTY;
        return variant.toStack((int) Math.min(amount, Integer.MAX_VALUE));
    }

    private static int put(Storage<ItemVariant> target, ItemStack stack) {
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = target.insert(ItemVariant.of(stack), stack.getCount(), transaction);
            transaction.commit();
            return (int) moved;
        }
    }
}

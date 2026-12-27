package gtnhqol.bogosorter.neoforge;

import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.Payloads;
import gtnhqol.bogosorter.Platform;
import gtnhqol.bogosorter.server.Server;
import gtnhqol.bogosorter.server.Slots;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//#if 1.21.1
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.items.IItemHandler;
//#else
import net.minecraft.util.TriState;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
//#endif
//#if <=26.2
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerInvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
//#endif
//#if >=26.1.2
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.item.ResourceHandlerSlot;
//#endif
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The entry point on both sides. The channel is optional: a client or a server without the mod can still connect,
 * and nothing is sent to a side that lacks it.
 */
@Mod(BogoSorterExtras.MODID)
public final class NeoForgeEntry implements Platform {

    public NeoForgeEntry(IEventBus modBus) {
        BogoSorterExtras.init(this);
        modBus.addListener(NeoForgeEntry::registerPayloads);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> Server.tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) Server.leave(player);
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> Server.stopped());
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(Payloads.ToServer.TYPE, Payloads.ToServer.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) Server.handle(player, payload.data());
        });
        registrar.playToClient(Payloads.ToClient.TYPE, Payloads.ToClient.CODEC,
                (payload, context) -> ClientHandlers.receive(payload.data()));
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public void sendToPlayer(ServerPlayer player, byte[] data) {
        //#if >=26.1.2
        if (!player.connection.hasChannel(Payloads.ToClient.TYPE)) return;
        //#else
        if (!player.connection.hasChannel(Payloads.ToClient.TYPE.id())) return;
        //#endif
        PacketDistributor.sendToPlayer(player, new Payloads.ToClient(data));
    }

    //#if <=1.21.1
    /** Other mods' fuels are in NeoForge's data maps, not in vanilla's table. */
    @Override
    public int burnTime(ItemStack stack) {
        return stack.getBurnTime(RecipeType.SMELTING);
    }
    //#endif

    @Override
    public boolean canUseBlock(ServerPlayer player, BlockPos pos) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        PlayerInteractEvent.RightClickBlock event =
                CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        return !event.isCanceled() && event.getUseBlock() != TriState.FALSE;
    }

    @Override
    public int playerSlot(Player player, Slot slot) {
        int index = -1;
        //#if <=26.2
        if (slot instanceof SlotItemHandler shown && (shown.getItemHandler() instanceof PlayerMainInvWrapper
                || shown.getItemHandler() instanceof PlayerInvWrapper
                // Draconic Evolution's chest wraps the inventory itself
                || shown.getItemHandler() instanceof InvWrapper wrapper && wrapper.getInv() == player.getInventory())) {
            index = slot.getContainerSlot();
        }
        //#endif
        //#if >=26.1.2
        if (slot instanceof ResourceHandlerSlot shown && shown.getResourceHandler() instanceof PlayerInventoryWrapper) {
            index = slot.getContainerSlot();
        }
        //#endif
        return index < 36 ? index : -1;
    }

    //#if 1.21.1
    @Override
    public Slots itemSlots(ServerLevel level, BlockPos pos, BlockEntity be) {
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, be.getBlockState(), be, null);
        if (handler == null) return null;
        return new Slots() {
            @Override
            public int end() {
                return handler.getSlots();
            }

            @Override
            public ItemStack get(int slot) {
                return handler.getStackInSlot(slot);
            }

            @Override
            public int insert(int slot, ItemStack stack) {
                return stack.getCount() - handler.insertItem(slot, stack.copy(), false).getCount();
            }
        };
    }
    //#else
    @Override
    public Slots itemSlots(ServerLevel level, BlockPos pos, BlockEntity be) {
        ResourceHandler<ItemResource> handler =
                level.getCapability(Capabilities.Item.BLOCK, pos, be.getBlockState(), be, null);
        if (handler == null) return null;
        return new Slots() {
            @Override
            public int end() {
                return handler.size();
            }

            @Override
            public ItemStack get(int slot) {
                ItemResource resource = handler.getResource(slot);
                if (resource.isEmpty()) return ItemStack.EMPTY;
                return resource.toStack(Math.max(1, handler.getAmountAsInt(slot)));
            }

            @Override
            public int insert(int slot, ItemStack stack) {
                try (Transaction transaction = Transaction.openRoot()) {
                    int moved = handler.insert(slot, ItemResource.of(stack), stack.getCount(), transaction);
                    transaction.commit();
                    return moved;
                }
            }
        };
    }
    //#endif
}

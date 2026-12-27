package gtnhqol.bogosorter.forge;

import gtnhqol.bogosorter.BogoSorterExtras;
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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.PlayerInvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

/**
 * The Forge 1.20.1 entry point on both sides. The channel is optional: a client or a server without the mod can still
 * connect, and nothing is sent to a side that lacks it.
 */
@Mod(BogoSorterExtras.MODID)
public final class ForgeEntry implements Platform {

    public ForgeEntry() {
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY,
                        (remote, isServer) -> true));
        BogoSorterExtras.init(this);
        ForgeNet.register();

        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) Server.tick(e.getServer());
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) Server.leave(player);
        });
        bus.addListener((ServerStoppedEvent e) -> Server.stopped());

        // the client half is a class of its own so a dedicated server never loads it
        if (FMLEnvironment.dist == Dist.CLIENT) ForgeClient.init(FMLJavaModLoadingContext.get().getModEventBus());
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public void sendToPlayer(ServerPlayer player, byte[] data) {
        ForgeNet.sendToPlayer(player, data);
    }

    /** Other mods give their fuels to Forge, not to vanilla's table. */
    @Override
    public int burnTime(ItemStack stack) {
        return ForgeHooks.getBurnTime(stack, RecipeType.SMELTING);
    }

    @Override
    public boolean canUseBlock(ServerPlayer player, BlockPos pos) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        PlayerInteractEvent.RightClickBlock event =
                ForgeHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        return !event.isCanceled() && event.getUseBlock() != Event.Result.DENY;
    }

    @Override
    public int playerSlot(Player player, Slot slot) {
        if (!(slot instanceof SlotItemHandler shown)) return -1;
        IItemHandler items = shown.getItemHandler();
        boolean players = items instanceof PlayerMainInvWrapper || items instanceof PlayerInvWrapper
                // Draconic Evolution's chest wraps the inventory itself
                || items instanceof InvWrapper wrapper && wrapper.getInv() == player.getInventory();
        return players && slot.getContainerSlot() < 36 ? slot.getContainerSlot() : -1;
    }

    @Override
    public Slots itemSlots(ServerLevel level, BlockPos pos, BlockEntity be) {
        IItemHandler handler = be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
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
}

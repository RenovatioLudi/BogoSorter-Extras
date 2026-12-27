package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.server.Refill;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Auto refill after using an item on a block or in the air, and after breaking a block. */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {

    @Shadow
    @Final
    protected ServerPlayer player;

    @Unique
    private Refill.Held bogosorter$held;

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void bogosorter$beforeUseOn(ServerPlayer who, Level level, ItemStack stack, InteractionHand hand,
            BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        bogosorter$held = Refill.before(who);
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void bogosorter$afterUseOn(ServerPlayer who, Level level, ItemStack stack, InteractionHand hand,
            BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        Refill.after(who, bogosorter$held);
        bogosorter$held = null;
    }

    @Inject(method = "useItem", at = @At("HEAD"))
    private void bogosorter$beforeUse(ServerPlayer who, Level level, ItemStack stack, InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir) {
        bogosorter$held = Refill.before(who);
    }

    @Inject(method = "useItem", at = @At("RETURN"))
    private void bogosorter$afterUse(ServerPlayer who, Level level, ItemStack stack, InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir) {
        Refill.after(who, bogosorter$held);
        bogosorter$held = null;
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void bogosorter$beforeBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        bogosorter$held = Refill.before(player);
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void bogosorter$afterBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Refill.after(player, bogosorter$held);
        bogosorter$held = null;
    }
}

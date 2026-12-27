package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.server.Refill;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#if >=26.1.2
import net.minecraft.world.phys.Vec3;
//#endif

/** Auto refill after attacking and after using an item on an entity. */
@Mixin(Player.class)
public abstract class PlayerMixin {

    @Unique
    private Refill.Held bogosorter$held;

    @Unique
    private void bogosorter$start() {
        bogosorter$held = (Object) this instanceof ServerPlayer player ? Refill.before(player) : null;
    }

    @Unique
    private void bogosorter$finish() {
        if ((Object) this instanceof ServerPlayer player) Refill.after(player, bogosorter$held);
        bogosorter$held = null;
    }

    @Inject(method = "attack", at = @At("HEAD"))
    private void bogosorter$beforeAttack(Entity target, CallbackInfo ci) {
        bogosorter$start();
    }

    @Inject(method = "attack", at = @At("RETURN"))
    private void bogosorter$afterAttack(Entity target, CallbackInfo ci) {
        bogosorter$finish();
    }

    //#if <=1.21.1
    @Inject(method = "interactOn", at = @At("HEAD"))
    private void bogosorter$beforeInteract(Entity target, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        bogosorter$start();
    }

    @Inject(method = "interactOn", at = @At("RETURN"))
    private void bogosorter$afterInteract(Entity target, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        bogosorter$finish();
    }
    //#else
    @Inject(method = "interactOn", at = @At("HEAD"))
    private void bogosorter$beforeInteract(Entity target, InteractionHand hand, Vec3 at,
            CallbackInfoReturnable<InteractionResult> cir) {
        bogosorter$start();
    }

    @Inject(method = "interactOn", at = @At("RETURN"))
    private void bogosorter$afterInteract(Entity target, InteractionHand hand, Vec3 at,
            CallbackInfoReturnable<InteractionResult> cir) {
        bogosorter$finish();
    }
    //#endif
}

package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.server.Refill;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Auto refill after eating or drinking, and after letting go of a bow or trident. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Unique
    private Refill.Held bogosorter$held;

    @Inject(method = {"completeUsingItem", "releaseUsingItem"}, at = @At("HEAD"))
    private void bogosorter$before(CallbackInfo ci) {
        bogosorter$held = (Object) this instanceof ServerPlayer player ? Refill.before(player) : null;
    }

    @Inject(method = {"completeUsingItem", "releaseUsingItem"}, at = @At("RETURN"))
    private void bogosorter$after(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) Refill.after(player, bogosorter$held);
        bogosorter$held = null;
    }
}

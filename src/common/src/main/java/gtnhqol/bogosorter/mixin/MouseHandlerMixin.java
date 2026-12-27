package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.client.Client;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the hotbar column swap shows, the wheel picks a slot of it instead of changing the held slot. On a container
 * screen a turn of the wheel also repeats a held move single.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void bogosorter$scroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        if (Client.scrolled(yOffset)) ci.cancel();
    }
}

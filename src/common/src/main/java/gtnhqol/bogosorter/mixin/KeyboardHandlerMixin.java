package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.client.Client;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells the mod whether a key event is a held key repeating, which screen events do not say, and drops the drop key's
 * repeats when "Hold Drop Key To Keep Dropping" is off.
 */
@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {

    //#if <=1.21.1
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void bogosorter$key(long window, int key, int scan, int action, int modifiers, CallbackInfo ci) {
        if (Client.keyEvent(key, scan, action)) ci.cancel();
    }
    //#else
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void bogosorter$key(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
        if (Client.keyEvent(event, action)) ci.cancel();
    }
    //#endif
}

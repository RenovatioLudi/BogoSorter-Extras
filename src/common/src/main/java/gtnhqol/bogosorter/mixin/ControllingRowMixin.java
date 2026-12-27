package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.client.Client;
import gtnhqol.bogosorter.client.ShortcutScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** As {@link ControlsRowMixin} for the rows of the Controlling mod's list, where GTNH's button is 20 wider. */
@Pseudo
@Mixin(targets = "com.blamejared.controlling.client.NewKeyBindsList$KeyEntry", remap = false)
public abstract class ControllingRowMixin {

    @Shadow
    @Final
    private KeyMapping key;

    @Shadow
    @Final
    @Mutable
    private Button btnChangeKeyBinding;

    @Shadow
    @Final
    private Button btnResetKeyBinding;

    @Inject(method = "<init>", at = @At("TAIL"), remap = false, require = 0)
    private void bogosorter$button(CallbackInfo ci) {
        if (key != Client.controlsKey) return;
        btnChangeKeyBinding = ShortcutScreen.button(156);
        //#if <=26.3
        btnResetKeyBinding.visible = false;
        //#else
        btnResetKeyBinding.setVisible(false);
        //#endif
    }
}

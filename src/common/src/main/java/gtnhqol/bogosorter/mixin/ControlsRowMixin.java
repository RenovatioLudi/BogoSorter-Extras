package gtnhqol.bogosorter.mixin;

import gtnhqol.bogosorter.client.Client;
import gtnhqol.bogosorter.client.ShortcutScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
//#if <=1.20.1
import net.minecraft.client.gui.screens.controls.KeyBindsList;
//#else
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
//#endif
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The "A Shortcuts Settings" row of the controls list is a button to the shortcut screen (GTNH BSButtonEntry). */
@Mixin(KeyBindsList.KeyEntry.class)
public abstract class ControlsRowMixin {

    @Shadow
    @Final
    private KeyMapping key;

    @Shadow
    @Final
    @Mutable
    private Button changeButton;

    @Shadow
    @Final
    private Button resetButton;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void bogosorter$button(CallbackInfo ci) {
        if (key != Client.controlsKey) return;
        changeButton = ShortcutScreen.button(136);
        //#if <=26.3
        resetButton.visible = false;
        //#else
        resetButton.setVisible(false);
        //#endif
    }
}

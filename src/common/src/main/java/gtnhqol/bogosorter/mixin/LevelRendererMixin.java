package gtnhqol.bogosorter.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
//#if >=26.1.2
import gtnhqol.bogosorter.client.Highlights;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

/** 26.1 and newer draw world outlines as gizmos, gathered once a frame; older versions draw from a render event. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    //#if >=26.1.2
    @Inject(method = "finalizeGizmoCollection", at = @At("HEAD"))
    private void bogosorter$outlines(CallbackInfo ci) {
        Highlights.collectGizmos();
    }
    //#endif
}

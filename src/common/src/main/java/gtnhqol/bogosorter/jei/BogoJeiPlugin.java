package gtnhqol.bogosorter.jei;

import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.client.Client;
import gtnhqol.bogosorter.client.Viewer;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif

/**
 * Tells the mod when the recipe viewer's search box has the keyboard. JEI finds this class itself and nothing else
 * names it, so the mod runs without JEI (and without NEI Rewrite, which serves the same API).
 */
@JeiPlugin
public final class BogoJeiPlugin implements IModPlugin {

    //#if >=26.1.2
    @Override
    public Identifier getPluginUid() {
        return BogoSorterExtras.id("hover");
    }
    //#else
    @Override
    public ResourceLocation getPluginUid() {
        return BogoSorterExtras.id("hover");
    }
    //#endif

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        Client.viewer = new Viewer() {
            @Override
            public boolean typing() {
                return runtime.getIngredientListOverlay().hasKeyboardFocus();
            }
        };
    }

    @Override
    public void onRuntimeUnavailable() {
        Client.viewer = null;
    }
}

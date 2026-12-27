package gtnhqol.bogosorter;

import com.mojang.logging.LogUtils;
//#if <=1.21.1
import net.minecraft.resources.ResourceLocation;
//#else
import net.minecraft.resources.Identifier;
//#endif
import org.slf4j.Logger;

/**
 * The shared part of the mod, compiled into every loader's jar. server/ does drop-off and pins; client/ does the
 * button, the outlines and the ticker. The loader modules hook both up.
 * Code here must not use loader APIs: what differs between loaders goes through {@link Platform}.
 */
public final class BogoSorterExtras {

    public static final String MODID = "bogosorter";
    public static final String NAME = "Inventory Bogo Sorter";
    /** NEI Rewrite's mod id. */
    public static final String NEI = "notenoughitems";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static Platform platform;

    private BogoSorterExtras() {
    }

    //#if 1.20.1
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
    //#elif 1.21.1
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
    //#else
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
    //#endif

    /** Called once on both sides, as early as the loader allows. */
    public static void init(Platform loader) {
        platform = loader;
        Config.load(loader.configDir());
    }
}

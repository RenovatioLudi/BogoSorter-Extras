package gtnhqol.bogosorter.client;

import gtnhqol.bogosorter.Config;
import net.minecraft.client.KeyMapping;

/** What the client code needs from the loader. */
public interface ClientPlatform {

    /** True when the server we are on has this mod. */
    boolean serverHasMod();

    void sendToServer(byte[] data);

    /** True when NEI Rewrite is installed. */
    boolean neiInstalled();

    /** True when the Controlling mod is installed. */
    boolean controllingInstalled();

    /** The modifier the loader keeps on a key's binding, or null where a binding holds none (Fabric). */
    default Config.Modifier bindingModifier(KeyMapping key) {
        return null;
    }

    /** Puts the modifier on the key's binding and saves the game's options. */
    default void setBindingModifier(KeyMapping key, Config.Modifier modifier) {
    }
}

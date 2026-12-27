package gtnhqol.bogosorter;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
//#if >1.20.1
import net.minecraft.network.RegistryFriendlyByteBuf;
//#endif
import net.minecraft.world.item.ItemStack;

/**
 * The wire format: one payload each way, a type byte and then the fields.
 */
public final class Net {

    /** Client to server. */
    public static final int DROPOFF = 0;
    public static final int PIN_GET = 1;
    public static final int PIN_TOGGLE = 2;
    public static final int SORT = 3;
    public static final int SHORTCUT = 4;
    public static final int HOTBAR_SWAP = 5;
    public static final int REFILL_SETTINGS = 6;
    public static final int DEBUG = 7;
    public static final int PAGES_ASK = 8;

    /** Server to client. */
    public static final int DROPOFF_RESULT = 0;
    public static final int THROTTLED = 1;
    public static final int PINS = 2;
    public static final int SERVER_SETTINGS = 3;
    public static final int REFILL_SOUND = 4;
    public static final int PAGES = 5;

    private Net() {
    }

    public static FriendlyByteBuf message(int type) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(type);
        return buf;
    }

    public static FriendlyByteBuf read(byte[] data) {
        return new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
    }

    public static void writeStack(FriendlyByteBuf buf, ItemStack stack, RegistryAccess registries) {
        //#if <=1.20.1
        buf.writeItem(stack);
        //#else
        ItemStack.OPTIONAL_STREAM_CODEC.encode(new RegistryFriendlyByteBuf(buf, registries), stack);
        //#endif
    }

    public static ItemStack readStack(FriendlyByteBuf buf, RegistryAccess registries) {
        //#if <=1.20.1
        return buf.readItem();
        //#else
        return ItemStack.OPTIONAL_STREAM_CODEC.decode(new RegistryFriendlyByteBuf(buf, registries));
        //#endif
    }

    public static byte[] bytes(FriendlyByteBuf buf) {
        byte[] out = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), out);
        return out;
    }
}

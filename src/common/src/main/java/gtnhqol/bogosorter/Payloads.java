package gtnhqol.bogosorter;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The two payloads of 1.21.1 and newer, each a byte array in {@link Net}'s format. */
public final class Payloads {

    /** Above any message the mod sends, and under what Minecraft lets a client send. */
    private static final int MAX_BYTES = 1 << 20;

    private Payloads() {
    }

    public record ToServer(byte[] data) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ToServer> TYPE = new CustomPacketPayload.Type<>(BogoSorterExtras.id("c2s"));
        public static final StreamCodec<FriendlyByteBuf, ToServer> CODEC = StreamCodec.of(
                (buf, payload) -> buf.writeByteArray(payload.data), buf -> new ToServer(buf.readByteArray(MAX_BYTES)));

        @Override
        public CustomPacketPayload.Type<ToServer> type() {
            return TYPE;
        }
    }

    public record ToClient(byte[] data) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ToClient> TYPE = new CustomPacketPayload.Type<>(BogoSorterExtras.id("s2c"));
        public static final StreamCodec<FriendlyByteBuf, ToClient> CODEC = StreamCodec.of(
                (buf, payload) -> buf.writeByteArray(payload.data), buf -> new ToClient(buf.readByteArray(MAX_BYTES)));

        @Override
        public CustomPacketPayload.Type<ToClient> type() {
            return TYPE;
        }
    }
}

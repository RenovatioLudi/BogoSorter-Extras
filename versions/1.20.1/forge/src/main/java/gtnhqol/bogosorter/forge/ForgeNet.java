package gtnhqol.bogosorter.forge;

import gtnhqol.bogosorter.BogoSorterExtras;
import gtnhqol.bogosorter.server.Server;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.ICustomPacket;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;
import org.apache.commons.lang3.tuple.Pair;

/**
 * The two payloads on Forge 1.20.1, one event channel each. Both accept any remote version and a missing channel too,
 * and nothing is sent to a side that lacks the channel.
 */
final class ForgeNet {

    private static final int MAX_BYTES = 1 << 20;
    private static final ResourceLocation TO_SERVER = BogoSorterExtras.id("c2s");
    private static final ResourceLocation TO_CLIENT = BogoSorterExtras.id("s2c");
    private static EventNetworkChannel toServer;
    private static EventNetworkChannel toClient;

    private ForgeNet() {
    }

    static void register() {
        toServer = NetworkRegistry.newEventChannel(TO_SERVER, () -> "1", v -> true, v -> true);
        toClient = NetworkRegistry.newEventChannel(TO_CLIENT, () -> "1", v -> true, v -> true);
        toServer.addListener((NetworkEvent.ClientCustomPayloadEvent event) -> {
            NetworkEvent.Context context = event.getSource().get();
            context.setPacketHandled(true);
            ServerPlayer player = context.getSender();
            if (player == null) return;
            byte[] data = event.getPayload().readByteArray(MAX_BYTES); // read now: the buffer is released after this call
            context.enqueueWork(() -> Server.handle(player, data));
        });
        toClient.addListener((NetworkEvent.ServerCustomPayloadEvent event) -> {
            NetworkEvent.Context context = event.getSource().get();
            context.setPacketHandled(true);
            byte[] data = event.getPayload().readByteArray(MAX_BYTES);
            context.enqueueWork(() -> ClientHandlers.receive(data));
        });
    }

    private static Packet<?> build(NetworkDirection direction, ResourceLocation id, byte[] data) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByteArray(data);
        ICustomPacket<Packet<?>> custom = direction.buildPacket(Pair.of(buf, 0), id);
        return custom.getThis();
    }

    static void sendToPlayer(ServerPlayer player, byte[] data) {
        if (!toClient.isRemotePresent(player.connection.connection)) return;
        player.connection.send(build(NetworkDirection.PLAY_TO_CLIENT, TO_CLIENT, data));
    }

    // ---- client side (only called on the client) ----

    static void sendToServer(byte[] data) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.send(build(NetworkDirection.PLAY_TO_SERVER, TO_SERVER, data));
    }

    static boolean serverHasChannel() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && toServer.isRemotePresent(connection.getConnection());
    }
}

package dev.nstut.fixture;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import io.netty.buffer.ByteBuf;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;

import java.lang.reflect.ParameterizedType;
import java.util.Map;
import java.util.UUID;

/** A local PLAY connection with the normal server listener and encoder, without a client process. */
final class PlayerLink {
    final ServerPlayer player;
    private final Map<UUID, ServerPlayer> index;
    private final EmbeddedChannel channel;

    // Make the player visible to FTB Teams' actual online-recipient lookup. Avoid joining
    // the world, generating extra chunk tickets or running FTB's automatic player tick.
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> byId(PlayerList list) throws ReflectiveOperationException {
        for (var field : PlayerList.class.getDeclaredFields()) {
            if (field.getType() != Map.class || !(field.getGenericType() instanceof ParameterizedType type)) continue;
            var args = type.getActualTypeArguments();
            if (args.length == 2 && args[0] == UUID.class && args[1] == ServerPlayer.class) {
                field.setAccessible(true);
                return (Map<UUID, ServerPlayer>) field.get(list);
            }
        }
        throw new NoSuchFieldException("Server player UUID index");
    }

    PlayerLink(MinecraftServer server, GameProfile profile) throws ReflectiveOperationException {
        index = byId(server.getPlayerList());
        player = new ServerPlayer(server, server.overworld(), profile);
        var connection = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(new PacketEncoder(PacketFlow.CLIENTBOUND), connection);
        connection.setProtocol(ConnectionProtocol.PLAY);
        new ServerGamePacketListenerImpl(server, connection, player);
        if (index.putIfAbsent(profile.getId(), player) != null) throw new IllegalStateException("Duplicate player");
        TeamManagerImpl.INSTANCE.playerLoggedIn(null, profile.getId(), profile.getName());
        player.initInventoryMenu();
        channel.runPendingTasks();
        channel.releaseOutbound(); // Exclude setup traffic before the first timed tick.
    }

    int drain(int sample, String phase, StringBuilder ledger) {
        channel.runPendingTasks();
        channel.checkException();
        int count = 0;
        ByteBuf packet;
        while ((packet = channel.readOutbound()) != null) {
            try {
                int bytes = packet.readableBytes();
                var buf = new FriendlyByteBuf(packet);
                int id = buf.readVarInt();
                var type = ConnectionProtocol.PLAY.getPacketsByIds(PacketFlow.CLIENTBOUND).get(id);
                String name = type == ClientboundCustomPayloadPacket.class ? buf.readResourceLocation().toString() : "play/" + id;
                // Architectury 9 multiplexes FTB messages inside a shared Forge payload.
                if (name.equals("architectury:network")) name = buf.readResourceLocation().toString();
                String task = "", progress = "";
                if (name.equals("ftbquests:update_task_progress")) {
                    // The pinned UpdateTaskProgressMessage writes team UUID, task long, then progress varlong.
                    if (!buf.readUUID().equals(player.getUUID())) throw new AssertionError("Wrong progress recipient");
                    task = Long.toHexString(buf.readLong());
                    progress = Long.toString(buf.readVarLong());
                    if (buf.isReadable()) throw new AssertionError("Unexpected FTB progress payload");
                }
                ledger.append(sample).append(',').append(phase).append(',').append(player.getGameProfile().getName())
                        .append(',').append(name).append(',').append(bytes).append(',')
                        .append(task).append(',').append(progress).append('\n');
                count++;
            } finally {
                packet.release();
            }
        }
        return count;
    }

    void close() {
        index.remove(player.getUUID(), player);
        channel.finishAndReleaseAll();
    }
}

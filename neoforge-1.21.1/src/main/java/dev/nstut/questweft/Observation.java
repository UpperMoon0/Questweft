package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** Answer on the next normal sample. Looking at a tooltip never starts a probe. */
final class Observation {
    enum Status { VALUE, LINK, UNLOADED, DENIED, NETWORK, STRUCTURE, UNKNOWN }
    record Ask(long task) implements CustomPacketPayload {
        static final Type<Ask> TYPE = new Type<>(ResourceLocation.parse("questweft:observe"));
        static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.of(
                (buf, msg) -> buf.writeLong(msg.task), buf -> new Ask(buf.readLong()));
        @Override public Type<Ask> type() { return TYPE; }
    }
    record Reply(long task, UUID team, Status status, long value) implements CustomPacketPayload {
        static final Type<Reply> TYPE = new Type<>(ResourceLocation.parse("questweft:reading"));
        static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = StreamCodec.of(
                (buf, msg) -> {
                    buf.writeLong(msg.task);
                    buf.writeUUID(msg.team);
                    buf.writeEnum(msg.status);
                    buf.writeLong(msg.value);
                }, buf -> new Reply(buf.readLong(), buf.readUUID(), buf.readEnum(Status.class), buf.readLong()));
        @Override public Type<Reply> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var channel = event.registrar("1");
        channel.playToServer(Ask.TYPE, Ask.CODEC, (msg, context) -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            var file = ServerQuestFile.INSTANCE;
            if (file == null || !(file.getTask(msg.task) instanceof MeasurementTask task)) return;
            file.getTeamData(player).ifPresent(team -> {
                if (!task.observable(team) || player.isSpectator()) return;
                var server = player.serverLevel().getServer();
                Bindings.of(server).observations.waiting.put(player.getUUID(),
                        new Watch(team.getTeamId(), msg.task, server.getTickCount()));
            });
        });
        channel.playToClient(Reply.TYPE, Reply.CODEC, (msg, context) -> Client.receive(msg));
    }

    private static class Client {
        static void receive(Reply msg) {
            var file = dev.ftb.mods.ftbquests.client.ClientQuestFile.INSTANCE;
            if (file != null && file.getTask(msg.task) instanceof MeasurementTask task) task.receive(msg);
        }
    }

    private record Watch(UUID team, long task, int tick) {}
    private final Map<UUID, Watch> waiting = new HashMap<>();

    void expire(int now) {
        if (!waiting.isEmpty()) waiting.values().removeIf(w -> now - w.tick > 25);
    }

    void report(TeamData data, MeasurementTask task, long value, Supplier<Status> unavailable) {
        if (waiting.isEmpty()) return;
        for (var player : data.getOnlineMembers()) {
            var watch = waiting.get(player.getUUID());
            if (watch == null || watch.task != task.id || !watch.team.equals(data.getTeamId())) continue;
            waiting.remove(player.getUUID());
            if (player.isSpectator() || !task.observable(data)) continue;
            PacketDistributor.sendToPlayer(player, new Reply(task.id, watch.team,
                    value < 0 ? unavailable.get() : Status.VALUE, value));
        }
    }
}

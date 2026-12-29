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
    enum Status { VALUE, LINK, UNLOADED, DENIED, NETWORK, STRUCTURE, FILTER, UNKNOWN }
    record Ask(long task, long generation) implements CustomPacketPayload {
        static final Type<Ask> TYPE = new Type<>(ResourceLocation.parse("questweft:observe"));
        static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.of(
                (buf, msg) -> buf.writeLong(msg.task).writeLong(msg.generation), buf -> new Ask(buf.readLong(), buf.readLong()));
        @Override public Type<Ask> type() { return TYPE; }
    }
    record Reply(long task, UUID team, Status status, long value, long progress, int misses, long generation) implements CustomPacketPayload {
        Reply(long task, UUID team, Status status, long value, long progress, int misses) {
            this(task, team, status, value, progress, misses, 0);
        }
        long remaining(int duration) { return Math.max(0L, duration - progress); }
        int graceLeft(int grace) { return Math.max(0, grace - misses); }
        static final Type<Reply> TYPE = new Type<>(ResourceLocation.parse("questweft:reading"));
        static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = StreamCodec.of(
                (buf, msg) -> {
                    buf.writeLong(msg.task);
                    buf.writeUUID(msg.team);
                    buf.writeEnum(msg.status);
                    buf.writeLong(msg.value);
                    buf.writeLong(msg.progress);
                    buf.writeVarInt(msg.misses);
                    buf.writeLong(msg.generation);
                }, buf -> new Reply(buf.readLong(), buf.readUUID(), buf.readEnum(Status.class), buf.readLong(), buf.readLong(), buf.readVarInt(), buf.readLong()));
        @Override public Type<Reply> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var channel = event.registrar("3");
        channel.playToServer(Ask.TYPE, Ask.CODEC, (msg, context) -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            var file = ServerQuestFile.INSTANCE;
            if (file == null || player.isSpectator()) return;
            if (file.getTask(msg.task) instanceof ProcessingTask order) {
                file.getTeamData(player).ifPresent(team -> {
                    if (order.observable(team)) PacketDistributor.sendToPlayer(player,
                            order.observation(team, player.serverLevel().getServer(), msg.generation));
                });
                return;
            }
            if (!(file.getTask(msg.task) instanceof MeasurementTask task)) return;
            file.getTeamData(player).ifPresent(team -> {
                if (!task.observable(team) || player.isSpectator()) return;
                var server = player.serverLevel().getServer();
                Bindings.of(server).observations.waiting.put(player.getUUID(),
                        new Watch(team.getTeamId(), msg.task, server.getTickCount(), msg.generation));
            });
        });
        channel.playToClient(Reply.TYPE, Reply.CODEC, (msg, context) -> Client.receive(msg));
    }

    static final class Hover {
        private static final java.util.concurrent.atomic.AtomicLong IDS = new java.util.concurrent.atomic.AtomicLong();
        private long generation, received, requested;
        private UUID team;
        private Reply latest;

        void clear() {
            team = null;
            latest = null;
            generation = received = requested = 0;
        }

        Ask begin(long task, UUID owner) {
            clear();
            team = owner;
            generation = IDS.incrementAndGet();
            return new Ask(task, generation);
        }

        void receive(Reply reply) {
            if (generation == 0 || generation != reply.generation || !reply.team.equals(team)) return;
            latest = reply;
            received = System.nanoTime();
        }

        Reply fresh(long now) {
            return now - received > 2_500_000_000L ? null : latest;
        }

        Reply request(long task, UUID owner) {
            long now = System.nanoTime();
            if (!owner.equals(team)) begin(task, owner);
            if (requested == 0 || now - requested >= 1_000_000_000L) {
                requested = now;
                PacketDistributor.sendToServer(new Ask(task, generation));
            }
            return fresh(now);
        }
    }

    private static class Client {
        static void receive(Reply msg) {
            var file = dev.ftb.mods.ftbquests.client.ClientQuestFile.INSTANCE;
            if (file != null && file.getTask(msg.task) instanceof MeasurementTask task) task.receive(msg);
            else if (file != null && file.getTask(msg.task) instanceof ProcessingTask order) order.receive(msg);
        }
    }

    static net.minecraft.network.chat.Component blocked(TeamData team, dev.ftb.mods.ftbquests.quest.Quest quest) {
        String reason = team.isLocked() ? "denied" : team.isExcludedByOtherQuestline(quest) ? "excluded"
                : team.getMilliSecondsUntilRepeatable(quest) > 0 ? "cooldown" : "blocked";
        return net.minecraft.network.chat.Component.translatable("questweft.observe." + reason);
    }

    private record Watch(UUID team, long task, int tick, long generation) {}
    private final Map<UUID, Watch> waiting = new HashMap<>();

    boolean requested() { return !waiting.isEmpty(); }

    void expire(int now) {
        if (!waiting.isEmpty()) waiting.values().removeIf(w -> now - w.tick > 25);
    }

    void report(TeamData data, MeasurementTask task, long value, long progress, int misses, Supplier<Status> unavailable) {
        if (waiting.isEmpty()) return;
        for (var player : data.getOnlineMembers()) {
            var watch = waiting.get(player.getUUID());
            if (watch == null || watch.task != task.id || !watch.team.equals(data.getTeamId())) continue;
            waiting.remove(player.getUUID());
            if (player.isSpectator() || !task.observable(data)) continue;
            PacketDistributor.sendToPlayer(player, new Reply(task.id, watch.team,
                    value < 0 ? unavailable.get() : Status.VALUE, value, progress, misses, watch.generation));
        }
    }
}

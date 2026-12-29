package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.network.NetworkDirection;
import net.minecraftforge.fml.network.NetworkRegistry;
import net.minecraftforge.fml.network.PacketDistributor;
import net.minecraftforge.fml.network.simple.SimpleChannel;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Answer only from a normal sample. No additional probing, loading, or client-selected team. */
final class Observation {
    enum Status { VALUE, LINK, UNLOADED, DENIED, NETWORK, STRUCTURE, FILTER, UNKNOWN }

    private static SimpleChannel channel;

    static final class Ask {
        final long task;
        final long generation;
        Ask(long task, long generation) {
            this.task = task;
            this.generation = generation;
        }
    }

    static final class Reply {
        final long task;
        final UUID team;
        final Status status;
        final long value;

        final long progress, generation;
        final int misses;

        long remaining(int duration) { return Math.max(0L, duration - progress); }
        int graceLeft(int grace) { return Math.max(0, grace - misses); }

        Reply(long task, UUID team, Status status, long value, long progress, int misses, long generation) {
            this.task = task;
            this.team = team;
            this.status = status;
            this.value = value;
            this.progress = progress;
            this.misses = misses;
            this.generation = generation;
        }

        void encode(PacketBuffer buf) {
            buf.writeLong(task);
            buf.writeUUID(team);
            buf.writeEnum(status);
            buf.writeLong(value);
            buf.writeLong(progress);
            buf.writeVarInt(misses);
            buf.writeLong(generation);
        }

        static Reply decode(PacketBuffer buf) {
            return new Reply(buf.readLong(), buf.readUUID(), buf.readEnum(Status.class), buf.readLong(),
                    buf.readLong(), buf.readVarInt(), buf.readLong());
        }
    }

    static void register() {
        channel = NetworkRegistry.newSimpleChannel(
                new ResourceLocation("questweft", "observe"), () -> "3", "3"::equals, "3"::equals);
        channel.registerMessage(0, Ask.class, (msg, buf) -> buf.writeLong(msg.task).writeLong(msg.generation),
                buf -> new Ask(buf.readLong(), buf.readLong()), (msg, ctx) -> {
                    ServerPlayerEntity sender = ctx.get().getSender();
                    if (sender != null) ctx.get().enqueueWork(() -> subscribe(sender, msg.task, msg.generation));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        channel.registerMessage(1, Reply.class, Reply::encode, Reply::decode, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> Client.receive(msg));
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    private static void subscribe(ServerPlayerEntity player, long task, long generation) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null || player.isSpectator()) return;
        Object target = file.getTask(task);
        if (!(target instanceof MeasurementTask) && !(target instanceof ProcessingTask)) return;
        TeamData data = file.getData(player);
        if (data == null) return;
        MinecraftServer server = player.getLevel().getServer();
        if (target instanceof ProcessingTask) {
            ProcessingTask order = (ProcessingTask) target;
            if (order.observable(data))
                channel.send(PacketDistributor.PLAYER.with(() -> player), order.observation(data, server, generation));
        } else if (((MeasurementTask) target).observable(data)) {
            Bindings.of(server).observations.watch(player.getUUID(), data.uuid, task, server.getTickCount(), generation);
        }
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
                channel.sendToServer(new Ask(task, generation));
            }
            return fresh(now);
        }
    }

    private static class Client {
        static void receive(Reply msg) {
            dev.ftb.mods.ftbquests.client.ClientQuestFile file = dev.ftb.mods.ftbquests.client.ClientQuestFile.INSTANCE;
            if (file != null && file.getTask(msg.task) instanceof MeasurementTask)
                ((MeasurementTask) file.getTask(msg.task)).receive(msg);
            else if (file != null && file.getTask(msg.task) instanceof ProcessingTask)
                ((ProcessingTask) file.getTask(msg.task)).receive(msg);
        }
    }

    static final class Watch {
        final UUID team;
        final long task;
        final int tick;

        final long generation;

        Watch(UUID team, long task, int tick, long generation) {
            this.generation = generation;
            this.team = team;
            this.task = task;
            this.tick = tick;
        }
    }

    private final Map<UUID, Watch> waiting = new HashMap<>();

    void watch(UUID player, UUID team, long task, int tick, long generation) {
        waiting.put(player, new Watch(team, task, tick, generation));
    }

    Watch consume(UUID player, UUID team, long task) {
        Watch watch = waiting.get(player);
        if (watch == null || watch.task != task || !watch.team.equals(team)) return null;
        return waiting.remove(player);
    }

    boolean requested() { return !waiting.isEmpty(); }

    void expire(int now) {
        if (!waiting.isEmpty()) waiting.values().removeIf(w -> now - w.tick > 25);
    }

    void report(TeamData data, MeasurementTask task, long value, long progress, int misses, Supplier<Status> unavailable) {
        if (waiting.isEmpty()) return;
        for (ServerPlayerEntity player : data.getOnlineMembers()) {
            Watch watch = consume(player.getUUID(), data.uuid, task.id);
            if (watch == null) continue;
            if (player.isSpectator() || !task.observable(data) || ServerQuestFile.INSTANCE == null
                    || ServerQuestFile.INSTANCE.getData(player) != data) continue;
            channel.send(PacketDistributor.PLAYER.with(() -> player),
                    new Reply(task.id, data.uuid, value < 0 ? unavailable.get() : Status.VALUE, value, progress, misses, watch.generation));
        }
    }
}

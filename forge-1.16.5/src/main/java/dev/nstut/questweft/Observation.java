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
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Answer only from a normal sample. No additional probing, loading, or client-selected team. */
final class Observation {
    enum Status { VALUE, LINK, UNLOADED, DENIED, NETWORK, STRUCTURE, FILTER, UNKNOWN, DIMENSION }

    // Check even a cached view. A permitted proxy need not own its inventory.
    static Status physicalStatus(UUID team, UUID owner, java.util.function.BooleanSupplier live) {
        if (!team.equals(owner)) return Status.DENIED;
        return live.getAsBoolean() ? Status.VALUE : Status.UNKNOWN;
    }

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
                new ResourceLocation("questweft", "observe"), () -> "4", "4"::equals, "4"::equals);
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
            if (!Bindings.of(server).observations.allowRate(player.getUUID(), server.getTickCount())) return;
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
        // Retain only an active hover's last six replies. No extra subscriptions or packets.
        private long[] samples;
        private int size;

        String history() {
            if (size < 2) return "";
            StringBuilder line = new StringBuilder();
            for (int i = 1; i < size; i++) {
                line.append(samples[i] > samples[i-1] ? "↑" : samples[i] < samples[i-1] ? "↓" : "→");
            }
            return line.toString();
        }

        void clear() {
            team = null;
            latest = null;
            samples = null;
            size = 0;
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
            long now = System.nanoTime();
            if (fresh(now) == null || reply.status != Status.VALUE) {
                samples = null;
                size = 0;
            }
            if (reply.status == Status.VALUE) {
                if (samples == null) samples = new long[6];
                if (size == samples.length) System.arraycopy(samples, 1, samples, 0, --size);
                samples[size++] = reply.value;
            }
            latest = reply;
            received = now;
        }

        Reply fresh(long now) {
            return now - received > 2_500_000_000L ? null : latest;
        }

        Reply request(long task, UUID owner) {
            long now = System.nanoTime();
            if (!owner.equals(team) || requested != 0 && now - requested > 2_500_000_000L) begin(task, owner);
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

    private static final class Target {
        final UUID team;
        final long task;

        Target(UUID team, long task) { this.team = team; this.task = task; }

        @Override public int hashCode() { return 31 * team.hashCode() + Long.hashCode(task); }
        @Override public boolean equals(Object value) {
            if (!(value instanceof Target)) return false;
            Target other = (Target) value;
            return task == other.task && team.equals(other.team);
        }
    }

    private final Map<UUID, Watch> waiting = new HashMap<>();
    private final Map<Target, Set<UUID>> viewers = new HashMap<>();
    private final Set<UUID> rateViewers = new HashSet<>();
    private int rateTick;

    boolean allowRate(UUID viewer, int tick) {
        if (tick != rateTick) {
            rateViewers.clear();
            rateTick = tick;
        }
        return rateViewers.add(viewer);
    }

    void watch(UUID player, UUID team, long task, int tick, long generation) {
        Watch old = waiting.put(player, new Watch(team, task, tick, generation));
        if (old != null) unlink(player, old);
        viewers.computeIfAbsent(new Target(team, task), k -> new HashSet<>()).add(player);
    }

    private void unlink(UUID player, Watch watch) {
        Target key = new Target(watch.team, watch.task);
        Set<UUID> group = viewers.get(key);
        group.remove(player);
        if (group.isEmpty()) viewers.remove(key);
    }

    Watch consume(UUID player, UUID team, long task) {
        Watch watch = waiting.get(player);
        if (watch == null || watch.task != task || !watch.team.equals(team)) return null;
        unlink(player, watch);
        return waiting.remove(player);
    }

    boolean requested(UUID team, long task) {
        return !viewers.isEmpty() && viewers.containsKey(new Target(team, task));
    }

    void expire(int now) {
        if (!rateViewers.isEmpty() && now != rateTick) rateViewers.clear();
        if (waiting.isEmpty()) return;
        waiting.entrySet().removeIf(entry -> {
            if (now - entry.getValue().tick <= 25) return false;
            unlink(entry.getKey(), entry.getValue());
            return true;
        });
    }

    void report(MinecraftServer server, TeamData data, MeasurementTask task,
                long value, long progress, int misses, Supplier<Status> unavailable) {
        Set<UUID> group = viewers.remove(new Target(data.uuid, task.id));
        if (group == null) return;
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        for (UUID id : group) {
            Watch watch = waiting.remove(id);
            ServerPlayerEntity player = server.getPlayerList().getPlayer(id);
            if (player == null || player.isSpectator() || file == null || file.getData(player) != data
                    || !task.observable(data)) continue;
            channel.send(PacketDistributor.PLAYER.with(() -> player),
                    new Reply(task.id, data.uuid, value < 0 ? unavailable.get() : Status.VALUE,
                            value, progress, misses, watch.generation));
        }
    }
}

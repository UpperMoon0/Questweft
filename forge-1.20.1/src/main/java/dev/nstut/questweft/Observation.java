package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** Answer on the next normal sample. Looking at a tooltip never starts a probe. */
final class Observation {
    enum Status { VALUE, LINK, UNLOADED, DENIED, NETWORK, STRUCTURE, FILTER, UNKNOWN, DIMENSION }
    record Ask(long task, long generation) {
        static void encode(Ask msg, FriendlyByteBuf buf) {
            buf.writeLong(msg.task);
            buf.writeLong(msg.generation);
        }
        static Ask decode(FriendlyByteBuf buf) { return new Ask(buf.readLong(), buf.readLong()); }
    }

    record Reply(long task, UUID team, Status status, long value, long progress, int misses, long generation) {
        Reply(long task, UUID team, Status status, long value, long progress, int misses) {
            this(task, team, status, value, progress, misses, 0);
        }
        long remaining(int duration) { return Math.max(0L, duration - progress); }
        int graceLeft(int grace) { return Math.max(0, grace - misses); }
        static void encode(Reply msg, FriendlyByteBuf buf) {
            buf.writeLong(msg.task);
            buf.writeUUID(msg.team);
            buf.writeEnum(msg.status);
            buf.writeLong(msg.value);
            buf.writeLong(msg.progress);
            buf.writeVarInt(msg.misses);
            buf.writeLong(msg.generation);
        }
        static Reply decode(FriendlyByteBuf buf) {
            return new Reply(buf.readLong(), buf.readUUID(), buf.readEnum(Status.class), buf.readLong(),
                    buf.readLong(), buf.readVarInt(), buf.readLong());
        }
    }

    private static class Network {
        static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
                ResourceLocation.parse("questweft:observe"), () -> "4", "4"::equals, "4"::equals);
    }

    static void register() {
        Network.CHANNEL.messageBuilder(Ask.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Ask::encode).decoder(Ask::decode)
                .consumerMainThread((msg, context) -> {
                    var player = context.get().getSender();
                    var file = ServerQuestFile.INSTANCE;
                    if (player == null || player.isSpectator() || file == null) return;
                    var team = file.getOrCreateTeamData(player);
                    if (team == null) return;
                    var server = player.serverLevel().getServer();
                    if (file.getTask(msg.task) instanceof ProcessingTask order) {
                        if (!Bindings.of(server).observations.allowRate(player.getUUID(), server.getTickCount())) return;
                        if (order.observable(team)) Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                                order.observation(team, server, msg.generation));
                        return;
                    }
                    if (!(file.getTask(msg.task) instanceof MeasurementTask task) || !task.observable(team)) return;
                    Bindings.of(server).observations.watch(player.getUUID(),
                            new Watch(team.getTeamId(), msg.task, server.getTickCount(), msg.generation));
                }).add();
        Network.CHANNEL.messageBuilder(Reply.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Reply::encode).decoder(Reply::decode)
                .consumerMainThread((msg, context) -> Client.receive(msg)).add();
    }

    static final class Hover {
        private static final java.util.concurrent.atomic.AtomicLong IDS = new java.util.concurrent.atomic.AtomicLong();
        private long generation, received, requested;
        private UUID team;
        private Reply latest;
        // Client-only, tied to this task generation. Do not persist across denial or stale replies.
        private final java.util.ArrayDeque<Long> values = new java.util.ArrayDeque<>(4);

        String recent() {
            if (values.size() < 2) return "";
            return values.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(" → "));
        }

        void clear() {
            team = null;
            values.clear();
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
            long now = System.nanoTime();
            if (fresh(now) == null || reply.status != Status.VALUE) values.clear();
            if (reply.status == Status.VALUE && reply.value >= 0) {
                if (values.size() == 4) values.removeFirst();
                values.addLast(reply.value);
            }
            latest = reply;
            received = now;
        }

        Reply fresh(long now) {
            return now - received > 2_500_000_000L ? null : latest;
        }

        Reply request(long task, UUID owner) {
            long now = System.nanoTime();
            if (!owner.equals(team)) begin(task, owner);
            if (requested == 0 || now - requested >= 1_000_000_000L) {
                requested = now;
                Network.CHANNEL.sendToServer(new Ask(task, generation));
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

    record Watch(UUID team, long task, int tick, long generation) {}
    private record Target(UUID team, long task) {}
    private final Map<UUID, Watch> waiting = new HashMap<>();
    private final Map<Target, java.util.Set<UUID>> viewers = new HashMap<>();

    private final java.util.Set<UUID> rateViewers = new java.util.HashSet<>();
    private int rateTick;

    boolean allowRate(UUID viewer, int tick) {
        if (tick != rateTick) {
            rateViewers.clear();
            rateTick = tick;
        }
        return rateViewers.add(viewer);
    }

    void watch(UUID player, Watch watch) {
        var old = waiting.put(player, watch);
        if (old != null) unlink(player, old);
        viewers.computeIfAbsent(new Target(watch.team, watch.task), k -> new java.util.HashSet<>()).add(player);
    }

    private void unlink(UUID player, Watch watch) {
        var key = new Target(watch.team, watch.task);
        var group = viewers.get(key);
        group.remove(player);
        if (group.isEmpty()) viewers.remove(key);
    }

    boolean requested(UUID team, long task) {
        return !viewers.isEmpty() && viewers.containsKey(new Target(team, task));
    }

    void expire(int now) {
        if (now != rateTick && !rateViewers.isEmpty()) rateViewers.clear();
        if (waiting.isEmpty()) return;
        waiting.entrySet().removeIf(entry -> {
            if (now - entry.getValue().tick <= 25) return false;
            unlink(entry.getKey(), entry.getValue());
            return true;
        });
    }

    void report(net.minecraft.server.MinecraftServer server, TeamData data, MeasurementTask task,
                long value, long progress, int misses, Supplier<Status> unavailable) {
        var group = viewers.remove(new Target(data.getTeamId(), task.id));
        if (group == null) return;
        var file = ServerQuestFile.INSTANCE;
        for (var id : group) {
            var watch = waiting.remove(id);
            var player = server.getPlayerList().getPlayer(id);
            if (player == null || player.isSpectator() || file == null || file.getOrCreateTeamData(player) != data
                    || !task.observable(data)) continue;
            Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Reply(task.id, watch.team,
                    value < 0 ? unavailable.get() : Status.VALUE, value, progress, misses, watch.generation));
        }
    }
}

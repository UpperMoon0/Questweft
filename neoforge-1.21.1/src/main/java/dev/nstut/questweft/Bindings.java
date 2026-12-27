package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.SavedData;

import java.lang.ref.WeakReference;
import java.util.*;

final class Bindings extends SavedData {
    private record Binding(ResourceKey<Level> dimension, BlockPos pos, ResourceLocation block) {}
    private record Position(ResourceKey<Level> dimension, BlockPos pos) {
        Position(Binding binding) { this(binding.dimension, binding.pos); }
    }
    private record Streak(WeakReference<BlockEntity> entity, long progress, long published) {}
    private record EventSource(UUID team, ResourceLocation key) {}
    private record Reading(BlockEntity entity, ResourceLocation metric, String filter) {}
    private record Subscription(UUID team, MeasurementTask task, Condition condition, String filter) {}

    private final MinecraftServer server;
    private final Map<ResourceLocation, Integer> lastFailure = new HashMap<>();
    private final Map<UUID, Binding> bindings = new HashMap<>();
    private final Map<Reading, Long> readings = new HashMap<>();
    private Map<Subscription, Streak> previous = Map.of();
    private Map<Subscription, Streak> current = new HashMap<>();
    private int tick;
    private final Map<Position, UUID> owners = new HashMap<>();
    private final Map<EventSource, Set<Object>> operations = new HashMap<>();
    private final Map<ResourceLocation, List<ProcessingTask>> byType = new HashMap<>();
    private ServerQuestFile indexedFile;
    private long generation;
    private int indexedSize;
    private int operationTick;

    void releaseSamples() {
        readings.clear();
        operations.clear();
    }

    UUID owner(BlockEntity entity, ResourceLocation key, Object operation) {
        UUID id = owners.get(new Position(location(entity)));
        if (id == null || resolve(id) != entity) return null;
        if (operationTick != server.getTickCount()) {
            operationTick = server.getTickCount();
            operations.clear();
        }
        return operations.computeIfAbsent(new EventSource(id, key),
                ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(operation) ? id : null;
    }

    List<ProcessingTask> processingTasks(ServerQuestFile file, ResourceLocation key) {
        long revision = ProcessingTask.generation();
        int size = file.getAllObjects().size();
        if (file != indexedFile || generation != revision || indexedSize != size) {
            byType.clear();
            for (var task : file.collect(ProcessingTask.class)) {
                byType.computeIfAbsent(task.key, ignored -> new ArrayList<>()).add(task);
            }
            indexedFile = file;
            generation = revision;
            indexedSize = size;
        }
        return byType.getOrDefault(key, List.of());
    }

    boolean release(ResourceKey<Level> dimension, BlockPos pos) {
        UUID owner = owners.get(new Position(dimension, pos));
        return owner != null && bind(owner, null);
    }

    private static Binding location(BlockEntity entity) {
        return new Binding(entity.getLevel().dimension(), entity.getBlockPos(),
                BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()));
    }

    private Bindings(MinecraftServer server) { this.server = server; }

    static Bindings of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(
                () -> new Bindings(server), (tag, registries) -> {
                    Bindings state = new Bindings(server);
                    if (tag.getInt("schema") != 1) throw new IllegalArgumentException("Unknown Questweft schema");
                    for (Tag item : tag.getList("bindings", Tag.TAG_COMPOUND)) {
                        CompoundTag entry = (CompoundTag) item;
                        state.bindings.put(entry.getUUID("team"), new Binding(
                                ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(entry.getString("dimension"))),
                                BlockPos.of(entry.getLong("pos")), ResourceLocation.parse(entry.getString("block"))));
                    }
                    state.bindings.forEach((team, target) -> state.owners.put(new Position(target), team));
                    return state;
                }, null), "questweft");
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("schema", 1);
        ListTag list = new ListTag();
        bindings.forEach((team, binding) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("team", team);
            entry.putString("dimension", binding.dimension.location().toString());
            entry.putLong("pos", binding.pos.asLong());
            entry.putString("block", binding.block.toString());
            list.add(entry);
        });
        tag.put("bindings", list);
        return tag;
    }

    boolean bind(UUID team, BlockEntity entity) {
        Binding target = entity == null ? null : location(entity);
        if (target != null && !team.equals(owners.getOrDefault(new Position(target), team))) return false;
        Binding old = bindings.remove(team);
        if (old != null) owners.remove(new Position(old));
        if (target != null) {
            bindings.put(team, target);
            owners.put(new Position(target), team);
        }
        current.keySet().removeIf(s -> s.team.equals(team));
        if (!previous.isEmpty()) previous.keySet().removeIf(s -> s.team.equals(team));
        setDirty();
        return true;
    }

    private BlockEntity resolve(UUID team) {
        Binding binding = bindings.get(team);
        if (binding == null) return null;
        var level = server.getLevel(binding.dimension);
        if (level == null) return null;
        var chunk = level.getChunkSource().getChunkNow(binding.pos.getX() >> 4, binding.pos.getZ() >> 4);
        if (chunk == null) return null;
        BlockEntity entity = chunk.getBlockEntity(binding.pos);
        if (entity == null || entity.isRemoved()) return null;
        return binding.block.equals(BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock())) ? entity : null;
    }

    private long read(Reading reading, Metrics.Probe probe) {
        try {
            return probe.read(reading.entity, reading.filter);
        } catch (RuntimeException failure) {
            Integer last = lastFailure.get(reading.metric);
            if (last == null || tick - last >= 1200) {
                lastFailure.put(reading.metric, tick);
                com.mojang.logging.LogUtils.getLogger().warn("Questweft measurement {} unavailable at {}",
                        reading.metric, reading.entity.getBlockPos(), failure);
            }
            return -1;
        }
    }

    void sample(TeamData data, MeasurementTask task, ResourceLocation key, Metrics.Probe probe,
                String filter, Condition condition) {
        int now = server.getTickCount();
        if (tick != now) {
            previous = now == tick + 1 ? current : Map.of();
            current = new HashMap<>();
            readings.clear();
            tick = now;
        }
        Subscription sub = new Subscription(data.getTeamId(), task, condition, filter);
        if (current.containsKey(sub)) return;
        BlockEntity entity = resolve(sub.team);
        long reading = entity == null ? -1 : readings.computeIfAbsent(
                new Reading(entity, key, filter), k -> read(k, probe));
        var before = previous.get(sub);
        long old = data.getProgress(task);
        boolean consecutive = before != null && before.entity.get() == entity && before.published == old;
        long next = condition.progress(reading, consecutive ? before.progress : old, consecutive);
        boolean publish = condition.duration() == 0 || next <= 1 || next % 20 == 0 || next == condition.maximum();
        current.put(sub, new Streak(new WeakReference<>(entity), next, publish ? next : old));
        if (publish && old != next) data.setProgress(task, next);
    }
}

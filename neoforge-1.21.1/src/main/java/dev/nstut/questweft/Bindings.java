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
    final WindowStore windows = new WindowStore(this::setDirty);

    private record Binding(ResourceKey<Level> dimension, BlockPos pos, ResourceLocation block) {}
    private record Position(ResourceKey<Level> dimension, BlockPos pos) {
        Position(Binding binding) { this(binding.dimension, binding.pos); }
    }
    private record Streak(List<WeakReference<Object>> sources, long progress, long published, int misses) {}
    private record Reading(BlockEntity entity, ResourceLocation metric, String filter) {}
    private record Subscription(UUID team, MeasurementTask task, Condition condition, String filter, Selection.Scope scope, Selection.Aggregate aggregate, int radius, String dimension, String corners) {}

    final Placements placements = new Placements();
    private static final boolean CHUNKS = net.neoforged.fml.ModList.get().isLoaded("ftbchunks");
    private final MinecraftServer server;
    private record Search(UUID team, Selection.Region region) {}
    private record StockQuery(Search search, ResourceLocation metric, String filter, Selection.Aggregate aggregate) {}
    private final Map<StockQuery, Long> totals = new HashMap<>();
    private final Map<Search, Set<BlockEntity>> searches = new HashMap<>();
    private final Map<ResourceLocation, Integer> lastFailure = new HashMap<>();
    private final Map<UUID, LinkedHashMap<Position, Binding>> bindings = new HashMap<>();
    private static final class Snapshot {
        final Object backing;
        final long amount;
        final Metrics.Failure failure;

        Snapshot(Object backing, long amount, Metrics.Failure failure) {
            this.backing = backing;
            this.amount = amount;
            this.failure = failure;
        }
    }

    private final Map<Reading, Snapshot> readings = new HashMap<>();
    private Map<Subscription, Streak> previous = Map.of();
    private Map<Subscription, Streak> current = new HashMap<>();
    private int tick;
    private final Map<Position, UUID> owners = new HashMap<>();
    private final OperationLedger<UUID, ResourceLocation> operations = new OperationLedger<>();
    private final Map<ResourceLocation, List<ProcessingTask>> byType = new HashMap<>();
    private ServerQuestFile indexedFile;
    private long generation;
    private int indexedSize;
    // One machine operation may report several kinds of evidence. Snapshot before the first
    // increment or completion, before FTB unlocks dependent quests, and discard at the next tick.
    private final Map<UUID, IdentityHashMap<Object, Set<ProcessingTask>>> lockedAtCommit = new HashMap<>();

    boolean wasLocked(UUID team, Object operation, ProcessingTask task) {
        IdentityHashMap<Object, Set<ProcessingTask>> history = lockedAtCommit.get(team);
        return history != null && history.getOrDefault(operation, Collections.emptySet()).contains(task);
    }

    void beforeUnlock(UUID team, Object operation, java.util.function.Predicate<ProcessingTask> locked) {
        IdentityHashMap<Object, Set<ProcessingTask>> history =
                lockedAtCommit.computeIfAbsent(team, ignored -> new IdentityHashMap<>());
        if (history.containsKey(operation)) return;
        Set<ProcessingTask> snapshot = Collections.newSetFromMap(new IdentityHashMap<>());
        for (List<ProcessingTask> group : byType.values()) {
            for (ProcessingTask candidate : group) if (locked.test(candidate)) snapshot.add(candidate);
        }
        history.put(operation, snapshot);
    }


    final Observation observations = new Observation();

    void releaseSamples() {
        observations.expire(server.getTickCount());
        // With no sample, the next observation cannot continue a streak. Drop task
        // references even if the last team disconnected and sample() never runs again.
        if (tick != server.getTickCount() && (!current.isEmpty() || !previous.isEmpty())) {
            previous = Collections.emptyMap();
            current = new HashMap<>();
        }
        if (server.getTickCount() % 20 == 0) windows.prune(server.overworld().getGameTime());
        readings.clear();
        searches.clear();
        totals.clear();
        if (operations.advance(server.getTickCount())) lockedAtCommit.clear();
    }

    // Identity matters here. Removing and replacing a link invalidates an in-flight batch.
    Object explicitLink(BlockEntity entity) {
        if (entity.isRemoved() || entity.getLevel() == null || entity.getLevel().getServer() != server) return null;
        var pos = new Position(location(entity));
        var owner = owners.get(pos);
        if (owner == null) return null;
        var link = bindings.get(owner).get(pos);
        return resolve(link) == entity && owner.equals(attributed(entity)) ? link : null;
    }

    boolean sameOwner(UUID owner, BlockEntity entity) {
        return explicitLink(entity) != null && owner.equals(owners.get(new Position(location(entity))));
    }

    UUID owner(BlockEntity entity, ResourceLocation key, Object operation, boolean exclusive) {
        UUID id = attributed(entity);
        if (id == null || resolve(location(entity)) != entity) return null;
        if (operations.advance(server.getTickCount())) lockedAtCommit.clear();
        return operations.accept(id, key, operation, exclusive) ? id : null;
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
        if (owner == null) return false;
        Position p = new Position(dimension, pos);
        owners.remove(p);
        var links = bindings.get(owner);
        links.remove(p);
        if (links.isEmpty()) bindings.remove(owner);
        changed(owner);
        return true;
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
                    state.windows.load(tag.getByteArray("orders"));
                    if (tag.getInt("schema") != 1 && tag.getInt("schema") != 2) throw new IllegalArgumentException("Unknown Questweft schema");
                    for (Tag item : tag.getList("bindings", Tag.TAG_COMPOUND)) {
                        CompoundTag entry = (CompoundTag) item;
                        state.insert(entry.getUUID("team"), new Binding(
                                ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(entry.getString("dimension"))),
                                BlockPos.of(entry.getLong("pos")), ResourceLocation.parse(entry.getString("block"))));
                    }
                    return state;
                }, null), "questweft");
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("schema", 2);
        tag.putByteArray("orders", windows.save(server.overworld().getGameTime()));
        ListTag list = new ListTag();
        bindings.forEach((team, links) -> links.values().forEach(binding -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("team", team);
            entry.putString("dimension", binding.dimension.location().toString());
            entry.putLong("pos", binding.pos.asLong());
            entry.putString("block", binding.block.toString());
            list.add(entry);
        }));
        tag.put("bindings", list);
        return tag;
    }

    boolean bind(UUID team, BlockEntity entity) {
        Binding target = entity == null ? null : location(entity);
        if (target != null && !team.equals(owners.getOrDefault(new Position(target), team))) return false;
        var old = bindings.remove(team);
        if (old != null) old.keySet().forEach(owners::remove);
        if (target != null) insert(team, target);
        changed(team);
        return true;
    }

    private void insert(UUID team, Binding target) {
        Position pos = new Position(target);
        bindings.computeIfAbsent(team, ignored -> new LinkedHashMap<>()).put(pos, target);
        owners.put(pos, team);
    }

    void placed(UUID team, BlockEntity entity) {
        var pos = new Position(location(entity));
        UUID linked = owners.get(pos);
        if (linked != null && !linked.equals(team)) release(pos.dimension, pos.pos);
    }

    boolean add(UUID team, BlockEntity entity) {
        var target = location(entity);
        if (owners.containsKey(new Position(target)) || bindings.containsKey(team) && bindings.get(team).size() >= 256) return false;
        insert(team, target);
        changed(team);
        return true;
    }

    String toggle(UUID team, BlockEntity entity) {
        return toggle(team, entity, null);
    }

    String toggle(UUID team, BlockEntity entity, UUID player) {
        var pos = new Position(location(entity));
        if (team.equals(owners.get(pos))) {
            release(pos.dimension, pos.pos);
            return "questweft.unlinked";
        }
        UUID claim = CHUNKS ? Claims.owner(entity) : null;
        boolean personal = claim == null && player != null && player.equals(Placements.placer(entity));
        if (!personal && !team.equals(claim != null ? claim : Placements.team(entity))) return "questweft.denied";
        if (bindings.containsKey(team) && bindings.get(team).size() >= 256) return "questweft.limit";
        if (owners.containsKey(pos)) {
            if (claim == null && !personal) return "questweft.occupied";
            release(pos.dimension, pos.pos);
        }
        if (personal) placements.transfer(entity, team);
        return add(team, entity) ? "questweft.linked" : "questweft.limit";
    }

    // Resolve only the caller's indexed target. Never load a chunk or expose a backing store.
    BlockPos highlight(UUID team, int index, Level level, BlockPos viewer) {
        var links = bindings.get(team);
        if (links == null || index < 1 || index > links.size()) return null;
        for (var target : links.values()) {
            if (--index != 0) continue;
            if (!level.dimension().equals(target.dimension) || !viewer.closerThan(target.pos, 30)) return null;
            var entity = resolve(target);
            return entity != null && team.equals(attributed(entity)) ? target.pos : null;
        }
        return null;
    }

    void list(UUID team, java.util.function.Consumer<String> output) {
        var links = bindings.get(team);
        if (links == null) return;
        int n = 0;
        for (var target : links.values()) output.accept(++n + ". " + target.block + " · " + target.dimension.location()
                + " " + target.pos.toShortString() + (resolve(target) == null ? " ✗" : " ✓"));
    }

    private void changed(UUID team) {
        searches.clear();
        totals.clear();
        current.keySet().removeIf(s -> s.team.equals(team));
        if (!previous.isEmpty()) previous.keySet().removeIf(s -> s.team.equals(team));
        setDirty();
    }

    BlockEntity terminal(UUID team) {
        LinkedHashMap<Position, Binding> links = bindings.get(team);
        if (links == null || links.isEmpty()) return null;
        BlockEntity entity = resolve(links.values().iterator().next());
        return entity != null && team.equals(attributed(entity)) ? entity : null;
    }

    private UUID attributed(BlockEntity entity) {
        UUID claim = CHUNKS ? Claims.owner(entity) : null;
        var p = new Position(location(entity));
        UUID linked = owners.get(p);
        if (linked == null) return claim != null ? claim : Placements.team(entity);
        if (claim != null && !claim.equals(linked)) return claim;
        UUID placed = Placements.team(entity);
        if (claim == null && placed != null && !placed.equals(linked)) return null;
        return location(entity).equals(bindings.get(linked).get(p)) ? linked : null;
    }

    boolean accepts(UUID team, BlockEntity entity, Selection selection) {
        var p = new Position(location(entity));
        if (!selection.dimensionMatches(p.dimension.location()) || !team.equals(attributed(entity))) return false;
        var links = bindings.get(team);
        var first = links == null ? null : links.firstEntry().getKey();
        return switch (selection.scope) {
            case SINGLE -> p.equals(first);
            case LINKED -> links != null && links.containsKey(p);
            case CLAIMED -> CHUNKS && team.equals(Claims.owner(entity));
            case RADIUS -> first != null && first.dimension == p.dimension && selection.inside(p.pos, first.pos);
            default -> selection.inside(p.pos, null);
        };
    }

    private BlockEntity resolve(Binding binding) {
        if (binding == null) return null;
        var level = server.getLevel(binding.dimension);
        if (level == null) return null;
        var chunk = level.getChunkSource().getChunkNow(binding.pos.getX() >> 4, binding.pos.getZ() >> 4);
        if (chunk == null) return null;
        BlockEntity entity = chunk.getBlockEntity(binding.pos);
        if (entity == null || entity.isRemoved()) return null;
        return binding.block.equals(BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock())) ? entity : null;
    }

    private static Object handler(ResourceLocation key, BlockEntity entity, String filter) {
        if (!key.getNamespace().equals("questweft") || !(key.getPath().equals("items")
                || key.getPath().equals("fluid") || key.getPath().equals("energy"))) return entity;
        net.minecraft.core.Direction face = Face.of(filter);
        var level = entity.getLevel();
        var pos = entity.getBlockPos();
        return switch (key.getPath()) {
            case "items" -> entity instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity container
                    && container.getLootTable() != null ? null :
                    entity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity ? entity :
                    level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos, face);
            case "fluid" -> level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, pos, face);
            case "energy" -> level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, pos, face);
            default -> entity;
        };
    }

    private long read(Reading reading, Metrics.Probe probe, Object view) {
        try {
            return probe instanceof StockProbe
                    ? ((StockProbe) probe).readView(reading.entity, reading.filter, view)
                    : probe.read(reading.entity, reading.filter);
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

    private Set<BlockEntity> candidates(UUID team, Selection sel) {
        var candidates = new LinkedHashSet<BlockEntity>();
        var links = bindings.get(team);
        if (links != null && sel.scope != Selection.Scope.CLAIMED) {
            for (Binding link : links.values()) {
                BlockEntity entity = resolve(link);
                if (entity != null) candidates.add(entity);
                if (sel.scope == Selection.Scope.SINGLE) break;
            }
        }
        if (sel.scope == Selection.Scope.AREA || sel.scope == Selection.Scope.RADIUS ||
                sel.scope == Selection.Scope.DIMENSION || sel.scope == Selection.Scope.CLAIMED) {
            if (sel.scope != Selection.Scope.CLAIMED) candidates.addAll(placements.forTeam(team));
            if (CHUNKS) {
                BlockPos center = links == null ? null : links.firstEntry().getKey().pos;
                Claims.collect(server, team, sel, center, candidates::add);
            }
        }
        candidates.removeIf(entity -> entity.isRemoved() || !accepts(team, entity, sel) || resolve(location(entity)) != entity);
        if (sel.scope == Selection.Scope.LINKED && links != null &&
                candidates.size() != links.values().stream().filter(l -> sel.dimensionMatches(l.dimension.location())).count()) {
            return Set.of();
        }
        return candidates;
    }

    boolean hasSamples(UUID team) {
        return current.keySet().stream().anyMatch(s -> s.team.equals(team))
                || previous.keySet().stream().anyMatch(s -> s.team.equals(team));
    }

    Observation.Status targetStatus(UUID team, Selection sel) {
        if (sel.scope == Selection.Scope.SINGLE || sel.scope == Selection.Scope.LINKED || sel.scope == Selection.Scope.RADIUS) {
            var links = bindings.get(team);
            if (links == null || links.isEmpty()) return Observation.Status.LINK;
            boolean matched = false;
            for (var link : links.values()) {
                if (!sel.dimensionMatches(link.dimension.location())) {
                    if (sel.scope != Selection.Scope.LINKED) return Observation.Status.DIMENSION;
                    continue;
                }
                matched = true;
                var level = server.getLevel(link.dimension);
                if (level == null || level.getChunkSource().getChunkNow(link.pos.getX() >> 4, link.pos.getZ() >> 4) == null)
                    return Observation.Status.UNLOADED;
                var entity = resolve(link);
                if (entity == null) return Observation.Status.LINK;
                if (!team.equals(attributed(entity))) return Observation.Status.DENIED;
                if (sel.scope != Selection.Scope.LINKED) break;
            }
            if (!matched) return Observation.Status.DIMENSION;
        }
        return Observation.Status.VALUE;
    }

    // A valid proxy link does not grant access to the physical inventory.
    Observation.Status backingStatus(UUID team, BlockEntity target) {
        if (!team.equals(attributed(target))) return Observation.Status.DENIED;
        return resolve(location(target)) == target ? Observation.Status.VALUE : Observation.Status.UNKNOWN;
    }

    private final class BackingCheck implements java.util.function.Predicate<BlockEntity> {
        final UUID team;
        Set<Object> stores;
        Observation.Status status = Observation.Status.VALUE;

        BackingCheck(UUID team) { this.team = team; }

        @Override public boolean test(BlockEntity target) {
            if (status != Observation.Status.VALUE) return false;
            status = target.isRemoved() || target.getLevel() == null || target.getLevel().getServer() != server
                    ? Observation.Status.UNKNOWN : backingStatus(team, target);
            if (status != Observation.Status.VALUE) return false;
            if (stores == null) stores = Collections.newSetFromMap(new IdentityHashMap<>());
            stores.add(target);
            return true;
        }
    }

    Observation.Status unavailable(UUID team, Selection sel, Metrics.Failure reason) {
        var status = targetStatus(team, sel);
        if (status != Observation.Status.VALUE) return status;
        return switch (reason) {
            case NETWORK -> Observation.Status.NETWORK;
            case STRUCTURE -> Observation.Status.STRUCTURE;
            case FILTER -> Observation.Status.FILTER;
            default -> Observation.Status.UNKNOWN;
        };
    }

    void sample(TeamData data, MeasurementTask task, ResourceLocation key, Metrics.Probe probe,
                String filter, Condition condition) {
        int now = server.getTickCount();
        if (tick != now) {
            previous = now == tick + 1 ? current : Map.of();
            current = new HashMap<>();
            searches.clear();
            totals.clear();
            readings.clear();
            tick = now;
        }
        Selection sel = task.selection;
        Subscription sub = new Subscription(data.getTeamId(), task, condition, filter, sel.scope, sel.aggregation, sel.radius, sel.dimension, sel.corners);
        if (current.containsKey(sub)) return;
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        // A backing may itself be a later endpoint or the identity returned by the resolver.
        // Keep physical continuity separate from logical deduplication until the scan ends.
        Set<Object> physical = condition.duration() > 0 ? Collections.newSetFromMap(new IdentityHashMap<>()) : null;
        long reading = -1;
        boolean diagnose = observations.requested(sub.team, task.id);
        Metrics.Failure failureReason = Metrics.Failure.UNKNOWN;
        var backingAccess = Observation.Status.VALUE;
        if (sel.inventory() && key.toString().equals("questweft:items")) {
            var item = ResourceLocation.tryParse(filter);
            if (filter.isEmpty() || (item != null && BuiltInRegistries.ITEM.containsKey(item)
                    && BuiltInRegistries.ITEM.get(item) != net.minecraft.world.item.Items.AIR)) {
                var members = new ArrayList<>(data.getOnlineMembers());
                var prior = previous.get(sub);
                if (sel.scope == Selection.Scope.PLAYER && prior != null && prior.sources.size() == 1) {
                    Object incumbent = prior.sources.getFirst().get();
                    members.sort(Comparator.comparing(member -> member != incumbent));
                }
                for (var member : members) {
                    if (member.isSpectator() || !sel.dimensionMatches(member.level().dimension().location())) continue;
                    long count = 0;
                    for (var stack : member.getInventory().items) {
                        if (!stack.isEmpty() && (filter.isEmpty() || stack.is(BuiltInRegistries.ITEM.get(item)))) count += stack.getCount();
                    }
                    seen.add(member);
                    if (sel.scope == Selection.Scope.PLAYER) {
                        if (condition.progress(count, 0, false) > 0 && (condition.duration() > 0 ||
                                condition.progress(count, 0, false) == condition.maximum())) {
                            reading = count;
                            seen.clear();
                            seen.add(member);
                            break;
                        }
                        reading = Math.max(reading, count);
                    } else reading = sel.combine(reading, count);
                }
            }
        } else if (!sel.inventory()) {
            var search = new Search(sub.team, sel.region());
            var candidates = searches.computeIfAbsent(search, k -> candidates(sub.team, sel));
            // Instantaneous stock uses a single tick snapshot. Streaks and adapter metrics
            // must still check their source identities on every subscription.
            var query = condition.duration() == 0 && key.getNamespace().equals("questweft")
                    && (key.getPath().equals("items") || key.getPath().equals("fluid") || key.getPath().equals("energy"))
                    ? new StockQuery(search, key, filter, sel.aggregation) : null;
            Long cached = query == null ? null : totals.get(query);
            if (cached != null && candidates.stream().noneMatch(BlockEntity::isRemoved)) {
                reading = cached;
            } else {
                boolean cacheable = true;
                StockViews views = new StockViews();
                Set<Object> parts = probe instanceof Metrics.MultiProbe && sel.aggregation == Selection.Aggregate.SUM ? new HashSet<>() : null;
                for (var entity : candidates) {
                    if (entity.isRemoved()) {
                        // A cached search may outlive a link within this tick. Never use a partial linked total.
                        if (sel.scope == Selection.Scope.LINKED) {
                            reading = -1;
                            break;
                        }
                        continue;
                    }
                    Object identity;
                    Snapshot snapshot;
                    try {
                        var check = new BackingCheck(sub.team);
                        var source = Metrics.inspect(entity, check, () -> Metrics.identity(key, entity));
                        if (check.status != Observation.Status.VALUE) { backingAccess = check.status; reading = -1; break; }
                        if (physical != null && check.stores != null) physical.addAll(check.stores);
                        identity = source.value();
                        if (identity == null && source.reason() != Metrics.Failure.UNKNOWN) failureReason = source.reason();
                        if (identity == null || (!(probe instanceof StockProbe) && seen.contains(identity))) continue;
                        if (probe instanceof Metrics.MultiProbe multi) {
                            var result = Metrics.inspect(entity, check, () -> multi.readUnique(entity, filter, parts == null ? new HashSet<>() : parts));
                            if (check.status != Observation.Status.VALUE) { backingAccess = check.status; reading = -1; break; }
                            if (physical != null && check.stores != null) physical.addAll(check.stores);
                            if (result.value() <= -3) { reading = -1; break; }
                            if (result.value() == -2) continue;
                            if (result.value() < 0) {
                                if (result.reason() != Metrics.Failure.UNKNOWN) failureReason = result.reason();
                                continue;
                            }
                            seen.add(identity);
                            reading = sel.combine(reading, result.value());
                            continue;
                        }
                        Reading request = new Reading(entity, key, filter);
                        snapshot = readings.get(request);
                        Object backing;
                        Object view = null;
                        if (snapshot != null) {
                            backing = snapshot.backing;
                        } else {
                            view = handler(key, entity, filter);
                            if (view == null) continue;
                            backing = probe instanceof StockProbe
                                    ? dev.nstut.questweft.api.StockIdentity.resolve(entity, view) : view;
                            if (backing == null) { reading = -1; break; }
                        }
                        if (backing instanceof BlockEntity && backing != entity) {
                            cacheable = false; // A remote backing can disappear independently.
                            BlockEntity target = (BlockEntity) backing;
                            backingAccess = backingStatus(sub.team, target);
                            if (backingAccess != Observation.Status.VALUE) {
                                reading = -1;
                                break;
                            }
                        }
                        if (snapshot == null) {
                            // A watch may arrive between two tasks sharing a cached read in the same tick.
                            var sampleView = view;
                            var result = Metrics.inspect(entity, check, () -> read(request, probe, sampleView));
                            if (check.status != Observation.Status.VALUE) { backingAccess = check.status; reading = -1; break; }
                            if (physical != null && check.stores != null) physical.addAll(check.stores);
                            snapshot = new Snapshot(backing, result.value(), result.reason());
                            if (check.stores == null) readings.put(request, snapshot);
                        }
                        if (probe instanceof StockProbe && dev.nstut.questweft.api.StockIdentity.registered(entity))
                            identity = snapshot.backing;
                    } catch (RuntimeException failure) {
                        reading = -1;
                        break;
                    }
                    long value = snapshot.amount;
                    Object backing = snapshot.backing;
                    if (value < 0) {
                        if (snapshot.failure != Metrics.Failure.UNKNOWN) failureReason = snapshot.failure;
                        continue;
                    }
                    StockViews.Result result = views.observe(backing, value);
                    if (result == StockViews.Result.CONFLICT) { reading = -1; break; }
                    if (result == StockViews.Result.DUPLICATE) continue;
                    seen.add(identity);
                    reading = sel.combine(reading, value);
                }
                if (query != null && cacheable) totals.put(query, reading);
            }
        }
        if (sel.aggregation == Selection.Aggregate.INVALID) reading = -1;
        var reason = failureReason;
        var access = backingAccess;
        if (condition.duration() == 0 && !sel.inventory()) {
            long next = condition.progress(reading, 0, false);
            if (diagnose) observations.report(server, data, task, reading, next, 0, () -> access == Observation.Status.VALUE ? unavailable(sub.team, sel, reason) : access);
            current.put(sub, new Streak(List.of(), next, next, 0));
            if (data.getProgress(task) != next) data.setProgress(task, next);
            return;
        }
        if (physical != null) seen.addAll(physical);
        var before = previous.get(sub);
        long old = data.getProgress(task);
        boolean consecutive = before != null && before.sources.size() == seen.size() && before.sources.stream().allMatch(ref -> seen.contains(ref.get())) && before.published == old;
        long next = condition.progress(reading, consecutive ? before.progress : old, consecutive);
        int misses = Grace.pause(condition.duration(), task.grace, consecutive, reading,
                consecutive ? before.progress : 0, next, consecutive ? before.misses : 0);
        if (misses > 0) next = before.progress;
        if (diagnose && !sel.inventory()) observations.report(server, data, task, reading, next, misses, () -> access == Observation.Status.VALUE ? unavailable(sub.team, sel, reason) : access);
        boolean publish = condition.duration() == 0 || next <= 1 || next % 20 == 0 || next == condition.maximum();
        current.put(sub, new Streak(seen.stream().map(WeakReference::new).toList(), next, publish ? next : old, misses));
        if (publish && old != next) data.setProgress(task, next);
    }
}

package dev.nstut.questweft;

import net.minecraftforge.registries.ForgeRegistries;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.nbt.*;
import net.minecraft.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.storage.WorldSavedData;

import java.lang.ref.WeakReference;
import java.util.*;

final class Bindings extends WorldSavedData {
    final WindowStore windows = new WindowStore(this::setDirty);

    private static final class Binding {
        final RegistryKey<World> dimension;
        final BlockPos pos;
        final ResourceLocation block;
        Binding(RegistryKey<World> dimension, BlockPos pos, ResourceLocation block) {
            this.dimension = dimension;
            this.pos = pos;
            this.block = block;
        }
        RegistryKey<World> dimension() { return dimension; }
        BlockPos pos() { return pos; }
        ResourceLocation block() { return block; }
        @Override public int hashCode() { return java.util.Objects.hash(dimension, pos, block); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Binding)) return false;
            Binding o = (Binding)other;
            return java.util.Objects.equals(dimension, o.dimension) && java.util.Objects.equals(pos, o.pos) && java.util.Objects.equals(block, o.block);
        }
}
    private static final class Position {
        final RegistryKey<World> dimension;
        final BlockPos pos;
        Position(RegistryKey<World> dimension, BlockPos pos) {
            this.dimension = dimension;
            this.pos = pos;
        }
        RegistryKey<World> dimension() { return dimension; }
        BlockPos pos() { return pos; }
        @Override public int hashCode() { return java.util.Objects.hash(dimension, pos); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Position)) return false;
            Position o = (Position)other;
            return java.util.Objects.equals(dimension, o.dimension) && java.util.Objects.equals(pos, o.pos);
        }

        Position(Binding binding) { this(binding.dimension, binding.pos); }
    }
    private static final class Streak {
        final List<WeakReference<Object>> sources;
        final long progress;
        final long published;
        final int misses;
        Streak(List<WeakReference<Object>> sources, long progress, long published, int misses) {
            this.sources = sources;
            this.progress = progress;
            this.published = published;
            this.misses = misses;
        }
        List<WeakReference<Object>> sources() { return sources; }
        long progress() { return progress; }
        long published() { return published; }
        @Override public int hashCode() { return java.util.Objects.hash(sources, progress, published, misses); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Streak)) return false;
            Streak o = (Streak)other;
            return java.util.Objects.equals(sources, o.sources) && java.util.Objects.equals(progress, o.progress) && java.util.Objects.equals(published, o.published) && misses == o.misses;
        }
}
    private static final class Reading {
        final TileEntity entity;
        final ResourceLocation metric;
        final String filter;
        Reading(TileEntity entity, ResourceLocation metric, String filter) {
            this.entity = entity;
            this.metric = metric;
            this.filter = filter;
        }
        TileEntity entity() { return entity; }
        ResourceLocation metric() { return metric; }
        String filter() { return filter; }
        @Override public int hashCode() { return java.util.Objects.hash(entity, metric, filter); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Reading)) return false;
            Reading o = (Reading)other;
            return java.util.Objects.equals(entity, o.entity) && java.util.Objects.equals(metric, o.metric) && java.util.Objects.equals(filter, o.filter);
        }
}
    private static final class Subscription {
        final UUID team;
        final MeasurementTask task;
        final Condition condition;
        final String filter;
        final Selection.Scope scope;
        final Selection.Aggregate aggregate;
        final int radius;
        final String dimension;
        final String corners;
        Subscription(UUID team, MeasurementTask task, Condition condition, String filter, Selection.Scope scope, Selection.Aggregate aggregate, int radius, String dimension, String corners) {
            this.team = team;
            this.task = task;
            this.condition = condition;
            this.filter = filter;
            this.scope = scope;
            this.aggregate = aggregate;
            this.radius = radius;
            this.dimension = dimension;
            this.corners = corners;
        }
        UUID team() { return team; }
        MeasurementTask task() { return task; }
        Condition condition() { return condition; }
        String filter() { return filter; }
        Selection.Scope scope() { return scope; }
        Selection.Aggregate aggregate() { return aggregate; }
        int radius() { return radius; }
        String dimension() { return dimension; }
        String corners() { return corners; }
        @Override public int hashCode() { return java.util.Objects.hash(team, task, condition, filter, scope, aggregate, radius, dimension, corners); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Subscription)) return false;
            Subscription o = (Subscription)other;
            return java.util.Objects.equals(team, o.team) && java.util.Objects.equals(task, o.task) && java.util.Objects.equals(condition, o.condition) && java.util.Objects.equals(filter, o.filter) && java.util.Objects.equals(scope, o.scope) && java.util.Objects.equals(aggregate, o.aggregate) && java.util.Objects.equals(radius, o.radius) && java.util.Objects.equals(dimension, o.dimension) && java.util.Objects.equals(corners, o.corners);
        }
}

    final Placements placements = new Placements();
    private static final boolean CHUNKS = net.minecraftforge.fml.ModList.get().isLoaded("ftbchunks");
    private final MinecraftServer server;
    private static final class Search {
        final UUID team;
        final Selection.Region region;
        Search(UUID team, Selection.Region region) {
            this.team = team;
            this.region = region;
        }
        UUID team() { return team; }
        Selection.Region region() { return region; }
        @Override public int hashCode() { return java.util.Objects.hash(team, region); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Search)) return false;
            Search o = (Search)other;
            return java.util.Objects.equals(team, o.team) && java.util.Objects.equals(region, o.region);
        }
}
    private final Map<Search, Set<TileEntity>> searches = new HashMap<>();
    private final Map<ResourceLocation, Integer> lastFailure = new HashMap<>();
    private final Map<UUID, LinkedHashMap<Position, Binding>> bindings = new HashMap<>();
    private static final class Snapshot {
        final Object backing;
        final long amount;

        final Metrics.Failure reason;

        Snapshot(Object backing, Metrics.Result<Long> result) {
            this.backing = backing;
            this.amount = result.value();
            this.reason = result.reason();
        }
    }

    private final Map<Reading, Snapshot> readings = new HashMap<>();
    private Map<Subscription, Streak> previous = Collections.emptyMap();
    private Map<Subscription, Streak> current = new HashMap<>();
    private int tick;
    private final Map<Position, UUID> owners = new HashMap<>();
    private final OperationLedger<UUID, ResourceLocation> operations = new OperationLedger<>();
    private final Map<ResourceLocation, List<ProcessingTask>> byType = new HashMap<>();
    private ServerQuestFile indexedFile;
    private long generation;
    private int indexedSize;
    // One machine operation may report several kinds of evidence. Snapshot before
    // FTB starts or completes a prerequisite, and discard at the next tick.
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
        if (operations.advance(server.getTickCount())) lockedAtCommit.clear();
    }

    Object explicitLink(TileEntity entity) {
        if (entity.isRemoved() || entity.getLevel() == null || entity.getLevel().getServer() != server) return null;
        Position pos = new Position(location(entity));
        UUID owner = owners.get(pos);
        if (owner == null) return null;
        Binding link = bindings.get(owner).get(pos);
        return resolve(link) == entity && owner.equals(attributed(entity)) ? link : null;
    }

    boolean sameOwner(UUID owner, TileEntity entity) {
        return explicitLink(entity) != null && owner.equals(owners.get(new Position(location(entity))));
    }

    UUID owner(TileEntity entity, ResourceLocation key, Object operation, boolean exclusive) {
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
            for (ProcessingTask task : file.collect(ProcessingTask.class)) {
                byType.computeIfAbsent(task.key, ignored -> new ArrayList<>()).add(task);
            }
            indexedFile = file;
            generation = revision;
            indexedSize = size;
        }
        return byType.getOrDefault(key, Collections.emptyList());
    }

    boolean release(RegistryKey<World> dimension, BlockPos pos) {
        UUID owner = owners.get(new Position(dimension, pos));
        if (owner == null) return false;
        Position p = new Position(dimension, pos);
        owners.remove(p);
        LinkedHashMap<Position, Binding> links = bindings.get(owner);
        links.remove(p);
        if (links.isEmpty()) bindings.remove(owner);
        changed(owner);
        return true;
    }

    private static Binding location(TileEntity entity) {
        return new Binding(entity.getLevel().dimension(), entity.getBlockPos(),
                Registry.BLOCK.getKey(entity.getBlockState().getBlock()));
    }

    private Bindings(MinecraftServer server) { super("questweft"); this.server = server; }

    static Bindings of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(() -> new Bindings(server), "questweft");
    }

    @Override public void load(CompoundNBT tag) {
        windows.load(tag.getByteArray("orders"));
                    if (tag.getInt("schema") != 1 && tag.getInt("schema") != 2) throw new IllegalArgumentException("Unknown Questweft schema");
                    for (INBT item : tag.getList("bindings", 10)) {
                        CompoundNBT entry = (CompoundNBT) item;
                        insert(entry.getUUID("team"), new Binding(
                                RegistryKey.create(Registry.DIMENSION_REGISTRY, new ResourceLocation(entry.getString("dimension"))),
                                BlockPos.of(entry.getLong("pos")), new ResourceLocation(entry.getString("block"))));
                    }
    }

    @Override public CompoundNBT save(CompoundNBT tag) {
        tag.putByteArray("orders", windows.save(server.overworld().getGameTime()));
        tag.putInt("schema", 2);
        ListNBT list = new ListNBT();
        bindings.forEach((team, links) -> links.values().forEach(binding -> {
            CompoundNBT entry = new CompoundNBT();
            entry.putUUID("team", team);
            entry.putString("dimension", binding.dimension.location().toString());
            entry.putLong("pos", binding.pos.asLong());
            entry.putString("block", binding.block.toString());
            list.add(entry);
        }));
        tag.put("bindings", list);
        return tag;
    }

    boolean bind(UUID team, TileEntity entity) {
        Binding target = entity == null ? null : location(entity);
        if (target != null && !team.equals(owners.getOrDefault(new Position(target), team))) return false;
        LinkedHashMap<Position, Binding> old = bindings.remove(team);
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

    void placed(UUID team, TileEntity entity) {
        Position pos = new Position(location(entity));
        UUID linked = owners.get(pos);
        if (linked != null && !linked.equals(team)) release(pos.dimension, pos.pos);
    }

    boolean add(UUID team, TileEntity entity) {
        Binding target = location(entity);
        if (owners.containsKey(new Position(target)) || bindings.containsKey(team) && bindings.get(team).size() >= 256) return false;
        insert(team, target);
        changed(team);
        return true;
    }

    String toggle(UUID team, TileEntity entity) {
        return toggle(team, entity, null);
    }

    String toggle(UUID team, TileEntity entity, UUID player) {
        Position pos = new Position(location(entity));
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

    boolean primary(UUID team, RegistryKey<World> dimension, BlockPos pos,
                    net.minecraft.entity.player.ServerPlayerEntity player) {
        LinkedHashMap<Position, Binding> links = bindings.get(team);
        Position key = new Position(dimension, pos);
        if (links == null || !team.equals(owners.get(key)) || player.getLevel().dimension() != dimension) return false;
        TileEntity target = resolve(links.get(key));
        if (target == null || !team.equals(attributed(target)) || !player.getLevel().mayInteract(player, pos)) return false;
        if (key.equals(links.keySet().iterator().next())) return true;
        LinkedHashMap<Position, Binding> reordered = new LinkedHashMap<>();
        reordered.put(key, links.get(key));
        reordered.putAll(links);
        bindings.put(team, reordered);
        changed(team);
        return true;
    }

    // One short burst per visible link, sent only to the requesting player.
    int highlight(UUID team, net.minecraft.entity.player.ServerPlayerEntity player) {
        LinkedHashMap<Position, Binding> links = bindings.get(team);
        if (links == null || !player.isAlive() || player.isSpectator()) return 0;
        net.minecraft.world.server.ServerWorld level = player.getLevel();
        int shown = 0;
        for (Binding target : links.values()) {
            BlockPos pos = target.pos;
            if (target.dimension != level.dimension()
                    || player.distanceToSqr(pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5) > 32*32) continue;
            TileEntity entity = resolve(target);
            if (entity == null || !team.equals(attributed(entity)) || !level.mayInteract(player, pos)) continue;
            if (level.sendParticles(player, net.minecraft.particles.ParticleTypes.HAPPY_VILLAGER, false,
                    pos.getX()+0.5, pos.getY()+1.1, pos.getZ()+0.5, 12, 0.3, 0.15, 0.3, 0.0)) shown++;
            if (shown == 32) break;
        }
        return shown;
    }

    void list(UUID team, java.util.function.Consumer<String> output) {
        LinkedHashMap<Position, Binding> links = bindings.get(team);
        if (links == null) return;
        int n = 0;
        for (Binding target : links.values()) output.accept(++n + ". " + target.block + " · " + target.dimension.location()
                + " " + Linker.coordinates(target.pos) + (resolve(target) == null ? " ✗" : " ✓"));
    }

    private void changed(UUID team) {
        searches.clear();
        current.keySet().removeIf(s -> s.team.equals(team));
        if (!previous.isEmpty()) previous.keySet().removeIf(s -> s.team.equals(team));
        setDirty();
    }

    TileEntity terminal(UUID team) {
        LinkedHashMap<Position, Binding> links = bindings.get(team);
        if (links == null || links.isEmpty()) return null;
        TileEntity entity = resolve(links.values().iterator().next());
        return entity != null && team.equals(attributed(entity)) ? entity : null;
    }

    private UUID attributed(TileEntity entity) {
        UUID claim = CHUNKS ? Claims.owner(entity) : null;
        Position p = new Position(location(entity));
        UUID linked = owners.get(p);
        if (linked == null) return claim != null ? claim : Placements.team(entity);
        if (claim != null && !claim.equals(linked)) return claim;
        UUID placed = Placements.team(entity);
        if (claim == null && placed != null && !placed.equals(linked)) return null;
        return location(entity).equals(bindings.get(linked).get(p)) ? linked : null;
    }

    boolean accepts(UUID team, TileEntity entity, Selection selection) {
        Position p = new Position(location(entity));
        if (!selection.dimensionMatches(p.dimension.location()) || !team.equals(attributed(entity))) return false;
        LinkedHashMap<Position, Binding> links = bindings.get(team);
        Position first = links == null ? null : links.keySet().iterator().next();
        switch (selection.scope) {
            case SINGLE: return p.equals(first);
            case LINKED: return links != null && links.containsKey(p);
            case CLAIMED: return CHUNKS && team.equals(Claims.owner(entity));
            case RADIUS: return first != null && first.dimension == p.dimension && selection.inside(p.pos, first.pos);
            default: return selection.inside(p.pos, null);
        }
    }

    private TileEntity resolve(Binding binding) {
        if (binding == null) return null;
        net.minecraft.world.server.ServerWorld level = server.getLevel(binding.dimension);
        if (level == null) return null;
        net.minecraft.world.chunk.Chunk chunk = level.getChunkSource().getChunkNow(binding.pos.getX() >> 4, binding.pos.getZ() >> 4);
        if (chunk == null) return null;
        TileEntity entity = chunk.getBlockEntity(binding.pos);
        if (entity == null || entity.isRemoved()) return null;
        return binding.block.equals(Registry.BLOCK.getKey(entity.getBlockState().getBlock())) ? entity : null;
    }

    private static Object handler(ResourceLocation key, TileEntity entity, String filter) {
        if (!key.getNamespace().equals("questweft")) return entity;
        net.minecraft.util.Direction face = Face.of(filter);
        switch (key.getPath()) {
            case "items": return entity instanceof net.minecraft.tileentity.LockableLootTileEntity
                    && entity.save(new CompoundNBT()).contains("LootTable") ? null :
                    entity instanceof net.minecraft.tileentity.ChestTileEntity ? entity :
                    entity.getCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face).orElse(null);
            case "fluid": return entity.getCapability(net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, face).orElse(null);
            case "energy": return entity.getCapability(net.minecraftforge.energy.CapabilityEnergy.ENERGY, face).orElse(null);
            default: return entity;
        }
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
                org.apache.logging.log4j.LogManager.getLogger("questweft").warn("Questweft measurement {} unavailable at {}",
                        reading.metric, reading.entity.getBlockPos(), failure);
            }
            return -1;
        }
    }

    private Set<TileEntity> candidates(UUID team, Selection sel) {
        Set<TileEntity> candidates = new LinkedHashSet<>();
        LinkedHashMap<Position, Binding> links = bindings.get(team);
        if (links != null && sel.scope != Selection.Scope.CLAIMED) {
            for (Binding link : links.values()) {
                TileEntity entity = resolve(link);
                if (entity != null) candidates.add(entity);
                if (sel.scope == Selection.Scope.SINGLE) break;
            }
        }
        if (sel.scope == Selection.Scope.AREA || sel.scope == Selection.Scope.RADIUS ||
                sel.scope == Selection.Scope.DIMENSION || sel.scope == Selection.Scope.CLAIMED) {
            if (sel.scope != Selection.Scope.CLAIMED) candidates.addAll(placements.forTeam(team));
            if (CHUNKS) {
                BlockPos center = links == null ? null : links.keySet().iterator().next().pos;
                Claims.collect(server, team, sel, center, candidates::add);
            }
        }
        candidates.removeIf(entity -> entity.isRemoved() || !accepts(team, entity, sel) || resolve(location(entity)) != entity);
        if (sel.scope == Selection.Scope.LINKED && links != null &&
                candidates.size() != links.values().stream().filter(l -> sel.dimensionMatches(l.dimension.location())).count()) {
            return Collections.emptySet();
        }
        return candidates;
    }

    boolean hasSamples(UUID team) {
        return current.keySet().stream().anyMatch(s -> s.team.equals(team))
                || previous.keySet().stream().anyMatch(s -> s.team.equals(team));
    }

    Observation.Status targetStatus(UUID team, Selection sel) {
        if (sel.scope == Selection.Scope.SINGLE || sel.scope == Selection.Scope.LINKED || sel.scope == Selection.Scope.RADIUS) {
            Map<Position, Binding> links = bindings.get(team);
            if (links == null || links.isEmpty()) return Observation.Status.LINK;
            boolean matched = false;
            for (Binding link : links.values()) {
                if (!sel.dimensionMatches(link.dimension.location())) {
                    if (sel.scope != Selection.Scope.LINKED) return Observation.Status.DIMENSION;
                    continue;
                }
                matched = true;
                net.minecraft.world.server.ServerWorld level = server.getLevel(link.dimension);
                if (level == null || level.getChunkSource().getChunkNow(link.pos.getX() >> 4, link.pos.getZ() >> 4) == null)
                    return Observation.Status.UNLOADED;
                TileEntity entity = resolve(link);
                if (entity == null) return Observation.Status.LINK;
                if (!team.equals(attributed(entity))) return Observation.Status.DENIED;
                if (sel.scope != Selection.Scope.LINKED) break;
            }
            if (!matched) return Observation.Status.DIMENSION;
        }
        return Observation.Status.VALUE;
    }

    Observation.Status unavailable(UUID team, Selection sel, Metrics.Failure reason) {
        Observation.Status status = targetStatus(team, sel);
        if (status != Observation.Status.VALUE) return status;
        switch (reason) {
            case FILTER: return Observation.Status.FILTER;
            case NETWORK: return Observation.Status.NETWORK;
            case STRUCTURE: return Observation.Status.STRUCTURE;
            default: return Observation.Status.UNKNOWN;
        }
    }

    void sample(TeamData data, MeasurementTask task, ResourceLocation key, Metrics.Probe probe,
                String filter, Condition condition) {
        int now = server.getTickCount();
        if (tick != now) {
            previous = now == tick + 1 ? current : Collections.emptyMap();
            current = new HashMap<>();
            searches.clear();
            readings.clear();
            tick = now;
        }
        Selection sel = task.selection;
        Subscription sub = new Subscription(data.uuid, task, condition, filter, sel.scope, sel.aggregation, sel.radius, sel.dimension, sel.corners);
        if (current.containsKey(sub)) return;
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        long reading = -1;
        Metrics.Failure reason = Metrics.Failure.UNKNOWN;
        Observation.Status rejected = null;
        if (sel.inventory() && key.toString().equals("questweft:items")) {
            ResourceLocation item = ResourceLocation.tryParse(filter);
            if (filter.isEmpty() || (item != null && ForgeRegistries.ITEMS.containsKey(item)
                    && Registry.ITEM.get(item) != net.minecraft.item.Items.AIR)) {
                java.util.List<net.minecraft.entity.player.ServerPlayerEntity> members = new ArrayList<>(data.getOnlineMembers());
                Streak prior = previous.get(sub);
                if (sel.scope == Selection.Scope.PLAYER && prior != null && prior.sources.size() == 1) {
                    Object incumbent = prior.sources.get(0).get();
                    members.sort(Comparator.comparing(member -> member != incumbent));
                }
                for (net.minecraft.entity.player.ServerPlayerEntity member : members) {
                    if (member.isSpectator() || !sel.dimensionMatches(member.level.dimension().location())) continue;
                    long count = 0;
                    for (net.minecraft.item.ItemStack stack : member.inventory.items) {
                        if (!stack.isEmpty() && (filter.isEmpty() || stack.getItem() == Registry.ITEM.get(item))) count += stack.getCount();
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
            Set<TileEntity> candidates = searches.computeIfAbsent(new Search(sub.team, sel.region()), k -> candidates(sub.team, sel));
            StockViews views = new StockViews();
            Set<Object> parts = probe instanceof Metrics.MultiProbe && sel.aggregation == Selection.Aggregate.SUM
                    ? new HashSet<>() : null;
            for (net.minecraft.tileentity.TileEntity entity : candidates) {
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
                    Metrics.Result<Object> resolved = Metrics.inspect(() -> Metrics.identity(key, entity));
                    identity = resolved.value();
                    if (identity == null && resolved.reason() != Metrics.Failure.UNKNOWN) reason = resolved.reason();
                    if (identity == null || (!(probe instanceof StockProbe) && seen.contains(identity))) continue;
                    // Unique totals depend on earlier contributors, so never cache them as raw readings.
                    if (parts != null) {
                        Metrics.Result<Long> result = Metrics.inspect(() ->
                                ((Metrics.MultiProbe)probe).readUnique(entity, filter, parts));
                        if (result.value() >= 0) {
                            seen.add(identity);
                            reading = sel.combine(reading, result.value());
                        } else if (result.reason() == Metrics.Failure.STRUCTURE) {
                            // An aggregated network cannot subtract a shared physical endpoint.
                            // Discard all previous contributors regardless of traversal order.
                            reason = result.reason();
                            reading = -1;
                            break;
                        } else if (result.value() != -2 && result.reason() != Metrics.Failure.UNKNOWN) {
                            reason = result.reason();
                        }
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
                    if (backing instanceof TileEntity && backing != entity) {
                        TileEntity target = (TileEntity) backing;
                        Observation.Status status = Observation.physicalStatus(sub.team, attributed(target),
                                () -> resolve(location(target)) == target);
                        if (status != Observation.Status.VALUE) {
                            rejected = status;
                            reading = -1;
                            break;
                        }
                    }
                    if (snapshot == null) {
                        Object source = view;
                        snapshot = new Snapshot(backing, Metrics.inspect(() -> read(request, probe, source)));
                        readings.put(request, snapshot);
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
                    if (snapshot.reason != Metrics.Failure.UNKNOWN) reason = snapshot.reason;
                    continue;
                }
                StockViews.Result result = views.observe(backing, value);
                if (result == StockViews.Result.CONFLICT) { reading = -1; break; }
                if (result == StockViews.Result.DUPLICATE) continue;
                seen.add(identity);
                reading = sel.combine(reading, value);
            }
        }
        if (sel.aggregation == Selection.Aggregate.INVALID) reading = -1;
        Metrics.Failure failure = reason;
        Observation.Status rejection = rejected;
        java.util.function.Supplier<Observation.Status> diagnostic =
                observations.requested(sub.team, task.id) && !sel.inventory()
                        ? () -> rejection != null ? rejection : unavailable(sub.team, sel, failure)
                        : null;
        if (condition.duration() == 0 && !sel.inventory()) {
            long next = condition.progress(reading, 0, false, task.policy, filter);
            if (diagnostic != null) observations.report(server, data, task, reading, next, 0, diagnostic);
            current.put(sub, new Streak(Collections.emptyList(), next, next, 0));
            if (data.getProgress(task) != next) data.setProgress(task, next);
            return;
        }
        Streak before = previous.get(sub);
        long old = data.getProgress(task);
        boolean consecutive = before != null && before.sources.size() == seen.size() && before.sources.stream().allMatch(ref -> seen.contains(ref.get())) && before.published == old;
        long next = condition.progress(reading, consecutive ? before.progress : old, consecutive, task.policy, filter);
        int misses = Grace.pause(condition.duration(), task.grace, consecutive, reading,
                consecutive ? before.progress : 0, next, consecutive ? before.misses : 0);
        if (misses > 0) next = before.progress;
        if (diagnostic != null) observations.report(server, data, task, reading, next, misses, diagnostic);
        boolean publish = condition.duration() == 0 || next <= 1 || next % 20 == 0 || next == condition.maximum();
        current.put(sub, new Streak(seen.stream().map(WeakReference::new).collect(java.util.stream.Collectors.toList()), next, publish ? next : old, misses));
        if (publish && old != next) data.setProgress(task, next);
    }
}

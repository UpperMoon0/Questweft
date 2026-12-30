package dev.nstut.questweft;

import dev.nstut.questweft.api.Objective.Problem;

import java.util.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.DimensionManager;

public final class Bindings extends WorldSavedData {
    final WindowStore windows = new WindowStore(this::markDirty);

    private static final String KEY = "questweft";
    private final Map<Short, List<Target>> links = new HashMap<>();
    private final Map<Integer, Map<BlockPos, Short>> owners = new HashMap<>();

    private final Map<Short, List<UUID>> online = new HashMap<>();
    // One machine operation may report several kinds of evidence. Snapshot only at
    // first progress or completion, before FTB unlocks dependent quests, and discard at the next tick.
    private final Map<Short, IdentityHashMap<Object, Set<ProcessingTask>>> lockedAtCommit = new HashMap<>();

    boolean wasLocked(Short team, Object operation, ProcessingTask task) {
        IdentityHashMap<Object, Set<ProcessingTask>> history = lockedAtCommit.get(team);
        return history != null && history.getOrDefault(operation, Collections.emptySet()).contains(task);
    }

    void beforeUnlock(Short team, Object operation, java.util.function.Predicate<ProcessingTask> locked) {
        IdentityHashMap<Object, Set<ProcessingTask>> history =
                lockedAtCommit.computeIfAbsent(team, ignored -> new IdentityHashMap<>());
        if (history.containsKey(operation)) return;
        Set<ProcessingTask> snapshot = Collections.newSetFromMap(new IdentityHashMap<>());
        for (List<ProcessingTask> group : processing.tasks.values()) {
            for (ProcessingTask candidate : group) if (locked.test(candidate)) snapshot.add(candidate);
        }
        history.put(operation, snapshot);
    }

    final ProcessingTask.Index processing = new ProcessingTask.Index();

    static Short validLink(Short claim, Short linked) {
        return claim == null || claim.equals(linked) ? linked : null;
    }

    private final OperationLedger<Short, net.minecraft.util.ResourceLocation> operations = new OperationLedger<>();

    void advanceOperations(int tick) {
        if (operations.advance(tick)) lockedAtCommit.clear();
    }

    boolean first(int tick, net.minecraft.util.ResourceLocation id, Object token, Short team, boolean exclusive) {
        advanceOperations(tick);
        return operations.accept(team, id, token, exclusive);
    }
    final Claims claims = new Claims();
    final Observation observations = new Observation();
    final IdleSubscriptions subscriptions = new IdleSubscriptions();

    void endTick(int tick) {
        subscriptions.expire(tick);
        observations.expire(tick);
        if (onlineTick != tick && !online.isEmpty()) online.clear();
        claims.expire(tick);
        advanceOperations(tick);
    }

    private int onlineTick = -1;

    List<UUID> online(MinecraftServer server, short team) {
        if (onlineTick != server.getTickCounter()) {
            onlineTick = server.getTickCounter();
            online.clear();
            com.feed_the_beast.ftbquests.quest.ServerQuestFile file =
                    com.feed_the_beast.ftbquests.quest.ServerQuestFile.INSTANCE;
            if (file != null) {
                for (net.minecraft.entity.player.EntityPlayerMP player : server.getPlayerList().getPlayers()) {
                    if (player.isSpectator() || player instanceof net.minecraftforge.common.util.FakePlayer) continue;
                    com.feed_the_beast.ftbquests.quest.QuestData data = file.getData(player);
                    if (data != null) online.computeIfAbsent(data.getTeamUID(), id -> new ArrayList<>()).add(player.getUniqueID());
                }
            }
        }
        return online.getOrDefault(team, Collections.emptyList());
    }

    private MinecraftServer server;
    public Bindings(String name) { super(name); }

    static Bindings of(MinecraftServer server) {
        MapStorage storage = server.getWorld(0).getPerWorldStorage();
        Bindings state = (Bindings) storage.getOrLoadData(Bindings.class, KEY);
        if (state == null) {
            state = new Bindings(KEY);
            storage.setData(KEY, state);
        }
        state.server = server;
        return state;
    }

    void unbind(short team) {
        List<Target> old = links.remove(team);
        if (old != null) {
            for (Target target : old) {
                Map<BlockPos, Short> index = owners.get(target.dimension);
                index.remove(target.pos);
                if (index.isEmpty()) owners.remove(target.dimension);
            }
            markDirty();
        }
    }

    void release(int dimension, BlockPos pos) {
        Map<BlockPos, Short> index = owners.get(dimension);
        Short team = index == null ? null : index.remove(pos);
        if (team == null) return;
        if (index.isEmpty()) owners.remove(dimension);
        List<Target> list = links.get(team);
        list.removeIf(t -> t.dimension == dimension && pos.equals(t.pos));
        if (list.isEmpty()) links.remove(team);
        markDirty();
    }

    boolean bind(short team, TileEntity entity, boolean replace) {
        Target target = Target.of(entity);
        Short owner = owner(target);
        Short claim = Claims.owner(target);
        if (claim != null && claim != team) return false;
        if (owner != null && owner != team) return false;
        if (replace) unbind(team);
        else if (owner != null) return false;
        return add(team, target);
    }

    static boolean authorized(short team, Short claim, Short owner, boolean placer, boolean teamPlacement) {
        if (claim != null) return claim == team;
        return placer || (owner == null && teamPlacement);
    }

    String toggle(com.feed_the_beast.ftbquests.quest.QuestData data, TileEntity entity, UUID player) {
        short team = data.getTeamUID();
        Target target = Target.of(entity);
        Short owner = owner(target);
        if (owner != null && owner == team) {
            release(target.dimension, target.pos);
            return "questweft.unlinked";
        }
        Short claim = Claims.owner(target);
        NBTTagCompound tag = entity.getTileData();
        boolean personal = player.equals(tag.getUniqueId("questweft_placer"));
        boolean placedByTeam = tag.hasKey("questweft_uid") && tag.getShort("questweft_uid") == team
                && data.getTeamID().equals(tag.getString("questweft_team"));
        if (!authorized(team, claim, owner, personal, placedByTeam)) return "questweft.denied";
        if (all(team).size() >= 256) return "questweft.limit";
        if (owner != null) release(target.dimension, target.pos);
        if (personal && claim == null) {
            Placements.record(entity, data);
            entity.markDirty();
        }
        return add(team, target) ? "questweft.linked" : "questweft.limit";
    }

    Short owner(Target target) {
        return owners.getOrDefault(target.dimension, Collections.emptyMap()).get(target.pos);
    }

    boolean add(short team, Target target) {
        if (owner(target) != null || all(team).size() >= 256) return false;
        owners.computeIfAbsent(target.dimension, ignored -> new HashMap<>()).put(target.pos, team);
        links.computeIfAbsent(team, ignored -> new ArrayList<>()).add(target);
        markDirty();
        return true;
    }

    List<Target> all(short team) { return links.getOrDefault(team, Collections.emptyList()); }

    // A proxy may expose a different loaded tile. A position alone is not proof
    // of ownership after replacement, and getBlockType() can load a missing chunk.
    boolean ownsBacking(short team, TileEntity source) {
        if (source.isInvalid() || !(source.getWorld() instanceof WorldServer)
                || !source.getWorld().isBlockLoaded(source.getPos(), false)) return false;
        Target backing = Target.of(source);
        if (backing.resolve() != source) return false;
        return ownsBacking(team, backing, Claims.owner(backing));
    }

    boolean ownsBacking(short team, Target backing, Short claim) {
        if (claim != null && claim != team) return false;
        Short linked = owner(backing);
        if (linked == null) return claim != null;
        if (linked != team) return false;
        for (Target link : all(team)) {
            if (link.dimension == backing.dimension && link.pos.equals(backing.pos))
                return link.block.equals(backing.block);
        }
        return false;
    }

    TileEntity terminal(short team) {
        Target target = get(team);
        if (target == null || !Short.valueOf(team).equals(validLink(Claims.owner(target), owner(target)))) return null;
        return target.resolve();
    }

    // A rolling total survives an outage. Diagnose links without probing a provider.
    Problem targetProblem(short team, Selection selection) {
        if (selection.scope != Selection.Scope.SINGLE && selection.scope != Selection.Scope.LINKED
                && selection.scope != Selection.Scope.RADIUS) return Problem.WAITING;
        if (get(team) == null) return Problem.LINK;
        boolean matched = false;
        for (Target target : all(team)) {
            if (!selection.matchesDimension(target.dimension)) {
                if (selection.scope == Selection.Scope.LINKED) continue;
                return Problem.DIMENSION;
            }
            matched = true;
            Short claim = Claims.owner(target);
            if (claim != null && claim != team) return Problem.CLAIM;
            WorldServer world = DimensionManager.getWorld(target.dimension);
            if (world == null || !world.isBlockLoaded(target.pos, false)) return Problem.UNLOADED;
            if (target.resolve() == null) return Problem.REPLACED;
            if (selection.scope != Selection.Scope.LINKED) break;
        }
        return matched ? Problem.WAITING : Problem.DIMENSION;
    }

    Target get(short team) { return all(team).isEmpty() ? null : all(team).get(0); }

    @Override public void readFromNBT(NBTTagCompound tag) {
        if (tag.getInteger("schema") != 1 && tag.getInteger("schema") != 2) throw new IllegalArgumentException("Unknown Questweft schema");
        windows.load(tag.getByteArray("orders"));
        links.clear();
        owners.clear();
        NBTTagList list = tag.getTagList("links", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound item = list.getCompoundTagAt(i);
            add(item.getShort("team"), new Target(item.getInteger("dim"),
                    BlockPos.fromLong(item.getLong("pos")), item.getString("block")));
        }
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        links.forEach((team, targets) -> targets.forEach(target -> {
            NBTTagCompound item = new NBTTagCompound();
            item.setShort("team", team);
            item.setInteger("dim", target.dimension);
            item.setLong("pos", target.pos.toLong());
            item.setString("block", target.block);
            list.appendTag(item);
        }));
        tag.setInteger("schema", 2);
        tag.setByteArray("orders", windows.save(server == null ? -1 : server.getWorld(0).getTotalWorldTime()));
        tag.setTag("links", list);
        return tag;
    }

    static final class Target {
        final int dimension;
        final BlockPos pos;
        final String block;

        Target(int dimension, BlockPos pos, String block) {
            this.dimension = dimension;
            this.pos = pos;
            // Vanilla swaps block IDs while retaining the same furnace tile.
            this.block = canonical(block);
        }

        private static String canonical(String block) {
            return "minecraft:lit_furnace".equals(block) ? "minecraft:furnace" : block;
        }

        static Target of(TileEntity tile) {
            return new Target(tile.getWorld().provider.getDimension(), tile.getPos().toImmutable(),
                    String.valueOf(tile.getBlockType().getRegistryName()));
        }

        TileEntity resolve() {
            WorldServer world = DimensionManager.getWorld(dimension);
            if (world == null || !world.isBlockLoaded(pos, false)) return null;
            TileEntity tile = world.getTileEntity(pos);
            return tile != null && !tile.isInvalid() && block.equals(canonical(String.valueOf(tile.getBlockType().getRegistryName()))) ? tile : null;
        }
    }
}

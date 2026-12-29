package dev.nstut.questweft;

import com.feed_the_beast.ftbquests.quest.QuestData;
import java.util.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Index only marked tiles. A world key and its tile entries are both weak. */
@Mod.EventBusSubscriber(modid = "questweft")
public final class Placements {
    private static final Map<World, Map<Short, Set<TileEntity>>> WORLDS = new WeakHashMap<>();

    private Placements() {}

    static void record(TileEntity tile, QuestData data) {
        NBTTagCompound tag = tile.getTileData();
        if (tag.hasKey("questweft_uid")) {
            Map<Short, Set<TileEntity>> teams = WORLDS.get(tile.getWorld());
            Set<TileEntity> old = teams == null ? null : teams.get(tag.getShort("questweft_uid"));
            if (old != null && old.remove(tile) && old.isEmpty()) teams.remove(tag.getShort("questweft_uid"));
        }
        tag.setShort("questweft_uid", data.getTeamUID());
        tag.setString("questweft_team", data.getTeamID());
        index(tile);
    }

    private static void index(TileEntity tile) {
        NBTTagCompound tag = tile.getTileData();
        if (!tag.hasKey("questweft_uid") || !(tile.getWorld() instanceof WorldServer)) return;
        WORLDS.computeIfAbsent(tile.getWorld(), key -> new HashMap<>())
                .computeIfAbsent(tag.getShort("questweft_uid"), key -> Collections.newSetFromMap(new WeakHashMap<>()))
                .add(tile);
    }

    @SubscribeEvent
    public static void loaded(ChunkEvent.Load event) {
        if (event.getWorld() instanceof WorldServer) event.getChunk().getTileEntityMap().values().forEach(Placements::index);
    }

    @SubscribeEvent
    public static void unloaded(ChunkEvent.Unload event) {
        if (!(event.getWorld() instanceof WorldServer)) return;
        Map<Short, Set<TileEntity>> teams = WORLDS.get(event.getWorld());
        if (teams == null) return;
        for (TileEntity tile : event.getChunk().getTileEntityMap().values()) {
            Set<TileEntity> set = teams.get(tile.getTileData().getShort("questweft_uid"));
            if (set != null && set.remove(tile) && set.isEmpty()) teams.remove(tile.getTileData().getShort("questweft_uid"));
        }
    }

    @SubscribeEvent
    public static void closed(WorldEvent.Unload event) {
        if (event.getWorld() instanceof WorldServer) WORLDS.remove(event.getWorld());
    }

    static List<Bindings.Target> select(Bindings state, QuestData data, Selection selection, int tick) {
        List<Bindings.Target> links = state.all(data.getTeamUID());
        if (selection.scope != Selection.Scope.RADIUS && selection.scope != Selection.Scope.AREA
                && selection.scope != Selection.Scope.DIMENSION && selection.scope != Selection.Scope.CLAIMED) return links;
        Bindings.Target anchor = links.isEmpty() ? null : links.get(0);
        if (selection.scope == Selection.Scope.RADIUS && anchor == null) return Collections.emptyList();
        List<Bindings.Target> result = new ArrayList<>();
        state.claims.add(result, data.getTeamUID(), tick, selection, anchor);
        if (selection.scope != Selection.Scope.CLAIMED) addUnclaimed(result, state, data, selection, links, anchor);
        result.sort(Comparator.comparingInt((Bindings.Target t) -> t.dimension).thenComparing(t -> t.pos));
        return result;
    }

    private static void addUnclaimed(List<Bindings.Target> result, Bindings state, QuestData data,
                                     Selection selection, List<Bindings.Target> links, Bindings.Target anchor) {
        for (Bindings.Target link : links) {
            if (Claims.owner(link) == null && selection.includes(anchor, link) && link.resolve() != null) result.add(link);
        }
        for (Map<Short, Set<TileEntity>> teams : WORLDS.values()) {
            Set<TileEntity> set = teams.get(data.getTeamUID());
            if (set == null) continue;
            for (TileEntity tile : set) {
                if (tile.isInvalid() || !tile.getWorld().isBlockLoaded(tile.getPos(), false)) continue;
                NBTTagCompound tag = tile.getTileData();
                if (tag.getShort("questweft_uid") != data.getTeamUID()
                        || !data.getTeamID().equals(tag.getString("questweft_team"))) continue;
                Bindings.Target target = Bindings.Target.of(tile);
                if (state.owner(target) == null && Claims.owner(target) == null && selection.includes(anchor, target) && target.resolve() == tile) {
                    result.add(target);
                }
            }
        }
    }
}

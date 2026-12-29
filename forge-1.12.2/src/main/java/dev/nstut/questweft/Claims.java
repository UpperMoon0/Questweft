package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.data.ForgeTeam;
import com.feed_the_beast.ftblib.lib.math.ChunkDimPos;
import com.feed_the_beast.ftbutilities.data.ClaimedChunk;
import com.feed_the_beast.ftbutilities.data.ClaimedChunks;
import java.util.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.Loader;

final class Claims {
    private int tick = -1;
    private final Map<Short, List<ChunkDimPos>> byTeam = new HashMap<>();

    void expire(int now) {
        if (tick != now && !byTeam.isEmpty()) byTeam.clear();
    }

    static Short owner(Bindings.Target target) {
        return Loader.isModLoaded("ftbutilities") ? Utilities.owner(target) : null;
    }

    void add(List<Bindings.Target> result, short team, int now, Selection selection, Bindings.Target anchor) {
        if (!Loader.isModLoaded("ftbutilities")) return;
        if (tick != now) {
            byTeam.clear();
            Utilities.collect(byTeam);
            tick = now;
        }
        for (ChunkDimPos pos : byTeam.getOrDefault(team, Collections.emptyList())) {
            if (!selection.matchesDimension(pos.dim)) continue;
            WorldServer world = DimensionManager.getWorld(pos.dim);
            if (world == null) continue;
            Chunk chunk = world.getChunkProvider().getLoadedChunk(pos.posX, pos.posZ);
            if (chunk == null) continue;
            for (TileEntity tile : chunk.getTileEntityMap().values()) {
                if (tile.isInvalid()) continue;
                Bindings.Target target = Bindings.Target.of(tile);
                if (selection.includes(anchor, target) && Objects.equals(owner(target), team)) result.add(target);
            }
        }
    }

    // Resolve optional classes only when the companion is loaded.
    private static final class Utilities {
        static Short owner(Bindings.Target target) {
            if (!ClaimedChunks.isActive()) return null;
            ForgeTeam team = ClaimedChunks.instance.getChunkTeam(new ChunkDimPos(target.pos, target.dimension));
            return team == null ? null : team.getUID();
        }

        static void collect(Map<Short, List<ChunkDimPos>> index) {
            if (!ClaimedChunks.isActive()) return;
            for (ClaimedChunk claim : ClaimedChunks.instance.getAllChunks()) {
                if (!claim.isInvalid()) index.computeIfAbsent(claim.getTeam().getUID(), key -> new ArrayList<>())
                        .add(claim.getPos());
            }
        }
    }
}

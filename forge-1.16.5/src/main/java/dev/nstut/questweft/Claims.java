package dev.nstut.questweft;

import dev.ftb.mods.ftbchunks.data.*;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.world.chunk.Chunk;
import java.util.UUID;
import java.util.function.Consumer;

final class Claims {
    static UUID owner(TileEntity entity) {
        if (!FTBChunksAPI.isManagerLoaded()) return new UUID(0,0);
        ClaimedChunk claim = FTBChunksAPI.getManager().getChunk(new ChunkDimPos(entity.getLevel(), entity.getBlockPos()));
        return claim == null ? null : claim.getTeamData().getTeamId();
    }

    static void collect(MinecraftServer server, UUID id, Selection selection, BlockPos center, Consumer<TileEntity> consumer) {
        if (!FTBChunksAPI.isManagerLoaded()) return;
        FTBChunksTeamData data = FTBChunksAPI.getManager().teamData.get(id);
        if (data == null) return;
        for (ClaimedChunk claim : data.getClaimedChunks()) {
            ChunkDimPos p = claim.pos;
            if (!selection.overlaps(p.dimension.location(), p.x, p.z, center)) continue;
            ServerWorld level = server.getLevel(p.dimension);
            if (level == null) continue;
            Chunk chunk = level.getChunkSource().getChunkNow(p.x, p.z);
            if (chunk != null) chunk.getBlockEntities().values().forEach(consumer);
        }
    }
}

package dev.nstut.questweft;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.*;
import java.util.function.Consumer;

// Only loaded when FTB Chunks is present.
final class Claims {
    static void listen() {
        dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent.After changed = (source, claim) -> {
            var server = source.getServer();
            if (server.isSameThread()) Bindings.of(server).claimsChanged();
        };
        dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent.AFTER_CLAIM.register(changed);
        dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent.AFTER_UNCLAIM.register(changed);
    }

    static UUID owner(BlockEntity entity) {
        var api = FTBChunksAPI.api();
        if (!api.isManagerLoaded()) return new UUID(0,0);
        var chunk = api.getManager().getChunk(new ChunkDimPos(entity.getLevel(), entity.getBlockPos()));
        return chunk == null ? null : chunk.getTeamData().getTeam().getId();
    }
    static void collect(MinecraftServer server, UUID id, Selection selection, net.minecraft.core.BlockPos center, Consumer<BlockEntity> consumer) {
        var api = FTBChunksAPI.api();
        if (!api.isManagerLoaded()) return;
        FTBTeamsAPI.api().getManager().getTeamByID(id).ifPresent(team -> {
            for (var claim : api.getManager().getOrCreateData(team).getClaimedChunks()) {
                var p = claim.getPos();
                if (!selection.overlaps(p.dimension().location(), p.x(), p.z(), center)) continue;
                var level = server.getLevel(p.dimension());
                if (level == null) continue;
                var chunk = level.getChunkSource().getChunkNow(p.x(), p.z());
                if (chunk != null) chunk.getBlockEntities().values().forEach(consumer);
            }
        });
    }
}

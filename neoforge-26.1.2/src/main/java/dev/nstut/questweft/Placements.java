package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.*;
import java.util.*;

final class Placements {
    private static final String KEY = "questweft:team";
    private final Map<UUID, Set<BlockEntity>> index = new HashMap<>();

    static UUID team(BlockEntity entity) {
        var tag = entity.getPersistentData();
        return tag.read(KEY, net.minecraft.core.UUIDUtil.CODEC).orElse(null);
    }

    static UUID placer(BlockEntity entity) {
        var tag = entity.getPersistentData();
        return tag.read("questweft:placer", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
    }

    void transfer(BlockEntity entity, UUID team) {
        entity.getPersistentData().store(KEY, net.minecraft.core.UUIDUtil.CODEC, team);
        entity.setChanged();
        index(entity);
    }

    private void index(BlockEntity entity) {
        UUID id = team(entity);
        if (id != null) index.computeIfAbsent(id, k -> Collections.newSetFromMap(new WeakHashMap<>())).add(entity);
    }

    static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !ServerQuestFile.exists()
                || player instanceof net.neoforged.neoforge.common.util.FakePlayer) return;
        if (event.getBlockSnapshot().getState().is(event.getPlacedBlock().getBlock())) return;
        var entity = event.getLevel().getBlockEntity(event.getPos());
        if (entity == null || entity.isRemoved()) return;
        ServerQuestFile.getInstance().getTeamData(player).ifPresent(data -> {
            entity.getPersistentData().store("questweft:placer", net.minecraft.core.UUIDUtil.CODEC, player.getUUID());
            entity.getPersistentData().store(KEY, net.minecraft.core.UUIDUtil.CODEC, data.getTeamId());
            entity.setChanged();
            var state = Bindings.of(player.level().getServer());
            state.placed(data.getTeamId(), entity);
            state.placements.index(entity);
        });
    }

    static void loaded(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
            // Wait for chunk promotion and overworld data storage initialization.
            level.getServer().schedule(new net.minecraft.server.TickTask(level.getServer().getTickCount(), () -> {
                if (level.getChunkSource().getChunkNow(chunk.getPos().x(), chunk.getPos().z()) != chunk) return;
                var index = Bindings.of(level.getServer()).placements;
                chunk.getBlockEntities().values().forEach(index::index);
            }));
        }
    }

    Set<BlockEntity> forTeam(UUID team) {
        var set = index.get(team);
        if (set == null) return Set.of();
        set.removeIf(entity -> entity.isRemoved() || !team.equals(team(entity)));
        return set;
    }
}

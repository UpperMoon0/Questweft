package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.*;
import java.util.*;

final class Placements {
    private static final String KEY = "questweft:team";
    private final Map<UUID, Set<TileEntity>> index = new HashMap<>();

    static UUID team(TileEntity entity) {
        net.minecraft.nbt.CompoundNBT tag = entity.getTileData();
        return tag.hasUUID(KEY) ? tag.getUUID(KEY) : null;
    }

    static UUID placer(TileEntity entity) {
        net.minecraft.nbt.CompoundNBT tag = entity.getTileData();
        return tag.hasUUID("questweft:placer") ? tag.getUUID("questweft:placer") : null;
    }

    void transfer(TileEntity entity, UUID team) {
        entity.getTileData().putUUID(KEY, team);
        entity.setChanged();
        index(entity);
    }

    private void index(TileEntity entity) {
        UUID id = team(entity);
        if (id != null) index.computeIfAbsent(id, k -> Collections.newSetFromMap(new WeakHashMap<>())).add(entity);
    }

    static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayerEntity) || ServerQuestFile.INSTANCE == null
                || event.getEntity() instanceof net.minecraftforge.common.util.FakePlayer) return;
        ServerPlayerEntity player = (ServerPlayerEntity)event.getEntity();
        if (event.getBlockSnapshot().getReplacedBlock().is(event.getPlacedBlock().getBlock())) return;
        net.minecraft.tileentity.TileEntity entity = event.getWorld().getBlockEntity(event.getPos());
        if (entity == null || entity.isRemoved()) return;
        java.util.Optional.ofNullable(ServerQuestFile.INSTANCE.getData(player)).ifPresent(data -> {
            entity.getTileData().putUUID("questweft:placer", player.getUUID());
            entity.getTileData().putUUID(KEY, data.uuid);
            entity.setChanged();
            Bindings state = Bindings.of(player.getLevel().getServer());
            state.placed(data.uuid, entity);
            state.placements.index(entity);
        });
    }

    static void loaded(ChunkEvent.Load event) {
        if (event.getWorld() instanceof ServerWorld && event.getChunk() instanceof Chunk) {
            ServerWorld level = (ServerWorld)event.getWorld();
            Chunk chunk = (Chunk)event.getChunk();
            // Wait for chunk promotion and overworld data storage initialization.
            level.getServer().tell(new net.minecraft.util.concurrent.TickDelayedTask(level.getServer().getTickCount(), () -> {
                if (level.getChunkSource().getChunkNow(chunk.getPos().x, chunk.getPos().z) != chunk) return;
                Placements index = Bindings.of(level.getServer()).placements;
                chunk.getBlockEntities().values().forEach(index::index);
            }));
        }
    }

    Set<TileEntity> forTeam(UUID team) {
        Set<TileEntity> set = index.get(team);
        if (set == null) return Collections.emptySet();
        set.removeIf(entity -> entity.isRemoved() || !team.equals(team(entity)));
        return set;
    }
}

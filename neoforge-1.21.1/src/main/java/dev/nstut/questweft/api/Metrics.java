package dev.nstut.questweft.api;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.MeasurementTask;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Register on the main thread via FMLCommonSetupEvent.enqueueWork. */
public final class Metrics {
    private Metrics() {}

    @FunctionalInterface
    public interface Probe {
        /** Read a server snapshot without mutating the world. Return -1 when unavailable. */
        long read(BlockEntity target, String filter);
    }

    public static void register(String id, String icon, Probe probe) {
        register(id, icon, probe, entity -> entity);
    }

    private static final java.util.Map<ResourceLocation, java.util.function.Function<BlockEntity,Object>> identities = new java.util.HashMap<>();

    public static Object identity(ResourceLocation key, BlockEntity entity) {
        var resolver = identities.get(key);
        return resolver == null ? entity : resolver.apply(entity);
    }

    /** Supply the same identity for all endpoints sharing a measurement. Null means unavailable. */
    public static void register(String id, String icon, Probe probe, java.util.function.Function<BlockEntity,Object> identity) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        identities.put(key, java.util.Objects.requireNonNull(identity));
        TaskTypes.register(key, (taskId, quest) -> new MeasurementTask(taskId, quest, key, probe),
                () -> Icon.getIcon(icon));
    }
}

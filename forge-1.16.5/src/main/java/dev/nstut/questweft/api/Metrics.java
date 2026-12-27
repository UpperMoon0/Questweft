package dev.nstut.questweft.api;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.MeasurementTask;
import net.minecraft.util.ResourceLocation;
import net.minecraft.tileentity.TileEntity;

/** Register on the main thread via FMLCommonSetupEvent.enqueueWork. */
public final class Metrics {
    private Metrics() {}

    @FunctionalInterface
    public interface Probe {
        /** Read a server snapshot without mutating the world. Return -1 when unavailable. */
        long read(TileEntity target, String filter);
    }

    public static void register(String id, String icon, Probe probe) {
        register(id, icon, probe, entity -> entity);
    }

    private static final java.util.Map<ResourceLocation, java.util.function.Function<TileEntity,Object>> identities = new java.util.HashMap<>();

    public static Object identity(ResourceLocation key, TileEntity entity) {
        java.util.function.Function<TileEntity,Object> resolver = identities.get(key);
        return resolver == null ? entity : resolver.apply(entity);
    }

    /** Supply the same identity for all endpoints sharing a measurement. Null means unavailable. */
    public static void register(String id, String icon, Probe probe, java.util.function.Function<TileEntity,Object> identity) {
        ResourceLocation key = new ResourceLocation(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        identities.put(key, java.util.Objects.requireNonNull(identity));
        TaskTypes.register(key, quest -> new MeasurementTask(0, quest, key, probe),
                () -> Icon.getIcon(icon));
    }
}

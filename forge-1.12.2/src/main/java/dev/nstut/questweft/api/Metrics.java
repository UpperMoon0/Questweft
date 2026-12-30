package dev.nstut.questweft.api;

import com.feed_the_beast.ftblib.lib.icon.Icon;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import dev.nstut.questweft.MeasurementTask;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;

/** Register from the Forge Register&lt;TaskType&gt; event on both physical sides. */
public final class Metrics {
    private Metrics() { }

    @FunctionalInterface
    public interface Probe {
        /** Return a nonnegative server snapshot or -1 if unavailable. Do not mutate the target. */
        long read(TileEntity target, String filter);
    }

    public static void register(RegistryEvent.Register<TaskType> event, String id, String icon, Probe probe) {
        register(event, id, icon, probe, tile -> tile);
    }

    /** Return one shared object for all ports of a shared measurement, or null when unavailable. */
    public static void register(RegistryEvent.Register<TaskType> event, String id, String icon, Probe probe,
                                Function<TileEntity, Object> identity) {
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException(id);
        ResourceLocation key = new ResourceLocation(id);
        if (event.getRegistry().containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        Provider provider = new Provider(probe, identity);
        provider.type.setRegistryName(key).setIcon(Icon.getIcon(icon));
        event.getRegistry().register(provider.type);
    }

    /** A custom condition evaluated for a loaded machine, network or formed structure.
     * The identity function must return the same live object for all equivalent views.
     * A null identity or ineligible tile gives no reading, never a measured zero. */
    public static void condition(RegistryEvent.Register<TaskType> event, String id, String icon,
                                 java.util.function.Predicate<TileEntity> eligible,
                                 java.util.function.BiPredicate<TileEntity, String> condition,
                                 Function<TileEntity, Object> identity, Objective.Picker picker) {
        Objects.requireNonNull(eligible);
        Objects.requireNonNull(condition);
        Objects.requireNonNull(identity);
        register(event, id, icon, (tile, filter) -> !eligible.test(tile) ? -1
                : condition.test(tile, filter) ? 1 : 0, identity);
        Objective.register(id, picker, "active", t -> Objective.Problem.FILTER);
        Objective.flag(id);
    }

    private static final class Provider implements TaskType.Provider {
        final TaskType type = new TaskType(this);
        final Probe probe;
        final Function<TileEntity, Object> identity;

        Provider(Probe probe, Function<TileEntity, Object> identity) {
            this.probe = Objects.requireNonNull(probe);
            this.identity = Objects.requireNonNull(identity);
        }

        @Override public Task create(Quest quest) {
            return new MeasurementTask(quest, type, probe, identity);
        }
    }
}

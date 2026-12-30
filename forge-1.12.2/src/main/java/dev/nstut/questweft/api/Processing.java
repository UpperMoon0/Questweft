package dev.nstut.questweft.api;

import com.feed_the_beast.ftblib.lib.icon.Icon;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import dev.nstut.questweft.ProcessingTask;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;

/** Register from the Forge Register&lt;TaskType&gt; event on both physical sides. */
public final class Processing {
    private Processing() { }

    public static void register(RegistryEvent.Register<TaskType> event, String id, String icon) {
        ResourceLocation key = new ResourceLocation(id);
        if (event.getRegistry().containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        Provider provider = new Provider(false);
        provider.type.setRegistryName(key).setIcon(Icon.getIcon(icon));
        event.getRegistry().register(provider.type);
    }

    /** Register a cumulative order whose items must be removed by an atomic server callback. */
    public static void registerSurrender(RegistryEvent.Register<TaskType> event, String id, String icon) {
        ResourceLocation key = new ResourceLocation(id);
        if (event.getRegistry().containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        Provider provider = new Provider(true);
        provider.type.setRegistryName(key).setIcon(Icon.getIcon(icon));
        event.getRegistry().register(provider.type);
    }

    /**
     * Pass a stable UUID to prevent replay after a restart. Other tokens only identify one tick.
     * Recheck and debit the entire stack, or return false without mutation. Throw on uncertain
     * removal and reconcile the receipt before retrying. The provider must prove its own persistence.
     */
    public static boolean surrender(TileEntity source, String id, Object operation, net.minecraft.item.ItemStack offered,
                                    java.util.function.BooleanSupplier consume) {
        return ProcessingTask.surrender(source, new ResourceLocation(id), operation, offered, consume);
    }

    public static void record(TileEntity source, String id, Object operation, ResourceLocation recipe,
                              net.minecraft.item.ItemStack input, net.minecraft.item.ItemStack output) {
        ProcessingTask.record(source, new ResourceLocation(id), operation, recipe, input, output);
    }

    private static final class Provider implements TaskType.Provider {
        final boolean exclusive;
        Provider(boolean exclusive) { this.exclusive = exclusive; }
        final TaskType type = new TaskType(this);
        @Override public Task create(Quest quest) { return new ProcessingTask(quest, type, exclusive); }
    }
}

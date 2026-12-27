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
        Provider provider = new Provider();
        provider.type.setRegistryName(key).setIcon(Icon.getIcon(icon));
        event.getRegistry().register(provider.type);
    }

    public static void record(TileEntity source, String id, Object operation, ResourceLocation recipe,
                              net.minecraft.item.ItemStack input, net.minecraft.item.ItemStack output) {
        ProcessingTask.record(source, new ResourceLocation(id), operation, recipe, input, output);
    }

    private static final class Provider implements TaskType.Provider {
        final TaskType type = new TaskType(this);
        @Override public Task create(Quest quest) { return new ProcessingTask(quest, type); }
    }
}

package dev.nstut.questweft.api;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.ProcessingTask;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** For committed processing only. Never publish simulations, recipe matches or inventory transfers. */
public final class Processing {
    private Processing() {}

    public static void register(String id, String icon) {
        ResourceLocation key = new ResourceLocation(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        TaskTypes.register(key, quest -> new ProcessingTask(0, quest, key), () -> Icon.getIcon(icon));
    }

    /** Use the same operation object for all notifications of one completion in this server tick. */
    public static void record(TileEntity source, String id, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        ProcessingTask.record(source, new ResourceLocation(id), operation, recipe, input, output);
    }
}

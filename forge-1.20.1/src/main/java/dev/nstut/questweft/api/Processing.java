package dev.nstut.questweft.api;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.ProcessingTask;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** For committed processing only. Never publish simulations, recipe matches or inventory transfers. */
public final class Processing {
    private Processing() {}

    public static void register(String id, String icon) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        TaskTypes.register(key, (taskId, quest) -> new ProcessingTask(taskId, quest, key), () -> Icon.getIcon(icon));
    }

    /** Register an exclusive, cumulative order. Ordinary record calls cannot advance this task. */
    public static void registerSurrender(String id, String icon) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        TaskTypes.register(key, (taskId, quest) -> new ProcessingTask(taskId, quest, key, true), () -> Icon.getIcon(icon));
    }

    /**
     * Use a dedicated operation token. Reuse in another provider or team in this tick is rejected.
     * Offer a homogeneous batch from an explicitly linked source to a single exact order.
     * The callback must recheck and remove exactly the offered batch synchronously or return
     * false without mutation. It must never edit quests, change bindings or submit other events.
     * Returns false without invoking the callback for absent, ambiguous or oversized orders.
     * Persist a random UUID before the first call and reuse it for the same payment across restarts.
     * Other tokens retain only tick-local identity. An exception can leave an unresolved debit.
     * Do not retry a failed operation with a fresh token. Review /questweft receipts first.
     */
    public static boolean surrender(BlockEntity source, String id, Object operation, ItemStack offered,
                                    java.util.function.BooleanSupplier consume) {
        return ProcessingTask.surrender(source, ResourceLocation.parse(id), operation, offered, consume);
    }

    /** Use the same operation object for all notifications of one completion in this server tick. */
    public static void record(BlockEntity source, String id, Object operation, @org.jetbrains.annotations.Nullable ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        ProcessingTask.record(source, ResourceLocation.parse(id), operation, recipe, input, output);
    }
}

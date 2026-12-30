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

    private static final java.util.Set<ResourceLocation> NO_RECIPE = new java.util.HashSet<>();

    /** Register a committed operation with input and output but no observable recipe ID. */
    public static void registerWithoutRecipe(String id, String icon) {
        register(id, icon);
        NO_RECIPE.add(new ResourceLocation(id));
    }

    public static boolean withoutRecipe(ResourceLocation id) { return NO_RECIPE.contains(id); }

    public static void register(String id, String icon) {
        ResourceLocation key = new ResourceLocation(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        TaskTypes.register(key, quest -> new ProcessingTask(0, quest, key), () -> Icon.getIcon(icon));
    }

    /** Register a cumulative order whose items must be removed by an atomic server callback. */
    public static void registerSurrender(String id, String icon) {
        ResourceLocation key = new ResourceLocation(id);
        if (TaskTypes.TYPES.containsKey(key)) throw new IllegalStateException("Duplicate task " + id);
        TaskTypes.register(key, quest -> new ProcessingTask(0, quest, key, true), () -> Icon.getIcon(icon));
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
    public static boolean surrender(TileEntity source, String id, Object operation, net.minecraft.item.ItemStack offered,
                                    java.util.function.BooleanSupplier consume) {
        return ProcessingTask.surrender(source, new ResourceLocation(id), operation, offered, consume);
    }

    /**
     * Give a distinct committed output its own notification identity while sharing the
     * operation's team and prerequisite snapshot. Create once per part and reuse on
     * retries. Never use for duplicate views of one output or for surrender.
     */
    public static Object part(Object operation) {
        return ProcessingTask.part(operation);
    }

    /** Use the same operation object for all notifications of one completion in this server tick. */
    public static void record(TileEntity source, String id, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        if (id == null) return;
        ResourceLocation key;
        try { key = new ResourceLocation(id); }
        catch (net.minecraft.util.ResourceLocationException invalid) { return; }
        ProcessingTask.record(source, key, operation, recipe, input, output);
    }
}

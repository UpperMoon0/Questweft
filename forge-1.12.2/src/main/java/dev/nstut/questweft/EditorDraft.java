package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.ConfigGroup;
import dev.nstut.questweft.api.Objective;
import com.feed_the_beast.ftbquests.quest.task.Task;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fluids.FluidRegistry;

/** Bound only to live native Questweft editors. ConfigGroup IDs are not unique. */
public final class EditorDraft {
    private static final List<EditorDraft> drafts = new ArrayList<>();
    private final WeakReference<ConfigGroup> group;
    private final WeakReference<Task> task;

    private EditorDraft(ConfigGroup group, Task task) {
        this.group = new WeakReference<>(group);
        this.task = new WeakReference<>(task);
    }

    static void attach(ConfigGroup group, Task task) {
        drafts.removeIf(d -> d.group.get() == null || d.task.get() == null || d.group.get() == group);
        drafts.add(new EditorDraft(group, task));
    }

    private static Task bound(ConfigGroup root) {
        for (EditorDraft draft : drafts) {
            for (ConfigGroup g = draft.group.get(); g != null; g = g.parent) {
                if (g == root) return draft.task.get();
                if (g.parent == g) break;
            }
        }
        return null;
    }

    static MeasurementTask find(ConfigGroup group) {
        Task task = bound(group);
        return task instanceof MeasurementTask ? (MeasurementTask)task : null;
    }

    /** FTBLib calls the creation callback even when it just restored a cancelled draft. */
    public static boolean cancelled(ConfigGroup group) {
        return bound(group) != null;
    }

    private static String problem(Task task) {
        if (task instanceof ProcessingTask) return ((ProcessingTask)task).problem();
        if (task instanceof CompoundTask) return ((CompoundTask)task).problem();
        return task instanceof MeasurementTask ? ((MeasurementTask)task).problem() : "";
    }

    public static boolean valid(ConfigGroup group) {
        return problem(bound(group)).isEmpty();
    }

    public static String title(String title, ConfigGroup group) {
        Task task = bound(group);
        if (task == null) return title;
        String problem = problem(task);
        if (!problem.isEmpty()) return "§c" + problem;
        if (task instanceof MeasurementTask) return ((MeasurementTask)task).preview();
        if (task instanceof ProcessingTask) return ((ProcessingTask)task).getAltTitle();
        return "Complete " + task.getMaxProgress() + " selected tasks";
    }

    static String problem(String key, String filter) {
        Objective rule = Objective.get(key);
        boolean sided = Metric.stock(key) != null;
        if (sided) {
            try { Face.name(filter); }
            catch (IllegalArgumentException invalid) { return "Filter needs a valid face"; }
            filter = Face.resource(filter);
        }
        if (key.equals("questweft:energy") || rule.picker == Objective.Picker.NONE)
            return filter.isEmpty() ? "" : "Clear the resource filter";
        if (key.equals("questweft:fluid"))
            return filter.isEmpty() || FluidRegistry.isFluidRegistered(filter) ? "" : "Choose a registered fluid";
        if (key.equals("questweft_ae2:fluid_stock") || key.equals("questweft_refined_storage:fluid_stock"))
            return !filter.isEmpty() && FluidRegistry.isFluidRegistered(filter) ? "" : "Choose a registered fluid";
        if (key.equals("questweft_mekanism:chemical_stock") || key.equals("questweft_mekanism:gas_stored")) {
            if (filter.isEmpty()) return key.endsWith(":gas_stored") ? "" : "Choose a registered gas";
            return !rule.hasChoices() || rule.options().containsKey(filter) ? "" : "Choose a registered gas";
        }
        if (rule.picker == Objective.Picker.TEXT) return rule.textProblem(filter);
        if (rule.picker == Objective.Picker.DISK)
            return rule.accepts(filter) ? "" : "Choose a storage disk and tier";
        if (filter.isEmpty()) return key.endsWith(":item_stock") || key.equals("questweft_ae2:patterns") ? "Choose an item" : "";
        if (!filter.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || filter.equals("minecraft:air"))
            return "Check the resource filter";
        ResourceLocation id = new ResourceLocation(filter);
        if (rule.picker == Objective.Picker.BLOCK) {
            if (!ForgeRegistries.BLOCKS.containsKey(id)) return "Choose a registered block";
            net.minecraft.block.Block block = ForgeRegistries.BLOCKS.getValue(id);
            String problem = rule.blockProblem(block);
            if (!problem.isEmpty()) return problem;
            if (block.getBlockState().getValidStates().stream().noneMatch(block::hasTileEntity))
                return "Choose a block with a tile entity";
            return "";
        }
        return ForgeRegistries.ITEMS.containsKey(id) ? "" : "Choose a registered item";
    }
}

package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.util.registry.Registry;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

public final class ProcessingTask extends Task {
    final Selection selection = new Selection();
    private static final java.util.concurrent.atomic.AtomicLong GENERATION = new java.util.concurrent.atomic.AtomicLong();
    static long generation() { return GENERATION.get(); }
    final ResourceLocation key;
    private String recipe = "", input = "", output = "";
    private long count = 1;

    public ProcessingTask(long id, Quest quest, ResourceLocation key) {
        super(quest);
        this.key = key;
        GENERATION.incrementAndGet();
    }

    @Override public net.minecraft.util.text.ITextComponent getAltTitle() {
        net.minecraft.util.text.IFormattableTextComponent title = getType().getDisplayName().copy();
        if (!recipe.isEmpty()) title.append(" [" + recipe + "]");
        if (!input.isEmpty() || !output.isEmpty()) title.append(" " + input + " → " + output);
        return title;
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public long getMaxProgress() { return count; }

    private static boolean matches(String filter, ItemStack item) {
        return filter.isEmpty() || (!item.isEmpty() && filter.equals(Registry.ITEM.getKey(item.getItem()).toString()));
    }

    public static void record(TileEntity source, ResourceLocation key, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        if (!(source.getLevel() instanceof ServerWorld) || !source.getLevel().getServer().isSameThread()
                || source.isRemoved() || operation == null) return;
        Bindings state = Bindings.of(source.getLevel().getServer());
        java.util.UUID team = state.owner(source, key, operation);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (team == null || file == null) return;
        dev.ftb.mods.ftbquests.quest.TeamData data = file.getNullableTeamData(team);
        if (data == null || data.isLocked()) return;
        // Freeze eligibility before any completion can unlock the next task or quest.
        java.util.List<ProcessingTask> eligible = new java.util.ArrayList<ProcessingTask>();
        for (ProcessingTask task : state.processingTasks(file, key)) {
            if (!state.accepts(team, source, task.selection) || file.getTask(task.id) != task || (!task.recipe.isEmpty() && (recipe == null || !task.recipe.equals(recipe.toString())))
                    || !matches(task.input, input) || !matches(task.output, output)
                    || data.isCompleted(task) || !data.canStartTasks(task.quest)) continue;
            if (data.getProgress(task) < task.count) eligible.add(task);
        }
        for (ProcessingTask task : eligible) {
            long previous = data.getProgress(task);
            if (previous < task.count) data.setProgress(task, previous + 1);
        }
    }

    @Override public void getConfig(ConfigGroup group) {
        super.getConfig(group);
        selection.edit(group, false, false);
        group.addString("recipe", recipe, v -> recipe = v, "", null);
        group.addString("input", input, v -> input = v, "", null);
        group.addString("output", output, v -> output = v, "", null);
        group.addLong("count", count, v -> count = v, 1, 1, Long.MAX_VALUE);
    }

    @Override public void writeData(CompoundNBT tag) {
        super.writeData(tag);
        selection.write(tag);
        tag.putString("recipe", recipe);
        tag.putString("input", input);
        tag.putString("output", output);
        tag.putLong("count", count);
    }

    @Override public void readData(CompoundNBT tag) {
        super.readData(tag);
        selection.read(tag);
        recipe = tag.getString("recipe");
        input = tag.getString("input");
        output = tag.getString("output");
        count = Math.max(1, tag.getLong("count"));
    }

    @Override public void writeNetData(PacketBuffer buf) {
        super.writeNetData(buf);
        selection.write(buf);
        buf.writeUtf(recipe);
        buf.writeUtf(input);
        buf.writeUtf(output);
        buf.writeLong(count);
    }

    @Override public void readNetData(PacketBuffer buf) {
        super.readNetData(buf);
        selection.read(buf);
        recipe = buf.readUtf();
        input = buf.readUtf();
        output = buf.readUtf();
        count = Math.max(1, buf.readLong());
    }
}

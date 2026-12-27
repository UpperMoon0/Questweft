package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftblibrary.json5.Json5Util;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class ProcessingTask extends Task {
    final Selection selection = new Selection();
    private static final java.util.concurrent.atomic.AtomicLong GENERATION = new java.util.concurrent.atomic.AtomicLong();
    static long generation() { return GENERATION.get(); }
    final Identifier key;
    private String recipe = "", input = "", output = "";
    private long count = 1;

    public ProcessingTask(long id, Quest quest, Identifier key) {
        super(id, quest);
        this.key = key;
        GENERATION.incrementAndGet();
    }

    @Override public net.minecraft.network.chat.Component getAltTitle() {
        var title = getType().getDisplayName().copy();
        if (!recipe.isBlank()) title.append(" [" + recipe + "]");
        if (!input.isBlank() || !output.isBlank()) title.append(" " + input + " → " + output);
        return title;
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public long getMaxProgress() { return count; }

    private static boolean matches(String filter, ItemStack item) {
        return filter.isEmpty() || (!item.isEmpty() && filter.equals(BuiltInRegistries.ITEM.getKey(item.getItem()).toString()));
    }

    public static void record(BlockEntity source, Identifier key, Object operation, @org.jetbrains.annotations.Nullable Identifier recipe,
                              ItemStack input, ItemStack output) {
        if (!(source.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || source.isRemoved() || operation == null) return;
        Bindings state = Bindings.of(level.getServer());
        var team = state.owner(source, key, operation);
        var file = ServerQuestFile.exists() ? ServerQuestFile.getInstance() : null;
        if (team == null || file == null) return;
        var data = file.getNullableTeamData(team);
        if (data == null || data.isLocked()) return;
        // Freeze eligibility before any completion can unlock the next task or quest.
        var eligible = new java.util.ArrayList<ProcessingTask>();
        for (var task : state.processingTasks(file, key)) {
            if (!state.accepts(team, source, task.selection) || file.getTask(task.id) != task || (!task.recipe.isEmpty() && (recipe == null || !task.recipe.equals(recipe.toString())))
                    || !matches(task.input, input) || !matches(task.output, output)
                    || data.isCompleted(task) || !data.canStartTasks(task.getQuest()) || !task.checkTaskSequence(data)) continue;
            if (data.getProgress(task) < task.count) eligible.add(task);
        }
        for (var task : eligible) {
            long previous = data.getProgress(task);
            if (previous < task.count) data.setProgress(task, previous + 1);
        }
    }

    @Override public void fillConfigGroup(EditableConfigGroup group) {
        super.fillConfigGroup(group);
        selection.edit(group, false, false);
        group.addString("recipe", recipe, v -> recipe = v, "", null);
        group.addString("input", input, v -> input = v, "", null);
        group.addString("output", output, v -> output = v, "", null);
        group.addLong("count", count, v -> count = v, 1, 1, Long.MAX_VALUE);
    }

    @Override public void writeData(Json5Object tag, HolderLookup.Provider provider) {
        super.writeData(tag, provider);
        selection.write(tag);
        tag.addProperty("recipe", recipe);
        tag.addProperty("input", input);
        tag.addProperty("output", output);
        tag.addProperty("count", count);
    }

    @Override public void readData(Json5Object tag, HolderLookup.Provider provider) {
        super.readData(tag, provider);
        selection.read(tag);
        recipe = Json5Util.getString(tag, "recipe").orElse("");
        input = Json5Util.getString(tag, "input").orElse("");
        output = Json5Util.getString(tag, "output").orElse("");
        count = Math.max(1, Json5Util.getLong(tag, "count").orElse(0L));
    }

    @Override public void writeNetData(RegistryFriendlyByteBuf buf) {
        super.writeNetData(buf);
        selection.write(buf);
        buf.writeUtf(recipe);
        buf.writeUtf(input);
        buf.writeUtf(output);
        buf.writeLong(count);
    }

    @Override public void readNetData(RegistryFriendlyByteBuf buf) {
        super.readNetData(buf);
        selection.read(buf);
        recipe = buf.readUtf();
        input = buf.readUtf();
        output = buf.readUtf();
        count = Math.max(1, buf.readLong());
    }
}

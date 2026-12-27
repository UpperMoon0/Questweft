package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import net.minecraft.server.level.ServerPlayer;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class ProcessingTask extends Task {
    final Selection selection = new Selection();
    private static final java.util.concurrent.atomic.AtomicLong GENERATION = new java.util.concurrent.atomic.AtomicLong();
    static long generation() { return GENERATION.get(); }
    final ResourceLocation key;
    private String recipe = "", input = "", output = "";
    private long count = 1;
    private int window, batches = 1;

    public ProcessingTask(long id, Quest quest, ResourceLocation key) {
        super(id, quest);
        this.key = key;
        GENERATION.incrementAndGet();
    }

    @Override public net.minecraft.network.chat.Component getAltTitle() {
        var title = getType().getDisplayName().copy();
        if (!recipe.isBlank()) title.append(" [" + recipe + "]");
        if (!input.isBlank() || !output.isBlank()) title.append(" " + input + " → " + output);
        if (batches > 1) title.append(" " + batches + " × " + count);
        if (window > 0) title.append(" / " + window + "t");
        return title;
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public long getMaxProgress() { return Math.max(1, Window.target(count, batches)); }
    @Override public int autoSubmitOnPlayerTick() { return window > 0 ? 1 : 0; }

    @Override
    public void submitTask(TeamData data, ServerPlayer player, ItemStack stack) {
        if (data.isLocked() || data.isCompleted(this) || !data.canStartTasks(getQuest())
                || !checkTaskSequence(data)) return;
        update(data, player.serverLevel().getServer(), false);
    }

    private void update(TeamData data, net.minecraft.server.MinecraftServer server, boolean add) {
        long target = Window.target(count, batches);
        long progress = data.getProgress(this);
        if (target == 0 || progress >= target || window < 0 || window > Window.LIMIT) return;
        long next;
        if (window == 0) {
            next = add ? progress + 1 : progress;
        } else {
            next = Bindings.of(server).windows.update(orderKey(data.getTeamId()), server.overworld().getGameTime(),
                    window, target, progress, add);
        }
        if (next != progress) data.setProgress(this, next);
    }

    private String orderKey(Object team) {
        return team + "/" + id + "/" + key + "/" + count + "/" + batches + "/" + window + "/"
                + selection.scope + "/" + selection.radius + "/" + field(selection.dimension) + field(selection.corners)
                + field(recipe) + field(input) + field(output);
    }

    private static String field(String value) {
        return value.length() + ":" + value;
    }

    private static boolean matches(String filter, ItemStack item) {
        return filter.isEmpty() || (!item.isEmpty() && filter.equals(BuiltInRegistries.ITEM.getKey(item.getItem()).toString()));
    }

    public static void record(BlockEntity source, ResourceLocation key, Object operation, @org.jetbrains.annotations.Nullable ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        if (!(source.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || source.isRemoved() || operation == null) return;
        Bindings state = Bindings.of(level.getServer());
        var team = state.owner(source, key, operation);
        var file = ServerQuestFile.INSTANCE;
        if (team == null || file == null) return;
        var data = file.getNullableTeamData(team);
        if (data == null || data.isLocked()) return;
        // Freeze eligibility before any completion can unlock the next task or quest.
        var eligible = new java.util.ArrayList<ProcessingTask>();
        for (var task : state.processingTasks(file, key)) {
            if (!state.accepts(team, source, task.selection) || file.getTask(task.id) != task || (!task.recipe.isEmpty() && (recipe == null || !task.recipe.equals(recipe.toString())))
                    || !matches(task.input, input) || !matches(task.output, output)
                    || data.isCompleted(task) || !data.canStartTasks(task.getQuest()) || !task.checkTaskSequence(data)) continue;
            if (data.getProgress(task) < task.getMaxProgress()) eligible.add(task);
        }
        for (var task : eligible) {
            task.update(data, source.getLevel().getServer(), true);
        }
    }

    @Override public void fillConfigGroup(ConfigGroup group) {
        super.fillConfigGroup(group);
        selection.edit(group, false, false);
        group.addString("recipe", recipe, v -> recipe = v, "", null).setNameKey("questweft.editor.recipe");
        group.addString("input", input, v -> input = v, "", null).setNameKey("questweft.editor.input");
        group.addString("output", output, v -> output = v, "", null).setNameKey("questweft.editor.output");
        group.addInt("window", window, v -> window = v, 0, 0, Window.LIMIT).setNameKey("questweft.editor.window");
        group.addInt("batches", batches, v -> batches = v, 1, 1, Integer.MAX_VALUE).setNameKey("questweft.editor.batches");
        group.addLong("count", count, v -> count = v, 1, 1, Long.MAX_VALUE).setNameKey("questweft.editor.count");
    }

    @Override public void writeData(CompoundTag tag, HolderLookup.Provider provider) {
        super.writeData(tag, provider);
        selection.write(tag);
        tag.putInt("window", window);
        tag.putInt("batches", batches);
        tag.putString("recipe", recipe);
        tag.putString("input", input);
        tag.putString("output", output);
        tag.putLong("count", count);
    }

    @Override public void readData(CompoundTag tag, HolderLookup.Provider provider) {
        super.readData(tag, provider);
        selection.read(tag);
        window = tag.getInt("window");
        batches = tag.contains("batches") ? tag.getInt("batches") : 1;
        recipe = tag.getString("recipe");
        input = tag.getString("input");
        output = tag.getString("output");
        count = Math.max(1, tag.getLong("count"));
    }

    @Override public void writeNetData(RegistryFriendlyByteBuf buf) {
        super.writeNetData(buf);
        selection.write(buf);
        buf.writeUtf(recipe);
        buf.writeUtf(input);
        buf.writeUtf(output);
        buf.writeLong(count);
        buf.writeInt(window);
        buf.writeInt(batches);
    }

    @Override public void readNetData(RegistryFriendlyByteBuf buf) {
        super.readNetData(buf);
        selection.read(buf);
        recipe = buf.readUtf();
        input = buf.readUtf();
        output = buf.readUtf();
        count = Math.max(1, buf.readLong());
        window = buf.readInt();
        batches = buf.readInt();
    }
}

package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import net.minecraft.server.level.ServerPlayer;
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
    private int window, batches = 1;
    private boolean consecutive;

    public ProcessingTask(long id, Quest quest, Identifier key) {
        super(id, quest);
        this.key = key;
        GENERATION.incrementAndGet();
    }

    @Override public net.minecraft.network.chat.Component getAltTitle() {
        var title = getType().getDisplayName().copy();
        if (consecutive && (window < 1 || window > Window.LIMIT / 2))
            return net.minecraft.network.chat.Component.translatable("questweft.editor.invalid_interval");
        if (!recipe.isBlank()) title.append(" [" + recipe + "]");
        if (!input.isBlank() || !output.isBlank()) title.append(" " + input + " → " + output);
        if (batches > 1) title.append(" " + batches + " × " + count);
        if (consecutive) title.append(" ↻");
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
        update(data, player.level().getServer(), 0L);
    }

    private void update(TeamData data, net.minecraft.server.MinecraftServer server, long amount) {
        long target = Window.target(count, batches);
        long progress = data.getProgress(this);
        if (consecutive && (window < 1 || window > Window.LIMIT / 2)) return;
        if ((peak() && (window != 0 || batches != 1)) || target == 0 || progress >= target || window < 0 || window > Window.LIMIT) return;
        long next;
        if (window == 0) {
            next = Quantity.credit(progress, amount, target, peak());
        } else {
            next = Bindings.of(server).windows.contract(orderKey(data.getTeamId()), server.overworld().getGameTime(),
                    window, target, progress, amount, count, consecutive);
        }
        if (next != progress) data.setProgress(this, next);
    }

    private String kind() { return String.valueOf(key); }
    // Editor changes only. Invalid imported data must never silently grant credit.
    private void setIntervals(boolean value) {
        consecutive = value;
        if (value) setWindow(window);
    }

    private void setWindow(int ticks) {
        window = consecutive ? (ticks <= 0 ? 1200 : Math.min(ticks, Window.LIMIT / 2)) : ticks;
    }

    private boolean peak() { return kind().equals("questweft:efficiency"); }
    private boolean power() { return peak() || kind().startsWith("questweft:energy_"); }
    private boolean allowsRecipe() {
        return !power() && !kind().equals("questweft:item_throughput") && !kind().equals("questweft:item_delivery");
    }
    private String countLabel() {
        if (peak()) return "questweft.editor.bp";
        return kind().startsWith("questweft:") ? "questweft.editor.units" : "questweft.editor.count";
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

    public static void record(BlockEntity source, Identifier key, Object operation, @org.jetbrains.annotations.Nullable Identifier recipe,
                              ItemStack input, ItemStack output) {
        quantity(source, key, operation, recipe, input, output, null, 1);
    }

    public static long basisPoints(long useful, long supplied) {
        return Quantity.efficiency(useful, supplied);
    }

    public static void quantity(BlockEntity source, Identifier key, Object operation, @org.jetbrains.annotations.Nullable Identifier recipe,
                              ItemStack input, ItemStack output, String fluid, long amount) {
        if (amount <= 0) return;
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
                    || !matches(task.input, input) || !(fluid == null ? matches(task.output, output) : task.output.isEmpty() || task.output.equals(fluid))
                    || data.isCompleted(task) || !data.canStartTasks(task.getQuest()) || !task.checkTaskSequence(data)) continue;
            if (data.getProgress(task) < task.getMaxProgress()) eligible.add(task);
        }
        for (var task : eligible) {
            task.update(data, source.getLevel().getServer(), amount);
        }
    }

    @Override public void fillConfigGroup(EditableConfigGroup group) {
        super.fillConfigGroup(group);
        selection.edit(group, false, false);
        if (allowsRecipe()) group.addString("recipe", recipe, v -> recipe = v, "", null).setNameKey("questweft.editor.recipe");
        if (allowsRecipe() && !kind().equals("questweft:fluid_production")) group.addString("input", input, v -> input = v, "", null).setNameKey("questweft.editor.input");
        if (!power()) group.addString("output", output, v -> output = v, "", null).setNameKey(kind().equals("questweft:fluid_production") ? "questweft.editor.fluid" : "questweft.editor.output");
        if (!peak()) group.addInt("window", window, v -> setWindow(v), 0, 0, consecutive ? Window.LIMIT / 2 : Window.LIMIT).setNameKey("questweft.editor.window");
        if (!peak()) group.addBool("consecutive", consecutive, v -> setIntervals(v), false).setNameKey("questweft.editor.consecutive");
        if (!peak()) group.addInt("batches", batches, v -> batches = v, 1, 1, Integer.MAX_VALUE).setNameKey("questweft.editor.batches");
        group.addLong("count", count, v -> count = v, 1, 1, peak() ? 10000L : Long.MAX_VALUE).setNameKey(countLabel());
    }

    @Override public void writeData(Json5Object tag, HolderLookup.Provider provider) {
        super.writeData(tag, provider);
        selection.write(tag);
        tag.addProperty("window", window);
        tag.addProperty("batches", batches);
        tag.addProperty("consecutive", consecutive);
        tag.addProperty("recipe", recipe);
        tag.addProperty("input", input);
        tag.addProperty("output", output);
        tag.addProperty("count", count);
    }

    @Override public void readData(Json5Object tag, HolderLookup.Provider provider) {
        super.readData(tag, provider);
        selection.read(tag);
        window = Json5Util.getInt(tag, "window").orElse(0);
        consecutive = Json5Util.getBoolean(tag, "consecutive").orElse(false);
        batches = Json5Util.getInt(tag, "batches").orElse(1);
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
        buf.writeInt(window);
        buf.writeInt(batches);
        buf.writeBoolean(consecutive);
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
        consecutive = buf.readBoolean();
    }
}

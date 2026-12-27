package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import net.minecraft.entity.player.ServerPlayerEntity;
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
    private int window, batches = 1;
    private boolean consecutive;
    private boolean renew;

    public ProcessingTask(long id, Quest quest, ResourceLocation key) {
        super(quest);
        this.key = key;
        GENERATION.incrementAndGet();
    }

    @Override public net.minecraft.util.text.ITextComponent getAltTitle() {
        net.minecraft.util.text.IFormattableTextComponent title = getType().getDisplayName().copy();
        if (consecutive && (window < 1 || window > Window.LIMIT / 2))
            return new net.minecraft.util.text.TranslationTextComponent("questweft.editor.invalid_interval");
        if (!recipe.isEmpty()) title.append(" [" + recipe + "]");
        if (!input.isEmpty() || !output.isEmpty()) title.append(" " + input + " → " + output);
        if (batches > 1) title.append(" " + batches + " × " + count);
        if (consecutive) title.append(" ↻");
        if (window > 0) title.append(" / " + window + "t");
        return title;
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public long getMaxProgress() { return Math.max(1, Window.target(count, batches)); }
    @Override public int autoSubmitOnPlayerTick() { return window > 0 ? 1 : 0; }

    @Override
    public void submitTask(TeamData data, ServerPlayerEntity player, ItemStack stack) {
        if (data.isLocked() || data.isCompleted(this) || !data.canStartTasks(quest)) return;
        update(data, player.getLevel().getServer(), 0L);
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
            next = Bindings.of(server).windows.contract(orderKey(data.uuid), server.overworld().getGameTime(),
                    window, target, progress, amount, count, consecutive);
        }
        if (next != progress) data.setProgress(this, next);
    }

    private boolean paidOrder(TeamData data) {
        return Renewal.allowed(renew, data.isCompleted(quest), quest.tasks.size(), quest.rewards,
                reward -> reward.isTeamReward() && data.isRewardClaimed(new java.util.UUID(0L, 0L), reward));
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
        return filter.isEmpty() || (!item.isEmpty() && filter.equals(Registry.ITEM.getKey(item.getItem()).toString()));
    }

    public static void record(TileEntity source, ResourceLocation key, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        quantity(source, key, operation, recipe, input, output, null, 1);
    }

    public static long basisPoints(long useful, long supplied) {
        return Quantity.efficiency(useful, supplied);
    }

    public static void quantity(TileEntity source, ResourceLocation key, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack output, String fluid, long amount) {
        if (amount <= 0) return;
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
        java.util.Set<ProcessingTask> renewals = new java.util.HashSet<>();
        for (ProcessingTask task : state.processingTasks(file, key)) {
            if (!state.accepts(team, source, task.selection) || file.getTask(task.id) != task || (!task.recipe.isEmpty() && (recipe == null || !task.recipe.equals(recipe.toString())))
                    || !matches(task.input, input) || !(fluid == null ? matches(task.output, output) : task.output.isEmpty() || task.output.equals(fluid))
                    || !data.canStartTasks(task.quest)) continue;
            if (data.isCompleted(task)) {
                if (!task.paidOrder(data)) continue;
                if (Window.target(task.count, task.batches) == 0 || task.window < 0 || task.window > Window.LIMIT) continue;
                if (task.consecutive && (task.window < 1 || task.window > Window.LIMIT / 2)) continue;
                if (task.peak() && (task.window != 0 || task.batches != 1 || task.count > 10000)) continue;
                renewals.add(task);
            }
            eligible.add(task);
        }
        for (ProcessingTask task : eligible) {
            if (data.isLocked() || !data.canStartTasks(task.quest)) continue;
            if (data.isCompleted(task) != renewals.contains(task)) continue;
            if (renewals.contains(task)) {
                // Previous tasks can run synchronous reward callbacks during this same event.
                if (!task.paidOrder(data) || file.getTask(task.id) != task) continue;
                dev.ftb.mods.ftbquests.util.ProgressChange reset = new dev.ftb.mods.ftbquests.util.ProgressChange(file);
                reset.origin = task.quest;
                task.quest.forceProgressRaw(data, reset);
            }
            task.update(data, source.getLevel().getServer(), amount);
        }
    }

    @Override public void getConfig(ConfigGroup group) {
        super.getConfig(group);
        selection.edit(group, false, false);
        group.addBool("renew", renew, v -> renew = v, false).setNameKey("questweft.editor.renew");
        if (allowsRecipe()) group.addString("recipe", recipe, v -> recipe = v, "", null).setNameKey("questweft.editor.recipe");
        if (allowsRecipe() && !kind().equals("questweft:fluid_production")) group.addString("input", input, v -> input = v, "", null).setNameKey("questweft.editor.input");
        if (!power()) group.addString("output", output, v -> output = v, "", null).setNameKey(kind().equals("questweft:fluid_production") ? "questweft.editor.fluid" : "questweft.editor.output");
        if (!peak()) group.addInt("window", window, v -> setWindow(v), 0, 0, consecutive ? Window.LIMIT / 2 : Window.LIMIT).setNameKey("questweft.editor.window");
        if (!peak()) group.addBool("consecutive", consecutive, v -> setIntervals(v), false).setNameKey("questweft.editor.consecutive");
        if (!peak()) group.addInt("batches", batches, v -> batches = v, 1, 1, Integer.MAX_VALUE).setNameKey("questweft.editor.batches");
        group.addLong("count", count, v -> count = v, 1, 1, peak() ? 10000L : Long.MAX_VALUE).setNameKey(countLabel());
    }

    @Override public void writeData(CompoundNBT tag) {
        super.writeData(tag);
        selection.write(tag);
        tag.putBoolean("renew", renew);
        tag.putInt("window", window);
        tag.putInt("batches", batches);
        tag.putBoolean("consecutive", consecutive);
        tag.putString("recipe", recipe);
        tag.putString("input", input);
        tag.putString("output", output);
        tag.putLong("count", count);
    }

    @Override public void readData(CompoundNBT tag) {
        super.readData(tag);
        selection.read(tag);
        renew = tag.getBoolean("renew");
        window = tag.getInt("window");
        consecutive = tag.getBoolean("consecutive");
        batches = tag.contains("batches") ? tag.getInt("batches") : 1;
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
        buf.writeInt(window);
        buf.writeInt(batches);
        buf.writeBoolean(consecutive);
        buf.writeBoolean(renew);
    }

    @Override public void readNetData(PacketBuffer buf) {
        super.readNetData(buf);
        selection.read(buf);
        recipe = buf.readUtf();
        input = buf.readUtf();
        output = buf.readUtf();
        count = Math.max(1, buf.readLong());
        window = buf.readInt();
        batches = buf.readInt();
        consecutive = buf.readBoolean();
        renew = buf.readBoolean();
    }
}

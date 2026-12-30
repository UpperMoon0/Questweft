package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.ConfigValue;
import net.minecraft.util.text.TranslationTextComponent;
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
    private boolean best;
    private int sustain;

    private boolean invalidSustain() {
        return best && (window < 1 || window > Window.LIMIT || sustain != 0 || consecutive || peak() || exclusive)
                || sustain < 0 || sustain > 0 && (window < 1 || window > Window.LIMIT || consecutive || peak());
    }

    private void applyEditor(WindowEditor edit) {
        consecutive = edit.fixed();
        sustain = edit.duration();
        window = edit.width();
    }
    private boolean renew;

    private static final ThreadLocal<Boolean> IN_PAYMENT = new ThreadLocal<>();
    private final boolean exclusive;

    public ProcessingTask(long id, Quest quest, ResourceLocation key) {
        this(id, quest, key, false);
    }

    public ProcessingTask(long id, Quest quest, ResourceLocation key, boolean exclusive) {
        super(quest);
        this.exclusive = exclusive;
        this.key = key;
        GENERATION.incrementAndGet();
    }

    @Override public net.minecraft.util.text.ITextComponent getAltTitle() {
        net.minecraft.util.text.IFormattableTextComponent title = getType().getDisplayName().copy();
        if (invalidSustain() || consecutive && (window < 1 || window > Window.LIMIT / 2))
            return new net.minecraft.util.text.TranslationTextComponent("questweft.editor.invalid_interval");
        if (!recipe.isEmpty()) title.append(" [" + recipe + "]");
        if (!input.isEmpty() || !output.isEmpty()) title.append(" " + input + " → " + output);
        if (sustain > 0) title.append(" " + Window.target(count, batches));
        else if (batches > 1) title.append(" " + batches + " × " + count);
        if (best) title.append(" ↑");
        if (consecutive) title.append(" ↻");
        if (window > 0) title.append(" / " + window + "t");
        if (sustain > 0) title.append(" × " + sustain + "t");
        return title;
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public String formatMaxProgress() {
        return sustain > 0 ? Picker.clock(sustain, sustain) : super.formatMaxProgress();
    }

    @Override public String formatProgress(TeamData team, long progress) {
        return sustain > 0 ? Picker.clock(progress - 1, sustain) : super.formatProgress(team, progress);
    }

    @Override public long getMaxProgress() { return sustain > 0 ? sustain + 1L : Math.max(1, Window.target(count, batches)); }
    @Override public int autoSubmitOnPlayerTick() { return window > 0 ? 1 : 0; }

    @Override
    public void submitTask(TeamData data, ServerPlayerEntity player, ItemStack stack) {
        if (data.isLocked() || data.isCompleted(this) || !data.canStartTasks(quest)) return;
        update(data, player.getLevel().getServer(), 0L, null);
    }

    private void update(TeamData data, net.minecraft.server.MinecraftServer server, long amount, Object operation) {
        long target = Window.target(count, batches);
        long progress = data.getProgress(this);
        if (invalidSustain() || consecutive && (window < 1 || window > Window.LIMIT / 2)) return;
        if ((peak() && (window != 0 || batches != 1)) || target == 0 || progress >= getMaxProgress() || window < 0 || window > Window.LIMIT) return;
        long next;
        if (window == 0) {
            next = Quantity.credit(progress, amount, target, peak());
        } else {
            next = Bindings.of(server).windows.measure(orderKey(data.uuid), server.overworld().getGameTime(),
                    window, target, progress, amount, count, consecutive, sustain, best);
        }
        if (operation != null && next > progress && (progress == 0 || next == getMaxProgress()))
            Bindings.of(server).beforeUnlock(data.uuid, operation,
                    candidate -> !data.canStartTasks(candidate.quest));
        if (next != progress) data.setProgress(this, next);
    }

    private long cooldown(TeamData data) {
        return Renewal.remaining(getTags(), data.getCompletedTime(quest.id), System.currentTimeMillis());
    }

    private boolean paidOrder(TeamData data) {
        return Renewal.allowed(renew, data.isCompleted(quest), quest.tasks.size(), quest.rewards,
                reward -> reward.isTeamReward() && data.isRewardClaimed(new java.util.UUID(0L, 0L), reward))
                && cooldown(data) == 0;
    }

    private int personalXp;

    int payout(ServerPlayerEntity player, int amount) {
        return personal() && personalProgress(player) + amount == getMaxProgress() ? personalXp : 0;
    }

    boolean handIn() { return exclusive; }

    boolean renewing(TeamData team) {
        return exclusive && !personal() && team.isCompleted(this) && paidOrder(team);
    }

    private void resetOrder(TeamData team) {
        dev.ftb.mods.ftbquests.util.ProgressChange reset = new dev.ftb.mods.ftbquests.util.ProgressChange(ServerQuestFile.INSTANCE);
        reset.origin = quest;
        quest.forceProgressRaw(team, reset);
    }

    boolean personal() { return kind().equals("questweft:personal_hand_in"); }

    // Stored alongside inventory and XP in the player's own save, independent of party changes.
    private static final String PLAYER_SAVE = "PlayerPersisted";
    private String receiptKey() { return "questweft:v1:" + Long.toHexString(id); }
    private String terms() { return output + "/" + count + "/" + batches + "/" + personalXp; }

    String paymentTerms() {
        return kind() + "/" + terms() + "/" + orderKey("") + "/" + best + "/" + consecutive + "/" + sustain;
    }

    boolean restoreMilestone(ServerPlayerEntity player, TeamData team, HandInJournal journal, HandInJournal.Request request)
            throws java.io.IOException {
        if (IN_PAYMENT.get() != null || team.isLocked() || !team.canStartTasks(quest)
                || !exclusive || !output.equals(request.item())) return false;
        long units = personal() ? personalProgress(player) : request.before() + request.amount();
        if (units < request.amount() || units > getMaxProgress()) return false;
        IN_PAYMENT.set(Boolean.TRUE);
        try {
            if (!journal.advance(request.operation(), HandInJournal.Stage.PENDING, HandInJournal.Stage.DEBITED))
                return false;
            if (renewing(team)) resetOrder(team);
            if (team.getProgress(this) < units) team.setProgress(this, units);
            return journal.advance(request.operation(), HandInJournal.Stage.DEBITED, HandInJournal.Stage.CREDITED);
        } finally {
            IN_PAYMENT.remove();
        }
    }

    long personalProgress(ServerPlayerEntity player) {
        CompoundNBT persisted = player.getPersistentData().getCompound(PLAYER_SAVE);
        if (!persisted.contains(receiptKey())) return 0;
        CompoundNBT receipt = persisted.getCompound(receiptKey());
        if (!terms().equals(receipt.getString("terms")) || !receipt.contains("units")) return -1;
        return receipt.getLong("units");
    }

    boolean payPersonal(TeamData data, net.minecraft.server.MinecraftServer server,
            ServerPlayerEntity player, int amount, java.util.UUID operation) {
        if (!personal() || IN_PAYMENT.get() != null || !player.isAlive() || player.isSpectator() || player.isCreative()
                || window != 0 || sustain != 0 || best || consecutive || output.isEmpty() || !input.isEmpty()
                || !recipe.isEmpty() || (selection.scope != Selection.Scope.SINGLE && selection.scope != Selection.Scope.LINKED)
                || data.isLocked() || !data.canStartTasks(quest)) return false;
        Bindings state = Bindings.of(server);
        TileEntity terminal = state.terminal(data.uuid);
        if (terminal == null || !state.accepts(data.uuid, terminal, selection)) return false;
        ItemStack held = player.getMainHandItem();
        long target = Window.target(count, batches);
        long next = PersonalOrder.next(personalProgress(player), target, amount, held.getCount(), personalXp);
        if (next < 0 || held.isEmpty() || !matches(output, held)) return false;
        IN_PAYMENT.set(Boolean.TRUE);
        try {
            return HandIns.submit(server, player, data, this, operation, output, amount, () -> {
                CompoundNBT persistent = player.getPersistentData().getCompound(PLAYER_SAVE);
                CompoundNBT receipt = new CompoundNBT();
                receipt.putString("terms", terms());
                receipt.putLong("units", next);
                persistent.put(receiptKey(), receipt);
                player.getPersistentData().put(PLAYER_SAVE, persistent);
                held.shrink(amount);
                if (next == target && personalXp > 0) player.giveExperiencePoints(personalXp);
                return true;
            }, () -> {
                // FTB displays one shared milestone. Never sum two partial personal payments.
                if (data.getProgress(this) < next) data.setProgress(this, next);
            });
        } finally {
            IN_PAYMENT.remove();
        }
    }

    void personalStatus(net.minecraft.entity.player.ServerPlayerEntity player, java.util.function.BiConsumer<String, Object[]> line) {
        long units = personalProgress(player);
        if (units < 0) line.accept("changed", new Object[0]);
        else line.accept("personal", new Object[]{units, getMaxProgress(), personalXp});
    }

    private final Observation.Hover hover = new Observation.Hover();

    boolean observable(TeamData team) {
        return window > 0 && window <= Window.LIMIT && !consecutive && !exclusive && !invalidSustain()
                && !team.isLocked() && !team.isCompleted(this) && team.canStartTasks(quest)
                && !quest.chapter.alwaysInvisible && quest.isVisible(team);
    }

    Observation.Reply observation(TeamData team, net.minecraft.server.MinecraftServer server, long generation) {
        long progress = team.getProgress(this);
        long rate = Bindings.of(server).windows.current(orderKey(team.uuid), server.overworld().getGameTime(),
                window, Window.target(count, batches), progress, sustain, best);
        return new Observation.Reply(id, team.uuid, Bindings.of(server).targetStatus(team.uuid, selection), rate, progress, 0, generation);
    }

    void receive(Observation.Reply reply) {
        hover.receive(reply);
    }

    @Override public void addMouseOverText(dev.ftb.mods.ftblibrary.util.TooltipList list, TeamData team) {
        if (team == null || team.isCompleted(this)) { hover.clear(); return; }
        if (team.isLocked() || !team.canStartTasks(quest)) {
            hover.clear();
            list.add(new TranslationTextComponent(team.isLocked() ? "questweft.observe.denied" : "questweft.observe.blocked"));
            return;
        }
        if (!observable(team)) { hover.clear(); return; }
        Observation.Reply latest = hover.request(id, team.uuid);
        if (latest == null) {
            list.add(new net.minecraft.util.text.TranslationTextComponent("questweft.observe.waiting"));
            return;
        }
        if (latest.status != Observation.Status.VALUE) {
            list.add(new TranslationTextComponent("questweft.observe." + latest.status.name().toLowerCase(java.util.Locale.ROOT)));
            if (latest.value == 0) return;
        }
        String unit;
        switch (kind()) {
            case "questweft_mekanism:chemical_production":
            case "questweft_mekanism:chemical_consumption":
            case "questweft_mekanism:sps_polonium_consumed":
            case "questweft_mekanism:sps_antimatter_produced":
            case "questweft_create:fluid_throughput":
            case "questweft:fluid_production": unit = "questweft.metric.questweft.fluid.unit"; break;
            case "questweft:energy_generation":
            case "questweft:energy_consumption": unit = "questweft.metric.questweft.energy.unit"; break;
            case "questweft:chain_production":
            case "questweft:item_production":
            case "questweft:item_delivery":
            case "questweft_ae2:accepted_output":
            case "questweft:item_throughput": unit = "questweft.metric.questweft.items.unit"; break;
            default: unit = "questweft.observe.units";
        }
        list.add(new TranslationTextComponent("questweft.observe.rolling",
                window, latest.value, Window.target(count, batches), new TranslationTextComponent(unit)));
        if (best) list.add(new TranslationTextComponent("questweft.observe.best",
                latest.progress, Window.target(count, batches), new TranslationTextComponent(unit)));
        if (sustain > 0) list.add(new net.minecraft.util.text.TranslationTextComponent("questweft.observe.rate_remaining",
                Math.max(0L, sustain - Math.max(0L, latest.progress - 1L))));
        if (latest.value == 0) list.add(new net.minecraft.util.text.TranslationTextComponent("questweft.status.hint"));
        String history = hover.history();
        if (!history.isEmpty()) list.add(new TranslationTextComponent("questweft.observe.history", history));
    }

    void status(TeamData data, net.minecraft.server.MinecraftServer server,
                java.util.function.BiConsumer<String, Object[]> line) {
        long progress = data.getProgress(this);
        if (progress >= getMaxProgress()) {
            long wait = renew ? cooldown(data) : 0;
            if (wait < 0) line.accept("cooldown_invalid", new Object[0]);
            else if (wait > 0) line.accept("cooldown", new Object[]{(wait + 999) / 1000});
            else line.accept("done", new Object[0]);
            return;
        }
        if (data.isLocked() || !data.canStartTasks(quest)) {
            line.accept("blocked", new Object[0]);
            return;
        }
        long target = Window.target(count, batches);
        long current = progress;
        if (window <= 0 || consecutive) {
            line.accept(consecutive ? "fixed" : "units", new Object[]{progress, target});
        } else {
            current = Bindings.of(server).windows.current(orderKey(data.uuid), server.overworld().getGameTime(),
                    window, target, progress, sustain, best);
            if (best) line.accept("best", new Object[]{window, current, target, progress});
            else if (sustain > 0) line.accept("sustain", new Object[]{window, current, target, Math.max(0, progress - 1), sustain});
            else line.accept("rolling", new Object[]{window, current, target});
        }
        if (current == 0) line.accept("hint", new Object[0]);
    }

    private String kind() { return String.valueOf(key); }
    private boolean peak() { return kind().equals("questweft:efficiency"); }
    private boolean power() { return peak() || kind().startsWith("questweft:energy_"); }
    private boolean fluidOnly() {
        return kind().equals("questweft_create:fluid_throughput") || kind().equals("questweft_refined_storage:fluid_job");
    }
    private boolean fluidFilter() {
        return fluidOnly() || kind().equals("questweft:fluid_production");
    }
    private boolean allowsRecipe() {
        return !exclusive && !power() && EvidenceTypes.recipe(kind())
                && !dev.nstut.questweft.api.Processing.withoutRecipe(key);
    }
    private boolean allowsInput() {
        return !exclusive && !power() && EvidenceTypes.input(kind());
    }
    private boolean allowsOutput() { return !power() && EvidenceTypes.output(kind()); }

    private boolean unsupported(String recipe, String input, String output) {
        return !recipe.isEmpty() && !allowsRecipe() || !input.isEmpty() && !allowsInput()
                || !output.isEmpty() && !allowsOutput() || EvidenceTypes.incompatibleChemical(kind(), output);
    }

    private String countLabel() {
        if (EvidenceTypes.chemical(kind())) return "questweft.editor.millibuckets";
        if (peak()) return "questweft.editor.bp";
        if (kind().equals("questweft_ae2:accepted_output")) return "questweft.editor.accepted_items";
        if (kind().equals("questweft_create:fluid_throughput")) return "questweft.editor.millibuckets";
        return exclusive || kind().startsWith("questweft:") ? "questweft.editor.units" : "questweft.editor.count";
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

    public static Object part(Object operation) {
        return OperationLedger.part(operation);
    }

    public static void record(TileEntity source, ResourceLocation key, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        if (key == null || EvidenceTypes.quantity(key.toString())) return;
        quantity(source, key, operation, recipe, input, output, null, 1);
    }

    public static long basisPoints(long useful, long supplied) {
        return Quantity.efficiency(useful, supplied);
    }

    static void chain(TileEntity destination, Object operation, ItemStack input, ItemStack result) {
        dispatch(destination, ChainLinks.OUTPUT, operation, null, input, result, null, result.getCount(), null, null);
    }

    public static void quantity(TileEntity source, ResourceLocation key, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack output, String fluid, long amount) {
        if (ChainLinks.OUTPUT.equals(key)) return;
        dispatch(source, key, operation, recipe, input, output, fluid, amount, null, null);
    }

    public static boolean surrender(TileEntity source, ResourceLocation key, Object operation, ItemStack offered,
                                    java.util.function.BooleanSupplier consume) {
        return surrender(source, key, operation, offered, consume, null);
    }

    static boolean surrender(TileEntity source, ResourceLocation key, Object operation, ItemStack offered,
                             java.util.function.BooleanSupplier consume, ServerPlayerEntity player) {
        if (source == null || offered == null || offered.isEmpty() || consume == null) return false;
        return dispatch(source, key, operation, null, ItemStack.EMPTY, offered, null, offered.getCount(), consume, player);
    }

    private static boolean dispatch(TileEntity source, ResourceLocation key, Object operation, ResourceLocation recipe,
                                    ItemStack input, ItemStack output, String fluid, long amount,
                                    java.util.function.BooleanSupplier consume, ServerPlayerEntity player) {
        if (IN_PAYMENT.get() != null) return false;
        if (amount <= 0 || source == null || key == null || input == null || output == null) return false;
        if (!(source.getLevel() instanceof ServerWorld) || !source.getLevel().getServer().isSameThread()
                || source.isRemoved() || operation == null) return false;
        Bindings state = Bindings.of(source.getLevel().getServer());
        java.util.UUID team = state.owner(source, key, operation, consume != null);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (team == null || file == null) return false;
        Object completion = OperationLedger.root(operation);
        dev.ftb.mods.ftbquests.quest.TeamData data = file.getNullableTeamData(team);
        if (data == null || data.isLocked()) return false;
        // Freeze eligibility before any completion can unlock the next task or quest.
        java.util.List<ProcessingTask> eligible = new java.util.ArrayList<ProcessingTask>();
        java.util.Set<ProcessingTask> renewals = new java.util.HashSet<>();
        for (ProcessingTask task : state.processingTasks(file, key)) {
            if (task.personal() || task.exclusive != (consume != null)) continue;
            if (task.exclusive && (task.window != 0 || task.best || task.consecutive || task.sustain != 0
                    || task.output.isEmpty() || !task.input.isEmpty() || !task.recipe.isEmpty()
                    || (task.selection.scope != Selection.Scope.SINGLE && task.selection.scope != Selection.Scope.LINKED))) continue;
            if (state.wasLocked(team, completion, task) || task.unsupported(task.recipe, task.input, task.output)) continue;
            if (!state.accepts(team, source, task.selection) || file.getTask(task.id) != task || (!task.recipe.isEmpty() && (recipe == null || !task.recipe.equals(recipe.toString())))
                    || !matches(task.input, input) || !(fluid == null ? matches(task.output, output) : task.output.isEmpty() || task.output.equals(fluid))
                    || !data.canStartTasks(task.quest)) continue;
            if (data.isCompleted(task)) {
                if (!task.paidOrder(data)) continue;
                if (Window.target(task.count, task.batches) == 0 || task.window < 0 || task.window > Window.LIMIT) continue;
                if (task.invalidSustain() || task.consecutive && (task.window < 1 || task.window > Window.LIMIT / 2)) continue;
                if (task.peak() && (task.window != 0 || task.batches != 1 || task.count > 10000)) continue;
                renewals.add(task);
            }
            eligible.add(task);
        }
        if (consume != null) {
            if (eligible.size() != 1) return false;
            ProcessingTask order = eligible.get(0);
            long targetCount = Window.target(order.count, order.batches);
            long paid = renewals.contains(order) ? 0 : data.getProgress(order);
            if (paid < 0 || paid >= targetCount || amount > targetCount - paid) return false;
            IN_PAYMENT.set(Boolean.TRUE);
            try {
                java.util.UUID receipt = operation instanceof java.util.UUID
                        ? (java.util.UUID) operation : java.util.UUID.randomUUID();
                net.minecraft.server.MinecraftServer server = source.getLevel().getServer();
                return HandIns.submit(server, player, data, order, receipt, order.output, (int) amount, consume, () -> {
                    if (renewals.contains(order)) order.resetOrder(data);
                    order.update(data, server, amount, operation);
                });
            } finally {
                IN_PAYMENT.remove();
            }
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
            task.update(data, source.getLevel().getServer(), amount, completion);
        }
        return !eligible.isEmpty();
    }

    @Override public void getConfig(ConfigGroup group) {
        super.getConfig(group);
        Selection.Draft draft = selection.edit(group, false, false, exclusive);
        if (!personal()) group.addBool("renew", renew, v -> renew = v, false).setNameKey("questweft.editor.renew");
        boolean chemical = EvidenceTypes.chemical(kind());
        ConfigValue<String> recipeField = allowsRecipe() || !recipe.isEmpty()
                ? group.add("recipe", allowsRecipe() && !kind().startsWith("questweft_refined_storage:")
                        && !kind().startsWith("questweft_ae2:") ? IdSuggestions.field("recipes")
                        : new dev.ftb.mods.ftblibrary.config.StringConfig(), recipe, v -> recipe = v, "") : null;
        if (recipeField != null) recipeField.setNameKey("questweft.editor.recipe");
        ConfigValue<String> inputField = allowsInput() || !input.isEmpty()
                ? group.addString("input", input, v -> input = v, "", null) : null;
        if (inputField != null) inputField.setNameKey("questweft.editor.input");
        ConfigValue<String> typed = !allowsOutput() && output.isEmpty() ? null : group.add("output", chemical ? IdSuggestions.field(kind())
                        : new dev.ftb.mods.ftblibrary.config.StringConfig(), output, v -> output = v, "");
        if (typed != null) typed.setNameKey(exclusive ? "questweft.editor.payment"
                : chemical ? "questweft.editor.chemical" : fluidFilter() ? "questweft.editor.fluid" : "questweft.editor.output");
        if (allowsInput())
            Picker.item(group, "choose_input", false, id -> input = id);
        ConfigValue<ItemStack> picked = !allowsOutput() || chemical || fluidFilter() ? null
                : Picker.item(group, "choose_output", false, id -> output = id);
        if (fluidFilter()) group.add("choose_fluid",
                new dev.ftb.mods.ftblibrary.config.FluidConfig(true), net.minecraft.fluid.Fluids.EMPTY, fluid -> {
                    if (fluid != null && fluid != net.minecraft.fluid.Fluids.EMPTY)
                        output = Registry.FLUID.getKey(fluid).toString();
                }, net.minecraft.fluid.Fluids.EMPTY).setNameKey("questweft.pick.choose_fluid");
        WindowEditor edit = new WindowEditor(window, sustain, consecutive);
        ConfigValue<Integer> width = exclusive || peak() ? null : group.add("window", Picker.integer(0, Window.LIMIT), window, v -> { edit.window = v; applyEditor(edit); }, 0).setNameKey("questweft.editor.window");
        ConfigValue<Integer> duration = exclusive || peak() ? null : group.add("sustain", Picker.integer(0, Integer.MAX_VALUE), sustain, v -> { edit.sustain = v; applyEditor(edit); }, 0).setNameKey("questweft.editor.sustain");
        ConfigValue<Boolean> keepBest = exclusive || peak() ? null : group.addBool("best", best, v -> best = v, false).setNameKey("questweft.editor.best");
        ConfigValue<Boolean> fixed = exclusive || peak() ? null : group.addBool("consecutive", consecutive, v -> { edit.consecutive = v; applyEditor(edit); }, false).setNameKey("questweft.editor.consecutive");
        if (personal()) group.add("personal_xp", Picker.integer(0, 1000000), personalXp, v -> personalXp = v, 0).setNameKey("questweft.editor.personal_xp");
        ConfigValue<Integer> multiplier = peak() ? null : group.add("batches", Picker.integer(1, Integer.MAX_VALUE), batches, v -> batches = v, 1).setNameKey("questweft.editor.batches");
        ConfigValue<Long> units = group.add("count", Picker.amount(1, peak() ? 10000L : Long.MAX_VALUE), count, v -> count = v, 1L).setNameKey(countLabel());
        group.add("validation", new Picker.Preview() {
            @Override String problem() {
                String issue = draft.problem();
                if (!issue.isEmpty()) return issue;
                if (EvidenceTypes.unsupported(kind(), recipeField == null ? "" : recipeField.value,
                        inputField == null ? "" : inputField.value)) return "questweft.editor.stale_chemical";
                if (unsupported(recipeField == null ? "" : recipeField.value, inputField == null ? "" : inputField.value,
                        typed == null ? "" : typed.value)) return "questweft.editor.stale_filter";
                if (exclusive) {
                    // The picker setter follows the text setter in the native save order.
                    String payment = picked.value.isEmpty() ? typed.value : Registry.ITEM.getKey(picked.value.getItem()).toString();
                    ResourceLocation id = ResourceLocation.tryParse(payment);
                    if (id == null || !id.toString().equals(payment)
                            || !net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(id)
                            || Registry.ITEM.get(id) == net.minecraft.item.Items.AIR)
                        return "questweft.editor.invalid_payment";
                }
                if (keepBest != null && keepBest.value && (width.value == 0 || duration.value > 0 || fixed.value))
                    return "questweft.editor.invalid_interval";
                if (multiplier != null && Window.target(units.value, multiplier.value) == 0)
                    return "questweft.editor.bad_total";
                return "";
            }

            @Override public net.minecraft.util.text.ITextComponent getStringForGUI(String ignored) {
                String issue = problem();
                return issue.isEmpty() ? new TranslationTextComponent("questweft.editor.valid")
                        : new TranslationTextComponent(issue).withStyle(net.minecraft.util.text.TextFormatting.RED);
            }

            @Override public void addInfo(dev.ftb.mods.ftblibrary.util.TooltipList list) {
                list.add(getStringForGUI(""));
            }
        }, "", ignored -> {}, "").setNameKey("questweft.editor.validation").setCanEdit(false);
    }

    @Override public void writeData(CompoundNBT tag) {
        super.writeData(tag);
        selection.write(tag);
        tag.putBoolean("renew", renew);
        tag.putInt("window", window);
        tag.putInt("sustain", sustain);
        tag.putInt("batches", batches);
        if (personal()) tag.putInt("personal_xp", personalXp);
        tag.putBoolean("consecutive", consecutive);
        tag.putBoolean("best", best);
        tag.putString("recipe", recipe);
        tag.putString("input", input);
        tag.putString("output", output);
        tag.putLong("count", count);
    }

    @Override public void readData(CompoundNBT tag) {
        super.readData(tag);
        hover.clear();
        selection.read(tag);
        renew = tag.getBoolean("renew");
        window = tag.getInt("window");
        sustain = tag.getInt("sustain");
        consecutive = tag.getBoolean("consecutive");
        best = tag.getBoolean("best");
        batches = tag.contains("batches") ? tag.getInt("batches") : 1;
        if (personal()) personalXp = tag.getInt("personal_xp");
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
        buf.writeInt(sustain);
        buf.writeInt(batches);
        if (personal()) buf.writeInt(personalXp);
        buf.writeBoolean(consecutive);
        buf.writeBoolean(best);
        buf.writeBoolean(renew);
    }

    @Override public void readNetData(PacketBuffer buf) {
        super.readNetData(buf);
        hover.clear();
        selection.read(buf);
        recipe = buf.readUtf();
        input = buf.readUtf();
        output = buf.readUtf();
        count = Math.max(1, buf.readLong());
        window = buf.readInt();
        sustain = buf.readInt();
        batches = buf.readInt();
        if (personal()) personalXp = buf.readInt();
        consecutive = buf.readBoolean();
        best = buf.readBoolean();
        renew = buf.readBoolean();
    }
}

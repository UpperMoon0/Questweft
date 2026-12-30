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

    private final boolean exclusive;
    private static final ThreadLocal<Boolean> IN_PAYMENT = new ThreadLocal<>();

    public ProcessingTask(long id, Quest quest, ResourceLocation key) {
        this(id, quest, key, false);
    }

    public ProcessingTask(long id, Quest quest, ResourceLocation key, boolean exclusive) {
        super(id, quest);
        this.exclusive = exclusive;
        this.key = key;
        GENERATION.incrementAndGet();
    }

    @Override public net.minecraft.network.chat.Component getAltTitle() {
        var title = getType().getDisplayName().copy();
        if (invalidSustain() || consecutive && (window < 1 || window > Window.LIMIT / 2))
            return net.minecraft.network.chat.Component.translatable("questweft.editor.invalid_interval");
        if (!recipe.isBlank()) title.append(" [" + recipe + "]");
        if (!input.isBlank() || !output.isBlank()) title.append(" " + input + " → " + output);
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
        return sustain > 0 ? Picker.elapsed(sustain, sustain) : super.formatMaxProgress();
    }

    @Override public String formatProgress(TeamData team, long progress) {
        return sustain > 0 ? Picker.elapsed(progress - 1, sustain) : super.formatProgress(team, progress);
    }

    @Override public long getMaxProgress() { return sustain > 0 ? sustain + 1L : Math.max(1, Window.target(count, batches)); }
    @Override public int autoSubmitOnPlayerTick() { return window > 0 ? 1 : 0; }

    @Override
    public void submitTask(TeamData data, ServerPlayer player, ItemStack stack) {
        if (data.isLocked() || data.isCompleted(this) || !data.canStartTasks(getQuest())
                || !checkTaskSequence(data)) return;
        update(data, player.serverLevel().getServer(), 0L, null);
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
            next = Bindings.of(server).windows.measure(orderKey(data.getTeamId()), server.overworld().getGameTime(),
                    window, target, progress, amount, count, consecutive, sustain, best);
        }
        // The first partial increment can unlock ALL_STARTED or ONE_STARTED dependants.
        if (operation != null && next > progress && (progress == 0 || next == getMaxProgress()))
            Bindings.of(server).beforeUnlock(data.getTeamId(), operation,
                    candidate -> !data.canStartTasks(candidate.getQuest()) || !candidate.checkTaskSequence(data));
        if (next != progress) data.setProgress(this, next);
    }

    private int personalXp;

    int payout(ServerPlayer player, int amount) {
        return personal() && personalProgress(player) + amount == getMaxProgress() ? personalXp : 0;
    }

    boolean handIn() { return exclusive; }
    boolean personal() { return kind().equals("questweft:personal_hand_in"); }

    // Stored alongside inventory and XP in the player's own save, independent of party changes.
    private static final String PLAYER_SAVE = "PlayerPersisted";
    private String receiptKey() { return "questweft:v1:" + Long.toHexString(id); }
    private String terms() { return output + "/" + count + "/" + batches + "/" + personalXp; }

    String paymentTerms() {
        return kind() + "/" + terms() + "/" + orderKey("") + "/" + best + "/" + consecutive + "/" + sustain;
    }

    boolean restoreMilestone(ServerPlayer player, TeamData team, HandInJournal journal, HandInJournal.Request request)
            throws java.io.IOException {
        if (IN_PAYMENT.get() != null || team.isLocked() || !team.canStartTasks(getQuest())
                || !checkTaskSequence(team) || !exclusive || !output.equals(request.item())) return false;
        long units = personal() ? personalProgress(player) : request.before() + request.amount();
        if (units < request.amount() || units > getMaxProgress()) return false;
        IN_PAYMENT.set(Boolean.TRUE);
        try {
            if (!journal.advance(request.operation(), HandInJournal.Stage.PENDING, HandInJournal.Stage.DEBITED))
                return false;
            if (team.getProgress(this) < units) team.setProgress(this, units);
            return journal.advance(request.operation(), HandInJournal.Stage.DEBITED, HandInJournal.Stage.CREDITED);
        } finally {
            IN_PAYMENT.remove();
        }
    }

    long personalProgress(net.minecraft.server.level.ServerPlayer player) {
        net.minecraft.nbt.CompoundTag persisted = player.getPersistentData().getCompound(PLAYER_SAVE);
        if (!persisted.contains(receiptKey())) return 0;
        net.minecraft.nbt.CompoundTag receipt = persisted.getCompound(receiptKey());
        if (!terms().equals(receipt.getString("terms")) || !receipt.contains("units")) return -1;
        return receipt.getLong("units");
    }

    boolean payPersonal(TeamData data, net.minecraft.server.MinecraftServer server,
            net.minecraft.server.level.ServerPlayer player, int amount, java.util.UUID operation) {
        if (!personal() || IN_PAYMENT.get() != null || !player.isAlive() || player.isSpectator() || player.isCreative()
                || window != 0 || sustain != 0 || best || consecutive || output.isEmpty() || !input.isEmpty()
                || !recipe.isEmpty() || (selection.scope != Selection.Scope.SINGLE && selection.scope != Selection.Scope.LINKED)
                || data.isLocked() || !data.canStartTasks(getQuest()) || !checkTaskSequence(data)) return false;
        Bindings state = Bindings.of(server);
        net.minecraft.world.level.block.entity.BlockEntity terminal = state.terminal(data.getTeamId());
        if (terminal == null || !state.accepts(data.getTeamId(), terminal, selection)) return false;
        ItemStack held = player.getMainHandItem();
        long target = Window.target(count, batches);
        long next = PersonalOrder.next(personalProgress(player), target, amount, held.getCount(), personalXp);
        if (next < 0 || held.isEmpty() || !matches(output, held)) return false;
        IN_PAYMENT.set(Boolean.TRUE);
        try {
            return HandIns.submit(server, player, data, this, operation, output, amount, () -> {
                net.minecraft.nbt.CompoundTag persistent = player.getPersistentData().getCompound(PLAYER_SAVE);
                net.minecraft.nbt.CompoundTag receipt = new net.minecraft.nbt.CompoundTag();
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

    void personalStatus(net.minecraft.server.level.ServerPlayer player, java.util.function.BiConsumer<String, Object[]> line) {
        long units = personalProgress(player);
        if (units < 0) line.accept("changed", new Object[0]);
        else line.accept("personal", new Object[]{units, getMaxProgress(), personalXp});
    }

    private final Observation.Hover hover = new Observation.Hover();

    boolean canDescribe(TeamData team, ServerPlayer player) {
        return !player.isSpectator() && !team.isLocked() && getQuest().isSearchable(team)
                && team.canStartTasks(getQuest()) && checkTaskSequence(team);
    }

    boolean observable(TeamData team) {
        return window > 0 && window <= Window.LIMIT && !consecutive && !exclusive && !invalidSustain()
                && !team.isLocked() && !team.isCompleted(this) && team.canStartTasks(getQuest())
                && checkTaskSequence(team) && getQuest().isSearchable(team);
    }

    Observation.Reply observation(TeamData team, net.minecraft.server.MinecraftServer server, long generation) {
        long progress = team.getProgress(this);
        long rate = Bindings.of(server).windows.current(orderKey(team.getTeamId()), server.overworld().getGameTime(),
                window, Window.target(count, batches), progress, sustain, best);
        return new Observation.Reply(id, team.getTeamId(), Bindings.of(server).targetStatus(team.getTeamId(), selection), rate, progress, 0, generation);
    }

    void receive(Observation.Reply reply) {
        hover.receive(reply);
    }

    @Override public void addMouseOverText(dev.ftb.mods.ftblibrary.util.TooltipList list, TeamData team) {
        if (team == null || team.isCompleted(this)) { hover.clear(); return; }
        if (team.isLocked() || !team.canStartTasks(getQuest()) || !checkTaskSequence(team)) {
            hover.clear();
            list.add(Observation.blocked(team, getQuest()));
            return;
        }
        if (!observable(team)) { hover.clear(); return; }
        var latest = hover.request(id, team.getTeamId());
        if (latest == null) {
            list.add(net.minecraft.network.chat.Component.translatable("questweft.observe.waiting"));
            return;
        }
        if (latest.status() != Observation.Status.VALUE) {
            list.add(net.minecraft.network.chat.Component.translatable("questweft.observe."
                    + latest.status().name().toLowerCase(java.util.Locale.ROOT)));
            if (latest.value() == 0) return;
        }
        var unit = displayUnit();
        list.add(net.minecraft.network.chat.Component.translatable("questweft.observe.rolling",
                window, latest.value(), Window.target(count, batches), unit));
        String recent = hover.recent();
        if (!recent.isEmpty()) list.add(net.minecraft.network.chat.Component.translatable("questweft.observe.recent", recent));
        if (best && latest.status() == Observation.Status.VALUE)
            list.add(net.minecraft.network.chat.Component.translatable("questweft.observe.best", latest.progress(), unit));
        if (sustain > 0) list.add(net.minecraft.network.chat.Component.translatable("questweft.observe.rate_remaining",
                Math.max(0L, sustain - Math.max(0L, latest.progress() - 1L))));
        if (latest.value() == 0) list.add(net.minecraft.network.chat.Component.translatable("questweft.status.hint"));
    }

    void status(TeamData data, net.minecraft.server.MinecraftServer server,
                java.util.function.BiConsumer<String, Object[]> line) {
        long progress = data.getProgress(this);
        if (progress >= getMaxProgress()) {
            line.accept("done", new Object[0]);
            return;
        }
        if (data.isLocked() || !data.canStartTasks(getQuest()) || !checkTaskSequence(data)) {
            line.accept("blocked", new Object[0]);
            return;
        }
        long target = Window.target(count, batches);
        long current = progress;
        if (window <= 0 || consecutive) {
            line.accept(consecutive ? "fixed" : "units", new Object[]{progress, target});
        } else {
            current = Bindings.of(server).windows.current(orderKey(data.getTeamId()), server.overworld().getGameTime(),
                    window, target, progress, sustain, best);
            if (best) line.accept("best", new Object[]{window, current, target, progress});
            else if (sustain > 0) line.accept("sustain", new Object[]{window, current, target, Math.max(0, progress - 1), sustain});
            else line.accept("rolling", new Object[]{window, current, target});
        }
        if (current == 0) line.accept("hint", new Object[0]);
    }

    private String kind() { return String.valueOf(key); }
    private net.minecraft.network.chat.Component displayUnit() {
        return net.minecraft.network.chat.Component.translatable(chemical() ? "questweft.metric.questweft.fluid.unit" : outputRule() != null ? outputRule().unit() : switch (kind()) {
            case "questweft:fluid_production" -> "questweft.metric.questweft.fluid.unit";
            case "questweft:energy_generation", "questweft:energy_consumption" -> "questweft.metric.questweft.energy.unit";
            case "questweft:chain_production", "questweft:item_production", "questweft:item_delivery", "questweft:item_throughput" -> "questweft.metric.questweft.items.unit";
            default -> "questweft.observe.units";
        });
    }

    private static String decimal(long units, int scale) {
        return java.math.BigDecimal.valueOf(units, scale).stripTrailingZeros().toPlainString();
    }

    private static String filterError(String value, boolean fluid) {
        if (value.isEmpty()) return "";
        var id = ResourceLocation.tryParse(value);
        if (id == null || !id.toString().equals(value)) return "questweft.editor.canonical";
        boolean valid = fluid
                ? BuiltInRegistries.FLUID.getOptional(id).filter(f -> f != net.minecraft.world.level.material.Fluids.EMPTY).isPresent()
                : BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != net.minecraft.world.item.Items.AIR).isPresent();
        return valid ? "" : "questweft.editor.missing_resource";
    }

    private boolean peak() { return kind().equals("questweft:efficiency"); }
    private boolean power() { return peak() || kind().startsWith("questweft:energy_"); }
    private dev.nstut.questweft.api.Processing.Output outputRule() {
        return dev.nstut.questweft.api.Processing.output(key);
    }
    private boolean fluidOutput() {
        return outputRule() != null ? outputRule().fluid() : kind().equals("questweft:fluid_production");
    }
    private boolean chemical() { return dev.nstut.questweft.api.Processing.chemical(key); }
    private boolean allowsRecipe() {
        if (chemical()) return false;
        if (outputRule() != null) return false;
        return !exclusive && !power() && !kind().equals("questweft:item_throughput") && !kind().equals("questweft:item_delivery");
    }
    // Legacy editors allowed fields that these callbacks can never supply.
    private void normalizeFilters() {
        if (outputRule() != null) {
            recipe = "";
            input = "";
        }
        if (dev.nstut.questweft.api.Processing.withoutRecipe(key) || kind().equals("questweft:chain_production"))
            recipe = "";
        if (chemical()) {
            recipe = "";
            if (!dev.nstut.questweft.api.Processing.chemicalInput(key)) input = "";
        }
    }

    private String countLabel() {
        if (peak()) return "questweft.editor.bp";
        if (chemical()) return "questweft.editor.mb";
        var rule = outputRule();
        if (rule != null) return rule.jobs() ? "questweft.editor.jobs"
                : rule.fluid() ? "questweft.editor.mb" : "questweft.editor.items";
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
        return filter.isEmpty() || (!item.isEmpty() && filter.equals(BuiltInRegistries.ITEM.getKey(item.getItem()).toString()));
    }

    public static void record(BlockEntity source, ResourceLocation key, Object operation, @org.jetbrains.annotations.Nullable ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        if (requiresTypedEvent(key)) return;
        quantity(source, key, operation, recipe, input, output, null, 1);
    }

    private static boolean requiresTypedEvent(ResourceLocation key) {
        return key == null || key.getNamespace().equals("questweft") && switch (key.getPath()) {
            case "item_production", "fluid_production", "chain_production", "energy_generation",
                    "energy_consumption", "item_throughput", "item_delivery", "efficiency" -> true;
            default -> false;
        } || dev.nstut.questweft.api.Processing.output(key) != null || dev.nstut.questweft.api.Processing.chemical(key);
    }

    public static void recipeBatch(BlockEntity source, ResourceLocation key, Object operation, ResourceLocation recipe,
                                   java.util.Map<String, Long> inputs, java.util.Map<String, Long> outputs) {
        boolean units = ResourceLocation.parse("questweft:item_production").equals(key);
        if ((!units && requiresTypedEvent(key)) || inputs.isEmpty() || outputs.isEmpty()) return;
        distributeMatching(source, key, operation, recipe, inputs::containsKey,
                filter -> units ? outputs.getOrDefault(filter, 0L) : outputs.containsKey(filter) ? 1 : 0);
    }

    public static long basisPoints(long useful, long supplied) {
        return Quantity.efficiency(useful, supplied);
    }

    public static boolean surrender(BlockEntity source, ResourceLocation key, Object operation, ItemStack offered,
                                    java.util.function.BooleanSupplier consume) {
        return surrender(source, key, operation, offered, consume, null);
    }

    static boolean surrender(BlockEntity source, ResourceLocation key, Object operation, ItemStack offered,
                             java.util.function.BooleanSupplier consume, ServerPlayer player) {
        if (source == null || operation == null || offered == null || offered.isEmpty() || consume == null
                || IN_PAYMENT.get() != null || !(source.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || source.isRemoved()) return false;
        var file = ServerQuestFile.INSTANCE;
        if (file == null) return false;
        Bindings state = Bindings.of(level.getServer());
        var team = state.owner(source, key, operation, true);
        if (team == null) return false;
        var data = file.getNullableTeamData(team);
        if (data == null || data.isLocked()) return false;
        ProcessingTask selected = null;
        long remaining = 0;
        int amount = offered.getCount();
        for (var task : state.processingTasks(file, key)) {
            if (task.personal() || !task.exclusive || task.window != 0 || task.best || task.consecutive || task.sustain != 0
                    || !task.input.isEmpty() || !task.recipe.isEmpty() || task.output.isEmpty()
                    || !matches(task.output, offered) || state.wasLocked(team, operation, task)
                    || (task.selection.scope != Selection.Scope.SINGLE && task.selection.scope != Selection.Scope.LINKED)
                    || !state.accepts(team, source, task.selection) || file.getTask(task.id) != task
                    || data.isCompleted(task) || !data.canStartTasks(task.getQuest()) || !task.checkTaskSequence(data)) continue;
            long target = Window.target(task.count, task.batches);
            long progress = data.getProgress(task);
            if (target <= progress || progress < 0) continue;
            if (selected != null) return false;
            selected = task;
            remaining = target - progress;
        }
        if (selected == null || amount <= 0 || amount > remaining) return false;
        IN_PAYMENT.set(Boolean.TRUE);
        try {
            var order = selected;
            var receipt = operation instanceof java.util.UUID uuid ? uuid : java.util.UUID.randomUUID();
            return HandIns.submit(level.getServer(), player, data, order, receipt, order.output, amount, consume,
                    () -> order.update(data, level.getServer(), amount, operation));
        } finally {
            IN_PAYMENT.remove();
        }
    }

    static void chain(BlockEntity destination, Object operation, ItemStack input, ItemStack output) {
        distribute(destination, ChainLinks.OUTPUT, operation, null, input,
                filter -> matches(filter, output) ? output.getCount() : 0);
    }

    public static void quantity(BlockEntity source, ResourceLocation key, Object operation, @org.jetbrains.annotations.Nullable ResourceLocation recipe,
                              ItemStack input, ItemStack output, String fluid, long amount) {
        if (amount <= 0 || ChainLinks.OUTPUT.equals(key)) return;
        distribute(source, key, operation, recipe, input,
                filter -> (fluid == null ? matches(filter, output) : filter.isEmpty() || filter.equals(fluid)) ? amount : 0);
    }

    public static void outputBatch(BlockEntity source, ResourceLocation key, Object operation,
                                   java.util.Map<String, Long> amounts) {
        var rule = dev.nstut.questweft.api.Processing.output(key);
        if (rule == null || rule.fluid() || rule.jobs()) return;
        distribute(source, key, operation, null, ItemStack.EMPTY, filter -> amounts.getOrDefault(filter, 0L));
    }

    public static void batch(BlockEntity source, Object operation, ResourceLocation recipe, ItemStack input,
                             java.util.Map<String, Long> amounts) {
        distribute(source, ResourceLocation.parse("questweft:item_production"), operation, recipe, input,
                filter -> amounts.getOrDefault(filter, 0L));
    }

    private static void distribute(BlockEntity source, ResourceLocation key, Object operation, ResourceLocation recipe,
                                   ItemStack input, java.util.function.ToLongFunction<String> units) {
        distributeMatching(source, key, operation, recipe, filter -> matches(filter, input), units);
    }

    private static void distributeMatching(BlockEntity source, ResourceLocation key, Object operation, ResourceLocation recipe,
            java.util.function.Predicate<String> acceptsInput, java.util.function.ToLongFunction<String> units) {
        if (source == null || IN_PAYMENT.get() != null) return;
        if (!(source.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || source.isRemoved() || operation == null) return;
        Bindings state = Bindings.of(level.getServer());
        var team = state.owner(source, key, operation, false);
        var file = ServerQuestFile.INSTANCE;
        if (team == null || file == null) return;
        var data = file.getNullableTeamData(team);
        if (data == null || data.isLocked()) return;
        // Freeze eligibility before any completion can unlock the next task or quest.
        record Credit(ProcessingTask task, long units) {}
        var eligible = new java.util.ArrayList<Credit>();
        for (var task : state.processingTasks(file, key)) {
            if (task.exclusive || state.wasLocked(team, operation, task)) continue;
            if (!state.accepts(team, source, task.selection) || file.getTask(task.id) != task || (!task.recipe.isEmpty() && (recipe == null || !task.recipe.equals(recipe.toString())))
                    || !acceptsInput.test(task.input)
                    || data.isCompleted(task) || !data.canStartTasks(task.getQuest()) || !task.checkTaskSequence(data)) continue;
            long amount = units.applyAsLong(task.output);
            if (amount > 0 && data.getProgress(task) < task.getMaxProgress()) eligible.add(new Credit(task, amount));
        }
        for (var credit : eligible) {
            credit.task().update(data, source.getLevel().getServer(), credit.units(), operation);
        }
    }

    @Override public void fillConfigGroup(ConfigGroup group) {
        super.fillConfigGroup(group);
        var draft = selection.edit(group, false, false, exclusive);
        if (allowsRecipe() && !kind().equals("questweft:chain_production")
                && !dev.nstut.questweft.api.Processing.withoutRecipe(key)) {
            group.addString("recipe", recipe, v -> recipe = v, "", null).setNameKey("questweft.editor.recipe");
            if (!RecipeChoices.labels.isEmpty()) group.addEnum("choose_recipe", "", v -> {
                if (!v.isEmpty()) recipe = v;
            }, Picker.choices(RecipeChoices.labels)).setNameKey("questweft.editor.choose_recipe");
        }
        boolean acceptsInput = allowsRecipe() && !fluidOutput() || dev.nstut.questweft.api.Processing.chemicalInput(key);
        var rawInput = acceptsInput ? group.addString("input", input, v -> input = v, "", null).setNameKey("questweft.editor.input") : null;
        var typed = power() ? null : group.addString("output", output, v -> output = v, "", null)
                .setNameKey(exclusive ? "questweft.editor.payment" : chemical() ? "questweft.editor.chemical" :
                        fluidOutput() ? "questweft.editor.fluid" : "questweft.editor.output");
        var inputChoice = acceptsInput ? Picker.item(group, "choose_input", false, id -> input = id) : null;
        var picked = power() || fluidOutput() || chemical() ? null : Picker.item(group, "choose_output", false, id -> output = id);
        var fluidChoice = fluidOutput() ? Picker.fluid(group, id -> output = id) : null;
        var chemicals = chemical() ? dev.nstut.questweft.api.EditorRules.choices(key) : null;
        var selected = chemicals == null || chemicals.isEmpty() ? null : group.addEnum("choose_chemical", "",
                value -> { if (!value.isEmpty()) output = value; }, Picker.choices(chemicals))
                .setNameKey("questweft.editor.choose_resource");
        WindowEditor edit = new WindowEditor(window, sustain, consecutive);
        var width = !peak() && !exclusive ? group.add("window", Picker.integer(0, Window.LIMIT), window, v -> { edit.window = v; applyEditor(edit); }, 0).setNameKey("questweft.editor.window") : null;
        var duration = !peak() && !exclusive ? group.add("sustain", Picker.integer(0, Integer.MAX_VALUE), sustain, v -> { edit.sustain = v; applyEditor(edit); }, 0).setNameKey("questweft.editor.sustain") : null;
        var keepBest = !peak() && !exclusive ? group.addBool("best", best, v -> best = v, false).setNameKey("questweft.editor.best") : null;
        var fixed = !peak() && !exclusive ? group.addBool("consecutive", consecutive, v -> { edit.consecutive = v; applyEditor(edit); }, false).setNameKey("questweft.editor.consecutive") : null;
        if (personal()) group.add("personal_xp", Picker.integer(0, 1000000), personalXp, v -> personalXp = v, 0).setNameKey("questweft.editor.personal_xp");
        var multiplier = !peak() ? group.add("batches", Picker.integer(1, Integer.MAX_VALUE), batches, v -> batches = v, 1).setNameKey("questweft.editor.batches") : null;
        var units = group.add("count", Picker.amount(1, peak() ? 10000L : Long.MAX_VALUE), count, v -> count = v, 1L).setNameKey(countLabel());
        group.add("validation", new Picker.Preview() {
            @Override String problem() {
                String problem = draft.problem();
                if (!problem.isEmpty()) return problem;
                if (exclusive) {
                    var stack = picked.getValue();
                    var name = stack == null || stack.isEmpty() ? typed.getValue()
                            : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                    var id = ResourceLocation.tryParse(name);
                    if (id == null || !id.toString().equals(name) || BuiltInRegistries.ITEM.getOptional(id)
                            .filter(item -> item != net.minecraft.world.item.Items.AIR).isEmpty())
                        return "questweft.editor.payment_item";
                }
                if (chemicals != null) {
                    var name = selected == null || selected.getValue().isEmpty() ? typed.getValue() : selected.getValue();
                    if (!name.isEmpty() && !chemicals.containsKey(name)) return "questweft.editor.missing_resource";
                }
                if (rawInput != null && inputChoice.getValue().isEmpty()) {
                    problem = filterError(rawInput.getValue(), false);
                    if (!problem.isEmpty()) return problem;
                }
                if (!exclusive && picked != null && picked.getValue().isEmpty()) {
                    problem = filterError(typed.getValue(), false);
                    if (!problem.isEmpty()) return problem;
                }
                if (fluidChoice != null && fluidChoice.getValue().isEmpty()) {
                    problem = filterError(typed.getValue(), true);
                    if (!problem.isEmpty()) return problem;
                }
                if (keepBest != null && keepBest.getValue() &&
                        (width.getValue() == 0 || duration.getValue() > 0 || fixed.getValue()))
                    return "questweft.editor.invalid_interval";
                if (multiplier != null && Window.target(units.getValue(), multiplier.getValue()) == 0)
                    return "questweft.editor.bad_total";
                return "";
            }

            @Override public net.minecraft.network.chat.Component getStringForGUI(String ignored) {
                String problem = problem();
                if (!problem.isEmpty()) return net.minecraft.network.chat.Component.translatable(problem)
                        .withStyle(net.minecraft.ChatFormatting.RED);
                long amount = units.getValue();
                if (peak()) return net.minecraft.network.chat.Component.literal(decimal(amount, 2) + "%");
                var preview = net.minecraft.network.chat.Component.literal(Long.toString(amount)).append(displayUnit());
                if (fluidOutput() && (outputRule() == null || !outputRule().jobs()))
                    preview.append(net.minecraft.network.chat.Component.translatable("questweft.editor.buckets", decimal(amount, 3)));
                if (power()) preview.append(" (" + decimal(amount, 3) + " kFE)");
                if (multiplier.getValue() > 1) preview.append(" × " + multiplier.getValue());
                if (width != null) {
                    var effective = new WindowEditor(width.getValue(), sustain, fixed.getValue());
                    effective.sustain = duration.getValue();
                    if (effective.width() > 0)
                        preview.append(net.minecraft.network.chat.Component.translatable(
                                effective.fixed() ? "questweft.editor.per_fixed" : "questweft.editor.per_rolling",
                                decimal(5L * effective.width(), 2)));
                    if (effective.duration() > 0) preview.append(net.minecraft.network.chat.Component.translatable(
                            "questweft.editor.hold_seconds", decimal(5L * effective.duration(), 2)));
                }
                return preview;
            }
        }, "", ignored -> {}, "").setNameKey("questweft.editor.validation").setCanEdit(false);
    }

    @Override public void writeData(CompoundTag tag, HolderLookup.Provider provider) {
        super.writeData(tag, provider);
        selection.write(tag);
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

    @Override public void readData(CompoundTag tag, HolderLookup.Provider provider) {
        super.readData(tag, provider);
        hover.clear();
        selection.read(tag);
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
        normalizeFilters();
    }

    @Override public void writeNetData(RegistryFriendlyByteBuf buf) {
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
    }

    @Override public void readNetData(RegistryFriendlyByteBuf buf) {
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
        normalizeFilters();
    }
}

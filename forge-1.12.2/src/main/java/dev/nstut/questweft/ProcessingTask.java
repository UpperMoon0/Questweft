package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.ConfigGroup;
import com.feed_the_beast.ftblib.lib.io.DataIn;
import com.feed_the_beast.ftblib.lib.io.DataOut;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.QuestData;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskData;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import java.util.*;
import dev.nstut.questweft.api.Objective;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import net.minecraft.util.ResourceLocation;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;

public final class ProcessingTask extends Task {
    private static final java.util.concurrent.atomic.AtomicLong REVISION = new java.util.concurrent.atomic.AtomicLong();

    static final class Index {
        private ServerQuestFile indexed;
        private long revision;
        private int size;
        final Map<ResourceLocation, List<ProcessingTask>> tasks = new HashMap<>();

        List<ProcessingTask> forKey(ServerQuestFile file, ResourceLocation key) {
            if (file != indexed || revision != REVISION.get() || size != file.getAllObjects().size()) {
                tasks.clear();
                for (Object object : file.getAllObjects()) {
                    if (object instanceof ProcessingTask) {
                        ProcessingTask task = (ProcessingTask) object;
                        tasks.computeIfAbsent(task.type.getRegistryName(), ignored -> new ArrayList<>()).add(task);
                    }
                }
                revision = REVISION.get();
                size = file.getAllObjects().size();
                indexed = file;
            }
            return tasks.getOrDefault(key, Collections.emptyList());
        }
    }

    private final TaskType type;
    private final ProcessingFilters filters;
    private final Selection selection = new Selection();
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

    String problem() {
        String invalid = selection.problem(false);
        if (!invalid.isEmpty()) return invalid;
        if (Window.target(count, batches) == 0) return "Check amount and batch product";
        if (invalidSustain() || window < 0 || window > Window.LIMIT
                || consecutive && (window < 1 || window > Window.LIMIT / 2))
            return "Choose a valid interval and one rate mode";
        if (exclusive && (selection.scope != Selection.Scope.SINGLE && selection.scope != Selection.Scope.LINKED
                || window != 0 || sustain != 0 || best || consecutive))
            return "Payments require single or linked scope without a window";
        if (personal() && quest.canRepeat) return "Personal payments are once per player";
        if (exclusive) {
            invalid = SharedClaims.payoutProblem(quest);
            if (!invalid.isEmpty()) return invalid;
        }
        if (exclusive && output.isEmpty()) return "Choose a payment item";
        invalid = filters.problem(recipe, input, output);
        if (!invalid.isEmpty()) return invalid;
        if (!recipe.isEmpty() && !recipe.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            return "Check recipe ID";
        if (filters.crafting && !recipe.isEmpty()
                && !net.minecraftforge.fml.common.registry.ForgeRegistries.RECIPES.containsKey(new ResourceLocation(recipe)))
            return "Choose a registered crafting recipe";
        if (!input.isEmpty() && !validItem(input))
            return "Choose a registered input item";
        if (output.isEmpty()) return "";
        if (chemical()) {
            Objective gas = Objective.get(infusion() ? kind() : "questweft_mekanism:gas_stored");
            return !gas.hasChoices() || gas.options().containsKey(output) ? "" : infusion() ? "Choose a registered infusion type" : "Choose a registered gas";
        }
        if (EventUnits.fluid(kind()))
            return net.minecraftforge.fluids.FluidRegistry.isFluidRegistered(output) ? "" : "Choose a registered fluid";
        return filters.output && validItem(output) ? "" : "Check output item";
    }

    private static boolean validItem(String id) {
        return id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") && !id.equals("minecraft:air")
                && net.minecraftforge.fml.common.registry.ForgeRegistries.ITEMS.containsKey(new ResourceLocation(id));
    }

    private void applyEditor(WindowEditor edit) {
        consecutive = edit.fixed();
        sustain = edit.duration();
        window = edit.width();
    }

    private static final ThreadLocal<Boolean> IN_PAYMENT = new ThreadLocal<>();
    private final boolean exclusive;

    public ProcessingTask(Quest quest, TaskType type) {
        this(quest, type, false);
    }

    public ProcessingTask(Quest quest, TaskType type, boolean exclusive) {
        super(quest);
        this.exclusive = exclusive;
        this.type = type;
        this.filters = new ProcessingFilters(kind(), exclusive);
        REVISION.incrementAndGet();
    }
    @Override public TaskType getType() { return type; }
    @Override public long getMaxProgress() { return sustain > 0 ? sustain + 1L : Math.max(1, Window.target(count, batches)); }
    @Override public int autoSubmitOnPlayerTick() { return window > 0 ? 1 : 0; }
    private String accepted;
    private long acceptedMax;

    private void rememberSettings() {
        accepted = orderKey("") + "/" + sustain + "/" + consecutive + "/" + best;
        acceptedMax = getMaxProgress();
    }

    @Override public TaskData createData(QuestData data) {
        if (accepted == null && !exclusive) rememberSettings();
        return new Data(this, data);
    }

    // Debit-backed orders have separate persisted terms. Never erase a payment by editing a quest.
    private void applyEdit() {
        if (accepted == null || exclusive) return;
        String previous = accepted;
        long oldMax = acceptedMax;
        rememberSettings();
        if (accepted.equals(previous) || quest.chapter.file.isLoading() || quest.chapter.file.getTask(id) != this) return;
        for (QuestData team : quest.chapter.file.getAllData()) {
            TaskData entry = team.taskData.get(id);
            if (!(entry instanceof Data) || entry.task != this) continue;
            ((Data)entry).hover = new Observation.Hover();
            long next = MeasurementTask.progressAfterEdit(entry.progress, oldMax, acceptedMax);
            if (next != entry.progress) {
                entry.readProgress(next);
                team.markDirty();
            }
        }
        quest.chapter.file.clearCachedProgress();
    }

    boolean observable(QuestData team) {
        return window > 0 && window <= Window.LIMIT && !consecutive && !exclusive && !invalidSustain()
                && !isComplete(team) && quest.isVisible(team);
    }

    void describe(QuestData team, MinecraftServer server, Observation.Reply reply) {
        reply.streak = team.getTaskData(this).progress;
        reply.value = current(team, server, reply.streak);
        reply.problem = Bindings.of(server).targetProblem(team.getTeamUID(), selection);
    }

    private long current(QuestData team, MinecraftServer server, long progress) {
        return Bindings.of(server).windows.current(orderKey(team.getTeamUID() + "/" + team.getTeamID()),
                server.getWorld(0).getTotalWorldTime(), window, Window.target(count, batches), progress, sustain, best);
    }

    @SideOnly(Side.CLIENT)
    void receive(QuestData team, Observation.Reply reply) {
        Data d = (Data) team.getTaskData(this);
        if (d != null && observable(team)) d.hover.receive(reply);
    }

    @Override @SideOnly(Side.CLIENT)
    public void addMouseOverText(List<String> lines, TaskData data) {
        super.addMouseOverText(lines, data);
        // ButtonTask supplies null while prerequisites are incomplete.
        if (data == null && com.feed_the_beast.ftbquests.client.ClientQuestFile.existsWithTeam()) {
            QuestData self = com.feed_the_beast.ftbquests.client.ClientQuestFile.INSTANCE.self;
            if (quest.isVisible(self) && !quest.canStartTasks(self))
                lines.add(new TextComponentTranslation("questweft.status.LOCKED").getFormattedText());
            return;
        }
        if (!(data instanceof Data) || !com.feed_the_beast.ftbquests.client.ClientQuestFile.existsWithTeam()
                || data.data != com.feed_the_beast.ftbquests.client.ClientQuestFile.INSTANCE.self
                || !observable(data.data)) return;
        Observation.Reply reply = ((Data)data).hover.current(id, data.data.getTeamUID());
        if (reply == null) return;
        if (reply.value < 0) {
            lines.add(new TextComponentTranslation("questweft.status.LOCKED").getFormattedText());
            return;
        }
        lines.add(new TextComponentTranslation("questweft.status.rolling", window, reply.value,
                Window.target(count, batches)).getFormattedText());
        if (reply.problem != null && reply.problem != dev.nstut.questweft.api.Objective.Problem.WAITING)
            lines.add(new TextComponentTranslation("questweft.status." + reply.problem.name()).getFormattedText());
        ((Data)data).hover.history(lines);
        if (best) lines.add("Best: " + reply.streak);
        if (sustain > 0) lines.add(Math.max(0, sustain - Math.max(0, reply.streak - 1)) + " ticks left");
        if (reply.value == 0 && reply.problem == dev.nstut.questweft.api.Objective.Problem.WAITING)
            lines.add("Check links, recipe and output.");
    }

    private static final class Data extends TaskData<ProcessingTask> {
        Observation.Hover hover = new Observation.Hover();
        Data(ProcessingTask task, QuestData data) { super(task, data); }
        void update(MinecraftServer server, long amount, Object operation) {
            if (isComplete() || !task.quest.canStartTasks(data)) return;
            long target = Window.target(task.count, task.batches);
            if (task.invalidSustain() || task.consecutive && (task.window < 1 || task.window > Window.LIMIT / 2)) return;
            if ((task.peak() && (task.window != 0 || task.batches != 1)) || target == 0 || progress >= task.getMaxProgress()) return;
            long next = task.window == 0 ? Quantity.credit(progress, amount, target, task.peak())
                    : Bindings.of(server).windows.measure(task.orderKey(data.getTeamUID() + "/" + data.getTeamID()),
                            server.getWorld(0).getTotalWorldTime(), task.window, target, progress, amount, task.count, task.consecutive, task.sustain, task.best);
            // ALL_STARTED and ONE_STARTED can open on a partial first increment.
            if (operation != null && next > progress && (progress == 0 || next == task.getMaxProgress()))
                Bindings.of(server).beforeUnlock(data.getTeamUID(), operation, candidate -> !candidate.quest.canStartTasks(data));
            if (progress != next) setProgress(next);
        }
        @Override public void submitTask(EntityPlayerMP player, ItemStack stack) {
            if (task.window > 0 && player.getServer() != null) update(player.getServer(), 0L, null);
        }
    }

    private int personalXp;

    int payout(EntityPlayerMP player, int amount) {
        return personal() && personalProgress(player) + amount == getMaxProgress() ? personalXp : 0;
    }

    boolean handIn() { return exclusive; }
    boolean personal() { return kind().equals("questweft:personal_hand_in"); }

    // Stored alongside inventory and XP in the player's own save, independent of party changes.
    private static final String PLAYER_SAVE = "PlayerPersisted";
    private String receiptKey() { return "questweft:v1:" + Long.toHexString(id); }
    private String terms() { return output + "/" + count + "/" + batches + "/" + personalXp; }

    String paymentTerms(QuestData team) {
        return kind() + "/" + terms() + "/" + orderKey(team.getTeamID()) + "/" + best + "/" + consecutive + "/" + sustain;
    }

    boolean restoreMilestone(EntityPlayerMP player, QuestData team, HandInJournal journal, HandInJournal.Request request)
            throws java.io.IOException {
        if (IN_PAYMENT.get() != null || !quest.canStartTasks(team) || !exclusive || !output.equals(request.item())) return false;
        // Reward settings can change independently of the stored order terms.
        if (!SharedClaims.payoutProblem(quest).isEmpty()) return false;
        TaskData entry = team.taskData.get(id);
        if (entry == null || entry.task != this || entry.progress != request.before()) return false;
        long units = personal() ? personalProgress(player) : request.before() + request.amount();
        if (units < request.amount() || units > getMaxProgress()) return false;
        IN_PAYMENT.set(Boolean.TRUE);
        try {
            if (!journal.advance(request.operation(), HandInJournal.Stage.PENDING, HandInJournal.Stage.DEBITED))
                return false;
            if (entry.progress < units) entry.setProgress(units);
            return journal.advance(request.operation(), HandInJournal.Stage.DEBITED, HandInJournal.Stage.CREDITED);
        } finally {
            IN_PAYMENT.remove();
        }
    }

    long personalProgress(net.minecraft.entity.player.EntityPlayerMP player) {
        net.minecraft.nbt.NBTTagCompound persisted = player.getEntityData().getCompoundTag(PLAYER_SAVE);
        if (!persisted.hasKey(receiptKey())) return 0;
        net.minecraft.nbt.NBTTagCompound receipt = persisted.getCompoundTag(receiptKey());
        if (!terms().equals(receipt.getString("terms")) || !receipt.hasKey("units")) return -1;
        return receipt.getLong("units");
    }

    boolean payPersonal(QuestData data, net.minecraft.server.MinecraftServer server,
            net.minecraft.entity.player.EntityPlayerMP player, int amount, UUID operation) {
        if (!personal() || quest.canRepeat || IN_PAYMENT.get() != null || !player.isEntityAlive() || player.isSpectator() || player.isCreative()
                || window != 0 || sustain != 0 || best || consecutive || output.isEmpty() || !input.isEmpty()
                || !recipe.isEmpty() || (selection.scope != Selection.Scope.SINGLE && selection.scope != Selection.Scope.LINKED)
                || !quest.canStartTasks(data)) return false;
        Bindings state = Bindings.of(server);
        Bindings.Target terminal = state.get(data.getTeamUID());
        if (terminal == null || state.terminal(data.getTeamUID()) == null
                || !selection.includes(terminal, terminal)) return false;
        Data entry = (Data) data.getTaskData(this);
        if (entry == null || entry.task != this) return false;
        ItemStack held = player.getHeldItemMainhand();
        long target = Window.target(count, batches);
        long next = PersonalOrder.next(personalProgress(player), target, amount, held.getCount(), personalXp);
        if (next < 0 || held.isEmpty() || !matches(output, held)) return false;
        IN_PAYMENT.set(Boolean.TRUE);
        try {
            return HandIns.submit(server, player, data, this, operation, output, amount, () -> {
                net.minecraft.nbt.NBTTagCompound persistent = player.getEntityData().getCompoundTag(PLAYER_SAVE);
                net.minecraft.nbt.NBTTagCompound receipt = new net.minecraft.nbt.NBTTagCompound();
                receipt.setString("terms", terms());
                receipt.setLong("units", next);
                persistent.setTag(receiptKey(), receipt);
                player.getEntityData().setTag(PLAYER_SAVE, persistent);
                held.shrink(amount);
                if (next == target && personalXp > 0) player.addExperience(personalXp);
                return true;
            }, () -> {
                // FTB displays one shared milestone. Never sum two partial personal payments.
                if (entry.progress < next) entry.setProgress(next);
            });
        } finally {
            IN_PAYMENT.remove();
        }
    }

    void personalStatus(net.minecraft.entity.player.EntityPlayerMP player, java.util.function.BiConsumer<String, Object[]> line) {
        long units = personalProgress(player);
        if (units < 0) line.accept("changed", new Object[0]);
        else line.accept("personal", new Object[]{units, getMaxProgress(), personalXp});
    }

    void status(QuestData data, net.minecraft.server.MinecraftServer server,
                java.util.function.BiConsumer<String, Object[]> line) {
        TaskData entry = data.taskData.get(id);
        long progress = entry == null ? 0 : entry.progress;
        if (progress >= getMaxProgress()) {
            line.accept("done", new Object[0]);
            return;
        }
        if (!quest.canStartTasks(data)) {
            line.accept("blocked", new Object[0]);
            return;
        }
        long target = Window.target(count, batches);
        long current = progress;
        if (window <= 0 || consecutive) {
            line.accept(consecutive ? "fixed" : "units", new Object[]{progress, target});
        } else {
            current = current(data, server, progress);
            if (best) line.accept("best", new Object[]{window, current, target, progress});
            else if (sustain > 0) line.accept("sustain", new Object[]{window, current, target, Math.max(0, progress - 1), sustain});
            else line.accept("rolling", new Object[]{window, current, target});
        }
        if (current == 0) line.accept("hint", new Object[0]);
    }

    private String kind() { return String.valueOf(type.getRegistryName()); }
    private boolean peak() { return kind().equals("questweft:efficiency"); }
    private boolean infusion() { return kind().equals("questweft_mekanism:infusion_consumption"); }
    private boolean chemical() {
        return infusion() || kind().equals("questweft_mekanism:chemical_production")
                || kind().equals("questweft_mekanism:chemical_consumption");
    }
    private boolean unsupportedFilters() {
        return !filters.problem(recipe, input, output).isEmpty();
    }
    private String countLabel() {
        if (peak()) return "questweft.editor.bp";
        return exclusive || kind().startsWith("questweft:") ? "questweft.editor.units" : "questweft.count";
    }

    private String orderKey(Object team) {
        return team + "/" + id + "/" + type.getRegistryName() + "/" + count + "/" + batches + "/" + window + "/"
                + selection.scope + "/" + selection.radius + "/" + field(selection.dimension) + field(selection.corners)
                + field(recipe) + field(input) + field(output);
    }

    private static String field(String value) {
        return value.length() + ":" + value;
    }

    private static boolean matches(String id, ItemStack stack) {
        return id.isEmpty() || (!stack.isEmpty() && id.equals(String.valueOf(stack.getItem().getRegistryName())));
    }

    public static void record(TileEntity tile, ResourceLocation key, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack output) {
        if (key == null || !EventUnits.operation(key.toString())) return;
        dispatch(tile, key, operation, recipe, input, output, null, 1, null, null, null);
    }

    public static long basisPoints(long useful, long supplied) {
        return Quantity.efficiency(useful, supplied);
    }

    private static final ResourceLocation CHAIN = new ResourceLocation("questweft:chain_production");

    static void chain(TileEntity tile, Object operation, ItemStack input, ItemStack output) {
        dispatch(tile, CHAIN, operation, null, input, output, null, output.getCount(), null, null, null);
    }

    public static void quantity(TileEntity tile, ResourceLocation key, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack output, String fluid, long amount) {
        if (key == null || input == null || output == null || !EventUnits.valid(key.toString(),
                amount, fluid, input.isEmpty(), output.getCount(), recipe != null)) return;
        dispatch(tile, key, operation, recipe, input, output, fluid, amount, null, null, null);
    }

    public static boolean surrender(TileEntity source, ResourceLocation key, Object operation, ItemStack offered,
                                    java.util.function.BooleanSupplier consume) {
        return surrender(source, key, operation, offered, consume, null);
    }

    static boolean surrender(TileEntity source, ResourceLocation key, Object operation, ItemStack offered,
                             java.util.function.BooleanSupplier consume, EntityPlayerMP player) {
        if (source == null || offered == null || offered.isEmpty() || consume == null) return false;
        return dispatch(source, key, operation, null, ItemStack.EMPTY, offered, null, offered.getCount(), consume, player, null);
    }

    public static void producedBatch(TileEntity tile, Object operation, ResourceLocation recipe,
                                     ItemStack input, ItemStack[] results) {
        batch(tile, new ResourceLocation("questweft:item_production"), operation, recipe, input, results);
    }

    /** Committed drops of one Digital Miner operation, including secondary stacks. */
    public static void minedBatch(TileEntity tile, Object operation, ItemStack[] results) {
        batch(tile, new ResourceLocation("questweft_mekanism:miner_output"), operation, null, ItemStack.EMPTY, results);
    }

    private static void batch(TileEntity tile, ResourceLocation key, Object operation, ResourceLocation recipe,
                              ItemStack input, ItemStack[] results) {
        if (tile == null || operation == null || input == null || results == null) return;
        Map<String, Long> outputs = new HashMap<>();
        long total = 0;
        for (ItemStack result : results) {
            if (result == null || result.isEmpty()) continue;
            ResourceLocation id = result.getItem().getRegistryName();
            if (id == null) return;
            outputs.merge(id.toString(), (long) result.getCount(), Long::sum);
            total += result.getCount();
        }
        dispatch(tile, key, operation, recipe,
                input, ItemStack.EMPTY, null, total, null, null, outputs);
    }

    private static boolean dispatch(TileEntity tile, ResourceLocation key, Object operation, ResourceLocation recipe,
                                    ItemStack input, ItemStack output, String fluid, long amount,
                                    java.util.function.BooleanSupplier consume, EntityPlayerMP player, Map<String, Long> outputs) {
        if (IN_PAYMENT.get() != null) return false;
        if (amount <= 0 || tile == null || key == null || input == null || output == null) return false;
        if (EventUnits.fluid(key.toString()) && !dev.nstut.questweft.api.ResourceEvents.registeredFluid(fluid)) return false;
        if (CHAIN.equals(key) && consume != null) return false;
        if (!(tile.getWorld() instanceof net.minecraft.world.WorldServer) || tile.isInvalid() || operation == null) return false;
        MinecraftServer server = tile.getWorld().getMinecraftServer();
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (server == null || !server.isCallingFromMinecraftThread() || file == null) return false;
        if (!tile.getWorld().isBlockLoaded(tile.getPos(), false)) return false;
        Bindings state = Bindings.of(server);
        Bindings.Target target = Bindings.Target.of(tile);
        if (target.resolve() != tile) return false;
        Short claim = Claims.owner(target);
        Short linked = Bindings.validLink(claim, state.owner(target));
        Short owner = claim != null ? claim : linked;
        NBTTagCompound placement = tile.getTileData();
        if (owner == null && placement.hasKey("questweft_uid")) owner = placement.getShort("questweft_uid");
        if (owner == null) return false;
        if (linked != null) {
            boolean valid = false;
            for (Bindings.Target link : state.all(linked)) {
                if (link.dimension == target.dimension && link.pos.equals(target.pos)) {
                    valid = link.block.equals(target.block);
                    break;
                }
            }
            if (!valid) return false;
        }
        QuestData team = file.getData(owner.shortValue());
        if (team == null || !state.first(server.getTickCounter(), key, operation, owner, consume != null)) return false;
        if (linked == null && claim == null && !team.getTeamID().equals(placement.getString("questweft_team"))) return false;
        Bindings.Target primary = state.get(owner);
        if (primary != null && primary.dimension == target.dimension && primary.pos.equals(target.pos)) target = primary;
        List<Data> eligible = new ArrayList<>();
        List<Long> quantities = outputs == null ? null : new ArrayList<>();
        for (ProcessingTask task : state.processing.forKey(file, key)) {
            if (task.personal() || task.exclusive != (consume != null) || task.unsupportedFilters()) continue;
            if (task.exclusive && (task.window != 0 || task.best || task.consecutive || task.sustain != 0
                    || task.output.isEmpty() || !task.input.isEmpty() || !task.recipe.isEmpty()
                    || (task.selection.scope != Selection.Scope.SINGLE && task.selection.scope != Selection.Scope.LINKED))) continue;
            if (state.wasLocked(owner, operation, task)) continue;
            TaskData entry = team.taskData.get(task.id);
            if (!(entry instanceof Data) || entry.task != task) continue;
            Data data = (Data) entry;
            if (file.getTask(task.id) != task || data.isComplete()
                    || !task.quest.canStartTasks(team) || !matches(task.input, input)
                    || outputs == null && !(fluid == null ? matches(task.output, output) : task.output.isEmpty() || task.output.equals(fluid))
                    || (!task.recipe.isEmpty() && (recipe == null || !task.recipe.equals(recipe.toString())))) continue;
            Selection.Scope scope = task.selection.scope;
            if ((scope == Selection.Scope.CLAIMED && claim == null)
                    || ((scope == Selection.Scope.LINKED || scope == Selection.Scope.SINGLE) && linked == null)
                    || (scope == Selection.Scope.RADIUS && primary == null)) continue;
            if (!task.selection.includes(primary, target)) continue;
            if (outputs != null) {
                long units = task.output.isEmpty() ? amount : outputs.getOrDefault(task.output, 0L);
                if (units == 0) continue;
                quantities.add(units);
            }
            eligible.add(data);
        }
        if (consume != null) {
            if (eligible.size() != 1) return false;
            Data order = eligible.get(0);
            long targetCount = Window.target(order.task.count, order.task.batches);
            long paid = order.progress;
            if (paid < 0 || paid >= targetCount || amount > targetCount - paid) return false;
            IN_PAYMENT.set(Boolean.TRUE);
            try {
                UUID receipt = operation instanceof UUID ? (UUID) operation : UUID.randomUUID();
                return HandIns.submit(server, player, team, order.task, receipt, order.task.output, (int) amount,
                        consume, () -> order.update(server, amount, operation));
            } finally {
                IN_PAYMENT.remove();
            }
        }
        for (int i = 0; i < eligible.size(); i++)
            eligible.get(i).update(server, quantities == null ? amount : quantities.get(i), operation);
        return !eligible.isEmpty();
    }

    @Override public void writeData(NBTTagCompound tag) {
        super.writeData(tag);
        selection.write(tag);
        tag.setString("recipe", recipe);
        tag.setString("input", input);
        tag.setString("output", output);
        tag.setLong("count", count);
        tag.setInteger("window", window);
        tag.setInteger("sustain", sustain);
        tag.setInteger("batches", batches);
        if (personal()) tag.setInteger("personal_xp", personalXp);
        tag.setBoolean("consecutive", consecutive);
        tag.setBoolean("best", best);
    }
    private boolean paidOrder() {
        if (!exclusive || quest.chapter.file.isLoading() || quest.chapter.file.getTask(id) != this) return false;
        for (QuestData team : quest.chapter.file.getAllData()) {
            TaskData entry = team.taskData.get(id);
            if (entry != null && entry.task == this && entry.progress > 0) return true;
        }
        return false;
    }

    @Override public void readData(NBTTagCompound tag) {
        super.readData(tag);
        // An FTB editor mutates the registered task in place. Keep terms server-side
        // while any team has paid. The edit response echoes the authoritative values.
        if (quest.chapter.file instanceof ServerQuestFile && paidOrder()) return;
        selection.read(tag);
        recipe = tag.getString("recipe");
        input = tag.getString("input");
        output = tag.getString("output");
        count = Math.max(1, tag.getLong("count"));
        window = tag.getInteger("window");
        sustain = tag.getInteger("sustain");
        consecutive = tag.getBoolean("consecutive");
        best = tag.getBoolean("best");
        batches = tag.hasKey("batches") ? tag.getInteger("batches") : 1;
        if (personal()) personalXp = tag.getInteger("personal_xp");
        applyEdit();
    }
    @Override public void writeNetData(DataOut out) {
        super.writeNetData(out);
        NBTTagCompound tag = new NBTTagCompound();
        writeData(tag);
        out.writeNBT(tag);
    }
    @Override public void readNetData(DataIn in) {
        super.readNetData(in);
        readData(in.readNBT());
    }
    @Override @SideOnly(Side.CLIENT)
    public void getConfig(ConfigGroup config) {
        super.getConfig(config);
        if (paidOrder()) return;
        EditorDraft.attach(config, this);
        selection.edit(config, false, false, exclusive);
        if (EventUnits.fluid(kind()))
            SearchPicker.fluid(config, () -> output, value -> output = value, false);
        Objective gas = Objective.get(infusion() ? kind() : "questweft_mekanism:gas_stored");
        if (chemical() && gas.hasChoices()) SearchPicker.add(config, "choose_filter", gas::options, value -> output = value);
        if (filters.crafting)
            SearchPicker.add(config, "choose_recipe", SearchPicker::recipes, value -> recipe = value);
        if (filters.recipe || !recipe.isEmpty()) config.addString("recipe", () -> recipe, v -> recipe = v, "")
                .setDisplayName(new TextComponentTranslation("questweft.recipe"));
        if (filters.input || !input.isEmpty()) config.addString("input", () -> input, v -> input = v, "")
                .setDisplayName(new TextComponentTranslation("questweft.input"));
        if (filters.output || !output.isEmpty()) config.addString("output", () -> output, v -> output = v, "")
                .setDisplayName(new TextComponentTranslation(infusion() ? "questweft.editor.infusion" : chemical() ? "questweft.editor.gas" : exclusive ? "questweft.editor.payment" : EventUnits.fluid(kind()) ? "questweft.editor.fluid" : "questweft.output"));
        if (filters.input)
            Picker.item(config, "choose_input", false, id -> input = id);
        if (filters.output && !chemical() && !EventUnits.fluid(kind()))
            Picker.item(config, "choose_output", false, id -> output = id);
        config.addLong("count", () -> count, v -> count = v, 1L, 1L, peak() ? 10000L : Long.MAX_VALUE)
                .setDisplayName(new TextComponentTranslation(countLabel()));
        WindowEditor edit = new WindowEditor(window, sustain, consecutive);
        if (!exclusive && !peak()) config.addInt("window", () -> edit.window, v -> { edit.window = v; applyEditor(edit); }, 0, 0, Window.LIMIT)
                .setDisplayName(new TextComponentTranslation("questweft.window"));
        if (!exclusive && !peak()) config.addInt("sustain", () -> edit.sustain, v -> { edit.sustain = v; applyEditor(edit); }, 0, 0, Integer.MAX_VALUE)
                .setDisplayName(new TextComponentTranslation("questweft.editor.sustain"));
        if (!exclusive && !peak()) config.addBool("best", () -> best, v -> best = v, false)
                .setDisplayName(new TextComponentTranslation("questweft.editor.best"));
        if (!exclusive && !peak()) config.addBool("consecutive", () -> edit.consecutive, v -> { edit.consecutive = v; applyEditor(edit); }, false)
                .setDisplayName(new TextComponentTranslation("questweft.editor.consecutive"));
        if (personal()) config.addInt("personal_xp", () -> personalXp, v -> personalXp = v, 0, 0, 1000000)
                .setDisplayName(new TextComponentTranslation("questweft.editor.personal_xp"));
        if (!peak()) config.addInt("batches", () -> batches, v -> batches = v, 1, 1, Integer.MAX_VALUE)
                .setDisplayName(new TextComponentTranslation("questweft.batches"));
    }
    @Override @SideOnly(Side.CLIENT)
    public String getAltTitle() {
        if (invalidSustain() || consecutive && (window < 1 || window > Window.LIMIT / 2))
            return new TextComponentTranslation("questweft.editor.invalid_interval").getFormattedText();
        return getType().getDisplayName() + (best ? " ↑" : "") + (recipe.isEmpty() ? "" : " [" + recipe + "]")
                + (input.isEmpty() ? "" : " " + input) + (output.isEmpty() ? "" : " → " + output)
                + (sustain > 0 ? " " + Window.target(count, batches) : consecutive ? " " + batches + " × " + count : " × " + getMaxProgress()) + (window > 0 ? " / " + window + "t" : "") + (sustain > 0 ? " × " + sustain + "t" : "");
    }
}

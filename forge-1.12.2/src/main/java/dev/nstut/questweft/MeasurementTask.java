package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.ConfigGroup;
import com.feed_the_beast.ftblib.lib.io.DataIn;
import com.feed_the_beast.ftblib.lib.io.DataOut;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.QuestData;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskData;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import dev.nstut.questweft.api.Metrics;
import dev.nstut.questweft.api.Objective;
import dev.nstut.questweft.api.Objective.Problem;
import com.feed_the_beast.ftbquests.client.ClientQuestFile;
import java.lang.ref.WeakReference;
import java.util.*;
import com.feed_the_beast.ftblib.lib.util.misc.NameMap;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public final class MeasurementTask extends Task {
    private final TaskType type;
    private final Metrics.Probe probe;
    private final java.util.function.Function<TileEntity, Object> identity;
    private final Selection selection = new Selection();
    private String filter = "";
    private long threshold = 1;
    private int duration;
    private int interval = 20;
    static int interval(int ticks) { return ticks >= 1 && ticks <= 20 ? ticks : 20; }
    int grace;
    private Condition comparison = Condition.MINIMUM;

    public MeasurementTask(Quest quest, TaskType type, Metrics.Probe probe,
                           java.util.function.Function<TileEntity, Object> identity) {
        super(quest);
        this.type = type;
        this.probe = probe;
        this.identity = identity;
    }

    private boolean isItemStock() {
        return "questweft:items".equals(String.valueOf(type.getRegistryName()));
    }

    @Override public TaskType getType() { return type; }
    @Override public long getMaxProgress() { return comparison.maximum(threshold, duration); }
    @Override public int autoSubmitOnPlayerTick() { return duration > 0 ? 1 : interval; }
    // Keep the last accepted configuration separate from fields mutated in place by the GUI.
    private NBTTagCompound accepted;
    private long acceptedMax;

    @Override public TaskData createData(QuestData data) {
        if (accepted == null) rememberSettings();
        return new Data(this, data);
    }

    static NBTTagCompound settings(Selection selection, String filter, Condition comparison,
                                    long threshold, int duration, int grace, int interval) {
        NBTTagCompound tag = selection.write(new NBTTagCompound());
        tag.setString("filter", filter);
        tag.setString("comparison", comparison.name());
        tag.setLong("threshold", threshold);
        tag.setInteger("duration", duration);
        tag.setInteger("grace", grace);
        tag.setInteger("interval", interval);
        return tag;
    }

    private void rememberSettings() {
        accepted = settings(selection, filter, comparison, threshold, duration, grace, interval);
        acceptedMax = getMaxProgress();
    }

    static long progressAfterEdit(long progress, long oldMax, long newMax) {
        return oldMax > 0 && progress >= oldMax ? newMax : 0;
    }

    private void applyEdit() {
        if (accepted == null) return; // Initial load, before any team has data.
        NBTTagCompound previous = accepted;
        long oldMax = acceptedMax;
        rememberSettings();
        if (accepted.equals(previous)) return;
        com.feed_the_beast.ftbquests.quest.QuestFile file = quest.chapter.file;
        if (file.isLoading() || file.getTask(id) != this) return;
        // Both MessageEditObject and its client response use readData. Migrate in place
        // on both sides. setProgress would fire completion events and repeat payouts.
        for (QuestData team : file.getAllData()) {
            TaskData entry = team.taskData.get(id);
            if (!(entry instanceof Data) || entry.task != this) continue;
            Data data = (Data)entry;
            data.forgetSample();
            data.hover = new Observation.Hover();
            long next = progressAfterEdit(data.progress, oldMax, acceptedMax);
            if (next != data.progress) {
                data.readProgress(next);
                team.markDirty();
            }
        }
        file.clearCachedProgress();
    }

    @Override public void writeData(NBTTagCompound tag) {
        super.writeData(tag);
        selection.write(tag);
        if (interval != 20) tag.setInteger("interval", interval);
        tag.setString("filter", filter);
        tag.setString("comparison", comparison.name());
        tag.setLong("threshold", threshold);
        tag.setInteger("duration", duration);
        tag.setInteger("grace", grace);
    }

    @Override public void readData(NBTTagCompound tag) {
        super.readData(tag);
        selection.read(tag);
        interval = interval(tag.getInteger("interval"));
        filter = tag.getString("filter");
        comparison = tag.hasKey("comparison") ? Condition.parse(tag.getString("comparison")) : Condition.MINIMUM;
        threshold = tag.hasKey("threshold") ? Math.max(0, tag.getLong("threshold")) : 1;
        duration = Math.max(0, tag.getInteger("duration"));
        grace = Math.max(0, tag.getInteger("grace"));
        applyEdit();
    }

    @Override public void writeNetData(DataOut data) {
        super.writeNetData(data);
        NBTTagCompound settings = selection.write(new NBTTagCompound());
        if (interval != 20) settings.setInteger("interval", interval);
        data.writeNBT(settings);
        data.writeString(filter);
        data.writeString(comparison.name());
        data.writeVarLong(threshold);
        data.writeVarInt(duration);
        data.writeVarInt(grace);
    }

    @Override public void readNetData(DataIn data) {
        super.readNetData(data);
        NBTTagCompound settings = data.readNBT();
        selection.read(settings);
        interval = interval(settings.getInteger("interval"));
        filter = data.readString();
        comparison = Condition.parse(data.readString());
        threshold = Math.max(0, data.readVarLong());
        duration = Math.max(0, data.readVarInt());
        grace = Math.max(0, data.readVarInt());
        applyEdit();
    }

    @Override @SideOnly(Side.CLIENT)
    public void getConfig(ConfigGroup config) {
        super.getConfig(config);
        EditorDraft.attach(config, this);
        selection.edit(config, isItemStock(), true);
        Objective.Picker picker = objective().picker;
        if (picker != Objective.Picker.NONE || !filter.isEmpty())
            config.addString("filter", () -> filter, v -> filter = v.trim(), "")
                    .setDisplayName(new TextComponentTranslation("questweft.filter"));
        if (picker == Objective.Picker.ITEM)
            Picker.item(config, "choose_item", false, false, () -> filter, id -> filter = isItemStock() ? Picker.withSide(filter, id) : id);
        if (picker == Objective.Picker.BLOCK)
            Picker.item(config, "choose_block", true, false, () -> filter, id -> filter = id);
        if (picker == Objective.Picker.DISK)
            Picker.item(config, "choose_disk", false, true, () -> filter, id -> filter = id);
        if (objective().hasChoices())
            SearchPicker.add(config, "choose_filter", objective()::options, value -> filter = value);
        String kind = type.getRegistryName().toString();
        if (kind.equals("questweft:fluid") || kind.endsWith(":fluid_stock"))
            SearchPicker.fluid(config, () -> filter, value -> filter = value, kind.equals("questweft:fluid"));
        config.addEnum("comparison", () -> comparison, v -> comparison = v,
                NameMap.create(Condition.MINIMUM, Condition.MINIMUM, Condition.MAXIMUM, Condition.EXACT))
                .setDisplayName(new TextComponentTranslation("questweft.comparison"));
        config.addLong("threshold", () -> threshold, v -> threshold = v, 1L, 0L, Long.MAX_VALUE)
                .setDisplayName(new TextComponentTranslation("questweft.threshold").appendText(unit()));
        config.addInt("duration", () -> duration, v -> duration = v, 0, 0, Integer.MAX_VALUE)
                .setDisplayName(new TextComponentTranslation("questweft.duration"));
        config.addInt("interval", () -> interval, v -> interval = interval(v), 20, 1, 20)
                .setDisplayName(new TextComponentTranslation("questweft.interval"));
        config.addInt("grace", () -> grace, v -> grace = v, 0, 0, Window.LIMIT)
                .setDisplayName(new TextComponentTranslation("questweft.editor.grace"));
    }

    String problem() {
        if (duration < 0 || grace < 0) return "Use nonnegative ticks";
        if (comparison == Condition.INVALID) return "Choose a comparison";
        String scope = selection.problem(isItemStock());
        if (!scope.isEmpty()) return scope;
        if (objective().isFlag() && threshold > 1 && !selection.sumsMany())
            return "Use 0 or 1, or sum multiple targets";
        if ((selection.scope == Selection.Scope.PLAYER || selection.scope == Selection.Scope.TEAM)
                && filter.contains("@")) return "Remove the face for inventory stock";
        return EditorDraft.problem(String.valueOf(type.getRegistryName()), filter);
    }

    String preview() {
        return comparison.name() + " " + threshold + unit()
                + (duration == 0 ? " (once)" : " for " + duration + " ticks");
    }

    private Objective objective() { return Objective.get(String.valueOf(type.getRegistryName())); }

    private String unit() { return objective().unit.isEmpty() ? "" : " " + objective().unit; }

    @Override @SideOnly(Side.CLIENT)
    public String getAltTitle() {
        return getType().getDisplayName() + (filter.isEmpty() ? "" : " " + filter) + " " + comparison.name()
                + " " + threshold + unit() + (duration == 0 ? " (once)" : " for " + duration + " ticks");
    }

    boolean observable(QuestData team) {
        return selection.scope != Selection.Scope.PLAYER && selection.scope != Selection.Scope.TEAM
                && quest.isVisible(team) && !isComplete(team);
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
        if (!(data instanceof Data) || data.isComplete() || !ClientQuestFile.existsWithTeam()
                || data.data != ClientQuestFile.INSTANCE.self || !observable(data.data)) return;
        Data d = (Data) data;
        Observation.Reply reply = d.hover.current(id, d.data.getTeamUID());
        if (reply == null) return;
        if (reply.value < 0) {
            lines.add(new TextComponentTranslation("questweft.status." + reply.problem.name()).getFormattedText());
        } else {
            lines.add("Current: " + objective().display(reply.value, reply.value
                    + (reply.value == 1 && unit().equals(" items") ? " item" : unit())));
            lines.add(comparison.name() + " " + threshold + unit());
            if (duration > 0) lines.add(Math.max(0, duration - reply.streak) + " / " + duration + " ticks left");
            else lines.add("Snapshot interval: " + interval + " ticks");
            d.hover.history(lines);
            String hint = ZeroHint.forReading(type.getRegistryName().toString(), reply.value, threshold, comparison);
            if (!hint.isEmpty()) lines.add(hint);
            if (reply.misses > 0) lines.add("Grace left: " + Math.max(0, grace - reply.misses) + " ticks");
        }
    }

    private static final class Data extends TaskData<MeasurementTask> {
        private Problem problem;
        private Observation.Hover hover = new Observation.Hover();
        private final Runnable cleanup = this::forgetSample;

        private void forgetSample() {
            previous.clear();
            bindings.clear();
            teammates = Collections.emptySet();
            qualifyingPlayer = null;
            sampled = false;
            misses = 0;
            streak = 0;
        }

        private int lastTick;
        private long streak;
        private int misses;
        private final List<Bindings.Target> bindings = new ArrayList<>();
        private final List<WeakReference<Object>> previous = new ArrayList<>();
        private boolean sampled;
        private UUID qualifyingPlayer;
        private Set<UUID> teammates = Collections.emptySet();

        private void samplePlayers(MinecraftServer server, boolean consecutive) {
            long value = -1;
            UUID winner = null;
            UUID soleMember = null;
            int eligible = 0;
            boolean individual = task.selection.scope == Selection.Scope.PLAYER;
            Set<UUID> members = individual ? Collections.emptySet() : new HashSet<>();
            if (task.isItemStock()) {
                for (UUID id : Bindings.of(server).online(server, data.getTeamUID())) {
                    EntityPlayerMP member = server.getPlayerList().getPlayerByUUID(id);
                    if (member == null) continue;
                    if (member.isSpectator() || !task.selection.matchesDimension(member.dimension)) continue;
                    long amount = Metric.inventory(member.inventory.mainInventory, task.filter);
                    if (amount < 0) continue;
                    eligible++;
                    soleMember = id;
                    if (!individual) {
                        members.add(id);
                        value = task.selection.combine(value, amount);
                    } else if (task.comparison.progress(amount, task.threshold, 1, 0, false) == 1) {
                        winner = member.getUniqueID();
                        value = amount;
                        if (winner.equals(qualifyingPlayer)) break;
                    } else if (winner == null) {
                        value = Math.max(value, amount);
                    }
                }
            }
            // Keep the same sole observer during grace, including maximum and exact comparisons.
            if (individual && eligible == 1 && winner == null && soleMember.equals(qualifyingPlayer))
                winner = soleMember;
            publish(value, consecutive && (individual ? winner != null && winner.equals(qualifyingPlayer)
                    : members.equals(teammates)));
            teammates = members;
            qualifyingPlayer = winner;
        }


        Data(MeasurementTask task, QuestData data) { super(task, data); }

        @Override public void submitTask(EntityPlayerMP player, ItemStack stack) {
            MinecraftServer server = player.getServer();
            if (server == null || player.isSpectator() || isComplete() || !task.quest.canStartTasks(data)) return;
            int tick = server.getTickCounter();
            if (sampled && tick == lastTick) return;
            boolean consecutive = sampled && tick == lastTick + 1;
            lastTick = tick;
            sampled = true;
            problem = Problem.UNKNOWN;
            Bindings state = Bindings.of(server);
            state.subscriptions.touch(cleanup, tick);
            if (task.selection.scope == Selection.Scope.PLAYER || task.selection.scope == Selection.Scope.TEAM) {
                samplePlayers(server, consecutive);
                return;
            }
            Bindings.Target primary = state.get(data.getTeamUID());
            List<Bindings.Target> targets = Placements.select(state, data, task.selection, tick);
            if (primary == null && (task.selection.scope == Selection.Scope.SINGLE
                    || task.selection.scope == Selection.Scope.LINKED || task.selection.scope == Selection.Scope.RADIUS))
                problem = Problem.LINK;
            if (primary != null && !task.selection.matchesDimension(primary.dimension)
                    && (task.selection.scope == Selection.Scope.SINGLE || task.selection.scope == Selection.Scope.RADIUS
                    || task.selection.scope == Selection.Scope.LINKED)) problem = Problem.DIMENSION;
            int count = 0;
            long value = -1;
            StockViews views = new StockViews();
            Metric stock = Metric.stock(String.valueOf(task.type.getRegistryName()));
            for (Bindings.Target target : targets) {
                if (!task.selection.includes(primary, target)) continue;
                if (problem == Problem.DIMENSION) problem = Problem.UNKNOWN;
                Short claim = Claims.owner(target);
                if (claim != null && claim != data.getTeamUID()) {
                    problem = Problem.CLAIM;
                    value = -1;
                    break;
                }
                TileEntity tile = target.resolve();
                if (tile == null) {
                    net.minecraft.world.WorldServer world = net.minecraftforge.common.DimensionManager.getWorld(target.dimension);
                    problem = world == null || !world.isBlockLoaded(target.pos, false) ? Problem.UNLOADED : Problem.REPLACED;
                    value = -1;
                    break;
                }
                long reading;
                Object source;
                try {
                    if (stock == null) {
                        reading = task.probe.read(tile, task.filter);
                        if (reading < 0) {
                            problem = task.objective().problem(tile);
                            continue;
                        }
                        source = task.identity.apply(tile);
                    } else {
                        Object view = stock.identity(tile, task.filter);
                        reading = stock.read(tile, task.filter, view);
                        if (reading < 0) continue;
                        source = dev.nstut.questweft.api.StockIdentity.resolve(tile, view);
                        if (source instanceof TileEntity && source != tile) {
                            Bindings.Target backing = Bindings.Target.of((TileEntity) source);
                            Short linked = state.owner(backing);
                            Short owner = Claims.owner(backing);
                            if (backing.resolve() != source || (linked == null && owner == null)
                                    || (linked != null && linked != data.getTeamUID())
                                    || (owner != null && owner != data.getTeamUID())) {
                                problem = Problem.CLAIM;
                                value = -1;
                                break;
                            }
                        }
                    }
                } catch (RuntimeException unavailable) {
                    // Partial totals could incorrectly satisfy an upper bound.
                    value = -1;
                    break;
                }
                StockViews.Result result = views.observe(source, reading);
                if (result == StockViews.Result.CONFLICT) { value = -1; break; }
                if (result == StockViews.Result.DUPLICATE) continue;
                if (count == previous.size()) {
                    previous.add(new WeakReference<>(source));
                    bindings.add(target);
                    consecutive = false;
                } else if (previous.get(count).get() != source || bindings.get(count).dimension != target.dimension
                        || !bindings.get(count).pos.equals(target.pos)) {
                    previous.set(count, new WeakReference<>(source));
                    bindings.set(count, target);
                    consecutive = false;
                }
                count++;
                value = task.selection.combine(value, reading);
                if (task.selection.scope == Selection.Scope.SINGLE) break;
            }
            if (previous.size() != count) {
                previous.subList(count, previous.size()).clear();
                bindings.subList(count, bindings.size()).clear();
                consecutive = false;
            }
            publish(value, consecutive);
            state.observations.sampled(server, data, task, problem, value, streak, misses);
        }

        private void publish(long value, boolean consecutive) {
            // Legacy FTB broadcasts each setProgress to every player. Sample every tick
            // for correctness, but publish long streaks at one-second intervals.
            long next = task.comparison.progress(value, task.threshold, task.duration, streak, consecutive && progress > 0);
            misses = Grace.pause(task.duration, task.grace, consecutive && progress > 0, value, streak, next, misses);
            if (misses == 0) streak = next;
            if (task.duration == 0 || streak <= 1 || streak % 20 == 0 || streak == task.duration) {
                setProgress(streak);
            }
        }
    }
}

package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.LanguageMap;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.*;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.ItemStack;

import static dev.nstut.questweft.Condition.Comparison;

public final class MeasurementTask extends Task {
    final Selection selection = new Selection();
    private final ResourceLocation key;
    private final Metrics.Probe probe;
    final Metrics.Policy policy;
    final Presentation presentation;
    private final int interval;
    private long threshold = 1;
    private int duration;
    int grace;
    private Comparison comparison = Comparison.MINIMUM;
    private String filter = "";

    public MeasurementTask(long id, Quest quest, ResourceLocation key, Metrics.Probe probe) {
        this(id, quest, key, probe, Metrics.DEFAULT, 20);
    }

    public MeasurementTask(long id, Quest quest, ResourceLocation key, Metrics.Probe probe,
                           Metrics.Policy policy, int interval) {
        super(quest);
        this.presentation = new Presentation(policy, interval);
        this.policy = policy;
        this.interval = interval;
        this.key = key;
        this.probe = java.util.Objects.requireNonNull(probe);
    }

    // A provider's display hooks can run while typing an incomplete filter or rendering
    // a saved objective. Fall back to native formatting, but never accept failed validation.
    static final class Presentation {
        private final Metrics.Policy policy;

        Presentation(Metrics.Policy policy, int interval) {
            if (interval < 1 || interval > 20) throw new IllegalArgumentException("Expected interval in 1..20 ticks");
            this.policy = java.util.Objects.requireNonNull(policy);
        }

        private static <T> T optional(java.util.function.Supplier<T> hook, T fallback) {
            try {
                T value = hook.get();
                return value == null ? fallback : value;
            } catch (RuntimeException unavailable) {
                return fallback;
            }
        }

        String filterLabel() { return optional(policy::filterLabel, ""); }
        String problem(String filter) { return optional(() -> policy.problem(filter), "questweft.editor.missing_resource"); }
        ITextComponent quantity(long amount) { return optional(() -> policy.quantity(amount), null); }
        String formatProgress(long progress, long maximum) {
            return optional(() -> policy.formatProgress(progress, maximum), null);
        }
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public int autoSubmitOnPlayerTick() {
        if (duration > 0) return 1;
        int selected = 0;
        for (String tag : getTags()) {
            if (!tag.startsWith("questweft_sample_")) continue;
            String raw = tag.substring("questweft_sample_".length());
            if (selected != 0 || !raw.matches("[1-9]|1[0-9]|20")) return interval;
            selected = Integer.parseInt(raw);
        }
        return selected == 0 ? interval : selected;
    }
    private Condition condition() { return new Condition(threshold, comparison, duration); }
    @Override public long getMaxProgress() { return condition().maximum(); }

    @Override
    public void submitTask(TeamData data, ServerPlayerEntity player, ItemStack stack) {
        if (!active(data)) return;
        measure(data, player.getLevel().getServer());
    }

    void measure(TeamData data, net.minecraft.server.MinecraftServer server) {
        Bindings.of(server).sample(data, this, key, probe, filter, condition());
    }

    boolean active(TeamData data) {
        return !data.isLocked() && !data.isCompleted(this) && data.canStartTasks(quest);
    }

    boolean observable(TeamData data) {
        return !selection.inventory() && active(data) && !quest.chapter.alwaysInvisible && quest.isVisible(data);
    }

    private final Observation.Hover hover = new Observation.Hover();

    void receive(Observation.Reply reply) {
        hover.receive(reply);
    }

    @Override public void addMouseOverText(TooltipList list, TeamData data) {
        // FTB has already added the cached task title above the progress row.
        // Keep the original terms available even after completion.
        if (title.isEmpty()) {
            ITextComponent heading = getTitle();
            if (!heading.getString().equals(fullObjective().getString())) {
                list.add(heading.getString().equals(getType().getDisplayName().getString())
                        ? terms(comparison, threshold, filter, duration) : fullObjective());
            }
        }
        if (data == null || data.isCompleted(this)) { hover.clear(); return; }
        if (!active(data)) {
            hover.clear();
            list.add(new net.minecraft.util.text.TranslationTextComponent(data.isLocked() ? "questweft.observe.denied" : "questweft.observe.blocked"));
            return;
        }
        if (selection.inventory() || quest.chapter.alwaysInvisible || !quest.isVisible(data)) { hover.clear(); return; }
        Observation.Reply latest = hover.request(id, data.uuid);
        if (latest == null) {
            list.add(new TranslationTextComponent("questweft.observe.waiting"));
            return;
        }
        appendReading(list, latest);
        String history = hover.history();
        if (!history.isEmpty()) list.add(new TranslationTextComponent("questweft.observe.history", history));
    }

    boolean showLowHint(long value) {
        return comparison == Comparison.MINIMUM && value >= 0 && value < threshold;
    }

    void appendReading(TooltipList list, Observation.Reply latest) {
        if (duration > 0) list.add(new TranslationTextComponent("questweft.observe.remaining",
                latest.remaining(duration), duration, latest.graceLeft(grace)));
        if (latest.status == Observation.Status.VALUE) {
            list.add(new TranslationTextComponent("questweft.observe.value", quantity(latest.value), quantity(threshold)));
            if (showLowHint(latest.value)) {
                if (LanguageMap.getInstance().has(label("low"))) list.add(new TranslationTextComponent(label("low")));
            }
        } else {
            list.add(new TranslationTextComponent("questweft.observe." + latest.status.name().toLowerCase(java.util.Locale.ROOT)));
        }
    }

    @Override public String formatMaxProgress() {
        if (duration > 0) return Picker.clock(duration, duration);
        String formatted = presentation.formatProgress(getMaxProgress(), getMaxProgress());
        return formatted == null ? super.formatMaxProgress() : formatted;
    }

    @Override public String formatProgress(TeamData team, long progress) {
        if (duration > 0) return Picker.clock(progress, duration);
        String formatted = presentation.formatProgress(progress, getMaxProgress());
        return formatted == null ? super.formatProgress(team, progress) : formatted;
    }

    @Override public ITextComponent getAltTitle() {
        ITextComponent full = fullObjective();
        if (getQuestFile().isServerSide()) return full;
        return Heading.fit(full, getType().getDisplayName());
    }

    // Quest and task titles are cached across resizes. Reserve room for FTB's
    // icon and controls even at the minimum 320 logical pixels.
    private static final class Heading {
        static ITextComponent fit(ITextComponent full, ITextComponent metric) {
            net.minecraft.client.gui.FontRenderer font = net.minecraft.client.Minecraft.getInstance().font;
            int budget = 240;
            if (font.width(full) <= budget) return full;
            if (font.width(metric) <= budget) return metric;
            return new StringTextComponent(font.plainSubstrByWidth(metric.getString(), budget - font.width("...")) + "...");
        }
    }

    ITextComponent fullObjective() {
        return objective(comparison, threshold, filter, duration);
    }

    private ITextComponent objective(Comparison comparison, long threshold, String filter, int duration) {
        return new TranslationTextComponent("questweft.goal", getType().getDisplayName(),
                terms(comparison, threshold, filter, duration));
    }

    ITextComponent terms(Comparison comparison, long threshold, String filter, int duration) {
        return new TranslationTextComponent(filter.isEmpty() ? "questweft.unfiltered" : "questweft.terms",
                new String[]{">=", "<=", "=", "!"}[comparison.ordinal()],
                quantity(threshold), filter.startsWith("minecraft:") ? filter.substring(10) : filter,
                duration == 0 ? new TranslationTextComponent("questweft.once") : new TranslationTextComponent(duration == 1 ? "questweft.duration.one" : "questweft.duration", duration));
    }

    private String label(String suffix) {
        return "questweft.metric." + key.getNamespace() + "." + key.getPath() + "." + suffix;
    }

    private ITextComponent quantity(long amount) {
        ITextComponent formatted = presentation.quantity(amount);
        if (formatted != null) return formatted;
        StringTextComponent result = new StringTextComponent(Long.toString(amount));
        String unit = label("unit");
        if (amount == 1 && LanguageMap.getInstance().has(unit + ".one")) unit += ".one";
        if (LanguageMap.getInstance().has(unit)) result.append(new TranslationTextComponent(unit));
        return result;
    }

    @Override public void getConfig(ConfigGroup group) {
        super.getConfig(group);
        Selection.Draft scope = selection.edit(group, key.toString().equals("questweft:items"), true);
        EditorDraft draft = new EditorDraft(this, group, scope, key, filter, threshold, duration, comparison);
        group.add("preview", draft, "", ignored -> {
            filter = draft.resource();
            threshold = draft.amount.value;
            duration = draft.ticks.value;
            comparison = draft.mode.value;
        }, "").setNameKey("questweft.editor.preview").setCanEdit(false);
        group.add("grace", Picker.integer(0, Window.LIMIT), grace, v -> grace = v, 0).setNameKey("questweft.editor.grace");
    }

    @Override public void writeData(CompoundNBT tag) {
        super.writeData(tag);
        selection.write(tag);
        tag.putString("filter", filter);
        tag.putLong("threshold", threshold);
        tag.putInt("duration", duration);
        tag.putInt("grace", grace);
        tag.putString("comparison", comparison.name());
    }

    @Override public void readData(CompoundNBT tag) {
        super.readData(tag);
        hover.clear();
        selection.read(tag);
        filter = tag.getString("filter");
        threshold = tag.contains("threshold") ? Math.max(0, tag.getLong("threshold")) : 1;
        duration = Math.max(0, tag.getInt("duration"));
        grace = Math.max(0, tag.getInt("grace"));
        comparison = tag.contains("comparison") ? Comparison.parse(tag.getString("comparison")) : Comparison.MINIMUM;
    }

    @Override public void writeNetData(PacketBuffer buf) {
        super.writeNetData(buf);
        selection.write(buf);
        buf.writeUtf(filter);
        buf.writeLong(threshold);
        buf.writeInt(duration);
        buf.writeInt(grace);
        buf.writeEnum(comparison);
    }

    @Override public void readNetData(PacketBuffer buf) {
        super.readNetData(buf);
        hover.clear();
        selection.read(buf);
        filter = buf.readUtf();
        threshold = Math.max(0, buf.readLong());
        duration = Math.max(0, buf.readInt());
        grace = Math.max(0, buf.readInt());
        comparison = buf.readEnum(Comparison.class);
    }
}

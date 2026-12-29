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
    private long threshold = 1;
    private int duration;
    int grace;
    private Comparison comparison = Comparison.MINIMUM;
    private String filter = "";

    public MeasurementTask(long id, Quest quest, ResourceLocation key, Metrics.Probe probe) {
        super(quest);
        this.key = key;
        this.probe = probe;
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public int autoSubmitOnPlayerTick() { return duration > 0 ? 1 : 20; }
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
        return duration > 0 ? Picker.clock(duration, duration) : super.formatMaxProgress();
    }

    @Override public String formatProgress(TeamData team, long progress) {
        return duration > 0 ? Picker.clock(progress, duration) : super.formatProgress(team, progress);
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

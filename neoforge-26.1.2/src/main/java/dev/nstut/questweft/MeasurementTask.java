package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.util.NameMap;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.*;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.core.HolderLookup;
import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftblibrary.json5.Json5Util;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import static dev.nstut.questweft.Condition.Comparison;

public final class MeasurementTask extends Task {
    final Selection selection = new Selection();
    private final Identifier key;
    private final Metrics.Probe probe;
    private long threshold = 1;
    private int duration;
    private int sampling;

    private static int validInterval(int value) { return value >= 1 && value <= 20 ? value : 0; }
    int grace;
    private Comparison comparison = Comparison.MINIMUM;
    private String filter = "";

    public MeasurementTask(long id, Quest quest, Identifier key, Metrics.Probe probe) {
        super(id, quest);
        this.key = key;
        this.probe = probe;
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public int autoSubmitOnPlayerTick() {
        var display = Metrics.presentation(key);
        if (duration > 0) return 1;
        if (sampling != 0) return sampling;
        return display == null ? 20 : display.interval();
    }
    private Condition condition() { return new Condition(threshold, comparison, duration); }
    @Override public long getMaxProgress() { return condition().maximum(); }

    @Override
    public void submitTask(TeamData data, ServerPlayer player, ItemStack stack) {
        if (data.isLocked() || data.isCompleted(this) || !data.canStartTasks(getQuest())
                || !checkTaskSequence(data)) return;
        measure(data, player.level().getServer());
    }

    void measure(TeamData data, net.minecraft.server.MinecraftServer server) {
        Bindings.of(server).sample(data, this, key, probe, filter, condition());
    }

    boolean active(TeamData data) {
        return !data.isLocked() && !data.isCompleted(this) && data.canStartTasks(getQuest()) && checkTaskSequence(data);
    }

    boolean observable(TeamData data) {
        return !selection.inventory() && active(data) && getQuest().isSearchable(data);
    }

    private final Observation.Hover hover = new Observation.Hover();

    void receive(Observation.Reply reply) {
        hover.receive(reply);
    }

    @Override public void addMouseOverText(TooltipList list, TeamData data) {
        if (data == null || data.isCompleted(this)) { hover.clear(); return; }
        if (!active(data)) {
            hover.clear();
            list.add(Observation.blocked(data, getQuest()));
            return;
        }
        if (selection.inventory() || !getQuest().isSearchable(data)) { hover.clear(); return; }
        var latest = hover.request(id, data.getTeamId());
        if (latest == null) {
            list.add(Component.translatable("questweft.observe.waiting"));
            return;
        }
        appendReading(list, latest);
        String recent = hover.recent();
        if (!recent.isEmpty()) list.add(net.minecraft.network.chat.Component.translatable("questweft.observe.recent", recent));
    }

    boolean showLowHint(long value) {
        return comparison == Comparison.MINIMUM && value >= 0 && value < threshold;
    }

    void appendReading(TooltipList list, Observation.Reply latest) {
        if (duration > 0) list.add(Component.translatable("questweft.observe.remaining",
                latest.remaining(duration), duration, latest.graceLeft(grace)));
        if (latest.status() == Observation.Status.VALUE) {
            list.add(Component.translatable("questweft.observe.value", quantity(latest.value()), quantity(threshold)));
            if (showLowHint(latest.value())) {
                var tip = Component.translatableWithFallback(label("low"), "");
                if (!tip.getString().isBlank()) list.add(tip);
            }
        } else {
            list.add(Component.translatable("questweft.observe." + latest.status().name().toLowerCase(java.util.Locale.ROOT)));
        }
    }

    @Override public String formatMaxProgress() {
        return duration > 0 ? Picker.elapsed(duration, duration) : super.formatMaxProgress();
    }

    @Override public String formatProgress(TeamData team, long progress) {
        return duration > 0 ? Picker.elapsed(progress, duration) : super.formatProgress(team, progress);
    }

    private String label(String suffix) {
        return "questweft.metric." + key.getNamespace() + "." + key.getPath() + "." + suffix;
    }

    private Component quantity(long amount) {
        var display = Metrics.presentation(key);
        if (display != null) return display.quantity().apply(amount);
        var unit = Component.translatableWithFallback(label("unit"), "");
        if (amount == 1) unit = Component.translatableWithFallback(label("unit.one"), unit.getString());
        return Component.literal(Long.toString(amount)).append(unit);
    }

    @Override public Component getAltTitle() {
        return objective(comparison, threshold, filter, duration);
    }

    private Component objective(Comparison comparison, long threshold, String filter, int duration) {
        return Component.translatable("questweft.goal", getType().getDisplayName(),
                terms(comparison, threshold, filter, duration));
    }

    private Component terms(Comparison comparison, long threshold, String filter, int duration) {
        String resource = filter.startsWith("minecraft:") ? filter.substring(10) : filter;
        return Component.translatable("questweft.terms",
                switch (comparison) { case MINIMUM -> "≥"; case MAXIMUM -> "≤"; case EXACT -> "="; case INVALID -> "⚠"; },
                quantity(threshold), resource.isEmpty() ? "" : " " + resource,
                duration == 0 ? Component.translatable("questweft.once")
                        : Component.translatable(duration == 1 ? "questweft.duration.one" : "questweft.duration", duration));
    }

    @Override public void fillConfigGroup(EditableConfigGroup group) {
        super.fillConfigGroup(group);
        var draft = selection.edit(group, key.toString().equals("questweft:items"), true);
        var rule = dev.nstut.questweft.api.EditorRules.forMetric(key);
        var target = group.addString("filter", filter, v -> filter = v, "", null);
        dev.ftb.mods.ftblibrary.client.config.editable.EditableConfigValue<ItemStack> picked = switch (rule.kind()) {
            case ITEM -> Picker.item(group, "choose_item", false, id -> filter = Picker.withSide(filter, id));
            case BLOCK -> Picker.item(group, "choose_block", true, id -> filter = Picker.withSide(filter, id));
            default -> null;
        };
        var fluid = rule.kind() == dev.nstut.questweft.api.EditorRules.Kind.FLUID
                ? Picker.fluid(group, id -> filter = Picker.withSide(filter, id)) : null;
        var amount = group.add("threshold", Picker.amount(0, Long.MAX_VALUE), threshold, v -> threshold = v, 1L);
        var choices = dev.nstut.questweft.api.EditorRules.choices(key);
        var choice = choices == null || choices.isEmpty() ? null
                : group.addEnum("choose_resource", "", v -> { if (!v.isEmpty()) filter = v; }, Picker.choices(choices))
                        .setNameKey("questweft.editor.choose_resource");
        var ticks = group.add("duration", Picker.integer(0, Integer.MAX_VALUE), duration, v -> duration = v, 0);
        ticks.setNameKey("questweft.editor.ticks");
        var interval = group.add("sampling", Picker.integer(0, 20), sampling, v -> sampling = v, 0);
        interval.setNameKey("questweft.editor.sampling");
        group.add("grace", Picker.integer(0, Window.LIMIT), grace, v -> grace = v, 0).setNameKey("questweft.editor.grace");
        var mode = group.addEnum("comparison", comparison, v -> comparison = v,
                NameMap.of(Comparison.MINIMUM, comparison == Comparison.INVALID ? Comparison.values()
                                : new Comparison[]{Comparison.MINIMUM, Comparison.MAXIMUM, Comparison.EXACT})
                        .name(v -> Component.translatable("questweft." + v.name())).create());
        // Read the editor's private draft. Saving applies the fields in insertion order.
        group.add("preview", new Picker.Preview() {
            private String resource() {
                if (choice != null && !choice.getValue().isEmpty()) return choice.getValue();
                String resource = target.getValue();
                if (picked != null && !picked.getValue().isEmpty()) {
                    var item = picked.getValue().getItem();
                    if (rule.kind() == dev.nstut.questweft.api.EditorRules.Kind.BLOCK) {
                        if (!(item instanceof net.minecraft.world.item.BlockItem block)) return null;
                        return Picker.withSide(resource, net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.getBlock()).toString());
                    }
                    return Picker.withSide(resource, net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString());
                }
                if (fluid != null && fluid.getValue() != null && !fluid.getValue().isEmpty())
                    return Picker.withSide(resource, net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid.getValue().fluid()).toString());
                return resource;
            }

            @Override String problem() {
                String problem = draft.problem();
                if (!problem.isEmpty()) return problem;
                if (ticks.getValue() > 0 && interval.getValue() != 0) return "questweft.editor.sampling_timed";
                if (mode.getValue() == Comparison.INVALID) return "questweft.editor.bad_comparison";
                if (amount.getValue() > 1 && !draft.sumsMany() && dev.nstut.questweft.api.EditorRules.isFlag(key))
                    return "questweft.editor.flag";
                var resource = resource();
                if (draft.inventory() && resource != null && resource.contains("@")) return "questweft.editor.inventory_side";
                if (choices != null && resource != null && !resource.isEmpty() && !choices.containsKey(resource))
                    return "questweft.editor.missing_resource";
                return resource == null ? "questweft.editor.block" : rule.problem(resource);
            }

            @Override public Component getStringForGUI(String ignored) {
                var problem = problem();
                if (!problem.isEmpty()) return Component.translatable(problem).withStyle(net.minecraft.ChatFormatting.RED);
                var title = terms(mode.getValue(), amount.getValue(), resource(), ticks.getValue());
                return interval.getValue() == 0 ? title : title.copy().append(Component.translatable(
                        "questweft.editor.sampling_preview", interval.getValue()));
            }

            @Override public void addInfo(dev.ftb.mods.ftblibrary.util.TooltipList list, dev.ftb.mods.ftblibrary.client.gui.theme.Theme theme) {
                list.add(Component.translatable("questweft.goal", getType().getDisplayName(), getStringForGUI("")));
            }
        }, "", ignored -> {}, "").setNameKey("questweft.editor.preview").setCanEdit(false);
    }

    @Override public void writeData(Json5Object tag, HolderLookup.Provider provider) {
        super.writeData(tag, provider);
        selection.write(tag);
        tag.addProperty("filter", filter);
        tag.addProperty("threshold", threshold);
        tag.addProperty("duration", duration);
        if (duration == 0 && sampling != 0) tag.addProperty("sampling", sampling);
        tag.addProperty("grace", grace);
        tag.addProperty("comparison", comparison.name());
    }

    @Override public void readData(Json5Object tag, HolderLookup.Provider provider) {
        super.readData(tag, provider);
        hover.clear();
        selection.read(tag);
        filter = Json5Util.getString(tag, "filter").orElse("");
        threshold = tag.has("threshold") ? Math.max(0, Json5Util.getLong(tag, "threshold").orElse(0L)) : 1;
        duration = Math.max(0, Json5Util.getInt(tag, "duration").orElse(0));
        sampling = duration == 0 ? validInterval(Json5Util.getInt(tag, "sampling").orElse(0)) : 0;
        grace = Math.max(0, Json5Util.getInt(tag, "grace").orElse(0));
        comparison = tag.has("comparison") ? Comparison.parse(Json5Util.getString(tag, "comparison").orElse("")) : Comparison.MINIMUM;
    }

    @Override public void writeNetData(RegistryFriendlyByteBuf buf) {
        super.writeNetData(buf);
        selection.write(buf);
        buf.writeUtf(filter);
        buf.writeLong(threshold);
        // Previous readers clamp negative durations to instant. Keep the frame length unchanged.
        buf.writeInt(duration == 0 ? -sampling : duration);
        buf.writeInt(grace);
        buf.writeEnum(comparison);
    }

    @Override public void readNetData(RegistryFriendlyByteBuf buf) {
        super.readNetData(buf);
        hover.clear();
        selection.read(buf);
        filter = buf.readUtf();
        threshold = Math.max(0, buf.readLong());
        int cadence = buf.readInt();
        duration = Math.max(0, cadence);
        sampling = validInterval(-cadence);
        grace = Math.max(0, buf.readInt());
        comparison = buf.readEnum(Comparison.class);
    }
}

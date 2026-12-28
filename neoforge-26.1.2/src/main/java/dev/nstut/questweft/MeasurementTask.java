package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.util.NameMap;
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
    int grace;
    private Comparison comparison = Comparison.MINIMUM;
    private String filter = "";

    public MeasurementTask(long id, Quest quest, Identifier key, Metrics.Probe probe) {
        super(id, quest);
        this.key = key;
        this.probe = probe;
    }

    @Override public TaskType getType() { return TaskTypes.TYPES.get(key); }
    @Override public int autoSubmitOnPlayerTick() { return duration > 0 ? 1 : 20; }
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

    @Override public String formatProgress(TeamData team, long progress) {
        return duration > 0 ? Picker.clock(progress) : super.formatProgress(team, progress);
    }

    @Override public Component getAltTitle() {
        return Component.translatable("questweft.goal", getType().getDisplayName(),
                switch (comparison) { case MINIMUM -> "≥"; case MAXIMUM -> "≤"; case EXACT -> "="; case INVALID -> "⚠"; },
                threshold, filter.startsWith("minecraft:") ? filter.substring(10) : filter, duration == 0 ? "" : Component.translatable("questweft.duration", duration));
    }

    @Override public void fillConfigGroup(EditableConfigGroup group) {
        super.fillConfigGroup(group);
        selection.edit(group, key.toString().equals("questweft:items"), true);
        group.addString("filter", filter, v -> filter = v, "", null);
        if (key.toString().equals("questweft:items")) Picker.item(group, "choose_item", false, id -> filter = Picker.withSide(filter, id));
        if (key.toString().equals("questweft:infrastructure")) Picker.item(group, "choose_block", true, id -> filter = id);
        if (key.toString().equals("questweft:fluid")) Picker.fluid(group, id -> filter = Picker.withSide(filter, id));
        group.addLong("threshold", threshold, v -> threshold = v, 1, 0, Long.MAX_VALUE);
        group.addInt("duration", duration, v -> duration = v, 0, 0, Integer.MAX_VALUE);
        group.addInt("grace", grace, v -> grace = v, 0, 0, Window.LIMIT).setNameKey("questweft.editor.grace");
        group.addEnum("comparison", comparison, v -> comparison = v,
                NameMap.of(Comparison.MINIMUM, comparison == Comparison.INVALID ? Comparison.values()
                                : new Comparison[]{Comparison.MINIMUM, Comparison.MAXIMUM, Comparison.EXACT})
                        .name(v -> Component.translatable("questweft." + v.name())).create());
    }

    @Override public void writeData(Json5Object tag, HolderLookup.Provider provider) {
        super.writeData(tag, provider);
        selection.write(tag);
        tag.addProperty("filter", filter);
        tag.addProperty("threshold", threshold);
        tag.addProperty("duration", duration);
        tag.addProperty("grace", grace);
        tag.addProperty("comparison", comparison.name());
    }

    @Override public void readData(Json5Object tag, HolderLookup.Provider provider) {
        super.readData(tag, provider);
        selection.read(tag);
        filter = Json5Util.getString(tag, "filter").orElse("");
        threshold = tag.has("threshold") ? Math.max(0, Json5Util.getLong(tag, "threshold").orElse(0L)) : 1;
        duration = Math.max(0, Json5Util.getInt(tag, "duration").orElse(0));
        grace = Math.max(0, Json5Util.getInt(tag, "grace").orElse(0));
        comparison = tag.has("comparison") ? Comparison.parse(Json5Util.getString(tag, "comparison").orElse("")) : Comparison.MINIMUM;
    }

    @Override public void writeNetData(RegistryFriendlyByteBuf buf) {
        super.writeNetData(buf);
        selection.write(buf);
        buf.writeUtf(filter);
        buf.writeLong(threshold);
        buf.writeInt(duration);
        buf.writeInt(grace);
        buf.writeEnum(comparison);
    }

    @Override public void readNetData(RegistryFriendlyByteBuf buf) {
        super.readNetData(buf);
        selection.read(buf);
        filter = buf.readUtf();
        threshold = Math.max(0, buf.readLong());
        duration = Math.max(0, buf.readInt());
        grace = Math.max(0, buf.readInt());
        comparison = buf.readEnum(Comparison.class);
    }
}

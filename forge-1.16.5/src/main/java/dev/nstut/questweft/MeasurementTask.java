package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.NameMap;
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
        if (data.isLocked() || data.isCompleted(this) || !data.canStartTasks(quest)) return;
        measure(data, player.getLevel().getServer());
    }

    void measure(TeamData data, net.minecraft.server.MinecraftServer server) {
        Bindings.of(server).sample(data, this, key, probe, filter, condition());
    }

    @Override public String formatProgress(TeamData team, long progress) {
        return duration > 0 ? Picker.clock(progress) : super.formatProgress(team, progress);
    }

    @Override public ITextComponent getAltTitle() {
        return new net.minecraft.util.text.TranslationTextComponent("questweft.goal", getType().getDisplayName(),
                new String[]{"≥","≤","=","⚠"}[comparison.ordinal()],
                threshold, filter.startsWith("minecraft:") ? filter.substring(10) : filter, duration == 0 ? "" : new net.minecraft.util.text.TranslationTextComponent("questweft.duration", duration));
    }

    @Override public void getConfig(ConfigGroup group) {
        super.getConfig(group);
        selection.edit(group, key.toString().equals("questweft:items"), true);
        group.addString("filter", filter, v -> filter = v, "", null);
        if (key.toString().equals("questweft:items")) Picker.item(group, "choose_item", false, id -> filter = Picker.withSide(filter, id));
        if (key.toString().equals("questweft:infrastructure")) Picker.item(group, "choose_block", true, id -> filter = id);
        group.addLong("threshold", threshold, v -> threshold = v, 1, 0, Long.MAX_VALUE);
        group.addInt("duration", duration, v -> duration = v, 0, 0, Integer.MAX_VALUE);
        group.addInt("grace", grace, v -> grace = v, 0, 0, Window.LIMIT).setNameKey("questweft.editor.grace");
        group.addEnum("comparison", comparison, v -> comparison = v,
                NameMap.of(Comparison.MINIMUM, comparison == Comparison.INVALID ? Comparison.values()
                                : new Comparison[]{Comparison.MINIMUM, Comparison.MAXIMUM, Comparison.EXACT})
                        .name(v -> new net.minecraft.util.text.TranslationTextComponent("questweft." + v.name())).create());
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
        selection.read(buf);
        filter = buf.readUtf();
        threshold = Math.max(0, buf.readLong());
        duration = Math.max(0, buf.readInt());
        grace = Math.max(0, buf.readInt());
        comparison = buf.readEnum(Comparison.class);
    }
}

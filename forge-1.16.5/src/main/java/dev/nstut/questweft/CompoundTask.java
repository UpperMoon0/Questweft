package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.ItemStack;


public final class CompoundTask extends Task {
    private String members = "";
    private int required;
    private Compound condition = new Compound("", 0, 16);

    private void configure(String ids, int minimum) {
        members = ids;
        required = minimum;
        condition = new Compound(ids, minimum, 16);
    }

    @Override public long getMaxProgress() { return Math.max(1, condition.target); }
    @Override public int autoSubmitOnPlayerTick() { return 20; }

    private static final ResourceLocation KEY = new ResourceLocation("questweft:compound");
    static void register() {
        TaskTypes.register(KEY, quest -> new CompoundTask(0, quest), () -> dev.ftb.mods.ftblibrary.icon.Icon.getIcon("minecraft:item/comparator"));
    }
    private CompoundTask(long id, Quest quest) { super(quest); }
    @Override public TaskType getType() { return TaskTypes.TYPES.get(KEY); }

    @Override
    public void submitTask(TeamData data, ServerPlayerEntity player, ItemStack stack) {
        if (data.isLocked() || data.isCompleted(this) || !data.canStartTasks(quest)) return;
        evaluate(data);
    }

    void evaluate(TeamData data) {
        data.setProgress(this, condition.progress(memberId -> {
            Task member = dev.ftb.mods.ftbquests.quest.ServerQuestFile.INSTANCE.getTask(memberId);
            if (member == null || member instanceof CompoundTask || member.quest == quest) return -1;
            return data.isCompleted(member) ? 1 : 0;
        }));
    }

    @Override public void getConfig(ConfigGroup group) {
        super.getConfig(group);
        group.addString("members", members, v -> configure(v, required), "", null);
        group.add("required", Picker.integer(0, 64), required, v -> configure(members, v), 0);
    }

    @Override public void writeData(CompoundNBT tag) {
        super.writeData(tag);
        tag.putString("members", members);
        tag.putInt("required", required);
    }

    @Override public void readData(CompoundNBT tag) {
        super.readData(tag);
        configure(tag.getString("members"), tag.getInt("required"));
    }

    @Override public void writeNetData(PacketBuffer buf) {
        super.writeNetData(buf);
        buf.writeUtf(members);
        buf.writeInt(required);
    }

    @Override public void readNetData(PacketBuffer buf) {
        super.readNetData(buf);
        configure(buf.readUtf(), buf.readInt());
    }

}

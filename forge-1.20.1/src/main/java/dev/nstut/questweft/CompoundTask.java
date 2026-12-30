package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;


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

    private static final ResourceLocation KEY = ResourceLocation.parse("questweft:compound");
    static void register() {
        TaskTypes.register(KEY, CompoundTask::new, () -> dev.ftb.mods.ftblibrary.icon.Icon.getIcon("minecraft:item/comparator"));
    }
    private CompoundTask(long id, Quest quest) { super(id, quest); }
    @Override public TaskType getType() { return TaskTypes.TYPES.get(KEY); }

    @Override
    public void submitTask(TeamData data, ServerPlayer player, ItemStack stack) {
        if (data.isLocked() || data.isCompleted(this) || !data.canStartTasks(getQuest())
                || !checkTaskSequence(data)) return;
        evaluate(data);
    }

    void evaluate(TeamData data) {
        if (getQuest().canBeRepeated()) return;
        data.setProgress(this, condition.progress(memberId -> {
            Task member = dev.ftb.mods.ftbquests.quest.ServerQuestFile.INSTANCE.getTask(memberId);
            if (member == null || member instanceof CompoundTask || member.getQuest() == getQuest()) return -1;
            return data.isCompleted(member) ? 1 : 0;
        }));
    }

    @Override public void fillConfigGroup(ConfigGroup group) {
        super.fillConfigGroup(group);
        group.add("members", new SearchField(() -> getQuestFile().collect(Task.class).stream()
                .filter(t -> !(t instanceof CompoundTask) && t.getQuest() != getQuest())
                .map(t -> new SearchField.Choice(t.getCodeString(), t.getCodeString() + " " + t.getTitle().getString()))
                .toList(), true), members, v -> configure(v.strip(), required), "");
        group.add("required", Picker.integer(0, 64), required, v -> configure(members, v), 0);
    }

    @Override public void writeData(CompoundTag tag) {
        super.writeData(tag);
        tag.putString("members", members);
        tag.putInt("required", required);
    }

    @Override public void readData(CompoundTag tag) {
        super.readData(tag);
        configure(tag.getString("members"), tag.getInt("required"));
    }

    @Override public void writeNetData(FriendlyByteBuf buf) {
        super.writeNetData(buf);
        buf.writeUtf(members);
        buf.writeInt(required);
    }

    @Override public void readNetData(FriendlyByteBuf buf) {
        super.readNetData(buf);
        configure(buf.readUtf(), buf.readInt());
    }

}

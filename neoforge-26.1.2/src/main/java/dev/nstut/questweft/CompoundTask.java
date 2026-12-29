package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.core.HolderLookup;
import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftblibrary.json5.Json5Util;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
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

    private static final Identifier KEY = Identifier.parse("questweft:compound");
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
            Task member = dev.ftb.mods.ftbquests.quest.ServerQuestFile.getInstance().getTask(memberId);
            if (member == null || member instanceof CompoundTask || member.getQuest() == getQuest()) return -1;
            return data.isCompleted(member) ? 1 : 0;
        }));
    }

    @Override public void fillConfigGroup(EditableConfigGroup group) {
        super.fillConfigGroup(group);
        group.addString("members", members, v -> configure(v, required), "", null);
        group.add("required", Picker.integer(0, 64), required, v -> configure(members, v), 0);
    }

    @Override public void writeData(Json5Object tag, HolderLookup.Provider provider) {
        super.writeData(tag, provider);
        tag.addProperty("members", members);
        tag.addProperty("required", required);
    }

    @Override public void readData(Json5Object tag, HolderLookup.Provider provider) {
        super.readData(tag, provider);
        configure(Json5Util.getString(tag, "members").orElse(""), Json5Util.getInt(tag, "required").orElse(0));
    }

    @Override public void writeNetData(RegistryFriendlyByteBuf buf) {
        super.writeNetData(buf);
        buf.writeUtf(members);
        buf.writeInt(required);
    }

    @Override public void readNetData(RegistryFriendlyByteBuf buf) {
        super.readNetData(buf);
        configure(buf.readUtf(), buf.readInt());
    }

}

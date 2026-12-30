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
        var text = group.addString("members", members, v -> configure(v, required), "", null);
        var options = new java.util.LinkedHashMap<String, net.minecraft.network.chat.Component>();
        for (var task : getQuestFile().collect(Task.class)) {
            if (task instanceof CompoundTask || task instanceof UnavailableTask || task.getQuest() == getQuest()) continue;
            options.put(task.getCodeString(), task.getTitle());
        }
        var chosen = new java.util.ArrayList<java.util.function.Supplier<String>>();
        if (!options.isEmpty()) {
            var names = Picker.choices(options);
            for (int i = 0; i < 4; i++) {
                var entry = group.addEnum("member_" + i, "", v -> {
                    if (!v.isEmpty()) configure((members + " " + v).trim(), required);
                }, names).setNameKey("questweft.editor.choose_member");
                chosen.add(entry::getValue);
            }
        }
        var minimum = group.add("required", Picker.integer(0, 64), required, v -> configure(members, v), 0);
        group.add("validation", new Picker.Preview() {
            private String draft() {
                var ids = new StringBuilder(text.getValue());
                for (var entry : chosen) if (!entry.get().isEmpty()) ids.append(' ').append(entry.get());
                return ids.toString().trim();
            }

            @Override String problem() {
                var plan = new Compound(draft(), minimum.getValue(), 16);
                if (plan.target == 0 || plan.progress(id -> {
                    var task = getQuestFile().getTask(id);
                    return task == null || !options.containsKey(task.getCodeString()) ? -1 : 1;
                }) != plan.target) return "questweft.editor.invalid_members";
                return "";
            }

            @Override public net.minecraft.network.chat.Component getStringForGUI(String ignored) {
                if (!problem().isEmpty())
                    return net.minecraft.network.chat.Component.translatable(problem()).withStyle(net.minecraft.ChatFormatting.RED);
                return net.minecraft.network.chat.Component.translatable("questweft.editor.members_preview",
                        new Compound(draft(), minimum.getValue(), 16).target, new Compound(draft(), 0, 16).target);
            }
        }, "", ignored -> {}, "").setNameKey("questweft.editor.preview").setCanEdit(false);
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

package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.IntConfig;
import dev.ftb.mods.ftblibrary.config.ListConfig;
import dev.ftb.mods.ftblibrary.config.StringConfig;
import dev.ftb.mods.ftbquests.util.ConfigQuestObject;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.util.text.TextFormatting;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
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
            if (!allowed(member)) return -1;
            return data.isCompleted(member) ? 1 : 0;
        }));
    }

    // Both excluded classes are final. A placeholder may still have saved completion,
    // but it cannot supply a live member, even in an OR expression.
    static boolean available(Class<? extends Task> type) {
        return type != CompoundTask.class && type != StoredObjective.class;
    }

    private boolean allowed(dev.ftb.mods.ftbquests.quest.QuestObjectBase candidate) {
        return candidate instanceof Task && available(((Task) candidate).getClass())
                && ((Task) candidate).quest != quest;
    }

    @Override public void getConfig(ConfigGroup group) {
        super.getConfig(group);
        String original = members;
        List<Task> existing = new ArrayList<>();
        for (long member : condition.members()) {
            Task candidate = getQuestFile().getTask(member);
            if (!allowed(candidate)) {
                existing.clear(); // Never silently discard an unresolved reference on Save.
                break;
            }
            existing.add(candidate);
        }
        ListConfig<Task, ConfigQuestObject<Task>> picker = group.addList("choose_members", new ArrayList<>(existing),
                new ConfigQuestObject<Task>(this::allowed), null);
        picker.setNameKey("questweft.pick.members");
        StringConfig typed = group.addString("members", original, ignored -> {}, "", null);
        IntConfig minimum = group.add("required", Picker.integer(0, 64), required, ignored -> {}, 0);
        class Preview extends Picker.Preview {
            String selected() {
                if (existing.equals(picker.value)) return typed.value;
                return picker.value.stream().map(task -> task == null ? "0" : task.getCodeString())
                        .collect(Collectors.joining(" "));
            }
            @Override String problem() {
                if (!original.equals(typed.value) && !existing.equals(picker.value))
                    return "questweft.editor.compound_conflict";
                Compound draft = new Compound(selected(), minimum.value, 16);
                return draft.valid(member -> allowed(getQuestFile().getTask(member)))
                        ? "" : "questweft.editor.compound_invalid";
            }
            @Override public ITextComponent getStringForGUI(String ignored) {
                String error = problem();
                if (!error.isEmpty()) return new TranslationTextComponent(error).withStyle(TextFormatting.RED);
                Compound draft = new Compound(selected(), minimum.value, 16);
                return new TranslationTextComponent("questweft.editor.compound_count", draft.target, draft.members().size());
            }
            @Override public void addInfo(dev.ftb.mods.ftblibrary.util.TooltipList list) {
                list.add(getStringForGUI(""));
            }
        }
        Preview preview = new Preview();
        group.add("preview", preview, "", ignored -> configure(preview.selected(), minimum.value), "")
                .setNameKey("questweft.editor.preview").setCanEdit(false);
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

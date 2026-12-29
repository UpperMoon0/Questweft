package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.ConfigGroup;
import com.feed_the_beast.ftblib.lib.io.DataIn;
import com.feed_the_beast.ftblib.lib.io.DataOut;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.QuestData;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskData;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public final class CompoundTask extends Task {
    private String members = "";
    private int required;
    private Compound condition = new Compound("", 0, 16);

    private void configure(String ids, int minimum) {
        members = ids;
        required = minimum;
        condition = new Compound(ids, minimum, 8);
    }

    String problem() {
        if (condition.target == 0) return "Choose distinct tasks and a valid minimum";
        return condition.progress(id -> {
            Task member = quest.chapter.file.getTask((int) id);
            return member == null || member instanceof CompoundTask || member.quest == quest ? -1 : 1;
        }) == 0 ? "Choose existing tasks from other quests" : "";
    }

    @Override public long getMaxProgress() { return Math.max(1, condition.target); }
    @Override public int autoSubmitOnPlayerTick() { return 20; }

    private final TaskType type;
    private CompoundTask(Quest quest, TaskType type) { super(quest); this.type = type; }
    @Override public TaskType getType() { return type; }
    static void register(net.minecraftforge.event.RegistryEvent.Register<TaskType> event) {
        class Factory implements TaskType.Provider {
            final TaskType type = new TaskType(this);
            @Override public Task create(Quest quest) { return new CompoundTask(quest, type); }
        }
        TaskType type = new Factory().type;
        type.setRegistryName("questweft", "compound").setIcon(com.feed_the_beast.ftblib.lib.icon.Icon.getIcon("minecraft:comparator"));
        event.getRegistry().register(type);
    }
    @Override public TaskData createData(QuestData data) {
        return new TaskData<CompoundTask>(this, data) {
            @Override public void submitTask(EntityPlayerMP player, ItemStack stack) {
                if (isComplete() || quest.canRepeat || !quest.canStartTasks(data)) return;
                setProgress(condition.progress(id -> {
                    Task member = quest.chapter.file.getTask((int) id);
                    if (member == null || member instanceof CompoundTask || member.quest == quest) return -1;
                    return data.getTaskData(member).isComplete() ? 1 : 0;
                }));
            }
        };
    }

    @Override @SideOnly(Side.CLIENT)
    public void getConfig(ConfigGroup config) {
        super.getConfig(config);
        EditorDraft.attach(config, this);
        config.addString("members", () -> members, v -> configure(v, required), "")
                .setDisplayName(new TextComponentTranslation("questweft.members"));
        SearchPicker.add(config, "choose_member", () -> {
            java.util.Map<String, String> options = new java.util.TreeMap<>();
            for (Object object : quest.chapter.file.getAllObjects()) {
                if (!(object instanceof Task) || object instanceof CompoundTask) continue;
                Task member = (Task)object;
                if (member.quest != quest) options.put(member.getCodeString(), member.getUnformattedTitle());
            }
            return options;
        }, code -> configure(Compound.toggle(members, code), required));
        config.addInt("required", () -> required, v -> configure(members, v), 0, 0, 64)
                .setDisplayName(new TextComponentTranslation("questweft.required"));
    }

    @Override public void writeData(NBTTagCompound tag) {
        super.writeData(tag);
        tag.setString("members", members);
        tag.setInteger("required", required);
    }
    @Override public void readData(NBTTagCompound tag) {
        super.readData(tag);
        configure(tag.getString("members"), tag.getInteger("required"));
    }
    @Override public void writeNetData(DataOut out) {
        super.writeNetData(out);
        out.writeString(members);
        out.writeVarInt(required);
    }
    @Override public void readNetData(DataIn in) {
        super.readNetData(in);
        configure(in.readString(), in.readVarInt());
    }
}

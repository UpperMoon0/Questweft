package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.snbt.SNBTCompoundTag;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.PacketBuffer;

/** Inert until the next load with the adapter. Keep the original disk record off the wire. */
public final class StoredObjective extends Task {
    private final String type;
    private CompoundNBT original;
    private long maximum = 1;

    public StoredObjective(Quest quest, String type) {
        super(quest);
        this.type = type;
    }

    /** Only Questweft's shipped adapter namespaces own this fallback. */
    public static String provider(String type) {
        int colon = type.indexOf(':');
        if (colon < 1 || colon == type.length() - 1) return null;
        switch (type.substring(0, colon)) {
            case "questweft_create": return "Create";
            case "questweft_mekanism": return "Mekanism";
            case "questweft_ae2": return "AE2";
            case "questweft_refined_storage": return "Refined Storage";
            default: return null;
        }
    }

    @Override public TaskType getType() { return TaskTypes.CUSTOM; }
    @Override public boolean checkOnLogin() { return false; }
    @Override public long getMaxProgress() { return maximum; }

    @Override public void readData(CompoundNBT tag) {
        if (original != null) return;
        original = new SNBTCompoundTag();
        original.merge(tag);
        original.remove("id"); // The chapter writer supplies the live ID.
        super.readData(tag);
        title = restoreTitle(type);
        maximum = maximum(tag);
    }

    static String restoreTitle(String type) {
        if (type.startsWith("questweft_mekanism:fission_") || type.startsWith("questweft_mekanism:fusion_")
                || type.startsWith("questweft_mekanism:turbine_"))
            return "Restore Mekanism Generators, Mekanism and its Questweft add-on";
        return "Restore " + provider(type) + " and its Questweft add-on";
    }

    static long maximum(CompoundNBT tag) {
        // ProcessingTask always writes count, batches and sustain. Classify by the saved
        // schema so the core need not maintain a second registry of adapter operation IDs.
        if (tag.contains("count") || tag.contains("sustain") || tag.contains("batches")) {
            int sustain = tag.getInt("sustain");
            int batches = tag.contains("batches") ? tag.getInt("batches") : 1;
            return sustain > 0 ? sustain + 1L
                    : Math.max(1, Window.target(Math.max(1, tag.getLong("count")), batches));
        } else {
            return new Condition(tag.contains("threshold") ? tag.getLong("threshold") : 1,
                    tag.contains("comparison") ? Condition.Comparison.parse(tag.getString("comparison"))
                            : Condition.Comparison.MINIMUM, tag.getInt("duration")).maximum();
        }
    }

    @Override public void writeData(CompoundNBT tag) {
        // The chapter writer prepopulates both keys. Editor replies use an empty compound.
        if (!(tag instanceof SNBTCompoundTag) || !tag.contains("id") || !tag.contains("type")) {
            super.writeData(tag);
            return;
        }
        tag.merge(original);
        tag.putString("type", type); // Replace FTB's provisional "custom" type.
    }

    @Override public void writeNetData(PacketBuffer buffer) {
        // FTB 1605 CustomTask wire layout. Avoid CustomTaskEvent scripting on the server.
        super.writeNetData(buffer);
        buffer.writeVarInt(1);
        buffer.writeVarLong(maximum);
        buffer.writeBoolean(false);
    }
}

package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.CustomTask;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** FTB's custom task wire format, but keep the provider's original definition on disk. */
public final class MissingProviderTask extends CustomTask {
    private final ResourceLocation original;
    private CompoundTag definition;

    private MissingProviderTask(long id, Quest quest, ResourceLocation original) {
        super(id, quest);
        this.original = original;
    }

    public static MissingProviderTask forAdapter(long id, Quest quest, String type) {
        var key = ResourceLocation.tryParse(type);
        if (key == null) return null;
        return switch (key.getNamespace()) {
            case "questweft_refined_storage", "questweft_ae2", "questweft_create", "questweft_mekanism" ->
                    new MissingProviderTask(id, quest, key);
            default -> null;
        };
    }

    @Override public void readData(CompoundTag tag) {
        // The editor only sees a CustomTask. A subsequent edit must not replace the saved definition.
        if (definition != null) return;
        definition = tag.copy();
        definition.remove("id");
        definition.putString("type", original.toString());
        super.readData(tag);
        setRawTitle("Unavailable. Restore " + original.getNamespace() + " and its required mods.");
        setMaxProgress(limit(tag));
    }

    static long limit(CompoundTag tag) {
        if (tag.contains("count")) {
            int sustain = tag.getInt("sustain");
            if (sustain > 0) return sustain + 1L;
            return Math.max(1, Window.target(Math.max(1, tag.getLong("count")), tag.contains("batches") ? tag.getInt("batches") : 1));
        }
        if (!tag.contains("threshold") && !tag.contains("duration")) return Long.MAX_VALUE;
        var mode = tag.contains("comparison") ? Condition.Comparison.parse(tag.getString("comparison"))
                : Condition.Comparison.MINIMUM;
        return new Condition(tag.getLong("threshold"), mode, tag.getInt("duration")).maximum();
    }

    @Override public void writeData(CompoundTag tag) {
        // Quest.writeData sets the current id and "custom" first. Preserve the former, replace the latter.
        if (definition == null) throw new IllegalStateException("Missing definition for " + original);
        tag.merge(definition);
    }

    @Override public int autoSubmitOnPlayerTick() { return 0; }
    @Override public void submitTask(TeamData team, ServerPlayer player, ItemStack stack) {}
}

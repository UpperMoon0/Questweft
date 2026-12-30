package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import java.util.Set;

/** Keep the original task on disk. Clients receive only an inert FTB task. */
public final class UnavailableTask extends Task {
    private static final Set<String> ADAPTERS = Set.of("questweft_refined_storage", "questweft_create", "questweft_mekanism", "questweft_ae2");
    private static TaskType type;
    private CompoundTag saved = new CompoundTag();

    static void register() {
        // FTB synchronizes by type ID even when the client has more integrations.
        type = TaskTypes.register(ResourceLocation.parse("questweft:unavailable"), UnavailableTask::new,
                () -> Icon.getIcon("minecraft:item/barrier"));
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) disableCreation();
    }

    private static void disableCreation() {
        type.setGuiProvider((panel, quest, accept) -> {});
    }

    private static final java.util.Map<ResourceLocation, String> OPTIONAL = new java.util.HashMap<>();

    /** Declare an optional task's upstream even when that upstream is absent. */
    public static void optional(String id, String requiredMod) {
        var key = ResourceLocation.parse(id);
        if (!ADAPTERS.contains(key.getNamespace()) || requiredMod.isBlank()
                || OPTIONAL.putIfAbsent(key, requiredMod) != null) throw new IllegalArgumentException(id);
    }

    public static TaskType fallback(String id) {
        var key = ResourceLocation.tryParse(id);
        // The shared task is registered by the first installed storage adapter.
        if ("questweft:external_targets".equals(id) && !TaskTypes.TYPES.containsKey(key)) return type;
        if (key == null || !ADAPTERS.contains(key.getNamespace()) || TaskTypes.TYPES.containsKey(key)
                || ModList.get().isLoaded(key.getNamespace())
                && ModList.get().isLoaded(OPTIONAL.getOrDefault(key, key.getNamespace()))) return null;
        return type;
    }

    private UnavailableTask(long id, Quest quest) { super(id, quest); }

    @Override public void fillConfigGroup(dev.ftb.mods.ftblibrary.config.ConfigGroup group) {}
    @Override public TaskType getType() { return type; }
    @Override public boolean hideProgressNumbers() { return true; }
    @Override public long getMaxProgress() { return Long.MAX_VALUE; }
    @Override public void addMouseOverText(TooltipList list, TeamData team) {
        list.add(Component.translatable("questweft.restore_adapter"));
    }

    @Override public void readData(CompoundTag tag, HolderLookup.Provider provider) {
        super.readData(tag, provider);
        // An editor round trip of the inert client type must not replace the original.
        if (fallback(tag.getString("type")) != null) {
            saved = tag.copy();
            // FTB owns the identity and editable base fields.
            for (String field : java.util.List.of("id", "tags", "optional_task", "disable_toast"))
                saved.remove(field);
        }
    }

    @Override public void writeData(CompoundTag tag, HolderLookup.Provider provider) {
        super.writeData(tag, provider);
        tag.merge(saved);
    }
}

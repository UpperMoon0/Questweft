package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Display a native task editor with a transient quest in an isolated client run. */
@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class EditorFixture {
    private static int ticks;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null || ++ticks != 30) return;
        var file = new ClientQuestFile();
        var quest = new Quest(10001, new Chapter(10002, file, new ChapterGroup(10003, file)));
        var type = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items"));
        var task = type.createTask(10004, quest);
        CompoundTag config = new CompoundTag();
        config.putLong("threshold", 64);
        config.putString("filter", "minecraft:bread");
        config.putInt("duration", 1200);
        task.readData(config, net.minecraft.core.RegistryAccess.EMPTY);
        task.onEditButtonClicked(mc::stop, task.getAltTitle());
    }
}

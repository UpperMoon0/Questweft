package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class LoopbackClient {
    static boolean ready;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc = Minecraft.getInstance();
        if (!ClientQuestFile.exists()) return;
        var file = ClientQuestFile.getInstance();
        if (mc.player == null || mc.level == null || file == null || file.selfTeamData == null) return;
        var task = file.getTask(0x752100);
        if (task == null || mc.player.tickCount < 40) return;
        if (!ready) {
            if (Boolean.getBoolean("questweft.checkRecipes")) checkRecipes(task);
            Files.createFile(Loopback.ROOT.resolve(mc.getUser().getName() + ".ready"));
            ready = true;
        }
        if (Files.exists(Loopback.ROOT.resolve("hover"))) task.addMouseOverText(new TooltipList(), file.selfTeamData);
    }

    @SuppressWarnings("unchecked")
    private static void checkRecipes(dev.ftb.mods.ftbquests.quest.task.Task linked) {
        String recipe = "minecraft:iron_ingot_from_smelting_raw_iron";
        if (!RecipeChoices.labels.containsKey(recipe)) throw new AssertionError("Missing synced " + recipe);
        var type = dev.ftb.mods.ftbquests.quest.task.TaskTypes.TYPES.get(
                net.minecraft.resources.Identifier.parse("questweft:item_production"));
        var task = type.create(0x752387L, linked.getQuest());
        var group = new dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup("ftbquests");
        var fields = task.createSubGroup(group);
        task.fillConfigGroup(fields);
        var picker = (dev.ftb.mods.ftblibrary.client.config.editable.EditableEnum<String>) fields.getValues()
                .stream().filter(v -> v.getPath().endsWith(".choose_recipe")).findFirst().orElseThrow();
        picker.updateValue(recipe);
        group.save(true);
        if (!task.getAltTitle().getString().contains(recipe)) throw new AssertionError("Recipe selection lost");
        System.out.println("RECIPE_SYNC options=" + RecipeChoices.labels.size() + " selected=" + recipe);
    }
}

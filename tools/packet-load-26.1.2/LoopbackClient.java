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
            Files.createFile(Loopback.ROOT.resolve(mc.getUser().getName() + ".ready"));
            ready = true;
        }
        if (Files.exists(Loopback.ROOT.resolve("hover"))) task.addMouseOverText(new TooltipList(), file.selfTeamData);
    }
}

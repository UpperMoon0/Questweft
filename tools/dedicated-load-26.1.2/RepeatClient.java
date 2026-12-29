package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class RepeatClient {
    static int last = -1;
    static final Path dir = Path.of(System.getProperty("weft.control"));
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        var name = mc.getUser().getName();
        if (mc.player == null && mc.level == null) {
            if (last < 0 && !(mc.screen instanceof TitleScreen)) return;
            if (!Files.exists(dir.resolve("go-" + (last+1)))) return;
            last++;
            var addr = "127.0.0.1:25700";
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(addr),
                    new ServerData("Trial", addr, ServerData.Type.OTHER), false, null);
            System.out.println("CONNECT_TRIAL " + last);
        } else if (mc.player != null && mc.player.tickCount > 40 && ClientQuestFile.exists()) {
            var file = ClientQuestFile.getInstance();
            if (file.selfTeamData != null && file.getTask(51100) != null) {
                Path ready = dir.resolve(name + "-" + last);
                if (!Files.exists(ready)) Files.createFile(ready);
            }
        }
    }
}

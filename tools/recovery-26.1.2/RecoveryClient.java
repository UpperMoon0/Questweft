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
public final class RecoveryClient {
    static int last = -1, waitUntil;
    static final Path dir = Path.of(System.getProperty("weft.control"));
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        var name = mc.getUser().getName();
        if (mc.player == null && mc.level == null) {
            if (last < 0 && !(mc.screen instanceof TitleScreen)) return;
            if (!Files.exists(dir.resolve("go-" + (last+1)))) return;
            last++;
            var addr = "127.0.0.1:25701";
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(addr),
                    new ServerData("Trial", addr, ServerData.Type.OTHER), false, null);
            System.out.println("RECOVERY_CONNECT " + last);
        } else if (mc.player != null && mc.player.tickCount > 40 && ClientQuestFile.exists()) {
            var file = ClientQuestFile.getInstance();
            if (file.selfTeamData != null && file.getTask(0x751003L) != null) {
                Path ready = dir.resolve("ready-" + last);
                if (!Files.exists(ready)) {
                    System.out.println("RECOVERY_READY " + last + " " + name + " " + mc.player.getUUID());
                    Files.createFile(ready);
                    waitUntil = 0;
                }
                Path done = dir.resolve("done-" + last);
                Path expect = dir.resolve("expect-" + last);
                if (waitUntil == 0 && Files.exists(expect) && Files.size(expect) > 0) {
                    String command = Files.readString(expect);
                    mc.player.connection.sendCommand(command);
                    System.out.println("RECOVERY_REPLAY " + last + " " + command);
                    waitUntil = mc.player.tickCount + 40;
                }
                if (waitUntil > 0 && mc.player.tickCount >= waitUntil && !Files.exists(done)
                        && file.selfTeamData.getProgress(file.getTask(0x751003L)) == 3
                        && mc.player.getMainHandItem().is(net.minecraft.world.item.Items.BREAD)
                        && mc.player.getMainHandItem().getCount() == 5 && mc.player.totalExperience == 7) {
                    System.out.println("RECOVERY_VERIFIED " + last + " 5 bread, 3 progress, 7 XP");
                    Files.createFile(done);
                }
            }
        }
    }
}

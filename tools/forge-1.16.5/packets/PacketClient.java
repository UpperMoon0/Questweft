package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ConnectingScreen;
import net.minecraft.client.gui.screen.MainMenuScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.*;

@Mod.EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class PacketClient {
    private static final Path ROOT = Paths.get(System.getProperty("weft.root", "."));
    private static int run;
    private static boolean joining;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) throws Exception {
        String name = System.getProperty("weft.player");
        if (name == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (Files.exists(ROOT.resolve("stop"))) { mc.stop(); return; }
        if (joining) {
            if (mc.player != null && mc.level != null && ClientQuestFile.INSTANCE != null &&
                    ClientQuestFile.INSTANCE.getAllTasks().size() == (Boolean.getBoolean("weft.long") ? 19 : 18)) {
                Files.createFile(ROOT.resolve(name + "-" + run));
                joining = false;
            }
        } else if (mc.level == null && mc.screen != null && !mc.screen.getClass().equals(ConnectingScreen.class)
                && Files.exists(ROOT.resolve("ready-" + (run + 1)))) {
            run++;
            joining = true;
            mc.setScreen(new ConnectingScreen(new MainMenuScreen(), mc, "127.0.0.1", 25693));
        }
    }
}

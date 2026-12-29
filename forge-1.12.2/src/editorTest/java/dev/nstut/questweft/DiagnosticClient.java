package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.gui.Widget;
import com.feed_the_beast.ftbquests.client.ClientQuestFile;
import com.feed_the_beast.ftbquests.gui.tree.ButtonTask;
import com.feed_the_beast.ftbquests.gui.tree.GuiQuestTree;
import com.feed_the_beast.ftbquests.quest.task.Task;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Mouse;

@Mod.EventBusSubscriber(modid = "questweft", value = Side.CLIENT)
public final class DiagnosticClient {
    private static File root;
    private static int ticks, stage, stable;
    private static GuiQuestTree tree;
    private static final String[] EXPECT = {"Finish prerequisite", "Use your linker", "Visit the target", "Current: 0 items", "Access denied",
            "Current: 3 items", "Current: 8 items", "Current: 1 item", "Current: 8 items", "Last 20 ticks"};

    static void start() {
        root = new File(System.getProperty("questweft.diagnosticRoot"));
        if (!new File(root, "disposable-diagnostics").isFile()) throw new AssertionError("Disposable directory required");
        Minecraft mc = Minecraft.getMinecraft();
        mc.gameSettings.pauseOnLostFocus = false;
        mc.displayGuiScreen(new GuiConnecting(mc.currentScreen, mc, "127.0.0.1", 25585));
    }

    @SubscribeEvent public static void sample(TickEvent.ClientTickEvent event) throws Exception {
        if (root == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (++ticks > 1300) throw new AssertionError("Timed out at " + stage);
        if (mc.player == null || !ClientQuestFile.existsWithTeam()) return;
        ClientQuestFile file = ClientQuestFile.INSTANCE;
        Task task = file.getTask(0x654003);
        if (task == null) return;
        if (tree == null) {
            tree = file.questTreeGui;
            tree.openGui();
            tree.selectChapter(file.chapters.get(0));
            tree.viewQuest(task.quest);
            return;
        }
        boolean rival = mc.player.getName().equals("WeftB");
        boolean reconnect = new File(root, "reconnect").isFile() && !rival;
        if (tree.viewQuestPanel.panelTasks == null) return;
        for (Widget button : tree.viewQuestPanel.panelTasks.widgets) {
            if (!(button instanceof ButtonTask)) continue;
            boolean rate = stage == 9;
            if (((ButtonTask)button).task.id != (rate ? task.id + 3 : task.id)) continue;
            int scale = new ScaledResolution(mc).getScaleFactor();
            Mouse.setCursorPosition((button.getX() + button.width / 2) * scale,
                    mc.displayHeight - (button.getY() + button.height / 2) * scale);
            List<String> lines = new ArrayList<>();
            ((ButtonTask) button).addMouseOverText(lines);
            String text = net.minecraft.util.text.TextFormatting.getTextWithoutFormattingCodes(String.join(" | ", lines));
            if (ticks % 40 == 0) System.out.println("DIAG_POLL " + text);
            String expected = reconnect ? EXPECT[8] : rival ? EXPECT[1] : EXPECT[stage];
            if (!text.contains(expected)) { stable = 0; return; }
            if (++stable < 15) return;
            long progress = file.self.getTaskData(task).progress;
            if (rival && progress != 0 || stage == 7 && progress != 0) throw new AssertionError(text);
            if ((stage == 6 || stage == 8 || reconnect) && progress == 0) return;
            String label = mc.player.getName() + "-" + (reconnect ? "reconnect" : stage);
            System.out.println("DIAG_OK " + label + " progress=" + progress + " " + text);
            ScreenShotHelper.saveScreenshot(mc.gameDir, label + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (stage == 9 || rival || reconnect) {
                root = null;
                mc.shutdown();
            } else {
                new File(root, "step-" + stage++).createNewFile();
                stable = 0;
            }
            return;
        }
    }
}

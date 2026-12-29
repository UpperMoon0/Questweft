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
    private static int deliveries, duplicates;
    private static final String DELIVERY = "/questweft deliver 3 11330000-0000-4000-8000-000000000001";

    @SubscribeEvent public static void message(net.minecraftforge.client.event.ClientChatReceivedEvent event) {
        if (root != null && deliveries > 0 && event.getMessage().getUnformattedText()
                .equals("Existing operation. No new payment attempted.")) {
            System.out.println("DIAG_DUPLICATE_ACK " + (++duplicates));
        }
    }

    private static void deliver(Minecraft mc) {
        mc.player.sendChatMessage(DELIVERY);
        System.out.println("DIAG_SEND " + (++deliveries) + " " + DELIVERY);
    }
    private static final String[] EXPECT = {"Finish prerequisite", "Use your linker", "Visit the target", "Current: 0 items", "Access denied",
            "Current: 3 items", "Current: 8 items", "Current: 1 item", "Current: 8 items", "Last 20 ticks"};

    static void start() {
        root = new File(System.getProperty("questweft.diagnosticRoot"));
        if (!new File(root, "disposable-diagnostics").isFile()) throw new AssertionError("Disposable directory required");
        if (new File(root, "reopen").isFile()) stage = 13;
        Minecraft mc = Minecraft.getMinecraft();
        mc.gameSettings.pauseOnLostFocus = false;
        mc.displayGuiScreen(new GuiConnecting(mc.currentScreen, mc, "127.0.0.1", 25585));
    }

    @SubscribeEvent public static void sample(TickEvent.ClientTickEvent event) throws Exception {
        if (root == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (++ticks > 1300) throw new AssertionError("Timed out at " + stage);
        if (stage == 15 && deliveries == 2) {
            if (new File(root, "disconnected").isFile()) {
                stage = 16;
                mc.displayGuiScreen(new GuiConnecting(mc.currentScreen, mc, "127.0.0.1", 25585));
            }
            return;
        }
        if (mc.player == null || !ClientQuestFile.existsWithTeam()) return;
        ClientQuestFile file = ClientQuestFile.INSTANCE;
        Task task = file.getTask(0x654003);
        if (task == null) return;
        boolean repairs = new File(root, "repairs").isFile();
        if (repairs) {
            if (stage == 6 && deliveries == 0 && new File(root, "pay-now").isFile()) {
                if (mc.player.getHeldItemMainhand().getCount() != 8) return;
                deliver(mc);
                deliver(mc);
            }
            if (stage == 16) {
                if (deliveries == 2) deliver(mc);
                if (new File(root, "live-replayed").isFile() && duplicates == 2
                        && mc.player.getHeldItemMainhand().getCount() == 5 && mc.player.experienceTotal == 7) {
                    System.out.println("DIAG_OK live-replayed xp=7 bread=5");
                    root = null;
                    mc.shutdown();
                }
                return;
            }
            if (stage == 14 && deliveries == 2) {
                if (new File(root, "complete").isFile() && duplicates == 1) {
                    stage = 15;
                    tree = null;
                    mc.world.sendQuittingDisconnectingPacket();
                    mc.loadWorld(null);
                    mc.displayGuiScreen(new net.minecraft.client.gui.GuiMainMenu());
                }
                return;
            }
            if (stage == 14) {
                if (new File(root, "complete").isFile()) {
                    root = null;
                    mc.shutdown();
                }
                return;
            }
            for (int i = 0; i < 5; i++) {
                net.minecraft.nbt.NBTTagCompound sent = new net.minecraft.nbt.NBTTagCompound();
                file.getTask(task.id + i).writeData(sent);
                if (!sent.equals(net.minecraft.nbt.CompressedStreamTools.read(new File(root, i + ".nbt"))))
                    throw new AssertionError("Editor mismatch " + i + " " + sent);
            }
            task = file.getTask(task.id + new int[]{0, 5, 6, 1, 2, 3, 4}[stage / 2]);
        }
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
            boolean rate = !repairs && stage == 9;
            if (((ButtonTask)button).task.id != (rate ? task.id + 3 : task.id)) continue;
            int scale = new ScaledResolution(mc).getScaleFactor();
            Mouse.setCursorPosition((button.getX() + button.width / 2) * scale,
                    mc.displayHeight - (button.getY() + button.height / 2) * scale);
            List<String> lines = new ArrayList<>();
            ((ButtonTask) button).addMouseOverText(lines);
            String text = net.minecraft.util.text.TextFormatting.getTextWithoutFormattingCodes(String.join(" | ", lines));
            if (ticks % 40 == 0) System.out.println("DIAG_POLL " + text);
            String expected;
            if (repairs) expected = new String[]{"Current: 63 items", "Current: 65 items", "Grid offline",
                    "Current: 1 online", "Check the frame", "Current: 1", "Current: 0 RPM", "Current: 16 RPM",
                    "Current: 0 active", "Current: 1 active", "Current: 0 items", "Current: 192 items",
                    "Current: 0 disks", "Current: 3 disks"}[stage];
            else expected = reconnect ? EXPECT[8] : rival ? EXPECT[1] : EXPECT[stage];
            if (!text.contains(expected)) { stable = 0; return; }
            if (++stable < 15) return;
            long progress = file.self.getTaskData(task).progress;
            if (!repairs && (rival || stage == 7) && progress != 0) throw new AssertionError(text);
            if (!repairs && (stage == 6 || stage == 8 || reconnect) && progress == 0) return;
            if (repairs && (stage % 2 == 1) != (progress > 0)) return;
            String label = mc.player.getName() + "-" + (reconnect ? "reconnect" : stage);
            if (repairs) label = (new File(root, "reopen").isFile() ? "reopened-" : "repair-") + stage;
            System.out.println("DIAG_OK " + label + " progress=" + progress + " " + text);
            ScreenShotHelper.saveScreenshot(mc.gameDir, label + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            if (!repairs && (stage == 9 || rival || reconnect)) {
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

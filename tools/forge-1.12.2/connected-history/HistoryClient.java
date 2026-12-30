package dev.nstut.questweft;

import com.feed_the_beast.ftbquests.client.ClientQuestFile;
import com.feed_the_beast.ftbquests.net.MessageClaimReward;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid="questweft", value=Side.CLIENT)
public final class HistoryClient {
    static final File ROOT = new File(System.getProperty("questweft.diagnosticRoot"));
    static final String LIST = "/questweft receipts";
    static final String OLD = "/questweft deliver 3 8b04d5e3-775d-398e-b845-5efc5ca404d5";
    static final String NEXT = "/questweft deliver 3 12340000-0000-4000-8000-000000000009";
    static final int TASK = 0x751003;
    static int phase, tick, since, total, count, pages, duplicate;
    static boolean waiting, refused, denied, voided, reconciled;
    static final String VOID = LIST + " 71120000-0000-4000-8000-000000000014 void";
    static String cursor;
    static boolean has(String file) { return new File(ROOT, file).isFile(); }
    static void mark(String file) throws Exception { new File(ROOT, file).createNewFile(); }
    static void step(int n) { phase = n; since = tick; }
    static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    @SubscribeEvent public static void chat(ClientChatReceivedEvent e) {
        String s = e.getMessage().getUnformattedText();
        System.out.println("HISTORY_CHAT " + s);
        if (s.startsWith("Payment and reward checks are starting.")) { waiting = false; refused = true; }
        if (s.startsWith("Recorded 71120000-0000-4000-8000-000000000014 as VOID")) voided = true;
        if (s.contains("No open receipt for this operation.")) reconciled = true;
        if (s.startsWith("PENDING ")) { count++; total++; }
        if (s.contains(" open hand-in receipts")) {
            check(s.equals("45 open hand-in receipts"), "wrong count");
            check(count == (pages == 2 ? 5 : 20), "wrong page size " + count);
            System.out.println("HISTORY_PAGE " + (++pages) + " count=" + count);
            count = 0;
        }
        if (s.startsWith("Next page: ")) cursor = s.substring("Next page: ".length());
        if (s.contains("permission") || s.contains("commands.generic.permission")) denied = true;
        if (s.startsWith("Existing operation.")) duplicate++;
    }
    static void send(String text) {
        System.out.println("HISTORY_SEND " + text);
        Minecraft.getMinecraft().player.sendChatMessage(text);
    }
    static void claim() {
        System.out.println("HISTORY_CLAIM reward=" + (TASK + 1));
        new MessageClaimReward(TASK + 1, false).sendToServer();
    }
    @SubscribeEvent public static void run(TickEvent.ClientTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || !has("history")) return;
        Minecraft mc = Minecraft.getMinecraft();
        String name = mc.getSession().getUsername();
        boolean owner = name.equals("WeftA");
        check(owner || name.equals("WeftB"), "offline names");
        check(++tick < 13000, "timeout " + phase);
        if (phase == 0 && mc.currentScreen instanceof GuiMainMenu) {
            mc.gameSettings.pauseOnLostFocus = false;
            mark(name + ".ready");
            if (has("connect")) {
                step(1);
                mc.displayGuiScreen(new GuiConnecting(mc.currentScreen, mc, "127.0.0.1", 25772));
            }
            return;
        }
        if (mc.player == null || !ClientQuestFile.existsWithTeam()) return;
        ClientQuestFile file = ClientQuestFile.INSTANCE;
        if (file.getTask(TASK) == null) return;
        long progress = file.self.getTaskData(file.getTask(TASK)).progress;
        int xp = mc.player.experienceTotal, bread = mc.player.getHeldItemMainhand().getCount();
        if (phase == 1) {
            System.out.println("HISTORY_JOIN " + name + " uuid=" + mc.player.getUniqueID() + " progress=" + progress);
            mark(name + ".joined");
            send(LIST);
            waiting = true;
            step(2);
            return;
        }
        if (!owner) {
            check(progress == 0 && xp == 0 && bread == 0 && total == 0, "rival changed");
            if (denied && has("success") && phase != 99) {
                System.out.println("HISTORY_PASS rival denied progress=0 xp=0");
                mark("rival");
                step(99);
            }
        } else if (phase == 2) {
            if (!waiting && pages == 0 && tick - since >= 20) { send(LIST); waiting = true; since = tick; }
            if (cursor != null && tick - since >= 6) { send(cursor); cursor = null; since = tick; }
            if (pages == 3 && has("WeftB.joined")) {
                check(total == 45 && progress == 3 && bread == 5 && xp == 0, "seed");
                System.out.println("HISTORY_READY total=" + total + " refusedBeforeReady=" + refused);
                send(VOID);
                send(VOID);
                step(7);
            }
        } else if (phase == 7 && voided && reconciled) {
                send("/tp WeftA 0 101 0");
                send(OLD);
                step(3);
        } else if (phase == 3 && duplicate == 1 && tick - since >= 20) {
            check(progress == 3 && bread == 5 && xp == 0, "old payment replay");
            claim();
            step(4);
        } else if (phase == 4 && xp == 7 && progress == 0) {
            check(bread == 5, "claim inventory");
            send(NEXT);
            step(5);
        } else if (phase == 5 && bread == 2 && progress == 3) {
            check(xp == 7, "duplicate XP");
            send(NEXT);
            claim();
            claim();
            step(6);
        } else if (phase == 6 && duplicate == 2 && xp == 14 && progress == 0 && tick - since > 20) {
            check(bread == 2, "second inventory");
            System.out.println("HISTORY_PASS owner progress=0 xp=14 bread=2 duplicate=2");
            mark("success");
            step(99);
        }
        if (phase == 99 && has("rival")) mc.shutdown();
    }
}

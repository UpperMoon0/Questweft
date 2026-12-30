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
    static final int TASK = 0x751003;
    static int phase, tick, since;
    static boolean has(String file) { return new File(ROOT, file).isFile(); }
    static void mark(String file) throws Exception { new File(ROOT, file).createNewFile(); }
    static void step(int n) { phase = n; since = tick; }
    static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    @SubscribeEvent public static void chat(ClientChatReceivedEvent e) {
        String s = e.getMessage().getUnformattedText();
        System.out.println("HISTORY_CHAT " + s);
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
                mc.displayGuiScreen(new GuiConnecting(mc.currentScreen, mc, "127.0.0.1", 25778));
            }
            return;
        }
        if (mc.player == null || !ClientQuestFile.existsWithTeam()) return;
        ClientQuestFile file = ClientQuestFile.INSTANCE;
        if (file.getTask(TASK) == null) return;
        long progress = file.self.getTaskData(file.getTask(TASK)).progress;
        int xp = mc.player.experienceTotal, bread = mc.player.getHeldItemMainhand().getCount();
        String other=owner?"WeftB":"WeftA";
        if (phase==1 && progress==3 && tick-since>32) {
            check(xp==0,"starting experience");
            mark(name+".joined");
            step(2);
        } else if (phase==2 && has(other+".joined")) {
            if(owner) {
                send("/tp WeftA 0 101 0");
                send("/tp WeftB 0 101 0");
                send("/give WeftB minecraft:bread 5");
            }
            step(3);
        } else if (phase==3 && bread==5 && tick-since>25) {
            mark(name+".first");
            step(4);
        } else if (phase==4 && has(other+".first")) {
            claim();
            claim();
            step(5);
        } else if (phase==5 && progress==0 && tick-since>40) {
            check(bread==5,"initial inventory");
            System.out.println("RACE initial "+name+" xp="+xp);
            mark(name+".pay");
            step(6);
        } else if (phase==6 && has(other+".pay")) {
            String command="/questweft deliver 3 12340000-0000-4000-8000-00000000000"+(owner?"1":"2");
            System.out.println("RACE payment "+name+" ms="+System.currentTimeMillis());
            send(command);
            send(command);
            step(7);
        } else if (phase==7 && progress==3 && tick-since>45) {
            check(bread==5 || bread==2,"payment total");
            mark(name+".last");
            step(8);
        } else if (phase==8 && has(other+".last")) {
            System.out.println("RACE claim "+name+" ms="+System.currentTimeMillis());
            claim();
            claim();
            step(9);
        } else if (phase==9 && progress==0 && tick-since>45) {
            System.out.println("HISTORY_PASS "+name+" bread="+bread+" xp="+xp+" progress="+progress);
            mark(name+".done");
            step(99);
        }
        if (phase==99 && has(other+".done")) mc.shutdown();
    }
}

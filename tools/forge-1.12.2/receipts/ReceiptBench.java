package dev.nstut.questweft;

import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import com.feed_the_beast.ftbquests.quest.reward.Reward;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import com.mojang.authlib.GameProfile;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.UUID;
import net.minecraft.init.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import static dev.nstut.questweft.RepeatServer.*;

@Mod(modid="qwreceiptbench", version="0.0.1", dependencies="required-after:qwrepeat")
@Mod.EventBusSubscriber(modid="qwreceiptbench")
public final class ReceiptBench {
    private static int ticks;
    private static boolean observed, ready;
    private static final ThreadMXBean CPU = ManagementFactory.getThreadMXBean();
    private static long start, cpu;

    private static void begin() {
        cpu = CPU.getCurrentThreadCpuTime();
        start = System.nanoTime();
    }

    private static void report(String action) {
        long elapsed = System.nanoTime() - start;
        long cost = CPU.getCurrentThreadCpuTime() - cpu;
        System.out.println("BENCH_TIME action=" + action + " elapsed_ns=" + elapsed + " cpu_ns=" + cost);
    }

    private static void lookups(MinecraftServer server, ServerQuestData team, FakePlayer payer) throws Exception {
        HandInJournal index = HandIns.journal(server);
        check(index.indexedPending() == 0, "unexpected blocked receipt");
        UUID teamId = HandIns.teamId(team), member = payer.getUniqueID();
        begin();
        UUID conflict = index.conflict(REWARD, teamId, member);
        report("first_lookup");
        check(conflict == null, "blocked reward");
        long[] times = new long[10000];
        begin();
        for (int i = 0; i < times.length; i++) {
            long t = System.nanoTime();
            conflict = index.conflict(i % 2 == 0 ? REWARD : TASK, teamId, member);
            times[i] = System.nanoTime() - t;
            check(conflict == null, "blocked order");
        }
        report("10000_lookups");
        java.util.Arrays.sort(times);
        System.out.println("BENCH_LOOKUP pending=0 p50_ns=" + times[5000] + " p99_ns=" + times[9900]
                + " max_ns=" + times[9999]);
    }

    @SubscribeEvent public static void test(TickEvent.ServerTickEvent e) throws Exception {
        if (e.phase != TickEvent.Phase.END || !new File("benchmark").isFile()) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        check(server.isDedicatedServer() && !server.isServerInOnlineMode()
                && server.getPlayerList().getPlayers().isEmpty(), "dedicated offline only");
        if (++ticks == 1) System.out.println("BENCH_READY uptime_ms=" + ManagementFactory.getRuntimeMXBean().getUptime());
        if (ready) return;
        HandInJournal index = HandIns.journal(server);
        if (index.preparing()) {
            if (!observed) {
                begin();
                try {
                    index.conflict(REWARD, new UUID(0, 31), id("OfflinePlayer:WeftA"));
                    check(!index.preparing(), "unsafe partial index");
                } catch (HandInJournal.Preparing expected) {
                    report("blocked_during_prepare");
                    observed = true;
                }
            }
            return;
        }
        if (ticks < 20) return;
        ready = true;
        System.out.println("BENCH_QUERY tick=" + ticks + " uptime_ms="
                + ManagementFactory.getRuntimeMXBean().getUptime() + " refusedBeforeReady=" + observed);
        WorldServer level = server.getWorld(0);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        ServerQuestData team = file.getData("alpha");
        FakePlayer payer = new FakePlayer(level, new GameProfile(id("OfflinePlayer:WeftA"), "WeftA"));
        check(level.getSaveHandler().getPlayerNBTManager().readPlayerData(payer) != null, "player missing");
        level.getChunk(new BlockPos(0, 100, 0));
        Reward reward = file.getReward(REWARD);
        check(file.getData(payer) == team && reward.quest.canRepeat && reward.quest.isComplete(team), "initial order");
        check(payer.getHeldItemMainhand().getItem() == Items.BREAD && payer.getHeldItemMainhand().getCount() == 5
                && payer.experienceTotal == 0, "initial inventory");
        if (Boolean.getBoolean("probe")) lookups(server, team, payer);
        begin();
        team.claimReward(payer, reward, false);
        report("first_native_xp");
        check(payer.experienceTotal == 7 && team.getTaskData(file.getTask(TASK)).progress == 0, "initial reset");
        begin();
        int result = server.getCommandManager().executeCommand(server, "questweft receipts");
        report("first_operator_listing");
        check(result == 1 && index.after(null, 21).isEmpty() && index.openCount() == 0, "receipt listing");
        UUID operation = id("second");
        begin();
        boolean paid = Questweft.deliver(server, payer, team.getTeamUID(), 3, operation);
        report("first_hand_in");
        check(paid && team.getTaskData(file.getTask(TASK)).progress == 3, "delivery");
        begin();
        team.claimReward(payer, reward, false);
        report("second_native_xp");
        check(HandIns.resume(server, payer, team, id("first")) && HandIns.resume(server, payer, team, operation), "replay");
        team.claimReward(payer, reward, false);
        check(payer.getHeldItemMainhand().getCount() == 2 && payer.experienceTotal == 14
                && team.getTaskData(file.getTask(TASK)).progress == 0, "payout");
        check(HandIns.journal(server).read(operation).stage() == HandInJournal.Stage.SETTLED, "receipt");
        System.out.println("BENCH_PASS bread=2 xp=14 progress=0");
        server.initiateShutdown();
    }
}

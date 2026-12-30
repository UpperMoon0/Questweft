package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.EnumTristate;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.reward.*;
import com.feed_the_beast.ftbquests.quest.task.CheckmarkTask;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import com.mojang.authlib.GameProfile;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Exercise the real native claim callback in a marked disposable server across JVM restarts. */
@Mod(modid="qwdamage", version="0.0.1", dependencies="required-after:questweft;required-after:qwdiagnostic")
@Mod.EventBusSubscriber(modid="qwdamage")
public final class DamageServer {
    private static final int TASK = 0x763103, REWARD = TASK + 1;
    private static final UUID OP = UUID.nameUUIDFromBytes("truncated-legacy".getBytes(StandardCharsets.UTF_8));
    private static int ticks;

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }

    private static void seed(ServerQuestFile file, ServerQuestData team, HandInJournal journal) throws Exception {
        Chapter chapter = new Chapter(file);
        chapter.id = TASK - 2;
        Quest quest = new Quest(chapter);
        quest.id = TASK - 1;
        CheckmarkTask task = new CheckmarkTask(quest);
        task.id = TASK;
        XPReward xp = new XPReward(quest);
        xp.id = REWARD;
        xp.team = EnumTristate.FALSE;
        xp.autoclaim = RewardAutoClaim.DISABLED;
        xp.xp = 7;
        file.chapters.add(chapter);
        chapter.quests.add(quest);
        quest.tasks.add(task);
        quest.rewards.add(xp);
        file.refreshIDMap();
        for (ServerQuestData data : file.getAllData()) data.createTaskData(task);
        team.getTaskData(task).setProgress(task.getMaxProgress());
        file.saveNow();
        HandIns.saveTeam(team);
        // A cancelled offer for a different team, quest and task.
        check(journal.begin(new HandInJournal.Request(OP, null, HandIns.teamId(file.getData("rival")),
                0x751002, 0x751003, "minecraft:bread", 3, 0)), "seed");
        check(journal.advance(OP, HandInJournal.Stage.PENDING, HandInJournal.Stage.VOID), "void");
    }

    @SubscribeEvent public static void run(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || ++ticks != 10 || !new File("damage-trial").isFile()) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        check(server.isDedicatedServer() && !server.isServerInOnlineMode()
                && server.getPlayerList().getPlayers().isEmpty(), "offline dedicated server only");
        String phase = System.getProperty("damage.phase");
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        ServerQuestData team = file.getData("alpha");
        HandInJournal journal = HandIns.journal(server);
        if ("seed".equals(phase)) seed(file, team, journal);
        StringBuilder feedback = new StringBuilder();
        UUID player = UUID.nameUUIDFromBytes("OfflinePlayer:WeftA".getBytes(StandardCharsets.UTF_8));
        FakePlayer claimant = new FakePlayer(server.getWorld(0), new GameProfile(player, "WeftA")) {
            @Override public void sendMessage(ITextComponent text) {
                feedback.append(text.getUnformattedText()).append(" | ");
            }
        };
        Reward reward = file.getReward(REWARD);
        check(file.getData(claimant) == team && !reward.isTeamReward() && reward.quest.isComplete(team)
                && file.getTask(TASK) instanceof CheckmarkTask, "unrelated completed checkbox");
        check(!team.isRewardClaimed(player, reward), "unexpected prior claim");
        if ("broken".equals(phase)) {
            check(OP.equals(journal.failureOperation()), "missing index failure");
            team.claimReward(claimant, reward, false);
            check(!team.isRewardClaimed(player, reward) && claimant.experienceTotal == 0, "reward mutated");
            check(feedback.toString().contains(OP.toString()) && feedback.toString().contains("operator"), "silent refusal");
        } else if ("restored".equals(phase)) {
            check(journal.failureOperation() == null && journal.read(OP).stage() == HandInJournal.Stage.VOID, "rebuild");
            team.claimReward(claimant, reward, false);
            team.claimReward(claimant, reward, false);
            check(team.isRewardClaimed(player, reward) && claimant.experienceTotal == 7, "claim once");
        }
        System.out.println("DAMAGE_PASS " + phase + " receipt=" + OP + " xp=" + claimant.experienceTotal
                + " claimed=" + team.isRewardClaimed(player, reward) + " feedback=" + feedback);
        server.initiateShutdown();
    }
}

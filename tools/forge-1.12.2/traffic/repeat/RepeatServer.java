package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.EnumTristate;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.reward.*;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import com.mojang.authlib.GameProfile;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod(modid="qwrepeat", version="0.0.1", dependencies="required-after:questweft;required-after:qwdiagnostic")
@Mod.EventBusSubscriber(modid="qwrepeat")
public final class RepeatServer {
    static final int TASK = 0x751003, REWARD = TASK + 1;
    static int tick;
    static final boolean AUTO = Boolean.getBoolean("automatic");

    static final class Member extends EntityPlayerMP {
        Member(WorldServer level) {
            super(level.getMinecraftServer(), level, new GameProfile(id("OfflinePlayer:WeftA"), "WeftA"),
                    new PlayerInteractionManager(level));
        }
        @Override public void sendMessage(net.minecraft.util.text.ITextComponent text) {}
    }

    static UUID id(String text) { return UUID.nameUUIDFromBytes(text.getBytes(StandardCharsets.UTF_8)); }
    static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    static void setup(ServerQuestFile file) {
        Chapter chapter = new Chapter(file);
        chapter.id = TASK - 2;
        Quest quest = new Quest(chapter);
        quest.id = TASK - 1;
        quest.canRepeat = true;
        ProcessingTask task = (ProcessingTask)TaskType.createTask(quest, "questweft:hand_in");
        task.id = TASK;
        net.minecraft.nbt.NBTTagCompound config = new net.minecraft.nbt.NBTTagCompound();
        config.setString("output", "minecraft:bread");
        config.setLong("count", 3);
        task.readData(config);
        XPReward xp = new XPReward(quest);
        xp.id = REWARD;
        xp.team = EnumTristate.TRUE;
        xp.autoclaim = AUTO ? RewardAutoClaim.NO_TOAST : RewardAutoClaim.DISABLED;
        xp.xp = 7;
        file.chapters.add(chapter);
        chapter.quests.add(quest);
        quest.tasks.add(task);
        quest.rewards.add(xp);
        file.refreshIDMap();
        for (ServerQuestData data : file.getAllData()) data.createTaskData(task);
        file.saveNow();
    }

    static void state(MinecraftServer server, EntityPlayerMP payer, ServerQuestData team, int bread, int progress, int xp) throws Exception {
        long units = team.getTaskData(ServerQuestFile.INSTANCE.getTask(TASK)).progress;
        int open = HandIns.journal(server).open().size();
        System.out.println("REPEAT_STATE tick=" + tick + " bread=" + payer.getHeldItemMainhand().getCount()
                + " progress=" + units + " xp=" + payer.experienceTotal + " open=" + open);
        check(payer.getHeldItemMainhand().getCount() == bread && units == progress
                && payer.experienceTotal == xp && open == 0, "state mismatch");
    }

    @SubscribeEvent public static void test(TickEvent.ServerTickEvent e) throws Exception {
        if (e.phase != TickEvent.Phase.END || !new File("repeat").isFile()) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        check(server.isDedicatedServer() && !server.isServerInOnlineMode()
                && server.getPlayerList().getPlayers().isEmpty(), "offline dedicated server required");
        int phase = Integer.getInteger("round");
        if (++tick != (phase == 1 ? 1 : 81)) return;
        WorldServer level = server.getWorld(0);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (phase == 1) setup(file);
        ServerQuestData team = file.getData("alpha");
        EntityPlayerMP payer = AUTO ? new Member(level) : new FakePlayer(level, new GameProfile(id("OfflinePlayer:WeftA"), "WeftA"));
        if (AUTO) com.feed_the_beast.ftblib.lib.data.Universe.get().getPlayer(payer.getUniqueID()).tempPlayer = payer;
        check(file.getData(payer) == team, "team");
        BlockPos pos = new BlockPos(0,100,0);
        level.getChunk(pos);
        Reward reward = file.getReward(REWARD);
        check(reward.quest.canRepeat, "repeat flag");
        UUID a = id("first"), b = id("second");
        if (phase == 1) {
            level.setBlockState(pos, Blocks.CHEST.getDefaultState());
            check(Bindings.of(server).bind(team.getTeamUID(), level.getTileEntity(pos), true), "terminal");
            payer.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
            check(Questweft.deliver(server, payer, team.getTeamUID(), 3, a), "first payment");
            state(server, payer, team, 5, AUTO ? 0 : 3, AUTO ? 7 : 0);
        } else {
            check(level.getSaveHandler().getPlayerNBTManager().readPlayerData(payer) != null, "player missing");
            check(HandIns.resume(server, payer, team, a), "first replay");
            if (phase == 2) {
                state(server, payer, team, 5, AUTO ? 0 : 3, AUTO ? 7 : 0);
                if (!AUTO) check(!Questweft.deliver(server, payer, team.getTeamUID(), 3, id("premature")), "before claim");
                team.claimReward(payer, reward, false);
                team.claimReward(payer, reward, false);
                state(server, payer, team, 5, 0, 7);
                check(Questweft.deliver(server, payer, team.getTeamUID(), 3, b), "same-tick repeat");
                state(server, payer, team, 2, AUTO ? 0 : 3, AUTO ? 14 : 7);
                team.claimReward(payer, reward, false);
            }
            check(HandIns.resume(server, payer, team, b), "second replay");
            team.claimReward(payer, reward, false);
            state(server, payer, team, 2, 0, 14);
        }
        check(!team.isRewardClaimed(payer.getUniqueID(), reward), "stale claim");
        HandIns.savePlayer(server, payer);
        System.out.println("REPEAT_PASS phase=" + phase + " auto=" + AUTO);
        server.initiateShutdown();
    }
}

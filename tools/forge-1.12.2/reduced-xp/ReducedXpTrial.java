package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.EnumTristate;
import com.feed_the_beast.ftblib.lib.util.NBTUtils;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.reward.*;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import com.mojang.authlib.GameProfile;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Only for the marked, disposable, loopback fixture. */
@Mod(modid="qwreducedxp", name="Reduced XP trial", version="0.0.1", dependencies="required-after:questweft")
@Mod.EventBusSubscriber(modid="qwreducedxp")
public final class ReducedXpTrial {
    static final int ORDER = 0x751003, FIRST = ORDER + 1;
    static final BlockPos POS = new BlockPos(4096, 100, 4096);
    static final int ROUND = Integer.getInteger("round", 0);
    static int tick;
    static boolean enabled;
    static FakePlayer a, c;
    static ServerQuestData team;
    static UUID id(String s) { return UUID.nameUUIDFromBytes(s.getBytes(StandardCharsets.UTF_8)); }
    static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    @Mod.EventHandler public void prepare(FMLServerAboutToStartEvent event) {
        if (!new File("repeat-trial").isFile()) return;
        MinecraftServer server = event.getServer();
        check(server.isDedicatedServer() && !server.isServerInOnlineMode() && "world".equals(server.getFolderName()), "offline only");
        if (ROUND == 1) {
            check(!new File("world/level.dat").exists(), "fresh worlds only");
            seed("alpha", 31, "WeftA");
            seed("alpha", 31, "WeftC");
        } else check(ROUND == 2 && new File("world/level.dat").exists(), "expected saved world");
        enabled = true;
    }
    private static void seed(String team, int number, String name) {
        File root = new File("world/data/ftb_lib");
        new File(root, "teams").mkdirs();
        new File(root, "players").mkdirs();
        NBTTagCompound group = new NBTTagCompound();
        group.setString("ID", team);
        group.setShort("UID", (short) number);
        group.setString("Type", "server");
        NBTUtils.writeNBT(new File(root, "teams/" + team + ".dat"), group);
        NBTTagCompound member = new NBTTagCompound();
        member.setString("Name", name);
        member.setString("UUID", id("OfflinePlayer:" + name).toString());
        member.setString("TeamID", team);
        NBTUtils.writeNBT(new File(root, "players/" + name.toLowerCase(Locale.ROOT) + ".dat"), member);
    }
    static void setup(ServerQuestFile file) {
        Chapter chapter = new Chapter(file);
        chapter.id = ORDER - 2;
        file.chapters.add(chapter);
        Quest quest = new Quest(chapter);
        quest.id = ORDER - 1;
        quest.canRepeat = true;
        chapter.quests.add(quest);
        Task task = TaskType.createTask(quest, "questweft:hand_in");
        task.id = ORDER;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("output", "minecraft:bread");
        tag.setLong("count", 3);
        task.readData(tag);
        quest.tasks.add(task);
        XPReward xp = new XPReward(quest);
        xp.id = FIRST;
        xp.team = EnumTristate.TRUE;
        xp.autoclaim = RewardAutoClaim.DISABLED;
        xp.xp = 7;
        quest.rewards.add(xp);
        for (ServerQuestData data : file.getAllData()) data.createTaskData(task);
        file.refreshIDMap();
        file.saveNow();
    }
    static String message;
    static FakePlayer player(WorldServer world, String name) {
        FakePlayer p = new FakePlayer(world, new GameProfile(id("OfflinePlayer:" + name), name)) {
            @Override public void addExperience(int points) {
                super.addExperience("WeftA".equals(name) ? points - 2 : points);
            }
            @Override public void sendMessage(net.minecraft.util.text.ITextComponent text) {
                message = text.getUnformattedText();
            }
        };
        check(ServerQuestFile.INSTANCE.getData(p) == team, "team");
        if (ROUND == 1) p.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.BREAD, 6));
        else check(world.getSaveHandler().getPlayerNBTManager().readPlayerData(p) != null, "player");
        return p;
    }
    static long progress() { return team.getTaskData(ServerQuestFile.INSTANCE.getTask(ORDER)).progress; }
    static void state(String phase) {
        System.out.println("XPREPEAT_STATE " + phase + " round=" + ROUND + " progress=" + progress()
                + " xp=" + a.experienceTotal + "," + c.experienceTotal
                + " bread=" + a.getHeldItemMainhand().getCount() + "," + c.getHeldItemMainhand().getCount());
        check(progress() == 0 && a.experienceTotal == 5 && c.experienceTotal == 0, "reset with reduced XP");
        check(a.getHeldItemMainhand().getCount() == 3 && c.getHeldItemMainhand().getCount() == 6, "inventory");
    }
    @SubscribeEvent public static void test(TickEvent.ServerTickEvent event) throws Exception {
        if (!enabled || event.phase != TickEvent.Phase.END || ++tick != 21) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        check(server.getPlayerList().getPlayers().isEmpty(), "unexpected client");
        if (ROUND == 1) setup(file);
        team = file.getData("alpha");
        a = player(world, "WeftA");
        c = player(world, "WeftC");
        Reward first = file.getReward(FIRST);
        world.getChunk(POS);
        if (ROUND == 1) {
            world.setBlockState(POS, Blocks.CHEST.getDefaultState());
            TileEntity source = world.getTileEntity(POS);
            check(Bindings.of(server).bind(team.getTeamUID(), source, true), "link");
            check(Questweft.deliver(server, a, team.getTeamUID(), 3, id("first")) && progress() == 3, "order");
            team.claimReward(a, first, false);
        }
        check(world.getTileEntity(POS) != null && Bindings.of(server).terminal(team.getTeamUID()) == world.getTileEntity(POS), "binding");
        state(ROUND == 1 ? "claim" : "restart");
        check(!team.isRewardClaimed(a.getUniqueID(), first), "expected native reset");
        HandInJournal journal = HandIns.journal(server);
        check(journal.openCount() == 1, "receipt count");
        HandInJournal.Entry entry = journal.open().get(0);
        HandInJournal.Request xp = entry.request();
        check(entry.stage() == HandInJournal.Stage.PENDING && "shared_xp".equals(xp.item())
                && xp.amount() == 7 && xp.quest() == ORDER - 1 && xp.task() == FIRST, "pending manual XP");
        team.claimReward(c, first, false);
        for (FakePlayer who : new FakePlayer[]{c, a}) {
            UUID operation = id("retry-" + ROUND + who.getUniqueID());
            message = "";
            boolean accepted = Questweft.deliver(server, who, team.getTeamUID(), 3, operation);
            System.out.println("XPREPEAT_RETRY " + who.getName() + " accepted=" + accepted
                    + " receipt=" + (journal.read(operation) != null) + " feedback=" + message);
            state("retry");
            check(!accepted && journal.read(operation) == null && message.contains(xp.operation().toString()), "retry");
        }
        check(journal.openCount() == 1 && entry.equals(journal.read(xp.operation())), "pending claim changed");
        HandIns.savePlayer(server, a);
        HandIns.savePlayer(server, c);
        HandIns.saveTeam(team);
        System.out.println("XPREPEAT_PASS round=" + ROUND + " outstanding=" + xp.operation());
        server.initiateShutdown();
    }
}

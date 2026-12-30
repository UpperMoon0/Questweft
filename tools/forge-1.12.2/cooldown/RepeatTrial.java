package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.EnumTristate;
import com.feed_the_beast.ftblib.lib.util.NBTUtils;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.reward.*;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import com.mojang.authlib.GameProfile;
import dev.nstut.questweft.api.ResourceEvents;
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
@Mod(modid="qwdeadline", name="Repeat and window trial", version="0.0.1", dependencies="required-after:questweft")
@Mod.EventBusSubscriber(modid="qwdeadline")
public final class RepeatTrial {
    static final int ORDER = 0x751003, FIRST = ORDER + 1, LAST = FIRST + 1, WINDOW = ORDER + 10;
    static final BlockPos POS = new BlockPos(4096, 100, 4096);
    static final int ROUND = Integer.getInteger("round", 0);
    static int tick;
    static boolean enabled;
    static FakePlayer a, c;
    static ServerQuestData team;
    static TileEntity source;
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
            seed("rival", 32, "WeftB");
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
        for (int key : new int[]{ORDER, WINDOW}) {
            Quest quest = new Quest(chapter);
            quest.id = key - 1;
            quest.canRepeat = key == ORDER;
            chapter.quests.add(quest);
            Task task = TaskType.createTask(quest, key == ORDER ? "questweft:hand_in" : "questweft:item_throughput");
            task.id = key;
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("output", "minecraft:bread");
            tag.setLong("count", key == ORDER ? 3 : 100);
            if (key == WINDOW) tag.setInteger("window", 100);
            task.readData(tag);
            quest.tasks.add(task);
            if (key == ORDER) for (int reward : new int[]{FIRST, LAST}) {
                XPReward xp = new XPReward(quest);
                xp.id = reward;
                xp.team = EnumTristate.TRUE;
                xp.autoclaim = RewardAutoClaim.DISABLED;
                xp.xp = reward == FIRST ? 3 : 5;
                quest.rewards.add(xp);
            }
            for (ServerQuestData data : file.getAllData()) data.createTaskData(task);
        }
        file.refreshIDMap();
        file.saveNow();
    }
    static FakePlayer player(WorldServer world, String name) {
        FakePlayer p = new FakePlayer(world, new GameProfile(id("OfflinePlayer:" + name), name));
        check(ServerQuestFile.INSTANCE.getData(p) == team, "team");
        if (ROUND == 1) p.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.BREAD, 6));
        else check(world.getSaveHandler().getPlayerNBTManager().readPlayerData(p) != null, "player");
        return p;
    }
    static long progress(int key) {
        Task task = ServerQuestFile.INSTANCE.getTask(key);
        check(ServerQuestFile.INSTANCE.getData("rival").getTaskData(task).progress == 0, "rival");
        return team.getTaskData(task).progress;
    }
    static void snapshot(String phase) {
        System.out.println("COOLDOWN_STATE " + phase + " round=" + ROUND + " tick=" + tick + " progress=" + progress(ORDER)
                + " window=" + progress(WINDOW) + " xp=" + a.experienceTotal + "," + c.experienceTotal
                + " bread=" + a.getHeldItemMainhand().getCount() + "," + c.getHeldItemMainhand().getCount());
    }
    static void finish(MinecraftServer server) throws Exception {
        check(HandIns.journal(server).open().isEmpty(), "receipt");
        HandIns.savePlayer(server, a);
        HandIns.savePlayer(server, c);
        HandIns.saveTeam(team);
        System.out.println("COOLDOWN_PASS round=" + ROUND);
        server.initiateShutdown();
    }
    @SubscribeEvent public static void test(TickEvent.ServerTickEvent event) throws Exception {
        if (!enabled || event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        check(server.getPlayerList().getPlayers().isEmpty(), "unexpected client");
        if (++tick == 1) {
            if (ROUND == 1) setup(file);
            team = file.getData("alpha");
            a = player(world, "WeftA");
            c = player(world, "WeftC");
        }
        Reward first = file.getReward(FIRST), last = file.getReward(LAST);
        if (ROUND == 1) {
            if (tick == 1) {
                world.getChunk(POS);
                world.setBlockState(POS, Blocks.CHEST.getDefaultState());
                source = world.getTileEntity(POS);
                check(Bindings.of(server).bind(team.getTeamUID(), source, true), "link");
                check(pay(server, a, "a1", 1) && pay(server, c, "c1", 2), "split order");
                team.claimReward(c, first, false);
                team.claimReward(a, first, false);
                check(a.experienceTotal == 0 && c.experienceTotal == 3 && progress(ORDER) == 3, "first claim");
                check(!pay(server, a, "premature", 3), "premature new order");
                snapshot("partial-claim");
            }
            if (tick == 11) {
                ResourceEvents.transferred(source, new Object(), new ItemStack(Items.BREAD, 4));
                check(progress(WINDOW) == 4, "first batch");
                world.getChunkProvider().queueUnload(world.getChunk(POS));
            }
            if (tick == 31) {
                check(!world.isBlockLoaded(POS, false), "unload");
                ResourceEvents.transferred(source, new Object(), new ItemStack(Items.BREAD, 20));
                check(!pay(server, a, "unloaded", 1) && progress(WINDOW) == 4 && !world.isBlockLoaded(POS, false), "detached source");
                snapshot("unloaded");
                finish(server);
            }
            return;
        }
        if (tick == 1) {
            check(progress(WINDOW) == 4 && progress(ORDER) == 3 && team.isRewardClaimed(a.getUniqueID(), first)
                    && !team.isRewardClaimed(a.getUniqueID(), last), "saved partial claim");
            check(!world.isBlockLoaded(POS, false), "forced chunk");
            snapshot("restart");
        }
        if (tick != 21) return;
        check(!world.isBlockLoaded(POS, false), "offline force");
        world.getChunk(POS);
        source = world.getTileEntity(POS);
        check(source != null && Bindings.of(server).terminal(team.getTeamUID()) == source, "restore");
        team.claimReward(a, first, false);
        check(a.experienceTotal == 0 && c.experienceTotal == 3, "duplicate");
        team.claimReward(a, last, false);
        check(a.experienceTotal == 5 && progress(ORDER) == 0, "final claim");
        snapshot("reset");
        check(pay(server, a, "a2", 3), "same tick");
        snapshot("repaid");
        team.claimReward(c, last, false);
        team.claimReward(a, last, false);
        check(progress(ORDER) == 3, "reverse claim");
        team.claimReward(a, first, false);
        team.claimReward(c, first, false);
        check(progress(ORDER) == 0 && a.experienceTotal == 8 && c.experienceTotal == 8, "second payout");
        check(HandIns.resume(server, a, team, id("a2")), "replay");
        check(a.getHeldItemMainhand().getCount() == 2 && c.getHeldItemMainhand().getCount() == 4, "inventory");
        ResourceEvents.transferred(source, new Object(), new ItemStack(Items.BREAD, 3));
        check(progress(WINDOW) == 7, "restored window");
        snapshot("second-cycle");
        long now = world.getTotalWorldTime();
        world.getWorldInfo().setWorldTotalTime(now - 5);
        ResourceEvents.transferred(source, new Object(), new ItemStack(Items.BREAD, 2));
        check(progress(WINDOW) == 2, "clock rollback");
        snapshot("rollback");
        world.getWorldInfo().setWorldTotalTime(now + 94);
        poll();
        check(progress(WINDOW) == 2, "age 99");
        snapshot("age-99");
        world.getWorldInfo().setWorldTotalTime(now + 95);
        poll();
        check(progress(WINDOW) == 0, "age 100");
        snapshot("age-100");
        ResourceEvents.transferred(source, new Object(), new ItemStack(Items.BREAD, 3));
        Task task = file.getTask(WINDOW);
        task.quest.changeProgress(team, ChangeProgress.RESET);
        check(progress(WINDOW) == 0, "reset");
        ResourceEvents.transferred(source, new Object(), new ItemStack(Items.BREAD, 1));
        check(progress(WINDOW) == 1, "stale events");
        snapshot("manual-reset");
        finish(server);
    }
    static void poll() {
        team.getTaskData(ServerQuestFile.INSTANCE.getTask(WINDOW)).submitTask(a, ItemStack.EMPTY);
    }
    static boolean pay(MinecraftServer server, FakePlayer who, String token, int amount) {
        return Questweft.deliver(server, who, team.getTeamUID(), amount, id(token));
    }
}

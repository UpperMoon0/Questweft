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
@Mod(modid="qwautopayout", name="Automatic payout trial", version="0.0.1", dependencies="required-after:questweft")
@Mod.EventBusSubscriber(modid="qwautopayout")
public final class AutoTrial {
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
    static final int PERSONAL=ORDER+10;
    static final boolean CONTROL=Boolean.getBoolean("control");
    static void setup(ServerQuestFile file) {
        Chapter chapter=new Chapter(file);
        chapter.id=ORDER-2;
        file.chapters.add(chapter);
        for(int number:new int[]{ORDER,PERSONAL}) {
            Quest quest=new Quest(chapter);
            quest.id=number-1;
            chapter.quests.add(quest);
            Task task=TaskType.createTask(quest,number==ORDER?"questweft:hand_in":"questweft:personal_hand_in");
            task.id=number;
            NBTTagCompound tag=new NBTTagCompound();
            tag.setString("output","minecraft:bread");
            tag.setLong("count",3);
            tag.setString("scope","SINGLE");
            if(number==PERSONAL) tag.setInteger("personal_xp",7);
            task.readData(tag);
            quest.tasks.add(task);
            ItemReward item=new ItemReward(quest,new ItemStack(Items.DIAMOND));
            item.id=number+1;
            item.team=EnumTristate.TRUE;
            item.autoclaim=RewardAutoClaim.ENABLED;
            quest.rewards.add(item);
            for(ServerQuestData data:file.getAllData()) data.createTaskData(task);
        }
        file.refreshIDMap();
        file.saveNow();
    }
    static String feedback="";
    static void checkRejected(MinecraftServer server, ProcessingTask task, String variant) throws Exception {
        HandInJournal journal=HandIns.journal(server);
        for (int amount:new int[]{1,3}) {
            UUID op=id(variant+task.id+":"+amount);
            feedback="";
            boolean accepted=task.personal()?task.payPersonal(team,server,a,amount,op)
                    :Questweft.deliver(server,a,team.getTeamUID(),amount,op);
            check(!accepted && journal.read(op)==null && feedback.contains("manual claims"),"unprotected "+variant+" "+feedback);
            check(team.getTaskData(task).progress==0 && (!task.personal() || task.personalProgress(a)==0),"progress");
        }
        if (!task.personal()) {
            UUID op=id(variant+"automation");
            check(!dev.nstut.questweft.api.Processing.surrender(Bindings.of(server).terminal(team.getTeamUID()),
                    "questweft:hand_in",op,new ItemStack(Items.BREAD,3),
                    ()->{throw new AssertionError("automation debit");}) && journal.read(op)==null,"automated");
        }
        check(journal.openCount()==0 && a.experienceTotal==0 && a.getHeldItemMainhand().getCount()==6
                && !a.inventory.hasItemStack(new ItemStack(Items.DIAMOND)), "effects");
        check(task.problem().contains("manual claims"),"missing validation");
        System.out.println("PAYOUT_REFUSED "+variant+" personal="+task.personal()+" amount=1,3 bread=6 xp=0 progress=0 receipts=0");
    }
    @SubscribeEvent public static void test(TickEvent.ServerTickEvent event) throws Exception {
        if(!enabled || event.phase!=TickEvent.Phase.END || ++tick!=30) return;
        MinecraftServer server=FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world=server.getWorld(0);
        ServerQuestFile file=ServerQuestFile.INSTANCE;
        if(ROUND==1) setup(file);
        team=file.getData("alpha");
        a=new FakePlayer(world,new GameProfile(id("OfflinePlayer:WeftA"),"WeftA")){
            @Override public void sendMessage(net.minecraft.util.text.ITextComponent msg) {feedback=msg.getUnformattedText();}
        };
        world.getChunk(POS);
        if(ROUND==1){
            a.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(Items.BREAD,6));
            world.setBlockState(POS,Blocks.CHEST.getDefaultState());
            check(Bindings.of(server).bind(team.getTeamUID(),world.getTileEntity(POS),true),"binding");
        } else check(world.getSaveHandler().getPlayerNBTManager().readPlayerData(a)!=null,"player");
        if(CONTROL) {
            UUID op=id("baseline");
            check(Questweft.deliver(server,a,team.getTeamUID(),3,op),"old debit");
            HandInJournal.Entry entry=HandIns.journal(server).read(op);
            System.out.println("PAYOUT_CONTROL bread="+a.getHeldItemMainhand().getCount()+" state="+entry.stage());
            check(entry.stage()==HandInJournal.Stage.CREDITED,"expected unverified");
        } else for(int number:new int[]{PERSONAL,ORDER}) {
            ProcessingTask task=(ProcessingTask)file.getTask(number);
            Quest q=task.quest;
            ItemReward item=(ItemReward)file.getReward(number+1);
            XPReward xp;
            if(ROUND==1) {
                checkRejected(server,task,"item-only");
                xp=new XPReward(q);
                xp.id=number+2;
                xp.team=EnumTristate.TRUE;
                xp.autoclaim=RewardAutoClaim.ENABLED;
                xp.xp=7;
                q.rewards.add(0,xp);
                item.autoclaim=RewardAutoClaim.NO_TOAST;
                file.refreshIDMap();
                checkRejected(server,task,"mixed-xp-first");
            } else {
                xp=(XPReward)file.getReward(number+2);
                checkRejected(server,task,"mixed-restart");
                if (!task.personal()) {
                    // Isolate a restore of a pre-existing pending operation, after an
                    // operator changed the quest to include an automatic item.
                    HandInJournal journal=HandIns.journal(server);
                    UUID pending=id("synthetic-pending");
                    HandInJournal.Request request=new HandInJournal.Request(pending,a.getUniqueID(),
                            HandIns.teamId(team),q.id,task.id,"minecraft:bread",3,0);
                    check(journal.begin(request),"prepare recovery");
                    check(!task.restoreMilestone(a,team,journal,request)
                            && journal.read(pending).stage()==HandInJournal.Stage.PENDING
                            && team.getTaskData(task).progress==0,"unsafe recovery");
                    check(journal.resolve(pending,true,false),"void unpaid fixture");
                    System.out.println("PAYOUT_RECOVERY pending retained progress=0 synthetic void");
                }
                item.autoclaim=RewardAutoClaim.DISABLED;
                xp.team=EnumTristate.FALSE;
                checkRejected(server,task,"per-player-xp");
                xp.team=EnumTristate.TRUE;
                xp.xp=0;
                checkRejected(server,task,"zero-xp");
                xp.xp=7;
                check(task.problem().isEmpty(),"team XP with manual item");
                xp.autoclaim=RewardAutoClaim.DISABLED;
                if(task.personal()) continue;
                UUID op=id("item-only"+task.id+":3");
                check(task.personal()?task.payPersonal(team,server,a,3,op)
                        :Questweft.deliver(server,a,team.getTeamUID(),3,op),"manual repair");
                check(HandIns.journal(server).read(op).stage()==HandInJournal.Stage.SETTLED,"settlement");

            }
        }
        file.saveNow();
        HandIns.savePlayer(server,a);
        HandIns.saveTeam(team);
        System.out.println("PAYOUT_PASS round="+ROUND+" bread="+a.getHeldItemMainhand().getCount()+" open="+HandIns.journal(server).openCount());
        server.initiateShutdown();
    }
}

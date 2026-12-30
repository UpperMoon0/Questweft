package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.EnumTristate;
import com.feed_the_beast.ftblib.lib.util.NBTUtils;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.reward.*;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import com.feed_the_beast.ftblib.lib.data.*;
import com.feed_the_beast.ftblib.lib.math.ChunkDimPos;
import com.feed_the_beast.ftbutilities.data.*;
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
@Mod(modid="qwteams", name="Team changes", version="0.0.1", dependencies="required-after:questweft")
@Mod.EventBusSubscriber(modid="qwteams")
public final class TeamTrial {
    static final int ORDER = 0x751003, FIRST = ORDER + 1, LAST = FIRST + 1, PERSONAL = ORDER + 10;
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
        for (int key : new int[]{ORDER, PERSONAL}) {
            Quest quest = new Quest(chapter);
            quest.id = key - 1;
            quest.canRepeat = key == ORDER;
            chapter.quests.add(quest);
            Task task = TaskType.createTask(quest, key == ORDER ? "questweft:hand_in" : "questweft:personal_hand_in");
            task.id = key;
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("output", "minecraft:bread");
            tag.setLong("count", 3); tag.setString("scope","SINGLE");
            if (key == PERSONAL) tag.setInteger("personal_xp",7);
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
    static FakePlayer player(WorldServer world,String name) {
        FakePlayer p=new FakePlayer(world,new GameProfile(id("OfflinePlayer:"+name),name));
        if (ROUND==1) p.setHeldItem(EnumHand.MAIN_HAND,new ItemStack(Items.BREAD,10));
        else check(world.getSaveHandler().getPlayerNBTManager().readPlayerData(p)!=null,"player save");
        return p;
    }
    static void join(ForgeTeam group,ForgePlayer person) {
        group.setStatus(person, com.feed_the_beast.ftblib.lib.EnumTeamStatus.INVITED);
        check(group.addMember(person,false),"join");
    }
    static int bread(FakePlayer p) {return p.getHeldItemMainhand().getCount();}
    static void state(String event, ProcessingTask own) {
        System.out.println("TEAM_STATE "+event+" uid="+ServerQuestFile.INSTANCE.getData(a).getTeamUID()
                +" bread="+bread(a)+","+bread(c)+" xp="+a.experienceTotal+","+c.experienceTotal
                +" personal="+own.personalProgress(a)+","+own.personalProgress(c));
    }
    @SubscribeEvent public static void test(TickEvent.ServerTickEvent event) throws Exception {
        if (!enabled || event.phase!=TickEvent.Phase.END || ++tick!=30) return;
        MinecraftServer server=FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world=server.getWorld(0);
        ServerQuestFile file=ServerQuestFile.INSTANCE;
        Universe u=Universe.get();
        if (ROUND==1) setup(file);
        a=player(world,"WeftA");
        c=player(world,"WeftC");
        ForgePlayer pa=u.getPlayer(a.getUniqueID());
        ForgePlayer pc=u.getPlayer(c.getUniqueID());
        check(server.getPlayerList().getPlayers().isEmpty(),"expected offline identities");
        ProcessingTask own=(ProcessingTask)file.getTask(PERSONAL);
        Task order=file.getTask(ORDER);
        Bindings links=Bindings.of(server);
        world.getChunk(POS);
        if (ROUND==1) {
            team=(ServerQuestData)file.getData(a);
            ForgeTeam alpha=u.getTeam("alpha"), rival=u.getTeam("rival");
            check(team==file.getData(c) && team.getTeamUID()==31,"initial membership");
            world.setBlockState(POS, Blocks.CHEST.getDefaultState());
            source=world.getTileEntity(POS);
            check(links.bind((short)31,source,true),"link");
            check(!links.bind((short)32,source,true),"double ownership");
            check(own.payPersonal(team,server,a,1,id("personal1")),"start personal");
            check(Questweft.deliver(server,a,(short)31,1,id("shared1")),"shared first");
            state("partial",own);
            a.setPosition(POS.getX(),POS.getY()+1,POS.getZ());
            int[] particles={0};
            a.connection=new net.minecraft.network.NetHandlerPlayServer(server,
                    new net.minecraft.network.NetworkManager(net.minecraft.network.EnumPacketDirection.SERVERBOUND),a) {
                @Override public void sendPacket(net.minecraft.network.Packet<?> packet) {
                    if(packet instanceof net.minecraft.network.play.server.SPacketParticles) particles[0]++;
                }
            };
            server.getCommandManager().executeCommand(a,"questweft highlight 1");
            server.getCommandManager().executeCommand(a,"questweft highlight 1");
            check(particles[0]==8,"private burst and cooldown");
            System.out.println("TEAM_STATE particles="+particles[0]);
            check(alpha.removeMember(pa),"leave");
            join(rival,pa);
            check(file.getData(a).getTeamUID()==32,"moved");
            check(!own.payPersonal(team,server,a,2,id("stalePersonal")),"stale personal");
            check(!Questweft.deliver(server,a,(short)31,2,id("staleShared")),"stale shared");
            check(Questweft.deliver(server,c,(short)31,2,id("shared2")),"shared second");
            team.claimReward(a,file.getReward(FIRST),false);
            check(a.experienceTotal==0 && bread(a)==8 && team.getTaskData(order).progress==3,"former member");
            team.claimReward(c,file.getReward(FIRST),false);
            team.claimReward(c,file.getReward(FIRST),false);
            check(c.experienceTotal==3 && team.getTaskData(order).progress==3,"partial shared reward");
            check(ClaimedChunks.isActive(),"claims inactive");
            ClaimedChunk claim=new ClaimedChunk(new ChunkDimPos(POS,0),FTBUtilitiesTeamData.get(rival));
            ClaimedChunks.instance.addChunk(claim);
            ClaimedChunks.instance.update(u,System.currentTimeMillis());
            check(links.terminal((short)31)==null,"rival claim overrides old link");
            links.unbind((short)31);
            check(links.bind((short)32,source,true) && links.terminal((short)32)==source,"rival terminal");
            check(own.personalProgress(a)==1 && file.getData(a).getTaskData(order).progress==0,"personal moves alone");
            check(own.payPersonal(file.getData(a),server,a,1,id("personal2")),"continue after transfer");
            state("transferred",own);
            check(rival.removeMember(pa),"leave rival");
            join(alpha,pa);
            check(file.getData(a)==team,"rejoin");
            team.claimReward(a,file.getReward(LAST),false);
            check(a.experienceTotal==5 && team.getTaskData(order).progress==0,"shared final");
            claim.setInvalid();
            links.unbind((short)32);
            check(links.bind((short)31,source,true) && links.terminal((short)31)==source,"return terminal");
            check(Questweft.deliver(server,c,(short)31,1,id("shared3")),"next shared order");
            check(own.personalProgress(a)==2 && team.getTaskData(order).progress==1,"pending before deletion");
            alpha.delete();
            check(links.all((short)31).isEmpty(),"deleted link");
            ForgeTeam fresh=new ForgeTeam(u,(short)33,"rebuilt",TeamType.SERVER);
            u.addTeam(fresh);
            join(fresh,pa);
            join(fresh,pc);
            fresh.markDirty();
            team=(ServerQuestData)file.getData(a);
            check(team.getTeamUID()==33 && team==file.getData(c),"rebuilt");
            check(team.getTaskData(order).progress==0,"old shared progress");
            check(links.bind((short)33,source,true),"new terminal");
            state("rebuilt",own);
            HandIns.savePlayer(server,a);
            HandIns.savePlayer(server,c);
            HandIns.saveTeam(team);
        } else {
            team=(ServerQuestData)file.getData(a);
            check(team.getTeamUID()==33 && team==file.getData(c) && links.all((short)31).isEmpty(),"saved roles");
            check(own.personalProgress(a)==2 && team.getTaskData(order).progress==0,"restored");
            check(own.payPersonal(team,server,a,1,id("personal3")),"complete after restart");
            check(!own.payPersonal(team,server,a,1,id("duplicate")),"personal paid twice");
            check(!Questweft.deliver(server,c,(short)33,1,id("shared3")),"old receipt replay");
            check(a.experienceTotal==12 && c.experienceTotal==3 && bread(a)==6 && bread(c)==7,"final ledger");
            state("restored",own);
        }
        check(HandIns.journal(server).openCount()==0,"open receipts");
        System.out.println("TEAM_PASS round="+ROUND);
        server.initiateShutdown();
    }
}

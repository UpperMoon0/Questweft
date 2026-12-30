package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Hand;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.server.ServerLifecycleHooks;
import dev.ftb.mods.ftbteams.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import dev.ftb.mods.ftbteams.data.TeamRank;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

@Mod.EventBusSubscriber(modid="questweft")
public final class Loopback {
    static final Path ROOT=Paths.get(System.getProperty("weft.root","."));
    static final long PERSONAL=0x7BB011L, SHARED=0x7BB012L, REWARD=0x7BB013L;
    static final BlockPos POS=new BlockPos(4,80,4);
    static final boolean RESTART=Boolean.getBoolean("weft.restart");
    static int ticks;
    static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:"+name).getBytes(StandardCharsets.UTF_8));
    }
    static void check(boolean condition,String error) {
        if(!condition) throw new AssertionError(error);
    }
    static boolean seen(String key) { return Files.exists(ROOT.resolve(key)); }
    static void mark(String key) throws java.io.IOException {
        if(!seen(key)) {
            System.out.println("PARTY_TCP "+key);
            Files.createFile(ROOT.resolve(key));
        }
    }

    private static void setup(ServerQuestFile file) {
        Chapter chapter=new Chapter(file,file.defaultChapterGroup);
        chapter.id=0x7BB001;
        chapter.onCreated();
        for(long taskId:new long[]{PERSONAL,SHARED}) {
            Quest q=new Quest(chapter);
            q.id=taskId+0x100;
            q.onCreated();
            Task task=TaskType.createTask(q, taskId==PERSONAL?"questweft:personal_hand_in":"questweft:hand_in");
            task.id=taskId;
            CompoundNBT tag=new CompoundNBT();
            tag.putString("output","minecraft:bread");
            tag.putLong("count",3);
            if(taskId==PERSONAL) tag.putInt("personal_xp",7);
            task.readData(tag);
            task.onCreated();
            if(taskId==SHARED) {
                XPReward reward=new XPReward(q,11);
                reward.id=REWARD;
                tag=new CompoundNBT();
                tag.putBoolean("team_reward",true);
                tag.putString("auto","disabled");
                tag.putInt("xp",11);
                reward.readData(tag);
                reward.onCreated();
            }
        }
        file.refreshIDMap();
        file.save();
        file.saveNow();
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        if(!seen("disposable-loop")) return;
        event.getDispatcher().register(net.minecraft.command.Commands.literal("party_seen").then(
            net.minecraft.command.Commands.argument("step",com.mojang.brigadier.arguments.StringArgumentType.word()).executes(context -> {
                String step=context.getArgument("step",String.class);
                if(!Arrays.asList("part","away","race","claim","retry").contains(step)) return 0;
                ServerPlayerEntity player=context.getSource().getPlayerOrException();
                try { mark(step+"-"+player.getGameProfile().getName()); }
                catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
                return 1;
            })));
    }

    static boolean both(String step) { return seen(step+"-WeftA") && seen(step+"-WeftB"); }
    static int held(ServerPlayerEntity p) {
        check(p.getMainHandItem().getItem()==Items.BREAD,"missing bread");
        return p.getMainHandItem().getCount();
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if(event.phase!=TickEvent.Phase.END || !seen("disposable-loop") || ++ticks<20) return;
        MinecraftServer server=ServerLifecycleHooks.getCurrentServer();
        check(server.isDedicatedServer() && !server.usesAuthentication(),"offline only");
        ServerQuestFile file=ServerQuestFile.INSTANCE;
        ServerWorld world=server.overworld();
        if(ticks==20) {
            world.getChunkAt(POS);
            if(!RESTART) {
                setup(file);
                world.setBlockAndUpdate(POS,Blocks.BARREL.defaultBlockState());
            }
            mark(RESTART?"boot2":"boot1");
        }
        ServerPlayerEntity a=server.getPlayerList().getPlayerByName("WeftA");
        ServerPlayerEntity b=server.getPlayerList().getPlayerByName("WeftB");
        ProcessingTask personal=(ProcessingTask)file.getTask(PERSONAL);
        ProcessingTask shared=(ProcessingTask)file.getTask(SHARED);
        XPReward reward=(XPReward)file.getReward(REWARD);
        if(b==null || file.getData(b)==null) return;
        if(!RESTART && seen("accepted") && a==null) {
            mark("gone");
            return;
        }
        if(a==null || file.getData(a)==null) return;
        check(a.getUUID().equals(id("WeftA")) && b.getUUID().equals(id("WeftB")),"wrong UUID");
        if(!RESTART && !seen("joined")) {
            PartyTeam party=FTBTeamsAPI.getManager().createParty(a,"OrderWorkshop").getRight();
            party.invite(a,Collections.singletonList(b.getGameProfile()));
            party.join(b.createCommandSourceStack());
            check(file.getData(a)==file.getData(b),"member data");
            check(Bindings.of(server).add(party.getId(),world.getBlockEntity(POS)),"link");
            for(ServerPlayerEntity p:new ServerPlayerEntity[]{a,b}) {
                check(!p.hasPermissions(2),"operator");
                p.setItemInHand(Hand.MAIN_HAND,new ItemStack(Items.BREAD,8));
                HandIns.savePlayer(server,p);
            }
            mark("joined");
            return;
        }
        TeamData data=file.getData(b);
        check(data==file.getData(a) && !data.isLocked(),"team changed");
        PartyTeam party=(PartyTeam)FTBTeamsAPI.getManager().getPlayerTeam(b);
        if(!RESTART && !seen("accepted")) {
            if(!both("part")) return;
            check(personal.personalProgress(a)==1 && personal.personalProgress(b)==2
                    && data.getProgress(personal)==2 && data.getProgress(shared)==1,"partial balances");
            check(held(a)==7 && held(b)==5 && a.totalExperience+b.totalExperience==0,"partial debit");
            party.promote(a,Collections.singletonList(b.getGameProfile()));
            check(party.getHighestRank(b.getUUID())==TeamRank.OFFICER,"promotion");
            party.transferOwnership(a.createCommandSourceStack(),b.getGameProfile());
            check(party.isOwner(b.getUUID()),"transfer");
            System.out.println("PARTY_TCP partial=1/2 team=2 shared=1 XP=0/0 bread=7/5 owner=WeftB");
            mark("accepted");
            return;
        }
        if(!RESTART && !seen("resumed")) {
            if(!seen("gone") || !seen("away-WeftB")) return;
            check(personal.personalProgress(a)==1 && personal.personalProgress(b)==3 && b.totalExperience==7
                    && a.totalExperience==0 && held(a)==7 && held(b)==4,"offline accounting");
            check(data.getProgress(shared)==1 && data.getProgress(personal)==3,"offline order");
            mark("resumed");
            return;
        }
        if(!RESTART && !seen("claimable")) {
            if(!both("race")) return;
            check(personal.personalProgress(a)==3 && personal.personalProgress(b)==3,"personal balances");
            check(held(a)+held(b)==7 && a.totalExperience==7 && b.totalExperience==7,"race debit");
            check(data.isCompleted(shared.quest) && !data.isRewardClaimed(a.getUUID(),reward),"shared order");
            System.out.println("PARTY_TCP four shared offers, one two-bread debit, remaining="+held(a)+"/"+held(b));
            mark("claimable");
            return;
        }
        if(RESTART && !seen("retrying")) {
            check(party.isOwner(b.getUUID()) && data.isRewardClaimed(b.getUUID(),reward),"restart ownership");
            mark("retrying");
            return;
        }
        String finish=RESTART?"restored":"returned";
        if(seen(finish) || !both(RESTART?"retry":"claim")) return;
        check(personal.personalProgress(a)==3 && personal.personalProgress(b)==3,"saved contributions");
        check(held(a)+held(b)==7 && data.isCompleted(shared.quest) && data.isRewardClaimed(a.getUUID(),reward)
                && data.isRewardClaimed(b.getUUID(),reward),"saved reward");
        check(Math.min(a.totalExperience,b.totalExperience)==7 && Math.max(a.totalExperience,b.totalExperience)==18,"XP payout");
        check(HandIns.journal(server).open().isEmpty(),"unsettled debit");
        System.out.println("PARTY_TCP "+finish+" XP="+a.totalExperience+"/"+b.totalExperience+" bread="+held(a)+"/"+held(b)+" open=0");
        mark(finish);
    }
}

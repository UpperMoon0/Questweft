package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.XPLevelsReward;
import dev.nstut.questweft.mixin.PlayerSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@EventBusSubscriber(modid="questweft")
public final class Repeat {
    static final int PHASE = Integer.getInteger("repeat.phase", -1);
    static boolean ran, reduce;
    static UUID id(String key) { return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)); }
    static void check(boolean pass, String reason) { if (!pass) throw new AssertionError(reason); }

    static final class Member extends FakePlayer {
        Member(ServerLevel level, String name) {
            super(level, new GameProfile(id("OfflinePlayer:" + name), name));
            setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        }
    }

    @SubscribeEvent public static void xp(PlayerXpEvent.XpChange event) {
        if (reduce && event.getEntity() instanceof Member) event.setAmount(2);
    }

    static void pay(MinecraftServer server, Member member, int amount, String key) {
        server.getCommands().performPrefixedCommand(member.createCommandSourceStack(),
                "questweft deliver " + amount + " " + id(key));
    }

    static void configure(MinecraftServer server, Reward reward, boolean shared, boolean auto) {
        var tag = new net.minecraft.nbt.CompoundTag();
        reward.writeData(tag,server.registryAccess());
        tag.putBoolean("team_reward", shared);
        tag.putString("auto", auto ? "no_toast" : "disabled");
        reward.readData(tag,server.registryAccess());
    }

    static void unsupported(MinecraftServer server, Member a, ProcessingTask task, TeamData team, Reward reward)
            throws Exception {
        var journal = HandIns.journal(server);
        check(!HandIns.submit(server,null,team,task,id("no-payer"),"minecraft:bread",3,
                () -> { throw new AssertionError("Provider debit"); }, () -> { throw new AssertionError("Provider credit"); })
                && journal.read(id("no-payer"))==null, "Provider accepted without a payer");
        configure(server,reward,false,true);
        check(!reward.isTeamReward(), "Individual setup");
        pay(server,a,1,"individual");
        configure(server,reward,true,true);
        var levels = new XPLevelsReward(0x751005L,task.getQuest(),1);
        configure(server,levels,true,true);
        task.getQuest().addReward(levels);
        pay(server,a,3,"levels");
        task.getQuest().removeReward(levels);
        check(journal.read(id("individual"))==null && journal.read(id("levels"))==null
                && a.getMainHandItem().getCount()==12 && a.totalExperience==0 && team.getProgress(task)==0,
                "Unsupported reward attempted payment");
        System.out.println("REPEAT_PREFLIGHT provider=refused individual=refused levels=refused held=12");
    }

    static void fenced(MinecraftServer server, Member a, Member b, ProcessingTask task, TeamData team) throws Exception {
        var journal = HandIns.journal(server);
        check(journal.open().size()==1 && journal.open().getFirst().request().item().equals("shared_xp")
                && journal.open().getFirst().stage()==HandInJournal.Stage.PENDING, "Expected only uncertain XP");
        check(journal.read(id("reduced")).stage()==HandInJournal.Stage.SETTLED,"Manual payment not settled");
        String key="blocked-"+PHASE+"-"+task.getQuest().getRewards().size();
        pay(server,b,3,key);
        pay(server,a,1,key+"-payer");
        check(journal.read(id(key))==null && journal.read(id(key+"-payer"))==null
                && a.getMainHandItem().getCount()==6 && b.getMainHandItem().getCount()==9
                && a.totalExperience==9 && b.totalExperience==7
                && team.getCompletionCount(task.getQuest())==3 && team.getProgress(task)==0, "Fence bypass");
        System.out.println("REPEAT_MANUAL phase="+PHASE+" rewards="+task.getQuest().getRewards().size()
                +" count=3 held=6,9 xp=9,7 payment=SETTLED claim=PENDING teammate=blocked payer=blocked");
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (ran || PHASE < 0) return;
        ran = true;
        try {
            run(event.getServer());
            System.out.println("REPEAT_PASS phase=" + PHASE);
            event.getServer().halt(false);
        } catch (Throwable failure) {
            failure.printStackTrace();
            Runtime.getRuntime().halt(72);
        }
    }

    static void run(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Only offline dedicated worlds");
        var file = ServerQuestFile.INSTANCE;
        var manager = dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE;
        var level = server.overworld();
        var a = new Member(level,"WeftA");
        var b = new Member(level,"WeftB");
        for (var p : new Member[]{a,b}) {
            manager.playerLoggedIn(null,p.getUUID(),p.getGameProfile().getName());
            if (PHASE == 0) {
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.BREAD,12));
                ((PlayerSave) server.getPlayerList()).questweft$save(p);
            } else {
                check(server.getPlayerList().load(p).isPresent(), "Missing member");
            }
        }
        if (PHASE == 0) {
            var party = manager.createParty(a,"Repeat");
            party.join(null,b.getGameProfile());
            manager.saveNow();
        }
        var team = file.getTeamData(a).orElseThrow();
        check(team.getTeamId().equals(file.getTeamData(b).orElseThrow().getTeamId()), "Party changed");
        var task = (ProcessingTask)file.getTask(0x751003L);
        var quest = task.getQuest();
        var reward = file.getReward(0x751004L);
        var pos = new BlockPos(0,100,0);
        level.getChunkAt(pos);
        if (PHASE==0) {
            level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState());
            check(Bindings.of(server).bind(team.getTeamId(),level.getBlockEntity(pos)), "Binding failed");
        }
        var journal = HandIns.journal(server);
        if (PHASE==0) unsupported(server,a,task,team,reward);
        if (PHASE==4) {
            fenced(server,a,b,task,team);
            quest.removeReward(reward);
            check(quest.getRewards().isEmpty(),"Reward still attached");
            fenced(server,a,b,task,team);
            return;
        }
        int prior=Math.min(PHASE,2);
        check(quest.canBeRepeated() && reward.isTeamReward() && team.getCompletionCount(quest)==prior, "Bad repeat count");
        check(a.totalExperience==(prior==2?7:0) && b.totalExperience==(prior>0?7:0), "XP on restart");
        check(a.getMainHandItem().getCount()==(prior==0?12:prior==1?11:9)
                && b.getMainHandItem().getCount()==(prior==0?12:prior==1?10:9), "Inventory on restart");
        check(journal.open().isEmpty() && team.getProgress(task)==0, "Unexpected unresolved receipt on restart");
        if (prior>0) {
            pay(server,a,2,"final-"+(prior-1));
            pay(server,b,2,"final-"+(prior-1));
            check(team.getCompletionCount(quest)==prior && team.getProgress(task)==0,"Restart replay");
        }
        var first = PHASE==0?a:b;
        var second = PHASE==0?b:a;
        if (PHASE<2) {
            pay(server,first,1,"part-"+PHASE);
            check(team.getProgress(task)==1 && journal.open().isEmpty(), "Partial payment");
            pay(server,second,2,"final-"+PHASE);
            pay(server,first,2,"final-"+PHASE);
            pay(server,second,2,"final-"+PHASE);
            System.out.println("REPEAT_CYCLE team="+team.getTeamId()+" phase="+PHASE+" count="+team.getCompletionCount(quest)
                    +" held="+a.getMainHandItem().getCount()+","+b.getMainHandItem().getCount()
                    +" xp="+a.totalExperience+","+b.totalExperience+" open="+journal.open());
            check(team.getCompletionCount(quest)==prior+1 && team.getProgress(task)==0 && !team.isCompleted(quest),"Reset");
            check(second.totalExperience==7 && first.totalExperience==prior*7, "Duplicate payout");
            check(journal.open().isEmpty() && journal.read(id("final-"+PHASE)).stage()==HandInJournal.Stage.SETTLED,"Not settled");
        } else {
            System.out.println("REPEAT_RELOADED count=2 held=9,9 xp=7,7 open=0");
            if (PHASE==3) configure(server,reward,true,false);
            reduce=true;
            pay(server,a,3,"reduced");
            if (PHASE==3) {
                check(team.isCompleted(quest) && a.totalExperience==7 && journal.open().isEmpty(), "Manual claim setup");
                team.claimReward(a,reward,false);
            }
            reduce=false;
            if (PHASE==3) {
                fenced(server,a,b,task,team);
                manager.saveNow();
                team.saveIfChanged();
                return;
            }
            pay(server,b,3,"blocked");
            System.out.println("REPEAT_REDUCED count="+team.getCompletionCount(quest)+" xp="+a.totalExperience+" open="+journal.open());
            check(a.totalExperience==9 && b.totalExperience==7 && team.getCompletionCount(quest)==3, "Reduced XP");
            check(journal.open().size()==2 && journal.read(id("reduced")).stage()==HandInJournal.Stage.CREDITED
                    && journal.read(id("blocked"))==null && b.getMainHandItem().getCount()==9, "Lost payout fence");
        }
        manager.saveNow();
        team.saveIfChanged();
    }
}

package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.*;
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
            reduce=true;
            pay(server,a,3,"reduced");
            reduce=false;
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

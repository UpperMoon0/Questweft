package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.data.ChunkTeamDataImpl;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import dev.nstut.questweft.mixin.PlayerSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@EventBusSubscriber(modid="questweft")
public final class Transition {
    static final int STEP = Integer.getInteger("party.step",-1);
    static final BlockPos POS = new BlockPos(64,100,64);
    static boolean ran;
    static UUID id(String key) { return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)); }
    static void check(boolean pass, String reason) { if (!pass) throw new AssertionError(reason); }

    static final class Member extends FakePlayer {
        Member(ServerLevel level, String name) {
            super(level,new GameProfile(id("OfflinePlayer:"+name),name));
            setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        }
        void expect(int bread, int xp) {
            check(getMainHandItem().is(Items.BREAD) && getMainHandItem().getCount()==bread && totalExperience==xp,
                    getUUID()+" held="+getMainHandItem()+" XP="+totalExperience);
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (ran || STEP<0) return;
        ran=true;
        try {
            run(event.getServer());
            System.out.println("TRANSITION_PASS step="+STEP);
            event.getServer().halt(false);
        } catch (Throwable failure) {
            failure.printStackTrace();
            Runtime.getRuntime().halt(72);
        }
    }

    static void pay(MinecraftServer server, Member p, String key, boolean personal, int amount) {
        server.getCommands().performPrefixedCommand(p.createCommandSourceStack(),
                "questweft "+(personal?"personal 752003 ":"deliver ")+amount+" "+id(key));
    }

    static void join(PartyTeam party, Member member) throws Exception {
        party.join(null,member.getGameProfile());
    }

    // FakePlayers do not fire the ordinary network login which populates chunk limits.
    static void limits(Team team, Member owner) {
        var chunks=FTBChunksAPI.api().getManager();
        var personal=TeamManagerImpl.INSTANCE.getPlayerTeamForPlayerID(owner.getUUID()).orElseThrow();
        var data=(ChunkTeamDataImpl)chunks.getOrCreateData(personal);
        data.setExtraClaimChunks(4);
        data.updateLimits();
        if (team.isPartyTeam()) {
            var group=(ChunkTeamDataImpl)chunks.getOrCreateData(team);
            group.addMemberData(owner,data);
            group.updateLimits();
        }
    }

    static void claim(MinecraftServer server, Team team, boolean take) {
        var level=server.overworld();
        var claims=FTBChunksAPI.api().getManager().getOrCreateData(team);
        var chunk=new ChunkDimPos(level,POS);
        var source=server.createCommandSourceStack();
        var result=take?claims.claim(source,chunk,false):claims.unclaim(source,chunk,false);
        check(result.isSuccess(),"Claim change failed "+result.getResultId());
        var owner=Claims.owner(level.getBlockEntity(POS));
        check(take?team.getTeamId().equals(owner):owner==null,"Unexpected chunk owner "+owner);
    }

    static void run(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(),"Offline disposable server required");
        var file=ServerQuestFile.INSTANCE;
        var manager=TeamManagerImpl.INSTANCE;
        var journal=HandIns.journal(server);
        var state=Bindings.of(server);
        var level=server.overworld();
        level.getChunkAt(POS);
        var a=new Member(level,"WeftA");
        var b=new Member(level,"WeftB");
        var c=new Member(level,"WeftC");
        var d=new Member(level,"WeftD");
        var e=new Member(level,"WeftE");
        var members=new Member[]{a,b,c,d,e};
        for (var p:members) {
            if (STEP==1 && p==c) continue;
            manager.playerLoggedIn(null,p.getUUID(),p.getGameProfile().getName());
            if (STEP==0) p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.BREAD,12));
            else check(server.getPlayerList().load(p).isPresent(),"Missing player");
        }
        var shared=(ProcessingTask)file.getTask(0x751003L);
        var personal=(ProcessingTask)file.getTask(0x752003L);
        var reward=file.getReward(0x751004L);
        check(personal.personal() && !shared.personal() && reward.isTeamReward(),"Chapter setup");
        var rival=manager.getTeamForPlayerID(e.getUUID()).orElseThrow();
        PartyTeam party;
        if (STEP==0) {
            party=manager.createParty(a,"Foundry");
            join(party,b);
            join(party,c);
            join(party,d);
            limits(party,a);
            limits(rival,e);
            level.setBlockAndUpdate(POS,Blocks.BARREL.defaultBlockState());
            claim(server,party,true);
            check(state.bind(party.getTeamId(),level.getBlockEntity(POS)),"Initial link");
        } else party=(PartyTeam)manager.getTeamForPlayerID(b.getUUID()).orElseThrow();
        var team=file.getTeamData(b).orElseThrow();
        UUID tid=team.getTeamId();
        check(party.getMembers().size()==4 && tid.equals(party.getTeamId()),"Lost party");
        check(party.isOwner((STEP==0?a:b).getUUID()),"Lost owner");
        check(tid.equals(Claims.owner(level.getBlockEntity(POS))) && state.terminal(tid)!=null,"Lost claim or link");
        if (STEP==0) {
            pay(server,c,"personal-start",true,1);
            pay(server,a,"shared-start",false,1);
            c.expect(11,0);
            a.expect(11,0);
            check(team.getProgress(shared)==1 && personal.personalProgress(c)==1,"Failed partial orders");
            party.transferOwnership(a.createCommandSourceStack(),b.getGameProfile());
            check(party.isOwner(b.getUUID()) && !party.isOwner(a.getUUID()),"Transfer failed");
            claim(server,party,false);
            claim(server,rival,true);
            check(state.terminal(tid)==null,"Claim left stale link usable");
            pay(server,b,"stale-shared",false,1);
            pay(server,c,"stale-personal",true,1);
            pay(server,e,"unlinked-rival",false,1);
            b.expect(12,0);
            c.expect(11,0);
            check(journal.read(id("stale-shared"))==null && journal.read(id("stale-personal"))==null
                    && journal.read(id("unlinked-rival"))==null,"Refused payment created receipt");
            claim(server,rival,false);
            claim(server,party,true);
            System.out.println("TRANSITION_OWNER team="+tid+" owner=A->B claim=party->rival->party staleDebits=0 personal=1 shared=1");
        } else if (STEP==1) {
            check(team.getProgress(shared)==1 && team.getProgress(personal)==1,"Lost partial orders");
            check(server.getPlayerList().getPlayer(c.getUUID())==null,"Expected offline C");
            party.leave(c.getUUID());
            check(manager.getTeamForPlayerID(c.getUUID()).orElseThrow().getTeamId().equals(c.getUUID()),"Offline leave");
            pay(server,d,"shared-middle",false,1);
            d.expect(11,0);
            join(party,c);
            check(team.getProgress(shared)==2 && team.getProgress(personal)==1,"Offline merge");
            System.out.println("TRANSITION_OFFLINE team="+tid+" C=left/rejoined personal=1 shared=2");
            team.saveIfChanged();
            claim(server,party,false);
            party.forceDisband(server.createCommandSourceStack());
            for (var member:new Member[]{a,b,c,d})
                check(manager.getTeamForPlayerID(member.getUUID()).orElseThrow().getTeamId().equals(member.getUUID()),"Still in party");
            pay(server,d,"disbanded",false,1);
            check(journal.read(id("disbanded"))==null,"Old link followed disband");
            state.release(level.dimension(),POS);
            party=manager.createParty(b,"Renewed");
            join(party,a);
            join(party,c);
            join(party,d);
            team=file.getTeamData(b).orElseThrow();
            check(!team.getTeamId().equals(tid) && team.getProgress(shared)==0 && team.getProgress(personal)==0,
                    "Prior team credit moved to new party");
            limits(party,b);
            claim(server,party,true);
            check(state.bind(team.getTeamId(),level.getBlockEntity(POS)),"New link");
            System.out.println("TRANSITION_DISBAND old="+tid+" new="+team.getTeamId()+" members=4 personalTeam=0 shared=0");
        } else {
            check(!team.getTeamId().equals(journal.read(id("shared-start")).request().team()),"Restored old team");
            pay(server,a,"shared-start",false,1);
            pay(server,c,"personal-start",true,1);
            pay(server,b,"shared-middle",false,1);
            if (STEP==2) {
                check(personal.personalProgress(c)==1 && team.getProgress(personal)==0 && team.getProgress(shared)==0,
                        "Cross-party replay or lost personal balance");
                pay(server,b,"second-personal",true,1);
                pay(server,c,"finish-C",true,2);
                check(personal.personalProgress(c)==3 && personal.personalProgress(b)==1,"Personal pooling");
            }
            pay(server,d,"shared-final",false,3);
            pay(server,a,"competing-"+STEP,false,3);
            check(team.getProgress(shared)==3 && journal.read(id("competing-"+STEP))==null,"Duplicate shared debit");
            team.claimReward(a,reward,false);
            team.claimReward(b,reward,false);
            team.claimReward(d,reward,false);
            if (STEP==3) {
                pay(server,c,"finish-C",true,2);
                pay(server,b,"finish-B",true,2);
                pay(server,c,"duplicate-personal",true,1);
                check(journal.read(id("duplicate-personal"))==null,"Duplicate personal debit");
            }
            a.expect(11,7);
            b.expect(STEP==2?11:9,STEP==2?0:5);
            c.expect(9,5);
            d.expect(8,0);
            check(team.isRewardClaimed(d.getUUID(),reward) && team.getProgress(personal)==3,"Missing shared claim");
            System.out.println("TRANSITION_RACE step="+STEP+" team="+tid+" shared=3 sharedXP=7 personalC=3 personalB="
                    +personal.personalProgress(b)+" rival=0");
        }
        e.expect(12,0);
        var rivalData=file.getTeamData(e).orElseThrow();
        check(rivalData.getProgress(personal)==0 && rivalData.getProgress(shared)==0,"Rival credit");
        check(journal.open().isEmpty(),"Unexpected open receipt");
        for (var p:members) if (STEP!=1 || p!=c) ((PlayerSave)server.getPlayerList()).questweft$save(p);
        team.saveIfChanged();
        manager.saveNow();
    }
}

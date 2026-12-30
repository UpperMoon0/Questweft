package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import dev.nstut.questweft.api.Processing;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import static dev.nstut.questweft.HandInJournal.Stage.*;
import static dev.nstut.questweft.Recovery.*;

@EventBusSubscriber(modid="questweft")
public final class Rollback {
    static final UUID EXTRA=id("after-backup");
    static boolean tested;

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        String action=System.getProperty("rollback.action");
        if (tested || action==null) return;
        tested=true;
        try {
            verify(event.getServer(),action);
            event.getServer().halt(false);
        } catch (Throwable failure) {
            failure.printStackTrace();
            Runtime.getRuntime().halt(72);
        }
    }

    static void verify(MinecraftServer server,String action) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(),"Only in disposable offline worlds");
        var level=server.overworld();
        level.getChunkAt(POS);
        var player=new FakePlayer(level,new GameProfile(id("OfflinePlayer:WeftA"),"WeftA")) {};
        TeamManagerImpl.INSTANCE.playerLoggedIn(null,player.getUUID(),"WeftA");
        var file=ServerQuestFile.INSTANCE;
        var team=file.getTeamData(player).orElseThrow();
        var task=(ProcessingTask)file.getTask(0x751003L);
        var journal=HandIns.journal(server);
        var barrel=(BarrelBlockEntity)level.getBlockEntity(POS);
        check(barrel!=null && Bindings.of(server).terminal(team.getTeamId())==barrel,"Missing paid terminal");
        check(barrel.getItem(0).is(Items.BREAD) && barrel.getItem(0).getCount()==7 && team.getProgress(task)==1,
                "Expected paid checkpoint");
        check(journal.read(LOST).stage()==VOID && journal.read(PAID).stage()==SETTLED &&
                journal.read(EXTRA)==null && journal.open().isEmpty(),"Unexpected receipts");
        check(Files.readAllLines(LEDGER).equals(List.of(LOST+" initial 8",LOST+" removed 7",LOST+" restored 8",
                PAID+" removed 7")),"Provider ledger not restored");
        refused(barrel,LOST);
        refused(barrel,PAID);
        check(team.getProgress(task)==1 && barrel.getItem(0).getCount()==7 && journal.open().isEmpty(),
                "Replayed settled history");
        if (action.equals("diverge")) {
            check(Processing.surrender(barrel,"questweft:hand_in",EXTRA,new ItemStack(Items.BREAD,1),()->{
                barrel.getItem(0).shrink(1);
                barrel.setChanged();
                return true;
            }),"Post-backup payment refused");
            team.saveIfChanged();
            checkpoint(server,barrel,EXTRA,"removed");
            check(barrel.getItem(0).getCount()==6 && team.getProgress(task)==2 &&
                    journal.read(EXTRA).stage()==CREDITED && journal.open().size()==1,"Missing divergent state");
            System.out.println("ROLLBACK_PASS diverge replay=blocked bread=6 progress=2 extra=CREDITED open=1");
        } else {
            check(action.equals("restore"),"Unknown action");
            System.out.println("ROLLBACK_PASS restore replay=blocked bread=7 progress=1 extra=absent open=0");
        }
    }
}

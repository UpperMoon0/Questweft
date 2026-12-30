package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import dev.nstut.questweft.api.Processing;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

import static dev.nstut.questweft.HandInJournal.Stage.*;

@EventBusSubscriber(modid="questweft")
public final class Recovery {
    static final int STEP=Integer.getInteger("provider.step",-1);
    static final UUID LOST=id("lost");
    static final UUID PAID=id("paid");
    static final Path LEDGER=Path.of("provider.log");
    static final BlockPos POS=new BlockPos(0,100,0);
    static boolean ran;
    static UUID id(String text) { return UUID.nameUUIDFromBytes(text.getBytes(StandardCharsets.UTF_8)); }
    static void check(boolean pass,String reason) { if (!pass) throw new AssertionError(reason); }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (ran || STEP<0) return;
        ran=true;
        try {
            run(event.getServer());
            check(STEP!=0,"Missed interruption");
            System.out.println("PROVIDER_PASS step="+STEP);
            event.getServer().halt(false);
        } catch (Throwable failure) {
            failure.printStackTrace();
            Runtime.getRuntime().halt(72);
        }
    }

    static void checkpoint(MinecraftServer server, BarrelBlockEntity barrel, UUID key, String effect) {
        barrel.setChanged();
        server.saveEverything(true,true,true);
        try {
            Files.writeString(LEDGER,key+" "+effect+" "+barrel.getItem(0).getCount()+"\n",
                    StandardOpenOption.CREATE,StandardOpenOption.APPEND,StandardOpenOption.SYNC);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    static void refused(BarrelBlockEntity barrel,UUID key) {
        check(!Processing.surrender(barrel,"questweft:hand_in",UUID.fromString(key.toString()),
                new ItemStack(Items.BREAD,1),()->{ throw new AssertionError("Reentered debit "+key); }),
                "Accepted blocked payment");
    }

    static boolean debit(BarrelBlockEntity barrel) {
        var stack=barrel.getItem(0);
        if (!stack.is(Items.BREAD) || stack.getCount()!=8) return false;
        stack.shrink(1);
        barrel.setChanged();
        return true;
    }

    static void operator(MinecraftServer server,String args) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),("questweft receipts "+args).trim());
    }

    static void run(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(),"Only in offline disposable worlds");
        var level=server.overworld();
        level.getChunkAt(POS);
        var player=new FakePlayer(level,new GameProfile(id("OfflinePlayer:WeftA"),"WeftA")) {};
        var manager=TeamManagerImpl.INSTANCE;
        manager.playerLoggedIn(null,player.getUUID(),"WeftA");
        var file=ServerQuestFile.INSTANCE;
        var team=file.getTeamData(player).orElseThrow();
        var task=(ProcessingTask)file.getTask(0x751003L);
        check(task.getMaxProgress()==3 && !task.personal(),"Chapter");
        var journal=HandIns.journal(server);
        if (STEP==0) level.setBlockAndUpdate(POS,Blocks.BARREL.defaultBlockState());
        var barrel=(BarrelBlockEntity)level.getBlockEntity(POS);
        check(barrel!=null,"Missing barrel");
        if (STEP==0) {
            check(Bindings.of(server).bind(team.getTeamId(),barrel),"Missing link");
            manager.saveNow();
            team.markDirty();
            team.saveIfChanged();
            barrel.setItem(0,new ItemStack(Items.BREAD,8));
            checkpoint(server,barrel,LOST,"initial");
            var fault=new IllegalStateException("Injected interruption after durable external removal");
            try {
                Processing.surrender(barrel,"questweft:hand_in",LOST,new ItemStack(Items.BREAD,1),()->{
                    check(debit(barrel),"Debit failed");
                    checkpoint(server,barrel,LOST,"removed");
                    throw fault;
                });
                throw new AssertionError("Provider failure swallowed");
            } catch (IllegalStateException ex) {
                if (ex!=fault) throw ex;
            }
            check(journal.read(LOST).stage()==PENDING && team.getProgress(task)==0,"Unexpected progress");
            System.out.println("PROVIDER_HALT step=0 held=7 progress=0 PENDING");
            System.out.flush();
            Runtime.getRuntime().halt(71);
        }
        check(Bindings.of(server).terminal(team.getTeamId())==barrel,"Lost terminal");
        check(barrel.getItem(0).is(Items.BREAD) && barrel.getItem(0).getCount()==7,"Lost external balance");
        check(team.getProgress(task)==(STEP==1?0:1),"Wrong reloaded credit");
        check(journal.read(LOST).stage()==(STEP==1?PENDING:VOID),"Wrong interruption receipt");
        operator(server,"");
        refused(barrel,LOST);
        if (STEP==1) {
            refused(barrel,id("fresh"));
            check(journal.read(id("fresh"))==null,"Created a second receipt");
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),"questweft receipts "+LOST+" void");
            check(journal.read(LOST).stage()==PENDING,"Non-operator voided");
            check(Files.readAllLines(LEDGER).equals(java.util.List.of(LOST+" initial 8",LOST+" removed 7")),"No durable debit evidence");
            barrel.getItem(0).grow(1);
            checkpoint(server,barrel,LOST,"restored");
            operator(server,LOST+" void");
            check(journal.read(LOST).stage()==VOID && team.getProgress(task)==0 && barrel.getItem(0).getCount()==8,
                    "Void changed a balance");
            refused(barrel,LOST);
            check(Processing.surrender(barrel,"questweft:hand_in",PAID,new ItemStack(Items.BREAD,1),
                    ()->debit(barrel)),"Verified fresh payment rejected");
            team.saveIfChanged();
            checkpoint(server,barrel,PAID,"removed");
            check(journal.read(PAID).stage()==CREDITED && journal.open().size()==1,"Provider prematurely settled");
            System.out.println("PROVIDER_REVERSED replay=blocked fresh=blocked operator=VOID restored=8 replacement=CREDITED");
        } else {
            refused(barrel,PAID);
            check(journal.read(PAID).stage()==(STEP==2?CREDITED:SETTLED),"Lost successful payment");
            check(Files.readAllLines(LEDGER).equals(java.util.List.of(LOST+" initial 8",LOST+" removed 7",LOST+" restored 8",
                    PAID+" removed 7")),"Wrong evidence");
            if (STEP==2) operator(server,PAID+" settled");
            operator(server,PAID+" void");
            operator(server,LOST+" settled");
            operator(server,"");
            check(journal.open().isEmpty() && journal.read(PAID).stage()==SETTLED && journal.read(LOST).stage()==VOID,
                    "Terminal operation changed");
            System.out.println("PROVIDER_VERIFIED step="+STEP+" held=7 progress=1 VOID SETTLED open=0");
        }
        check(barrel.getItem(0).getCount()==7 && team.getProgress(task)==1,"Balance changed");
    }
}

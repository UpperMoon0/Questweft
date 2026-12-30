package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.*;
import net.minecraft.block.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.server.ServerLifecycleHooks;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "questweft")
public final class Workshop {
    static final BlockPos F = new BlockPos(1,90,1), H = F.east(2), B = H.below();
    static int tick, runs;
    static FakePlayer owner, other;
    static TeamData team, rival;
    static final Task[] tasks = new Task[6];

    public interface AfterCommit {
        void accept(net.minecraft.tileentity.TileEntity source, Object token, ItemStack input, ItemStack output);
    }
    private static AfterCommit listener;
    public static void afterCommit(AfterCommit callback) { listener = callback; }

    // Disposable example machine. This operation owns both the debit and the result.
    static void compact(ServerWorld level) {
        IInventory barrel = (IInventory)level.getBlockEntity(B);
        ItemStack input = barrel.getItem(0);
        if (input.getItem() != Items.IRON_INGOT || input.getCount() < 9 || !barrel.getItem(1).isEmpty()) return;
        ItemStack paid = barrel.removeItem(0, 9);
        ItemStack made = new ItemStack(Items.IRON_BLOCK);
        barrel.setItem(1, made);
        barrel.setChanged();
        check(paid.getCount() == 9 && barrel.getItem(1).getItem() == Items.IRON_BLOCK, "compaction");
        check(listener != null, "missing script listener");
        listener.accept(level.getBlockEntity(B), new Object(), paid, made.copy());
    }

    static void scripting(ServerWorld level, ServerQuestFile file) {
        Task batches = file.getTask(0x72B121L);
        IInventory barrel = (IInventory)level.getBlockEntity(B);
        barrel.setItem(0, new ItemStack(Items.IRON_INGOT, 18));
        barrel.setItem(1, new ItemStack(Items.STONE));
        compact(level);
        check(team.getProgress(batches)==0 && sum(barrel, Items.IRON_INGOT)==18, "blocked script");
        for (int i=1; i<=2; i++) {
            barrel.setItem(1, ItemStack.EMPTY);
            compact(level);
            check(team.getProgress(batches)==i && rival.getProgress(batches)==0, "script credit " + i);
            check(sum(barrel, Items.IRON_INGOT)==18-9*i && sum(barrel, Items.IRON_BLOCK)==1,"material balance");
        }
        check(team.isCompleted(batches), "script task incomplete");
        barrel.clearContent();
        System.out.println("SCRIPT_BATCH blocked=0 first=1 second=2 replay=0 rival=0");
    }

    static void check(boolean value, String error) {
        if (!value) throw new AssertionError(error);
    }
    static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }
    static FakePlayer player(ServerWorld level, String name) {
        FakePlayer p = new FakePlayer(level,new GameProfile(id(name),name));
        p.setPos(2,90,2);
        return p;
    }
    static int sum(IInventory inv, Item item) {
        int count = 0;
        for (int i=0; i<inv.getContainerSize(); i++)
            if (inv.getItem(i).getItem()==item) count += inv.getItem(i).getCount();
        return count;
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (!Boolean.getBoolean("workshop") || event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Dedicated loopback only");
        ServerWorld level = server.overworld();
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (++tick < 40) return;
        Bindings links = Bindings.of(server);
        if (tick == 40) {
            level.setChunkForced(0,0,true);
            owner = player(level,"WeftA");
            other = player(level,"WeftB");
            team = file.getData(owner.getUUID());
            rival = file.getData(other.getUUID());
            for (int i=1; i<=5; i++) {
                tasks[i] = file.getTask(0x72B100L+i);
                check(tasks[i]!=null,"missing task " + i);
            }
            level.getChunkAt(F);
            if (Boolean.getBoolean("restart")) {
                check(level.getBlockEntity(B)!=null && links.terminal(team.uuid)==level.getBlockEntity(B), "primary after restart");
                for (int i=1;i<=5;i++) check(team.isCompleted(tasks[i]) && rival.getProgress(tasks[i])==0,"reloaded "+i);
                if (Boolean.getBoolean("scripted")) {
                    check(team.isCompleted(file.getTask(0x72B121L)) && rival.getProgress(file.getTask(0x72B121L))==0,
                            "script restart");
                    System.out.println("SCRIPT_BATCH restart=2 rival=0");
                }
                System.out.println("WORKSHOP restored all five tasks, primary barrel, rival zero");
                server.halt(false);
                return;
            }
            dev.ftb.mods.ftbteams.data.TeamManager manager = dev.ftb.mods.ftbteams.FTBTeamsAPI.getManager();
            manager.playerLoggedIn(null,owner.getUUID(),"WeftA");
            manager.playerLoggedIn(null,other.getUUID(),"WeftB");
            manager.saveNow();
            level.setBlockAndUpdate(F,Blocks.FURNACE.defaultBlockState());
            level.setBlockAndUpdate(B,Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(H,Blocks.HOPPER.defaultBlockState());
            for (BlockPos pos : new BlockPos[]{F,H,B})
                check(links.add(team.uuid,level.getBlockEntity(pos)), "link " + pos);
            check(server.getCommands().performCommand(owner.createCommandSourceStack(),"questweft links")==1,"links");
            String command = "questweft primary 3 89 1";
            check(server.getCommands().performCommand(other.createCommandSourceStack(),command)==0,"foreign primary");
            owner.setPos(40,90,1);
            check(server.getCommands().performCommand(owner.createCommandSourceStack(),command)==0,"far primary");
            owner.setPos(2,90,2);
            check(links.terminal(team.uuid)==level.getBlockEntity(F), "original primary");
            check(server.getCommands().performCommand(owner.createCommandSourceStack(),command)==1,"primary");
            check(links.terminal(team.uuid)==level.getBlockEntity(B), "primary barrel");
            if (Boolean.getBoolean("scripted")) scripting(level,file);
            System.out.println("WORKSHOP rival and distant owner refused, primary changed to barrel");
        }
        if (!level.getChunkSource().isEntityTickingChunk(new net.minecraft.util.math.ChunkPos(F))) return;
        int n=++runs;
        IInventory furnace=(IInventory)level.getBlockEntity(F);
        IInventory hopper=(IInventory)level.getBlockEntity(H);
        IInventory barrel=(IInventory)level.getBlockEntity(B);
        if (n==1) {
            furnace.setItem(0,new ItemStack(Items.IRON_ORE,2));
            furnace.setItem(1,new ItemStack(Items.COAL,1));
            for (int i=0;i<barrel.getContainerSize();i++) barrel.setItem(i,new ItemStack(Items.STONE,64));
            hopper.setItem(0,new ItemStack(Items.BREAD,3));
        }
        if (n==40) {
            check(team.getProgress(tasks[1])>0, "no activity");
            check(team.getProgress(tasks[3])==0 && sum(hopper,Items.BREAD)==3,"full destination");
            barrel.clearContent();
            furnace.setItem(2,new ItemStack(Items.COBBLESTONE,64));
        }
        if (n==75) {
            check(team.getProgress(tasks[1])==0 && team.getProgress(tasks[2])==0,"blocked cooking");
            check(team.getProgress(tasks[3])==3 && sum(barrel,Items.BREAD)==3,"first pass");
            System.out.println("WORKSHOP blocked cooking reset, first pass=3");
            furnace.setItem(2,ItemStack.EMPTY);
            hopper.setItem(0,barrel.removeItem(0,3));
        }
        if (n==140) {
            check(team.getProgress(tasks[3])==6 && sum(barrel,Items.BREAD)==3,"gross recirculation");
            owner.setItemInHand(Hand.MAIN_HAND,new ItemStack(Items.BREAD,3));
            ProcessingTask pay=(ProcessingTask)tasks[4];
            UUID operation=id("workshop-payment");
            check(pay.payPersonal(team,server,owner,1,operation),"partial payment");
            check(!pay.payPersonal(team,server,owner,1,operation),"duplicate partial payment");
            check(team.getProgress(pay)==1 && owner.getMainHandItem().getCount()==2 && owner.totalExperience==0,
                    "duplicate consumed or paid out");
            check(pay.payPersonal(team,server,owner,2,id("workshop-balance")),"remaining balance");
            check(owner.getMainHandItem().isEmpty() && owner.totalExperience==7,"payout");
            System.out.println("WORKSHOP gross=6 physical=3 personal debit=3 xp=7 replay refused");
        }
        tasks[1].submitTask(team,owner,ItemStack.EMPTY);
        tasks[5].submitTask(team,owner,ItemStack.EMPTY);
        for (int i=1;i<=5;i++) check(rival.getProgress(tasks[i])==0,"rival " + i);
        if (n==510) {
            check(sum(furnace,Items.IRON_INGOT)==2 && team.getProgress(tasks[2])==2,"ingots");
            check(!((Cooking)furnace).questweft$cooking(server.getTickCount()),"empty lit furnace");
            for (int i=1;i<=5;i++) check(team.isCompleted(tasks[i]),"incomplete " + i);
            file.save();
            team.save();
            rival.save();
            file.saveNow();
            System.out.println("WORKSHOP ingots=2 production=2 idle furnace inactive, compound=3 rival=0");
            server.halt(false);
        }
    }
}

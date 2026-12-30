package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.nstut.questweft.api.CommittedChain;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.PacketBuffer;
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
    static CommittedChain expired;

    static void chain(ServerWorld level, Bindings links, Task task) {
        BlockPos a = F.west(), b = F.west(2), c = F.west(3);
        for (BlockPos pos : new BlockPos[]{a,b,c}) level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState());
        TileEntity first=level.getBlockEntity(a), second=level.getBlockEntity(b), foreign=level.getBlockEntity(c);
        ItemStack log=new ItemStack(Items.OAK_LOG), batch=new ItemStack(Items.OAK_PLANKS,4), result=new ItemStack(Items.STICK,8);
        check(CommittedChain.begin(first,new Object(),log,batch)==null,"unlinked");
        check(links.add(team.uuid,first) && links.add(team.uuid,second) && links.add(rival.uuid,foreign), "link chain");
        check(!CommittedChain.begin(first,new Object(),log,batch).finish(foreign,batch,result),"rival");
        check(!CommittedChain.begin(first,new Object(),log,batch).finish(first,batch,result),"self");
        CommittedChain mismatch=CommittedChain.begin(first,new Object(),log,batch);
        ItemStack changed=batch.copy();
        changed.getOrCreateTag().putInt("variant",1);
        check(!mismatch.finish(second,changed,result) && !mismatch.finish(second,batch,result),"NBT/reuse");
        CommittedChain replaced=CommittedChain.begin(first,new Object(),log,batch);
        check(links.release(level.dimension(),a) && links.add(team.uuid,first)
                && !replaced.finish(second,batch,result),"relinked");
        expired=CommittedChain.begin(first,new Object(),log,batch);
        Object token=new Object();
        ProcessingTask.quantity(second,ChainLinks.OUTPUT,token,null,log,result,null,8);
        ProcessingTask.record(second,ChainLinks.OUTPUT,token,null,log,result);
        check(team.getProgress(task)==0,"forged evidence");

        IInventory saw=(IInventory)first, bench=(IInventory)second;
        saw.setItem(0,log.copy());
        ItemStack used=saw.removeItem(0,1);
        saw.setItem(1,batch.copy());
        CommittedChain proof=CommittedChain.begin(first,token,used,saw.getItem(1));
        check(proof!=null && CommittedChain.begin(first,token,used,batch)==null,"duplicate");
        bench.setItem(0,saw.removeItem(1,4));
        ItemStack consumed=bench.removeItem(0,4);
        bench.setItem(1,result.copy());
        check(proof.finish(second,consumed,bench.getItem(1)) && !proof.finish(second,consumed,result),"once");
        check(team.getProgress(task)==8 && rival.getProgress(task)==0 && sum(bench,Items.STICK)==8
                && saw.isEmpty() && sum(bench,Items.OAK_PLANKS)==0,"chain ledger");
        System.out.println("LINKED_BATCH log=1 intermediate=4 sticks=8 rival=0 duplicate=0 relink=0");
    }

    static void rollingEdit(TileEntity barrel) {
        ProcessingTask task = (ProcessingTask)tasks[3];
        CompoundNBT original = new CompoundNBT();
        task.writeData(original);
        CompoundNBT changed = original.copy();
        changed.putInt("window", 200);
        task.readData(changed);
        IInventory inventory = (IInventory)barrel;
        for (int i = 0; i < 2; i++) {
            ItemStack stack = new ItemStack(i == 0 ? Items.BREAD : Items.APPLE, 3 - i);
            inventory.setItem(i, stack);
            dev.nstut.questweft.api.ResourceEvents.transferred(barrel, new Object(), inventory.getItem(i));
            check(team.getProgress(task) == 3 - i && rival.getProgress(task) == 0, "Changed window carried over");
            if (i == 0) {
                changed.putString("output", "minecraft:apple");
                task.readData(changed);
            } else team.setProgress(task, 0);
            task.submitTask(team, owner, ItemStack.EMPTY);
            check(team.getProgress(task) == 0, "Filter change or reset retained units");
            inventory.removeItemNoUpdate(i);
        }
        changed.putString("output", "minecraft:bread");
        task.readData(changed);
        task.submitTask(team, owner, ItemStack.EMPTY);
        check(team.getProgress(task) == 0, "Old filter revived history");
        task.readData(original);
        System.out.println("LINKED_BATCH bread=3 edit=0 apple=2 reset=0 restoredBread=0 rival=0");
    }

    static void migration(Quest quest) {
        for (String id : new String[]{"questweft:item_throughput","questweft:item_delivery",
                "questweft:fluid_production","questweft:chain_production","questweft:energy_generation",
                "questweft:energy_consumption","questweft:efficiency"}) {
            ProcessingTask task=(ProcessingTask)TaskType.createTask(quest,id);
            CompoundNBT old=new CompoundNBT();
            old.putString("recipe","test:old");
            old.putString("input","minecraft:stick");
            old.putString("output","minecraft:bread");
            task.readData(old);
            PacketBuffer packet=new PacketBuffer(io.netty.buffer.Unpooled.buffer());
            try {
                task.writeNetData(packet);
                ProcessingTask copy=(ProcessingTask)TaskType.createTask(quest,id);
                copy.readNetData(packet);
                CompoundNBT restored=new CompoundNBT();
                copy.writeData(restored);
                check(packet.readableBytes()==0 && restored.getString("input").equals("minecraft:stick")
                        && restored.getString("recipe").equals("test:old")
                        && restored.getString("output").equals("minecraft:bread"),"stale filter roundtrip "+id);
            } finally { packet.release(); }
        }
        MeasurementTask measure=(MeasurementTask)TaskType.createTask(quest,"questweft:items");
        CompoundNBT spec=new CompoundNBT();
        net.minecraft.nbt.ListNBT tags=new net.minecraft.nbt.ListNBT();
        tags.add(net.minecraft.nbt.StringNBT.valueOf("questweft_sample_7"));
        spec.put("tags",tags);
        measure.readData(spec);
        check(measure.autoSubmitOnPlayerTick()==7,"sample override");
        spec.putInt("duration",10);
        measure.readData(spec);
        check(measure.autoSubmitOnPlayerTick()==1,"sustained cadence");
        System.out.println("LINKED_BATCH roundtrips=7 cadence=7 sustained=1");
    }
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
                check(team.getProgress(file.getTask(0x72B131L))==8 && rival.getProgress(file.getTask(0x72B131L))==0,"chain reload");
                System.out.println("LINKED_BATCH restart=8 rival=0");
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
            check(server.getCommands().performCommand(other.createCommandSourceStack(),"questweft highlight")==0,"foreign highlight");
            migration(tasks[1].quest);
            rollingEdit(level.getBlockEntity(B));
            chain(level,links,file.getTask(0x72B131L));
            if (Boolean.getBoolean("scripted")) scripting(level,file);
            System.out.println("WORKSHOP rival and distant owner refused, primary changed to barrel");
        }
        if (tick==41) {
            check(!expired.finish(level.getBlockEntity(F.west(2)),new ItemStack(Items.OAK_PLANKS,4),new ItemStack(Items.STICK,8)), "expired");
            System.out.println("LINKED_BATCH expired=0");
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

package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.EnumTristate;
import com.feed_the_beast.ftblib.lib.util.NBTUtils;
import com.feed_the_beast.ftbquests.quest.*;
import com.feed_the_beast.ftbquests.quest.reward.*;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import com.mojang.authlib.GameProfile;
import dev.nstut.questweft.api.Processing;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import com.feed_the_beast.ftbquests.quest.task.TaskData;
import dev.nstut.questweft.api.*;
import net.minecraft.tileentity.*;
import net.minecraft.block.BlockHopper;
import net.minecraft.util.EnumFacing;

@Mod(modid="bakerytest", version="0.0.1", dependencies="required-after:questweft")
@Mod.EventBusSubscriber(modid="bakerytest")
public class Bakery {
    static boolean enabled, reload, alias = true;
    static int tick;
    static FakePlayer a, c;
    static TileEntityChest left, right;
    static TileEntityFurnace oven;
    static TileEntityHopper first, second;
    static ServerQuestData team, rival;
    static final short TEAM = 31;
    static final BlockPos ORIGIN = new BlockPos(4, 99, 4);

    @Mod.EventHandler public void prepare(FMLServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();
        if (!new File("disposable-bakery").isFile() || !server.isDedicatedServer()
                || server.isServerInOnlineMode() || !"world".equals(server.getFolderName())) return;
        reload = new File("world/level.dat").exists();
        if (!reload) {
            seed("alpha", TEAM, "WeftA");
            seed("alpha", TEAM, "WeftC");
            seed("rival", 32, "WeftB");
            seed("alpha", TEAM, "WeftD");
        }
        StockIdentity.register(TileEntityChest.class, (tile, view) -> alias && tile == right ? left : tile);
        enabled = true;
    }

    private static UUID id(String key) {
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }
    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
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
    static TaskData<?> data(ServerQuestData owner, int i) {
        return owner.getTaskData(ServerQuestFile.INSTANCE.getTask(0x771200 + i));
    }

    static FakePlayer baker(WorldServer world, String name) {
        return new FakePlayer(world, new GameProfile(id("OfflinePlayer:" + name), name));
    }

    static void setup(MinecraftServer server) {
        WorldServer world = server.getWorld(0);
        world.getChunk(ORIGIN);
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        team = file.getData("alpha");
        rival = file.getData("rival");
        a = baker(world, "WeftA");
        c = baker(world, "WeftC");
        check(file.getData(a) == team && file.getData(c) == team && file.getData(baker(world, "WeftB")) == rival, "teams");
        if (reload) {
            oven = (TileEntityFurnace)world.getTileEntity(ORIGIN.east(6));
            furnace(server, true);
            return;
        }
        world.setBlockState(ORIGIN, Blocks.CHEST.getDefaultState());
        world.setBlockState(ORIGIN.east(3), Blocks.CHEST.getDefaultState());
        world.setBlockState(ORIGIN.east(6), Blocks.FURNACE.getDefaultState());
        left = (TileEntityChest)world.getTileEntity(ORIGIN);
        right = (TileEntityChest)world.getTileEntity(ORIGIN.east(3));
        oven = (TileEntityFurnace)world.getTileEntity(ORIGIN.east(6));
        Bindings links = Bindings.of(server);
        check(links.bind(TEAM, left, true) && !links.bind(TEAM, left, false)
                && !links.bind((short)32, left, false) && links.bind(TEAM, right, false)
                && links.bind(TEAM, oven, false), "links");
        left.setInventorySlotContents(0, new ItemStack(Items.BREAD, 3));
        right.setInventorySlotContents(0, new ItemStack(Items.BREAD, 3));
        furnace(server, false);
        oven.setInventorySlotContents(0, new ItemStack(Blocks.IRON_ORE, 2));
        oven.setInventorySlotContents(1, new ItemStack(Blocks.PLANKS, 2));
        ProcessingTask order = (ProcessingTask)data(team, 4).task;
        for (FakePlayer player : new FakePlayer[]{a,c}) {
            player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.BREAD, 5));
            HandIns.savePlayer(server, player);
        }
        order.quest.canRepeat = true;
        check(!order.payPersonal(team, server, a, 1, id("invalid")) && a.getHeldItemMainhand().getCount() == 5, "repeat debit");
        order.quest.canRepeat = false;
        check(order.payPersonal(team, server, a, 1, id("a1")) && order.payPersonal(team, server, c, 2, id("c2"))
                && data(team,4).progress == 2 && a.experienceTotal + c.experienceTotal == 0, "partials");
        NBTTagCompound edit = new NBTTagCompound();
        order.writeData(edit);
        edit.setString("output", "minecraft:diamond");
        order.readData(edit);
        check(order.payPersonal(team, server, a, 2, id("a2")) && order.payPersonal(team, server, c, 1, id("c1"))
                && !order.payPersonal(team, server, a, 1, id("a3")), "completion");
        verifyPayments(order);
        unconfirmed(server, world);
    }

    static void unconfirmed(MinecraftServer server, WorldServer world) {
        StringBuilder chat = new StringBuilder();
        FakePlayer payer = new FakePlayer(world, new GameProfile(id("OfflinePlayer:WeftD"), "WeftD")) {
            @Override public void sendMessage(net.minecraft.util.text.ITextComponent msg) {
                chat.append(msg.getUnformattedText()).append(" | ");
            }
            @Override public void addExperience(int amount) { /* refuse expected XP after debit */ }
        };
        UUID op = id("unconfirmed");
        payer.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.BREAD, 5));
        int result = server.getCommandManager().executeCommand(payer, "questweft personal 00771204 3 " + op);
        System.out.println("BAKERY UNCERTAIN result=" + result + " held=" + payer.getHeldItemMainhand().getCount() + " " + chat);
        check(payer.getHeldItemMainhand().getCount() == 2 && payer.experienceTotal == 0
                && chat.toString().contains("review hand-in " + op) && !chat.toString().contains("Nothing consumed")
                && !chat.toString().contains("refused") && !chat.toString().contains("paid"), "uncertain message");
    }

    static void furnace(MinecraftServer server, boolean hot) {
        boolean resolved = Bindings.of(server).all(TEAM).stream().anyMatch(link -> link.resolve() == oven);
        check(resolved && oven.isBurning() == hot && oven.getWorld().getBlockState(oven.getPos()).getBlock()
                == (hot ? Blocks.LIT_FURNACE : Blocks.FURNACE), "furnace link or state");
        System.out.println("BAKERY FURNACE reload=" + reload + " tick=" + tick + " hot=" + hot
                + " ingots="+oven.getStackInSlot(2).getCount()+" goal="+data(team,21).progress+" rival="+data(rival,21).progress
                + " linked=" + resolved + " longHold=" + data(team,16).progress);
    }

    static long[] baseline = new long[4];
    static void resources() {
        net.minecraftforge.energy.EnergyStorage source = new net.minecraftforge.energy.EnergyStorage(200,200,200,200);
        net.minecraftforge.energy.EnergyStorage output = new net.minecraftforge.energy.EnergyStorage(125);
        for (int i=0;i<4;i++) baseline[i]=data(team,23+i).progress;
        check(source.extractEnergy(100,true)==100 && source.getEnergyStored()==200,"simulation");
        for (int i=0;i<2;i++) {
            int supplied=source.extractEnergy(100,false);
            int useful=output.receiveEnergy(75,false);
            ItemStack cookie=left.decrStackSize(5,1);
            check(cookie.getItem()==Items.COOKIE && cookie.getCount()==1,"delivery");
            Object token=new Object();
            for (int copy=0;copy<2;copy++) {
                ResourceEvents.consumed(left,token,supplied);
                ResourceEvents.generated(left,token,useful);
                ResourceEvents.converted(left,token,useful,supplied);
                ResourceEvents.delivered(left,token,cookie);
            }
        }
        check(output.getEnergyStored()==125 && source.getEnergyStored()==0 && left.getStackInSlot(5).getCount()==1,"balances");
        int[] delta={125,200,7500,2};
        for (int i=0;i<4;i++) {
            TaskData<?> entry=data(team,23+i);
            check(entry.progress==baseline[i]+delta[i] && data(rival,23+i).progress==0,"delta "+i+" actual="+entry.progress+" prior="+baseline[i]);
            NBTTagCompound tag=new NBTTagCompound();
            entry.task.writeData(tag);
            entry.task.readData(tag);
            check(entry.progress==baseline[i]+delta[i],"unchanged "+i);
            tag.setString("dimension","0");
            entry.task.readData(tag);
            check(entry.progress==0,"reset "+i);
        }
        System.out.println("BAKERY RESOURCES generated=125 consumed=200 peak=7500 surrendered=2 duplicate=0 rival=0 reset=0");
    }

    static void fluid() {
        Object token = new Object();
        check(!Processing.surrender(left, "questweft:fluid_production", token, new ItemStack(Items.BREAD),
                () -> { throw new AssertionError("invalid debit"); }), "fluid surrender");
        Processing.record(left, "questweft:fluid_production", token, null, ItemStack.EMPTY, new ItemStack(Items.BREAD));
        for (String id : new String[]{null, "", " ", "empty", "minecraft:empty", "Water", "water@up", "missing:oil"}) {
            ResourceEvents.fluidProduced(left, token, null, id, 1000);
            ProcessingTask.quantity(left, new net.minecraft.util.ResourceLocation("questweft:fluid_production"),
                    token, null, ItemStack.EMPTY, ItemStack.EMPTY, id, 1000);
            check(data(team,15).progress == 0, "invalid fluid " + id);
        }
        net.minecraftforge.fluids.FluidTank tank=new net.minecraftforge.fluids.FluidTank(1000);
        net.minecraftforge.fluids.FluidStack water=new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER,600);
        check(tank.fill(water,false)==600 && tank.getFluidAmount()==0,"simulated fill");
        ResourceEvents.fluidProduced(left, token, null, "water", tank.fill(water,true));
        ResourceEvents.fluidProduced(left, token, null, "water", 600);
        check(data(team,15).progress == 600, "corrected fluid and duplicate");
        ResourceEvents.fluidProduced(left, new Object(), null, "water", tank.fill(water,true));
        check(tank.getFluidAmount()==1000,"accepted volume");
        check(data(team,15).progress == 1000, "second fluid commit");
        System.out.println("BAKERY FLUID invalid=0 corrected=600 replay=600 next=1000");
    }

    static void verifyPayments(ProcessingTask order) {
        for (FakePlayer player : new FakePlayer[]{a,c})
            check(player.experienceTotal == 7 && player.getHeldItemMainhand().getCount() == 2
                    && order.personalProgress(player) == 3, "player receipt " + player.getName());
    }

    public interface BakeListener {
        void committed(TileEntityChest source, ItemStack input, ItemStack output, Object operation);
    }
    static BakeListener listener;
    public static void onBake(BakeListener callback) { listener = callback; }

    static void scriptCommit() {
        boolean script = net.minecraftforge.fml.common.Loader.isModLoaded("kubejs");
        check(script == (listener != null), "script registration");
        check(data(team,22).progress==0, "no simulation credit");
        left.setInventorySlotContents(4, new ItemStack(Items.WHEAT));
        ItemStack input = left.decrStackSize(4,1);
        check(input.getItem()==Items.WHEAT && left.getStackInSlot(4).isEmpty(), "recipe debit");
        left.setInventorySlotContents(5,new ItemStack(Items.COOKIE,3));
        ItemStack result = left.getStackInSlot(5).copy();
        check(result.getCount()==3,"recipe output");
        if (script) listener.committed(left,input,result,new Object());
        check(data(team,22).progress==(script?3:0) && data(rival,22).progress==0,"script progress");
        System.out.println("BAKERY recipe script="+script+" physical=3 credit="+data(team,22).progress+" rival=0");
    }

    static void partial() {
        for (int i=18; i<=19; i++) {
            Quest q=data(team,i).task.quest;
            q.dependencies.add(data(team,17).task.quest);
            q.dependencyRequirement=i==18 ? DependencyRequirement.ALL_STARTED : DependencyRequirement.ONE_STARTED;
            check(!q.canStartTasks(team), "started dependency was open");
        }
        for (int round=1; round<=2; round++) {
            Object token=new Object();
            for (String key : new String[]{"questweft:energy_generation","questweft:energy_consumption"}) {
                Processing.record(left,key,token,null,ItemStack.EMPTY,new ItemStack(Items.BREAD));
                ProcessingTask.quantity(left,new net.minecraft.util.ResourceLocation(key),token,null,
                        ItemStack.EMPTY,ItemStack.EMPTY,"water",99);
            }
            check(data(team,17).progress==round-1 && data(team,20).progress==(round-1)*3,"wrong type reserved or advanced");
            ResourceEvents.generated(left,token,1);
            ResourceEvents.consumed(left,token,3);
            System.out.println("BAKERY PARTIAL round="+round+" parent="+data(team,17).progress
                    +" all="+data(team,18).progress+" one="+data(team,19).progress+" open="+data(team,20).progress);
            check(data(team,17).progress==round && data(team,20).progress==round*3,"typed increment");
            for (int i=18; i<=19; i++) check(data(team,i).task.quest.canStartTasks(team)
                    && data(team,i).progress==(round-1)*3,"started goal "+i);
        }
    }

    static void batches() {
        ItemStack cocoa = new ItemStack(Items.DYE, 1, 3);
        ItemStack sugar = new ItemStack(Items.SUGAR);
        ItemStack[] results = {new ItemStack(Items.COOKIE, 3), sugar, new ItemStack(Items.COOKIE)};
        check(!data(team,10).task.quest.canStartTasks(team) && !data(team,14).task.quest.canStartTasks(team), "locked");
        for (int round = 1; round <= 2; round++) {
            Object token = new Object();
            // Reverse callback order for the second operation in the very same tick.
            if (round == 1) Processing.record(left, "bakerytest:mix", token, null, cocoa, sugar);
            ResourceEvents.producedBatch(left, token, null, cocoa, results);
            ResourceEvents.producedBatch(left, token, null, cocoa, results);
            ResourceEvents.produced(left, token, null, cocoa, sugar);
            Processing.record(left, "bakerytest:mix", token, null, cocoa, sugar);
            check(data(team,9).progress == 1 && data(team,10).progress == (round-1)*4
                    && data(team,11).progress == round*4 && data(team,12).progress == round*5
                    && data(team,13).progress == round && data(team,14).progress == 0, "mixed output " + round);
            System.out.println("BAKERY batch=" + round + " newlyUnlocked=" + data(team,10).progress
                    + " openCookies=" + data(team,11).progress + " all=" + data(team,12).progress
                    + " sugar=" + data(team,13).progress + " reverse=" + data(team,14).progress);
        }
        Processing.record(left, "bakerytest:mix", new Object(), null, cocoa, sugar);
        check(data(team,14).progress == 1, "next operation");
    }

    static CommittedChain expired;
    static void chains() {
        ItemStack input = new ItemStack(Items.WHEAT, 3);
        ItemStack middle = new ItemStack(Items.SUGAR);
        ItemStack loaf = new ItemStack(Items.BREAD);
        if (tick == 31) {
            expired = CommittedChain.begin(left, new Object(), input, middle);
            return;
        }
        check(!expired.finish(right, middle, loaf), "expired stage");
        check(!CommittedChain.begin(left, new Object(), input, middle).finish(left, middle, loaf), "same tile");
        CommittedChain mismatch = CommittedChain.begin(left, new Object(), input, middle);
        check(!mismatch.finish(right, new ItemStack(Items.SUGAR, 2), loaf)
                && !mismatch.finish(right, middle, loaf), "partial stage");
        Processing.record(right, "questweft:chain_production", new Object(), null, input, loaf);
        check(data(team,8).progress == 0, "unrelated credit");
        for (int i=1; i<=2; i++) {
            // Two controlled fixture stations perform a synchronous test recipe.
            Object token = new Object();
            left.setInventorySlotContents(1, input.copy());
            ItemStack taken = left.removeStackFromSlot(1);
            left.setInventorySlotContents(1, middle.copy());
            CommittedChain chain = CommittedChain.begin(left, token, taken, left.getStackInSlot(1));
            check(CommittedChain.begin(left, token, taken, middle) == null, "duplicate begin");
            right.setInventorySlotContents(1, left.removeStackFromSlot(1));
            ItemStack used = right.removeStackFromSlot(1);
            right.setInventorySlotContents(i+1, loaf.copy());
            check(chain.finish(right, used, right.getStackInSlot(i+1))
                    && !chain.finish(right, used, loaf) && data(team,8).progress == i, "chain amount");
        }
    }

    static void cycle(MinecraftServer server) {
        WorldServer world = server.getWorld(0);
        BlockPos p = ORIGIN.south(3);
        world.setBlockState(p, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.EAST));
        world.setBlockState(p.east(), Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.WEST));
        first = (TileEntityHopper)world.getTileEntity(p);
        second = (TileEntityHopper)world.getTileEntity(p.east());
        check(Bindings.of(server).bind(TEAM, first, false) && Bindings.of(server).bind(TEAM, second, false), "hopper links");
        first.setInventorySlotContents(0, new ItemStack(Items.BREAD));
    }

    @SubscribeEvent(priority=net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST) public static void run(TickEvent.ServerTickEvent event) {
        if (!enabled || event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        try {
            server.getWorld(0).resetUpdateEntityTick();
            if (++tick == 1) {
                setup(server);
                check(EditorDraft.problem("bakerytest:smelting","minecraft:iron_ore").isEmpty()
                        && EditorDraft.problem("bakerytest:smelting","minecraft:stone").contains("iron ore"),
                        "custom editor predicate");
                System.out.println("BAKERY FILTER stone=refused iron_ore=accepted");
            }
            if (reload) {
                data(team,16).submitTask(a, ItemStack.EMPTY);
                if (tick == 20) {
                    furnace(server, true);
                    check(data(team,16).progress == 20, "restarted hold");
                }
                if (tick == 205) {
                    furnace(server,true);
                    check(oven.getStackInSlot(2).getCount()==2 && data(team,21).progress==2
                            && data(team,21).isComplete() && data(rival,21).progress==0,"post-restart completion");
                }
                if (tick < 405) return;
                furnace(server, false);
                check(data(team,16).progress == 0, "cold reading");
                check(data(team,22).progress==(net.minecraftforge.fml.common.Loader.isModLoaded("kubejs")?3:0)
                        && data(rival,22).progress==0, "script restart");
                server.getPlayerList().readPlayerDataFromFile(a);
                server.getPlayerList().readPlayerDataFromFile(c);
                verifyPayments((ProcessingTask)data(team,4).task);
            } else {
                for (int i : new int[]{1,2,5,7,16}) data(team,i).submitTask(a, ItemStack.EMPTY);
                if (tick == 33) batches();
                if (tick == 35) partial();
                if (tick == 36) scriptCommit();
                if (tick == 37) resources();
                if (tick == 34) fluid();
                if (tick == 31 || tick == 32) chains();
                if (tick == 45) {
                    for (int i : new int[]{2,6}) {
                        TaskData<?> entry = data(team,i);
                        check(entry.progress > 0 && !entry.isComplete(), "expected partial goal " + i);
                        long before = entry.progress;
                        NBTTagCompound tag = new NBTTagCompound();
                        entry.task.writeData(tag);
                        entry.task.readData(tag);
                        check(entry.progress == before, "unchanged");
                        tag.setString("dimension", "0");
                        entry.task.readData(tag);
                        check(entry.progress == 0, "changed terms " + i);
                    }
                    System.out.println("BAKERY EDIT furnace hold and hopper reset on new dimension");
                }
                if (tick == 10) {
                    check(data(team,1).progress == 3, "alias "+data(team,1).progress);
                    right.setInventorySlotContents(0, new ItemStack(Items.BREAD, 4));
                }
                if (tick == 20) {
                    check(data(team,1).progress == 0, "ambiguous "+data(team,1).progress);
                    right.setInventorySlotContents(0, new ItemStack(Items.BREAD, 3));
                    alias = false;
                }
                if (tick == 30) {
                    check(data(team,1).isComplete(), "independent");
                    cycle(server);
                }
                if (tick % 40 == 0) System.out.println("BAKERY tick="+tick+" active="+data(team,2).progress+" ingots="+data(team,3).progress+" gross="+data(team,6).progress+" fire="+oven.isBurning()+" links="+Bindings.of(server).all(TEAM).size());
                if (tick < 220) return;
                furnace(server, true);
                check(data(team,21).progress==1 && !data(team,21).isComplete() && oven.getStackInSlot(2).getCount()==1,"first ingot");
                check(first.getStackInSlot(0).getCount()+second.getStackInSlot(0).getCount() == 1, "circulating bread");
                check(oven.getStackInSlot(2).getItem() == Items.IRON_INGOT, "physical output");
            }
            for (int i=1; i<=15; i++) {
                System.out.println("BAKERY goal="+i+" progress="+data(team,i).progress+" rival="+data(rival,i).progress);
                check(data(team,i).isComplete() && data(rival,i).progress == 0, "goal "+i);
            }
            System.out.println("BAKERY PASS "+(reload?"reload":"play")+" players=2 bread=2,2 xp=7,7");
            enabled = false;
            server.initiateShutdown();
        } catch (Throwable error) {
            error.printStackTrace();
            FMLCommonHandler.instance().exitJava(72,true);
        }
    }
}

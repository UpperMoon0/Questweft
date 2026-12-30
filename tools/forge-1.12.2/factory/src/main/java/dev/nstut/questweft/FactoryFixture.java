package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.data.ForgeTeam;
import com.feed_the_beast.ftblib.lib.data.TeamType;
import com.feed_the_beast.ftblib.lib.data.Universe;
import com.feed_the_beast.ftbquests.quest.Chapter;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import java.util.Arrays;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import com.mojang.authlib.GameProfile;
import com.feed_the_beast.ftbquests.quest.task.TaskData;
import net.minecraftforge.common.util.FakePlayer;
import mekanism.common.MekanismBlocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.inventory.IInventory;
import mekanism.api.energy.IStrictEnergyStorage;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.ThreadedFileIOBase;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod(modid = "weftfactoryfixture", version = "0.0.1", serverSideOnly = true, dependencies = "required-after:questweft_mekanism")
@Mod.EventBusSubscriber(modid = "weftfactoryfixture")
public final class FactoryFixture {
    private static final String MODE = System.getProperty("weft.factory", "off");
    private static final BlockPos POS = new BlockPos(2049, 80, 2049);
    private static final short TEAM = 41, RIVAL = 42;
    private static final int TASK = 0x761003;
    private static TileEntity machine;
    private static int[] lanes() {
        try {
            return (int[]) machine.getClass().getField("progress").get(machine);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static IInventory slots() { return (IInventory) machine; }
    private static IStrictEnergyStorage power() { return (IStrictEnergyStorage) machine; }
    private static int ticks;
    private static boolean finished;
    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private static void setup(MinecraftServer server, WorldServer world) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        check(file.chapters.isEmpty(), "Requires a blank disposable quest file");
        Chapter chapter = new Chapter(file);
        chapter.id = TASK - 2;
        Quest quest = new Quest(chapter);
        quest.id = TASK - 1;
        Task task = TaskType.createTask(quest, "questweft_mekanism:factory_processing");
        task.id = TASK;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("count", 1000);
        tag.setString("output", "minecraft:iron_ingot");
        task.readData(tag);
        file.chapters.add(chapter);
        chapter.quests.add(quest);
        quest.tasks.add(task);
        file.refreshIDMap();
        file.saveNow();
        for (short id : new short[]{TEAM, RIVAL}) {
            Universe u = Universe.get();
            ForgeTeam team = new ForgeTeam(u, id, "factory" + id, TeamType.SERVER);
            u.addTeam(team);
            team.markDirty();
            file.getData(id).createTaskData(task);
        }
        world.setBlockState(POS, MekanismBlocks.MachineBlock.getStateFromMeta(5));
        machine = world.getTileEntity(POS);
        for (int i = 5; i < 8; ++i) slots().setInventorySlotContents(i, new ItemStack(Blocks.IRON_ORE, 2));
        slots().setInventorySlotContents(8, new ItemStack(Blocks.DIRT, 64));
        power().setEnergy(0);
        machine.markDirty();
        check(Bindings.of(server).bind(TEAM, machine, true), "Binding rejected");
    }

    private static long progress(short team) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        return file.getData(team).getTaskData(file.getTask(TASK)).progress;
    }

    private static int amount(int start, int end, boolean inputs) {
        int result = 0;
        for (int i = start; i < end; i++) {
            ItemStack stack = slots().getStackInSlot(i);
            if (!stack.isEmpty()) {
                if (i == 8 && stack.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.DIRT)) continue;
                check(stack.getItem() == (inputs ? net.minecraft.item.Item.getItemFromBlock(Blocks.IRON_ORE)
                        : Items.IRON_INGOT), "Unexpected stack " + stack);
                result += stack.getCount();
            }
        }
        return result;
    }

    private static void snapshot(String label) {
        int pending = amount(5, 8, true);
        int made = amount(8, 11, false);
        System.out.println("FACTORY " + MODE + " " + label + " t=" + ticks + " pending=" + pending
                + " ingots=" + made + " team=" + progress(TEAM) + " rival=" + progress(RIVAL)
                + " lanes=" + Arrays.toString(lanes()) + " slot8=" + slots().getStackInSlot(8));
        check(pending + made == 6 && progress(TEAM) == made && progress(RIVAL) == 0, "Ledger mismatch");
    }

    private static void save(MinecraftServer server, WorldServer world) throws Exception {
        long start = System.nanoTime();
        machine.markDirty();
        server.saveAllWorlds(true);
        world.getChunkProvider().flushToDisk();
        ThreadedFileIOBase.getThreadedIOInstance().waitForFinish();
        System.out.println("FACTORY " + MODE + " saveNs=" + (System.nanoTime() - start));
    }

    private static final int WARM = 50, SAMPLES = 200;
    private static final int TEAMS = MODE.startsWith("load") ? Integer.parseInt(MODE.substring(4)) : 0;
    private static final long[] nanos = new long[SAMPLES];
    private static final FakePlayer[] observers = new FakePlayer[2];
    private static final TaskData[][] active = new TaskData[2][8];
    private static TileEntity second;
    private static int polls;

    private static void loadStart(MinecraftServer server, WorldServer world) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        Bindings state = Bindings.of(server);
        slots().setInventorySlotContents(8, ItemStack.EMPTY);
        world.setBlockState(POS.east(2), MekanismBlocks.MachineBlock.getStateFromMeta(5));
        second = world.getTileEntity(POS.east(2));
        for (int i = 5; i < 8; i++) ((IInventory) second).setInventorySlotContents(i, new ItemStack(Blocks.IRON_ORE, 2));
        if (TEAMS == 0) state.unbind(TEAM);
        if (TEAMS == 2) check(state.bind(RIVAL, second, true), "Second binding rejected");
        for (int team = 0; team < 2; team++) {
            String name = "Weft" + (char) ('A' + team);
            UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
            observers[team] = new FakePlayer(world, new GameProfile(id, name));
        }
        Quest quest = file.getTask(TASK).quest;
        for (int i = 0; i < active[0].length; ++i) {
            Task metric = TaskType.createTask(quest, "questweft_mekanism:energy_joules");
            metric.id = TASK + 1 + i;
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("scope", "RADIUS");
            tag.setInteger("radius", 16);
            tag.setLong("threshold", i + 1);
            tag.setInteger("duration", 1000);
            metric.readData(tag);
            quest.tasks.add(metric);
            for (int team = 0; team < 2; team++) {
                short uid = team == 0 ? TEAM : RIVAL;
                file.getData(uid).createTaskData(metric);
                active[team][i] = file.getData(uid).getTaskData(metric);
            }
        }
        file.refreshIDMap();
    }

    @SubscribeEvent public static void observe(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.START || event.world.provider.getDimension() != 0
                || second == null || ticks > WARM + SAMPLES) return;
        for (int i = 0; i < TEAMS; i++) for (TaskData metric : active[i]) {
            metric.submitTask(observers[i], ItemStack.EMPTY);
            polls++;
        }
    }

    private static long heap() {
        System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }

    private static void loadTick(MinecraftServer server, WorldServer world) throws Exception {
        Bindings state = Bindings.of(server);
        if (ticks == 0) loadStart(server, world);
        if (ticks > WARM && ticks <= WARM + SAMPLES)
            nanos[ticks - WARM - 1] = server.tickTimeArray[server.getTickCounter() % 100];
        if (ticks < WARM + SAMPLES) {
            power().setEnergy(power().getMaxEnergy());
            IStrictEnergyStorage other = (IStrictEnergyStorage) second;
            other.setEnergy(other.getMaxEnergy());
        } else if (ticks == WARM + SAMPLES) {
            check(polls == TEAMS * 8 * ticks, "Wrong poll count " + polls);
            check(state.subscriptions.size() == TEAMS * 8, "Missing subscriptions");
            for (int i = 0; i < TEAMS; i++) for (TaskData metric : active[i])
                check(metric.progress == 240, "Sustained reading " + metric.progress);
            for (int i = 0; i < 2; i++) {
                IInventory inventory = (IInventory) (i == 0 ? machine : second);
                for (int j = 0; j < 3; ++j) {
                    ItemStack output = inventory.getStackInSlot(8 + j);
                    check(output.getItem() == Items.IRON_INGOT && output.getCount() == 1
                            && inventory.getStackInSlot(5 + j).getCount() == 1, "Wrong throughput");
                }
            }
            check(progress(TEAM) == (TEAMS > 0 ? 3 : 0) && progress(RIVAL) == (TEAMS > 1 ? 3 : 0), "Wrong credit");
            System.out.println("FACTORY " + MODE + " tickNs=" + Arrays.toString(nanos));
            System.out.println("FACTORY " + MODE + " ingots=6 team=" + progress(TEAM) + " rival=" + progress(RIVAL)
                    + " polls=" + polls + " active=" + state.subscriptions.size() + " heapBytes=" + heap()
                    + " connections=" + server.getPlayerList().getPlayers().size());
            save(server, world);
            state.unbind(TEAM);
            state.unbind(RIVAL);
            world.getChunkProvider().queueUnload(world.getChunk(POS));
        } else if (ticks == WARM + SAMPLES + 10) {
            check(state.subscriptions.size() == 0 && polls == TEAMS * 8 * (WARM + SAMPLES), "Idle retention");
            check(!world.isBlockLoaded(POS, false) && world.getPersistentChunks().isEmpty(), "Chunk retained");
            System.out.println("FACTORY PASS " + MODE + " idle=0 forced=0 loaded=false heapBytes=" + heap());
            finished = true;
            server.initiateShutdown();
        }
        ticks++;
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (finished || MODE.equals("off") || event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        world.resetUpdateEntityTick(); // no clients online, prevent the vanilla 300-tick idle pause
        if (machine == null) {
            check(!world.isBlockLoaded(POS, false), "Remote chunk already loaded");
            world.getChunk(POS);
            if (MODE.equals("seed")) {
                setup(server, world);
                snapshot("seed");
                save(server, world);
                finished = true;
                server.initiateShutdown();
                return;
            }
            machine = world.getTileEntity(POS);
            check(Bindings.of(server).terminal(TEAM) == machine, "Binding not restored");
            snapshot("loaded");
            check(slots().getStackInSlot(8).getCount() == 64, "Missing output obstruction");
            check(progress(TEAM) == (MODE.equals("resume") ? 2 : 0), "Wrong restored total");
        }
        if (MODE.startsWith("load")) {
            loadTick(server, world);
            return;
        }
        power().setEnergy(power().getMaxEnergy());
        if (MODE.equals("resume") && ticks == 0) ticks = 250;
        if (ticks == 250) {
            snapshot("blocked");
            check(progress(TEAM) == 2 && lanes()[0] == 0, "Blocked lane");
            if (MODE.equals("clean") || MODE.equals("force")) {
                save(server, world);
                finished = true;
                if (MODE.equals("force")) FMLCommonHandler.instance().exitJava(72, true);
                server.initiateShutdown();
                return;
            }
            slots().setInventorySlotContents(8, ItemStack.EMPTY);
        }
        if (ticks == 660) {
            snapshot("drained");
            check(progress(TEAM) == 6, "Missing output");
            System.out.println("FACTORY PASS " + MODE);
            finished = true;
            server.initiateShutdown();
        }
        ++ticks;
    }
}

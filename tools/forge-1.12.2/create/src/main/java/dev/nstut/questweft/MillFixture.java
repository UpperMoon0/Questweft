package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.data.ForgeTeam;
import com.feed_the_beast.ftblib.lib.data.TeamType;
import com.feed_the_beast.ftblib.lib.data.Universe;
import com.feed_the_beast.ftbquests.quest.Chapter;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.melonstudios.createlegacy.block.ModBlocks;
import com.melonstudios.createlegacy.block.kinetic.BlockHandCrank;
import com.melonstudios.createlegacy.tileentity.TileEntityHandCrank;
import com.melonstudios.createlegacy.tileentity.TileEntityMillstone;
import net.minecraft.util.EnumFacing;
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

@Mod(modid = "weftmillfixture", version = "0.0.1", serverSideOnly = true, dependencies = "required-after:questweft_create")
@Mod.EventBusSubscriber(modid = "weftmillfixture")
public final class MillFixture {
    private static final String MODE = System.getProperty("weft.factory", "off");
    private static final BlockPos POS = new BlockPos(2049, 80, 2049);
    private static final short TEAM = 41, RIVAL = 42;
    private static final int TASK = 0x771003;
    private static TileEntityMillstone machine;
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
        Task task = TaskType.createTask(quest, "questweft_create:milling");
        task.id = TASK;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("count", 1000);
        tag.setString("input", "minecraft:wool");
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
        world.setBlockState(POS, ModBlocks.MILLSTONE.getDefaultState());
        world.setBlockState(POS.down(), ModBlocks.HAND_CRANK.getDefaultState()
                .withProperty(BlockHandCrank.FACING, EnumFacing.DOWN));
        machine = (TileEntityMillstone) world.getTileEntity(POS);
        machine.setInventorySlotContents(0, new ItemStack(Blocks.WOOL, 2));
        machine.setInventorySlotContents(1, new ItemStack(Blocks.DIRT, 64));
        machine.markDirty();
        check(Bindings.of(server).bind(TEAM, machine, true), "Binding rejected");
    }

    private static long progress(short team) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        return file.getData(team).getTaskData(file.getTask(TASK)).progress;
    }

    private static void save(MinecraftServer server, WorldServer world) throws Exception {
        long start = System.nanoTime();
        machine.markDirty();
        server.saveAllWorlds(true);
        world.getChunkProvider().flushToDisk();
        ThreadedFileIOBase.getThreadedIOInstance().waitForFinish();
        System.out.println("FACTORY " + MODE + " saveNs=" + (System.nanoTime() - start));
    }

    private static int work() {
        return machine.writeToNBT(new NBTTagCompound()).getInteger("progress");
    }

    private static void snapshot(String label) {
        int wool = machine.getStackInSlot(0).getCount();
        ItemStack out = machine.getStackInSlot(1);
        int string = out.getItem() == Items.STRING ? out.getCount() : 0;
        System.out.println("FACTORY " + MODE + " " + label + " t=" + ticks + " wool=" + wool
                + " string=" + string + " team=" + progress(TEAM) + " rival=" + progress(RIVAL)
                + " work=" + work() + " rpm=" + machine.speed() + " slot1=" + out);
        check(wool + progress(TEAM) == 2 && string == 2 * progress(TEAM) && progress(RIVAL) == 0, "Ledger mismatch");
    }

    private static boolean checkpoint;

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (finished || MODE.equals("off") || event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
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
            machine = (TileEntityMillstone) world.getTileEntity(POS);
            check(Bindings.of(server).terminal(TEAM) == machine, "Binding not restored");
            snapshot("loaded");
            checkpoint = MODE.equals("resume");
            if (checkpoint) check(progress(TEAM) == 1 && work() > 0, "Missing work after restart");
            else check(machine.getStackInSlot(1).getCount() == 64 && progress(TEAM) == 0, "No obstruction");
        }
        if (ticks % 5 == 0) ((TileEntityHandCrank) world.getTileEntity(POS.down())).resetTimer();
        if (ticks == 15 && !checkpoint) {
            snapshot("blocked");
            check(progress(TEAM) == 0 && Math.abs(machine.speed()) == 16, "Blocked output counted or missing power");
            machine.setInventorySlotContents(1, ItemStack.EMPTY);
        }
        if (!checkpoint && progress(TEAM) == 1 && work() > 0) {
            snapshot("active");
            checkpoint = true;
            if (MODE.equals("clean") || MODE.equals("force")) {
                save(server, world);
                finished = true;
                if (MODE.equals("force")) FMLCommonHandler.instance().exitJava(72, true);
                server.initiateShutdown();
                return;
            }
        }
        if (ticks == 155) {
            snapshot("drained");
            check(checkpoint && progress(TEAM) == 2, "Missing output");
            System.out.println("FACTORY PASS " + MODE);
            finished = true;
            server.initiateShutdown();
        }
        ++ticks;
    }
}

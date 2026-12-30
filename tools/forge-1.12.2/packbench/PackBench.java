package dev.nstut.questweft;

import appeng.api.util.AEPartLocation;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.me.helpers.MachineSource;
import appeng.tile.crafting.TileCraftingTile;
import appeng.util.item.AEItemStack;
import com.raoulvdberge.refinedstorage.api.network.INetwork;
import com.melonstudios.createlegacy.block.ModBlocks;
import com.melonstudios.createlegacy.block.kinetic.BlockHandCrank;
import com.melonstudios.createlegacy.tileentity.TileEntityHandCrank;
import com.melonstudios.createlegacy.tileentity.TileEntityMillstone;
import io.netty.channel.*;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import net.minecraftforge.fml.relauncher.Side;
import java.util.concurrent.Future;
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

@Mod(modid = "weftpackbench", version = "0.0.1", serverSideOnly = true, dependencies = "required-after:questweft_mekanism")
@Mod.EventBusSubscriber(modid = "weftpackbench")
public final class PackBench {
    private static final String MODE = System.getProperty("weft.bench", "off");
    private static final BlockPos POS = new BlockPos(2049, 80, 2049);
    private static final short TEAM = 51, RIVAL = 52;
    private static final int TASK = 0x761003;
    private static TileEntity machine;
    private static IInventory slots() { return (IInventory) machine; }
    private static IStrictEnergyStorage power() { return (IStrictEnergyStorage) machine; }
    private static int ticks;
    private static boolean finished;
    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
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
        System.out.println("PACKBENCH " + MODE + " saveNs=" + (System.nanoTime() - start));
    }

    @jdk.jfr.Name("questweft.ServerTick")
    @jdk.jfr.StackTrace(false)
    public static final class ProfileTick extends jdk.jfr.Event {
        public int sample;
        public long gameNanos;
        public long cpuNanos;
        public long observerNanos;
        public long observerCpuNanos;
        public int encodedPackets;
        public int encodedBytes;
    }

    private static final boolean PROFILING = Boolean.getBoolean("weft.profile");
    private static ProfileTick marker;
    private static final ThreadMXBean CPU = ManagementFactory.getThreadMXBean();
    private static long tickCpuStart;
    private static int encoded, payloadBytes;

    private static final int WARM = 50, SAMPLES = 200;
    private static final int TEAMS = MODE.equals("off") ? 0 : Integer.parseInt(MODE);
    private static final long[] nanos = new long[SAMPLES];
    private static final FakePlayer[] observers = new FakePlayer[2];
    private static final TaskData[][] active = new TaskData[2][8];
    private static TileEntity second;
    private static int polls;

    private static void loadStart(MinecraftServer server, WorldServer world) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        Bindings state = Bindings.of(server);
        world.setBlockState(POS, MekanismBlocks.MachineBlock.getStateFromMeta(5));
        machine = world.getTileEntity(POS);
        for (int i = 5; i < 8; ++i) slots().setInventorySlotContents(i, new ItemStack(Blocks.IRON_ORE, 2));
        if (TEAMS > 0) check(state.bind(TEAM, machine, false), "First factory binding");
        world.setBlockState(MILL, ModBlocks.MILLSTONE.getDefaultState());
        world.setBlockState(MILL.down(), ModBlocks.HAND_CRANK.getDefaultState()
                .withProperty(BlockHandCrank.FACING, EnumFacing.DOWN));
        mill = (TileEntityMillstone) world.getTileEntity(MILL);
        mill.setInventorySlotContents(0, new ItemStack(Blocks.WOOL, 2));
        if (TEAMS > 0) check(state.bind(TEAM, mill, false), "Mill binding");
        rs = (INetwork) world.getTileEntity(ROOT);
        cpu = (TileCraftingTile) world.getTileEntity(ROOT.east(2).south(3));
        chest = (IInventory) world.getTileEntity(ROOT.east(2));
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
        Quest quest = file.getTask(RS).quest;
        add(quest, "questweft_create:milling", TASK - 1, "input", "minecraft:wool");
        add(quest, "questweft_mekanism:factory_processing", TASK, "output", "minecraft:iron_ingot");
        ChannelPipeline pipeline = NetworkRegistry.INSTANCE.getChannel("ftbquests", Side.SERVER).pipeline();
        // Outbound Netty traversal is tail to head. Observe the encoded buffer before
        // FMLOutboundHandler selects recipients. Never consume or retain the buffer.
        pipeline.addAfter("fml:outbound", "packbench:encoded", new ChannelOutboundHandlerAdapter() {
            @Override public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                if (ticks > WARM && ticks <= WARM + SAMPLES && msg instanceof FMLProxyPacket) {
                    FMLProxyPacket packet = (FMLProxyPacket) msg;
                    int bytes = packet.payload().readableBytes();
                    encoded++;
                    payloadBytes += bytes;
                    if (marker != null) {
                        marker.encodedPackets++;
                        marker.encodedBytes += bytes;
                    }
                }
                ctx.write(msg, promise);
            }
        });
        pipeline.addLast(new ChannelOutboundHandlerAdapter() {
            @Override public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                if (ticks > WARM && ticks <= WARM + SAMPLES) {
                    packets++;
                    if (msg.getClass().getSimpleName().equals("MessageUpdateTaskProgress")) updates++;
                }
                ctx.write(msg, promise);
            }
        });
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

    @SubscribeEvent public static void observe(TickEvent.WorldTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.START || event.world.provider.getDimension() != 0
                || second == null || ticks > WARM + SAMPLES) return;
        if (ticks > WARM) craft((WorldServer) event.world);
        long start = marker == null ? 0 : System.nanoTime();
        long cpu = marker == null ? 0 : CPU.getCurrentThreadCpuTime();
        for (int i = 0; i < TEAMS; i++) for (TaskData metric : active[i]) {
            metric.submitTask(observers[i], ItemStack.EMPTY);
            polls++;
        }
        if (marker != null) {
            marker.observerCpuNanos = CPU.getCurrentThreadCpuTime() - cpu;
            marker.observerNanos = System.nanoTime() - start;
        }
    }

    private static long heap() {
        System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }

    private static void loadTick(MinecraftServer server, WorldServer world) throws Exception {
        Bindings state = Bindings.of(server);
        if (ticks == 0) {
            loadStart(server, world);
            if (PROFILING) {
                check(CPU.isCurrentThreadCpuTimeSupported() && CPU.isThreadCpuTimeEnabled(), "Thread CPU clock unavailable");
                CPU.getCurrentThreadCpuTime();
                ProfileTick warmup = new ProfileTick();
                warmup.begin();
                warmup.end();
                warmup.commit();
            }
        }
        if (ticks >= WARM && ticks < WARM + SAMPLES) {
            if (ticks % 5 == 0) ((TileEntityHandCrank) world.getTileEntity(MILL.down())).resetTimer();
            if (ticks == 150) {
                chest.setInventorySlotContents(0, ItemStack.EMPTY);
                chest.setInventorySlotContents(1, ItemStack.EMPTY);
            }
        }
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
            ledger();
            System.out.println("PACKBENCH " + MODE + " tickNs=" + Arrays.toString(nanos));
            System.out.println("PACKBENCH " + MODE + " ingots=6 team=" + progress(TEAM) + " rival=" + progress(RIVAL)
                    + " polls=" + polls + " active=" + state.subscriptions.size() + " heapBytes=" + heap()
                    + " connections=" + server.getPlayerList().getPlayers().size());
            save(server, world);
            state.unbind(TEAM);
            state.unbind(RIVAL);
            world.getChunkProvider().queueUnload(world.getChunk(POS));
        } else if (ticks == WARM + SAMPLES + 10) {
            boolean retained = world.isBlockLoaded(POS, false);
            System.out.println("PACKBENCH " + MODE + " initialLoaded=" + retained + " forced=" + world.getPersistentChunks().size()
                    + " idle=" + state.subscriptions.size());
            // A live grid may immediately revisit the chunk. Retire the fixture after measuring its first unload.
            if (retained) {
                for (BlockPos pos : new java.util.ArrayList<>(world.getChunk(POS).getTileEntityMap().keySet()))
                    if (pos.getY() >= 79) world.setBlockToAir(pos);
            }
        } else if (ticks == WARM + SAMPLES + 15 && world.isBlockLoaded(POS, false)) {
            world.getChunkProvider().queueUnload(world.getChunk(POS));
        } else if (ticks == WARM + SAMPLES + 25) {
            check(state.subscriptions.size() == 0 && polls == TEAMS * 8 * (WARM + SAMPLES), "Idle retention");
            check(!world.isBlockLoaded(POS, false) && world.getPersistentChunks().isEmpty(), "Chunk retained");
            System.out.println("PACKBENCH PASS teams=" + MODE + " idle=0 forced=0 loaded=false heapBytes=" + heap());
            finished = true;
            server.initiateShutdown();
        }
        ticks++;
    }

    private static final BlockPos ROOT = new BlockPos(2052, 80, 2052), MILL = POS.south(8);
    private static final int RS = 0x751003;
    private static TileEntityMillstone mill;
    private static TileCraftingTile cpu;
    private static INetwork rs;
    private static IInventory chest;
    private static Future<ICraftingJob> plan;
    private static boolean started;
    private static int packets, updates;

    private static void add(Quest quest, String type, int id, String key, String item) {
        Task task = TaskType.createTask(quest, type);
        task.id = id;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("scope", "LINKED");
        tag.setString(key, item);
        tag.setLong("count", 1000);
        task.readData(tag);
        quest.tasks.add(task);
        for (short team : new short[]{TEAM, RIVAL}) ServerQuestFile.INSTANCE.getData(team).createTaskData(task);
    }

    private static void craft(WorldServer world) throws Exception {
        IGridNode node = cpu.getGridNode(AEPartLocation.INTERNAL);
        check(node != null && node.isActive() && cpu.getCluster() != null && rs.canRun(), "Storage offline");
        if (started) return;
        ICraftingGrid grid = node.getGrid().getCache(ICraftingGrid.class);
        MachineSource source = new MachineSource(cpu);
        if (plan == null) {
            plan = grid.beginCraftingJob(world, node.getGrid(), source,
                    AEItemStack.fromItemStack(new ItemStack(Items.GOLD_NUGGET, 36)), null);
        } else if (plan.isDone()) {
            check(grid.submitJob(plan.get(), null, (CraftingCPUCluster) cpu.getCluster(), false, source) != null,
                    "AE2 order failed");
            check(rs.getCraftingManager().request(null, new ItemStack(Items.IRON_NUGGET), 36) != null,
                    "RS order failed");
            started = true;
        }
    }

    private static void ledger() {
        int gold = 0, iron = 0;
        for (int slot = 0; slot < chest.getSizeInventory(); ++slot) {
            ItemStack stack = chest.getStackInSlot(slot);
            if (stack.getItem() == Items.GOLD_NUGGET) gold += stack.getCount();
            if (stack.getItem() == Items.IRON_NUGGET) iron += stack.getCount();
        }
        check(started && gold == 36 && iron == 36, "Chest gold=" + gold + " iron=" + iron);
        check(!((CraftingCPUCluster) cpu.getCluster()).isBusy() && rs.getCraftingManager().getTasks().isEmpty(), "Jobs pending");
        check(mill.getStackInSlot(0).isEmpty() && mill.getStackInSlot(1).getItem() == Items.STRING
                && mill.getStackInSlot(1).getCount() == 4, "Mill output " + mill.getStackInSlot(1));
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        for (int id : new int[]{RS, RS + 1, TASK - 1}) {
            long actual = file.getData(TEAM).getTaskData(file.getTask(id)).progress;
            check(actual == (TEAMS == 0 ? 0 : id == TASK - 1 ? 2 : 1), "Wrong credit " + id + "=" + actual);
            check(file.getData(RIVAL).getTaskData(file.getTask(id)).progress == 0, "Misattributed output");
        }
        check(encoded == updates && packets == updates && payloadBytes >= encoded, "FTB encoding mismatch");
        System.out.println("PACKBENCH " + MODE + " gold=" + gold + " iron=" + iron + " string="
                + mill.getStackInSlot(1).getCount() + " ftbWrites=" + packets + " updates=" + updates
                + " encoded=" + encoded + " payloadBytes=" + payloadBytes);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (finished || MODE.equals("off")) return;
        if (event.phase == TickEvent.Phase.START) {
            if (PROFILING && ticks > WARM && ticks <= WARM + SAMPLES) {
                marker = new ProfileTick();
                marker.sample = ticks - WARM;
                tickCpuStart = CPU.getCurrentThreadCpuTime();
                marker.begin();
            }
            return;
        }
        if (marker != null) {
            marker.end();
            marker.cpuNanos = CPU.getCurrentThreadCpuTime() - tickCpuStart;
            MinecraftServer current = FMLCommonHandler.instance().getMinecraftServerInstance();
            marker.gameNanos = current.tickTimeArray[current.getTickCounter() % 100];
            marker.commit();
            marker = null;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        if (ticks == 0) {
            check(!world.isBlockLoaded(POS, false), "Chunk already loaded");
            world.getChunk(POS);
        }
        loadTick(server, world);
    }
}

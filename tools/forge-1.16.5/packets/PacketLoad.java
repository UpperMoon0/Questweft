package dev.nstut.questweft;

import net.minecraft.entity.player.ServerPlayerEntity;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.components.millstone.MillstoneTileEntity;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.inventory.slot.FactoryInputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.Direction;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Hand;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.block.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.state.properties.BlockStateProperties;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.server.ServerLifecycleHooks;

import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Dedicated, offline disposable worlds only. Requires a marker and an explicit team count. */
@Mod.EventBusSubscriber(modid = "questweft")
public final class PacketLoad {
    private static final BlockPos MILL = new BlockPos(1605, 100, 1605), FACTORY = MILL.east(3), BARREL = MILL.south(2);
    private static final boolean SOAK = Boolean.getBoolean("weft.soak");
    private static final boolean LONG = Boolean.getBoolean("weft.long");
    private static final BlockPos PIPE = MILL.north(3);
    private Task freight;
    private int removedStone, removedIron, fed;
    private final StringBuilder transfers = new StringBuilder("tick,offered,received,credited,rival\n");
    private static final int BASE = 10, BEGIN = BASE + 40, END = BEGIN + (LONG ? 12000 : SOAK ? 3600 : 440), COOL = END + 160;
    private final int teams = Integer.getInteger("weft.teams", -1);
    private final List<ServerPlayerEntity> players = new ArrayList<>();
    private final List<TeamData> data = new ArrayList<>();
    private final List<Task> scans = new ArrayList<>();
    private Task gravel, iron;
    private Object state;
    private final Map<String, Field> fields = new HashMap<>();
    private final StringBuilder csv = new StringBuilder("tick,phase,elapsed_ns,packets,heap_after_gc_bytes,players,machines,teams,subscriptions,loaded_chunks,forced_chunks,retained,polls,output\n");
    private final StringBuilder trace = new StringBuilder("sample,server_tick,epoch_ms,vanilla_ns,io_ns,gravel,iron,owner_mill,owner_factory,rival\n");
    private int t, last, sample, subscriptions, polls, retained;
    private long start, epoch, io;
    private final com.sun.management.ThreadMXBean clock =
            (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
    private final List<java.lang.management.GarbageCollectorMXBean> collectors =
            java.lang.management.ManagementFactory.getGarbageCollectorMXBeans();
    private final StringBuilder profile = new StringBuilder("sample,cpu_ns,allocated_bytes,gc_ms\n");
    private long cpu, allocated, gc;

    private long collectorMillis() {
        long total = 0;
        for (int i = 0; i < collectors.size(); i++) total += collectors.get(i).getCollectionTime();
        return total;
    }
    private String phase;
    private boolean done, waiting;
    private int loading, settling;
    private final List<PacketMeter> meters = new ArrayList<>();
    private final StringBuilder packets = new StringBuilder("tick,player,in,out\n");
    private final StringBuilder payloads = new StringBuilder("tick,player,direction,channel,count\n");

    private int drain(int tick) {
        synchronized (PacketMeter.class) {
            int count = 0;
            for (PacketMeter meter : meters) count += meter.drain(tick, packets, payloads);
            return count;
        }
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (RUN.teams >= 0 && Files.exists(Paths.get("disposable-load")))
            ServerQuestFile.INSTANCE.getData((ServerPlayerEntity)e.getPlayer()).setLocked(true);
    }

    private static final PacketLoad RUN = new PacketLoad();

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (RUN.teams < 0 || RUN.teams > 3 || RUN.done) return;
        if (RUN.t == 0 && !Files.isRegularFile(Paths.get("disposable-load"))) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (RUN.teams == 3) {
            if (event.phase == TickEvent.Phase.END && ++RUN.t == 10) {
                check(server.isDedicatedServer() && !server.usesAuthentication(), "Dedicated offline only");
                RUN.createTasks(server);
                ServerQuestFile.INSTANCE.saveNow();
                RUN.done = true;
                System.out.println("WEFT_SEED_READY");
                server.halt(false);
            }
            return;
        }
        if (RUN.t == 0 && RUN.state == null) {
            Path root = Paths.get(System.getProperty("weft.root"));
            String run = System.getProperty("weft.run");
            if (event.phase != TickEvent.Phase.START) return;
            if (!Files.exists(root.resolve("ready-" + run))) Files.createFile(root.resolve("ready-" + run));
            if (!Files.exists(root.resolve("WeftA-" + run)) || !Files.exists(root.resolve("WeftB-" + run)) ||
                    ++RUN.settling < 60) return;
        }
        if (event.phase == TickEvent.Phase.START) RUN.pre(server);
        else RUN.post(server);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private void init(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Expected dedicated offline JVM");
        Class<?> type = Class.forName("dev.nstut.questweft.Bindings");
        Method of = type.getDeclaredMethod("of", MinecraftServer.class);
        of.setAccessible(true);
        state = of.invoke(null, server);
        for (String key : Arrays.asList("current", "previous", "bindings", "owners", "readings", "searches", "lockedAtCommit")) {
            Field f = type.getDeclaredField(key);
            f.setAccessible(true);
            fields.put(key, f);
        }
        for (String name : Arrays.asList("WeftA", "WeftB")) {
            UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
            ServerPlayerEntity player = server.getPlayerList().getPlayer(id);
            check(player != null && player.getGameProfile().getName().equals(name), "Offline identity mismatch");
            players.add(player);
            TeamData team = ServerQuestFile.INSTANCE.getData(player);
            check(team.uuid.equals(id) && team.isLocked(), "Incorrect initial team");
            data.add(team);
            meters.add(new PacketMeter(name, player.connection.connection.channel()));
        }
    }

    private void link(String method, int team, TileEntity block) throws Exception {
        Method m = state.getClass().getDeclaredMethod(method, UUID.class, TileEntity.class);
        m.setAccessible(true);
        check((Boolean)m.invoke(state, data.get(team).uuid, block), "Link failed");
    }

    private int entries(String field) throws IllegalAccessException {
        return ((Map<?, ?>) fields.get(field).get(state)).size();
    }

    private Task task(MinecraftServer server, Quest quest, long id, String type, String filter) {
        Task task = TaskType.createTask(quest, type);
        task.id = id;
        CompoundNBT tag = new CompoundNBT();
        boolean grid = type.endsWith(":online");
        tag.putString("scope", grid || type.endsWith(":item_throughput") ? "LINKED" : "AREA");
        tag.putString("dimension", "minecraft:overworld");
        tag.putString("corners", "1600 99 1600 1615 102 1615");
        tag.putString("filter", filter);
        tag.putLong("count", 100000);
        tag.putLong("threshold", grid ? 1 : 100000);
        tag.putInt("duration", grid ? (LONG ? 30000 : 7200) : 600);
        task.readData(tag);
        task.onCreated();
        return task;
    }

    private void createTasks(MinecraftServer server) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        Chapter chapter = new Chapter(file, file.defaultChapterGroup);
        chapter.id = 0x752001;
        chapter.onCreated();
        Quest quest = new Quest(chapter);
        quest.id = 0x752002;
        quest.onCreated();
        gravel = task(server, quest, 0x752003, "questweft_create:milling", "");
        iron = task(server, quest, 0x752004, "questweft_mekanism:factory_processing", "");
        for (int i = 0; i < 16; i++)
            scans.add(task(server, quest, 0x752100 + i,
                    SOAK && i >= 12 ? (i % 2 == 0 ? "questweft_ae2:online" : "questweft_refined_storage:online")
                            : "questweft:infrastructure",
                    SOAK && i >= 12 ? "" : i % 2 == 0 ? "create:millstone" : "mekanism:basic_smelting_factory"));
        if (LONG) task(server, quest, 0x752005, "questweft:item_throughput", "");
        file.refreshIDMap();
        file.save();
    }

    private void build(MinecraftServer server) throws Exception {
        ServerWorld level = server.overworld();
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        gravel = file.getTask(0x752003);
        iron = file.getTask(0x752004);
        for (int i = 0; i < 16; i++) scans.add(Objects.requireNonNull(file.getTask(0x752100 + i)));
        for (int i = 0; i < teams; i++) data.get(i).setLocked(false);
        level.setBlock(MILL.below(2), AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.UP), 3);
        level.setBlock(MILL.below(), AllBlocks.SHAFT.getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.Y), 3);
        level.setBlock(MILL, AllBlocks.MILLSTONE.getDefaultState(), 3);
        level.setBlock(FACTORY, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SMELTING).getBlock().defaultBlockState(), 3);
        level.setBlock(BARREL, Blocks.BARREL.defaultBlockState(), 3);
        if (teams > 0) {
            link("add", 0, level.getBlockEntity(MILL));
            link("add", 0, level.getBlockEntity(FACTORY));
        }
        if (SOAK) {
            BlockPos me = MILL.south(5), rs = FACTORY.south(5);
            place(level, me, "appliedenergistics2:drive");
            place(level, me.west(), "appliedenergistics2:creative_energy_cell");
            place(level, me.east(), "appliedenergistics2:controller");
            place(level, rs, "refinedstorage:disk_drive");
            place(level, rs.east(), "refinedstorage:creative_controller");
            link("add", 0, level.getBlockEntity(me));
            link("add", 0, level.getBlockEntity(rs));
        }
        if (LONG) {
            freight = Objects.requireNonNull(file.getTask(0x752005));
            level.setBlockAndUpdate(PIPE.west(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(PIPE.east(2), Blocks.BARREL.defaultBlockState());
            for (BlockPos pos : new BlockPos[]{PIPE, PIPE.east()})
                level.setBlockAndUpdate(pos, MekanismBlocks.BASIC_LOGISTICAL_TRANSPORTER.getBlock().defaultBlockState());
            mekanism.common.tile.transmitter.TileEntityTransmitter tube =
                    (mekanism.common.tile.transmitter.TileEntityTransmitter) level.getBlockEntity(PIPE);
            tube.getTransmitter().setConnectionTypeRaw(Direction.WEST, mekanism.common.lib.transmitter.ConnectionType.PULL);
            tube.getTransmitter().refreshConnections();
            link("add", 0, level.getBlockEntity(PIPE.east()));
        }
        if (teams == 2) link("add", 1, level.getBlockEntity(BARREL));
    }

    private static void place(ServerWorld level, BlockPos pos, String id) {
        level.setBlockAndUpdate(pos, Objects.requireNonNull(net.minecraftforge.registries.ForgeRegistries.BLOCKS
                .getValue(new net.minecraft.util.ResourceLocation(id))).defaultBlockState());
    }

    private void pre(MinecraftServer server) {
        if (done) return;
        try {
            ServerWorld level = server.overworld();
            if (t == 0) init(server);
            if (t == BASE) {
                if (++loading == 1) level.setChunkForced(100, 100, true);
                waiting = !level.getChunkSource().isEntityTickingChunk(new net.minecraft.util.math.ChunkPos(MILL));
                check(loading < 1200, "Chunk never began ticking");
                if (waiting) return;
                System.out.println("WEFT_CHUNK_READY " + loading);
            }
            if (t == END) {
                for (TeamData team : data) team.setLocked(true);
                if (teams > 0) link("bind", 0, null);
                if (teams > 1) link("bind", 1, null);
                level.setChunkForced(100, 100, false);
            }
            if (t >= END && t < COOL) return;
            if (t == 0 || t == BASE || t == COOL) drain(0);
            if (SOAK) {
                cpu = clock.getCurrentThreadCpuTime();
                allocated = clock.getThreadAllocatedBytes(Thread.currentThread().getId());
                gc = collectorMillis();
            }
            epoch = System.currentTimeMillis();
            start = System.nanoTime();
            io = 0;
            phase = t < BASE ? "baseline" : t < BEGIN ? "warmup" : t >= COOL ? "cooldown" : "steady";
            if (t == BASE) build(server);
            if (t >= BASE && t < END) {
                MillstoneTileEntity mill = (MillstoneTileEntity) level.getBlockEntity(MILL);
                TileEntityFactory<?> factory = (TileEntityFactory<?>) level.getBlockEntity(FACTORY);
                if (LONG && t >= BEGIN && t < END - 300 && (t - BEGIN) % 200 == 0) {
                    net.minecraft.inventory.IInventory source = (net.minecraft.inventory.IInventory) level.getBlockEntity(PIPE.west());
                    check(source.getItem(0).isEmpty(), "Pipe source backed up");
                    source.setItem(0, new ItemStack(Items.IRON_INGOT, 4));
                    fed += 4;
                }
                if (LONG && t > BEGIN && (t - BEGIN) % 2400 == 0) {
                    for (int i = 0; i < mill.outputInv.getSlots(); i++) {
                        ItemStack old = mill.outputInv.getStackInSlot(i);
                        if (old.getItem() == Items.GRAVEL) removedStone += old.getCount();
                        mill.outputInv.setStackInSlot(i, ItemStack.EMPTY);
                    }
                    for (mekanism.api.inventory.IInventorySlot slot : factory.getInventorySlots(null)) {
                        if (slot.getStack().getItem() == Items.IRON_INGOT) {
                            removedIron += slot.getCount();
                            slot.setStack(ItemStack.EMPTY);
                        }
                    }
                }
                if (t == BEGIN || LONG && t > BEGIN && (t - BEGIN) % 2400 == 0) {
                    check(mill.getSpeed() != 0, "Mill stopped");
                    mill.inputInv.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, SOAK ? 32 : 4));
                    if (factory.isSorting()) factory.toggleSorting();
                    factory.getInventorySlots(null).stream().filter(FactoryInputInventorySlot.class::isInstance)
                            .limit(2).forEach(slot -> slot.setStack(new ItemStack(Items.IRON_ORE, SOAK ? 32 : 4)));
                }
                mekanism.api.energy.IEnergyContainer energy = factory.getEnergyContainer();
                energy.setEnergy(energy.getMaxEnergy());
                int offset = (t - BEGIN) % 1200;
                if (LONG && (offset == 500 || offset == 580)) {
                    BlockPos me = MILL.south(5), rs = FACTORY.south(5);
                    if (offset == 500) {
                        level.removeBlock(me, false);
                        level.removeBlock(rs, false);
                    } else {
                        place(level, me, "appliedenergistics2:drive");
                        // The RS graph listens for Forge placement. Raw setBlockAndUpdate
                        // bypasses that event when the neighbouring controller is already live.
                        ServerPlayerEntity owner = players.get(0);
                        ItemStack held = owner.getMainHandItem();
                        BlockPos support = rs.east();
                        ItemStack drive = new ItemStack(Objects.requireNonNull(net.minecraftforge.registries.ForgeRegistries.ITEMS
                                .getValue(new net.minecraft.util.ResourceLocation("refinedstorage:disk_drive"))));
                        owner.setItemInHand(Hand.MAIN_HAND, drive);
                        try {
                            net.minecraft.util.math.BlockRayTraceResult hit = new net.minecraft.util.math.BlockRayTraceResult(
                                    net.minecraft.util.math.vector.Vector3d.atCenterOf(support), Direction.WEST, support, false);
                            check(drive.useOn(new net.minecraft.item.ItemUseContext(owner, Hand.MAIN_HAND, hit)).consumesAction()
                                    && level.getBlockEntity(rs) != null, "Drive placement");
                        } finally {
                            owner.setItemInHand(Hand.MAIN_HAND, held);
                        }
                    }
                }
                if (offset == 220 || offset == 330) {
                    long begin = System.nanoTime();
                    if (offset == 220) {
                        phase = "save";
                        ServerQuestFile.INSTANCE.saveNow();
                        server.saveAllChunks(true, true, true);
                    } else {
                        phase = "reload";
                        server.reloadResources(server.getPackRepository().getSelectedIds()).join();
                    }
                    io = System.nanoTime() - begin;
                }
            }
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    // Forge increments tickCount after ServerTickEvent.START. Sample inside the
    // overworld tick so END cleanup sees the same clock as FTB player submissions.
    @SubscribeEvent
    public static void world(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.world instanceof ServerWorld)
                || event.world.dimension() != net.minecraft.world.World.OVERWORLD || RUN.state == null
                || RUN.done || RUN.waiting || RUN.t < BASE || RUN.t >= END) return;
        RUN.submit();
    }

    private void submit() {
        for (int i = 0; i < players.size(); i++) {
            ServerPlayerEntity player = players.get(i);
            if (t % 20 == 0) player.setItemInHand(Hand.MAIN_HAND,
                    new ItemStack(t % 40 == 0 ? Items.COBBLESTONE : Items.IRON_ORE));
            if (i < teams) for (Task task : scans) task.submitTask(data.get(i), player, ItemStack.EMPTY);
        }
    }

    private void post(MinecraftServer server) {
        if (done || waiting) return;
        if (t >= END && t < COOL) { t++; return; }
        ServerWorld level = server.overworld();
        long elapsed = System.nanoTime() - start;
        if (SOAK) {
            long used = clock.getCurrentThreadCpuTime() - cpu;
            long bytes = clock.getThreadAllocatedBytes(Thread.currentThread().getId()) - allocated;
            profile.append(sample + 1).append(',').append(used).append(',').append(bytes).append(',')
                    .append(collectorMillis() - gc).append('\n');
        }
        try {
            subscriptions = entries("current");
            polls = entries("readings");
            retained = 0;
            for (String key : fields.keySet()) retained += entries(key);
        } catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
        boolean active = t >= BASE && t < END;
        boolean loaded = level.getChunkSource().getChunkNow(100, 100) != null;
        int tickets = level.getForcedChunks().size();
        check(server.getPlayerCount() == 2, "Unexpected client");
        check(loaded == active && tickets == (active ? 1 : 0), "Chunk state " + t + " loaded=" + loaded + " forced=" + tickets);
        check(subscriptions == (active ? scans.size() * teams : 0), "Subscriptions " + subscriptions + " at " + t);
        int stone = 0, ingots = 0;
        long x = 0, y = 0, rival = 0;
        if (!active) for (TeamData team : data)
            check(!Bindings.of(server).hasSamples(team.uuid), "Idle subscription retained");
        if (active) {
            MillstoneTileEntity mill = (MillstoneTileEntity) level.getBlockEntity(MILL);
            TileEntityFactory<?> factory = (TileEntityFactory<?>) level.getBlockEntity(FACTORY);
            for (int i = 0; i < mill.outputInv.getSlots(); i++) {
                ItemStack stack = mill.outputInv.getStackInSlot(i);
                if (stack.getItem() == Items.GRAVEL) stone += stack.getCount();
            }
            ingots = factory.getInventorySlots(null).stream().filter(s -> s.getStack().getItem() == Items.IRON_INGOT)
                    .mapToInt(s -> s.getCount()).sum();
            if (LONG) {
                stone += removedStone;
                ingots += removedIron;
                net.minecraft.inventory.IInventory target = (net.minecraft.inventory.IInventory) level.getBlockEntity(PIPE.east(2));
                int arrived = 0;
                for (int i=0; i<target.getContainerSize(); i++) arrived += target.getItem(i).getCount();
                long credited = data.get(0).getProgress(freight), other = data.get(1).getProgress(freight);
                check(credited == arrived && other == 0 && arrived <= fed, "Freight " + t + " " + credited + "/" + arrived);
                transfers.append(t + "," + fed + "," + arrived + "," + credited + "," + other + "\n");
                if (t == END - 1) check(arrived == fed && fed == 236, "Lost deliveries");
            }
            if (LONG && t >= BEGIN && ((t-BEGIN)%1200 == 570 || (t-BEGIN)%1200 == 1150)) {
                boolean disconnected = (t-BEGIN)%1200 == 570;
                for (int i=12;i<16;i++) {
                    long streak = data.get(0).getProgress(scans.get(i));
                    long other = data.get(1).getProgress(scans.get(i));
                    System.out.println("WEFT_CHURN t="+t+" i="+i+" ticks="+streak+" rival="+other);
                    check(other==0 && (disconnected ? streak == 0 : streak >= 400 && streak <= 580), "Churn "+i+" "+streak);
                }
            }
            x = data.get(0).getProgress(gravel);
            y = data.get(0).getProgress(iron);
            rival = data.get(1).getProgress(gravel) + data.get(1).getProgress(iron);
            check(rival == 0 && x == (teams > 0 ? stone : 0) && y == (teams > 0 ? ingots : 0),
                    "Incorrect credit tick=" + t + " physical=" + stone + "/" + ingots + " credit=" + x + "/" + y + " rival=" + rival);
            if (t == END - 1) {
                if (SOAK) for (int i = 12; i < 16; i++) {
                    long uptime = data.get(0).getProgress(scans.get(i));
                    check(uptime >= (LONG ? 500 : 3400) && data.get(1).getProgress(scans.get(i)) == 0, "Grid isolation " + i + " " + uptime);
                    System.out.println("WEFT_GRID " + scans.get(i).getType().id + " ticks=" + uptime + " rival=0");
                }
                check(stone > 0 && ingots > 0, "Insufficient real output");
                System.out.printf("WEFT_TOTAL %d %d %d %d %d%n", stone, ingots, x, y, rival);
            }
        } else check(retained == 0 && polls == 0, "Retained samples after unload");
        String heap = "";
        if (t == END - 1 || t == COOL + 9 || LONG && t >= BEGIN && t < END && (t - BEGIN) % 2400 == 2399) {
            System.gc();
            heap = Long.toString(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory());
        }
        if (LONG && !heap.isEmpty()) System.out.println("WEFT_HEAP t="+t+" bytes="+heap+" retained="+retained
                +" gravel="+stone+" iron="+ingots+" offered="+fed+" traceChars="+(csv.length()+trace.length()
                +profile.length()+packets.length()+payloads.length()+transfers.length()));
        int packetCount = drain(sample + 1);
        csv.append(++sample + "," + phase + "," + elapsed + "," + packetCount + "," + heap + "," + players.size() + ","
                + (active ? 2 : 0) + "," + (active ? teams : 0) + "," + subscriptions + "," + (loaded ? 1 : 0)
                + "," + tickets + "," + retained + "," + polls + "," + (active ? stone + ingots - last : 0) + "\n");
        last = stone + ingots;
        trace.append(sample + "," + server.getTickCount() + "," + epoch + ","
                + server.tickTimes[server.getTickCount() % 100] + "," + io + "," + stone + "," + ingots
                + "," + x + "," + y + "," + rival + "\n");
        if (++t == COOL + 10) {
            done = true;
            try {
                if (LONG) Files.write(Paths.get("freight.csv"), transfers.toString().getBytes(StandardCharsets.UTF_8));
                if (SOAK) Files.write(Paths.get("profile.csv"), profile.toString().getBytes(StandardCharsets.UTF_8));
                Files.write(Paths.get("samples.csv"), csv.toString().getBytes(StandardCharsets.UTF_8));
                Files.write(Paths.get("packets.csv"), packets.toString().getBytes(StandardCharsets.UTF_8));
                Files.write(Paths.get("payloads.csv"), payloads.toString().getBytes(StandardCharsets.UTF_8));
                Files.write(Paths.get("trace.csv"), trace.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) { throw new IllegalStateException(e); }
            System.out.println("WEFT_LOAD_COMPLETE " + teams);
            server.halt(false);
        }
    }
}

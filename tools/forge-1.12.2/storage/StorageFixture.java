package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.data.ForgeTeam;
import com.feed_the_beast.ftblib.lib.data.TeamType;
import com.feed_the_beast.ftblib.lib.data.Universe;
import com.feed_the_beast.ftbquests.quest.Chapter;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import com.raoulvdberge.refinedstorage.RSBlocks;
import com.raoulvdberge.refinedstorage.RSItems;
import com.raoulvdberge.refinedstorage.api.autocrafting.task.ICraftingTask;
import com.raoulvdberge.refinedstorage.api.network.INetwork;
import com.raoulvdberge.refinedstorage.api.util.Action;
import com.raoulvdberge.refinedstorage.apiimpl.network.node.NetworkNodeCrafter;
import com.raoulvdberge.refinedstorage.apiimpl.network.node.NetworkNodeExporter;
import com.raoulvdberge.refinedstorage.item.ItemPattern;
import com.raoulvdberge.refinedstorage.tile.TileNode;
import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.ThreadedFileIOBase;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Runs only on disposable loopback worlds when weft.storage is set. */
@Mod(modid = "weftstoragefixture", version = "0.0.1", serverSideOnly = true,
        dependencies = "required-after:questweft_refined_storage")
@Mod.EventBusSubscriber(modid = "weftstoragefixture")
public final class StorageFixture {
    static final boolean SHARED = "shared".equals(System.getProperty("weft.provider"));
    static final String MODE = System.getProperty("weft.storage", "off");
    static final BlockPos POS = new BlockPos(2052, 80, 2052);
    static final short TEAM = 51, RIVAL = 52;
    private static final int TASK = 0x751003;
    static final int TOTAL = 36;
    private static INetwork network;
    private static IInventory chest;
    private static int ticks, uptime;
    private static boolean finished;
    private static final ItemStack NUGGET = new ItemStack(Items.IRON_NUGGET);

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static TileEntity place(WorldServer world, FakePlayer player, BlockPos pos, Block block, int meta) {
        world.setBlockState(pos, block.getStateFromMeta(meta));
        block.onBlockPlacedBy(world, pos, world.getBlockState(pos), player, new ItemStack(block, 1, meta));
        return world.getTileEntity(pos);
    }

    static void setupQuest(String key) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        check(file.chapters.isEmpty(), "Requires blank disposable world");
        Chapter chapter = new Chapter(file);
        chapter.id = TASK - 2;
        Quest quest = new Quest(chapter);
        quest.id = TASK - 1;
        addTask(quest, key, TASK, "minecraft:iron_nugget");
        if (SHARED) addTask(quest, "questweft_ae2:completed_job", TASK + 1, "minecraft:gold_nugget");
        file.chapters.add(chapter);
        chapter.quests.add(quest);
        file.refreshIDMap();
        file.saveNow();
        for (short id : new short[]{TEAM, RIVAL}) {
            Universe u = Universe.get();
            ForgeTeam team = new ForgeTeam(u, id, "storage" + id, TeamType.SERVER);
            u.addTeam(team);
            team.markDirty();
            for (Task task : quest.tasks) file.getData(id).createTaskData(task);
        }
    }

    private static void addTask(Quest quest, String key, int taskId, String output) {
        Task task = TaskType.createTask(quest, key);
        task.id = taskId;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("count", 10);
        tag.setString("output", output);
        tag.setString("scope", "LINKED");
        task.readData(tag);
        quest.tasks.add(task);
    }

    private static void setup(MinecraftServer server, WorldServer world) {
        setupQuest("questweft_refined_storage:completed_job");
        UUID id = UUID.nameUUIDFromBytes("OfflinePlayer:WeftRS".getBytes(StandardCharsets.UTF_8));
        FakePlayer builder = new FakePlayer(world, new GameProfile(id, "WeftRS"));
        place(world, builder, POS, RSBlocks.CONTROLLER, 1);
        place(world, builder, POS.west(), RSBlocks.STORAGE, 0);
        TileNode<?> tile = (TileNode<?>) place(world, builder, POS.north(), RSBlocks.CRAFTER, 0);
        NetworkNodeCrafter crafter = (NetworkNodeCrafter) tile.getNode();
        ItemStack pattern = new ItemStack(RSItems.PATTERN);
        ItemPattern.setVersion(pattern);
        ItemPattern.setProcessing(pattern, false);
        ItemPattern.setInputSlot(pattern, 0, new ItemStack(Items.IRON_INGOT));
        crafter.getPatternInventory().setStackInSlot(0, pattern);
        check(Bindings.of(server).bind(TEAM, tile, true), "Binding rejected");
        IInventory dest = (IInventory) place(world, builder, POS.east(2), Blocks.CHEST, 0);
        for (int i = 0; i < dest.getSizeInventory(); i++)
            dest.setInventorySlotContents(i, new ItemStack(Blocks.STONE, 64));
        TileNode<?> export = (TileNode<?>) place(world, builder, POS.east(), RSBlocks.EXPORTER, 0);
        NetworkNodeExporter exporter = (NetworkNodeExporter) export.getNode();
        exporter.setDirection(EnumFacing.EAST);
        exporter.getItemFilters().setStackInSlot(0, NUGGET.copy());
        check(exporter.getUpgrades().insertItem(0, new ItemStack(RSItems.UPGRADE, 1, 4), false).isEmpty(),
                "Exporter stack upgrade rejected");
        exporter.markDirty();
    }

    static long progress(short team) { return progress(team, false); }

    static long progress(short team, boolean ae) {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        return file.getData(team).getTaskData(file.getTask(ae && SHARED ? TASK + 1 : TASK)).progress;
    }

    private static int count(ItemStack item) {
        ItemStack result = network.extractItem(item, 1024, Action.SIMULATE);
        return result == null ? 0 : result.getCount();
    }

    static void snapshot(String label) {
        int delivered = 0, filled = 0;
        for (int i = 0; i < chest.getSizeInventory(); i++) {
            ItemStack stack = chest.getStackInSlot(i);
            if (stack.getItem() == Items.IRON_NUGGET) delivered += stack.getCount();
            else if (stack.getCount() == 64) filled++;
        }
        int stored = count(NUGGET);
        int jobs = network.getCraftingManager().getTasks().size();
        for (ICraftingTask task : network.getCraftingManager().getTasks()) {
            System.out.println("STORAGE " + MODE + " task=" + task.getId() + " requested=" + task.getQuantity()
                    + " percent=" + task.getCompletionPercentage());
            check(task.getQuantity() == TOTAL && !task.hasMissing(), "Unexpected active order");
        }
        System.out.println("STORAGE " + MODE + " " + label + " t=" + ticks + " online=" + uptime
                + " jobs=" + jobs + " ingots=" + count(new ItemStack(Items.IRON_INGOT))
                + " internal=" + stored + " delivered=" + delivered + " fullSlots=" + filled
                + " team=" + progress(TEAM) + " rival=" + progress(RIVAL));
        check(progress(RIVAL) == 0, "Rival gained credit");
        if (label.equals("blocked")) {
            check(jobs == 1 && stored < TOTAL && filled == 27 && delivered == 0 && progress(TEAM) == 0,
                    "Expected one pending job without credit");
        }
        if (label.equals("crafted") || label.equals("drained")) {
            check(jobs == 0 && stored + delivered == TOTAL && count(new ItemStack(Items.IRON_INGOT)) == 0
                    && progress(TEAM) == 1, "Wrong output or credit");
            if (label.equals("crafted")) check(filled == 27 && delivered == 0, "Destination not blocked");
            else check(delivered == TOTAL, "Exporter failed to drain");
        }
    }

    static void startShared() {
        check(count(new ItemStack(Items.IRON_INGOT)) == TOTAL / 9, "RS input lost");
        check(network.getCraftingManager().request(null, NUGGET.copy(), TOTAL) != null, "RS order rejected");
    }

    static void seedShared() {
        check(network.insertItem(new ItemStack(Items.IRON_INGOT), TOTAL / 9, Action.PERFORM) == null, "RS insert rejected");
        snapshot("seed");
    }

    static boolean deliverShared(long me, boolean opened) {
        int gold = 0;
        for (int i = 0; i < chest.getSizeInventory(); i++) {
            ItemStack stack = chest.getStackInSlot(i);
            if (stack.getItem() == Items.GOLD_NUGGET) gold += stack.getCount();
        }
        check(me + gold == TOTAL, "Gold ledger mismatch");
        if (!opened) {
            snapshot("crafted");
            check(gold == 0, "Unexpected gold in full chest");
            chest.setInventorySlotContents(0, ItemStack.EMPTY);
            chest.setInventorySlotContents(1, ItemStack.EMPTY);
        } else if (me == 0 && count(NUGGET) == 0) {
            snapshot("drained");
            System.out.println("STORAGE " + MODE + " goldDelivered=" + gold + " remainingME=" + me);
            return true;
        }
        return false;
    }

    static void stop(MinecraftServer server, WorldServer world) throws Exception {
        server.saveAllWorlds(true);
        world.getChunkProvider().flushToDisk();
        ThreadedFileIOBase.getThreadedIOInstance().waitForFinish();
        System.out.println("STORAGE " + MODE + " saved");
        finished = true;
        if (MODE.equals("force")) FMLCommonHandler.instance().exitJava(72, true);
        server.initiateShutdown();
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (finished || MODE.equals("off") || event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        world.resetUpdateEntityTick();
        if ("ae2".equals(System.getProperty("weft.provider"))) {
            AEOrder.tick(server, world);
            return;
        }
        if (network == null) {
            check(!world.isBlockLoaded(POS, false), "Expected chunk unloaded");
            world.getChunk(POS);
            if (MODE.equals("seed")) setup(server, world);
            network = (INetwork) world.getTileEntity(POS);
            chest = (IInventory) world.getTileEntity(POS.east(2));
            check(Bindings.of(server).terminal(TEAM) == world.getTileEntity(POS.north()), "Binding lost");
        }
        uptime = network.canRun() ? uptime + 1 : 0;
        if (SHARED) {
            ++ticks;
            AEOrder.tick(server, world);
            return;
        }
        if (MODE.equals("resume")) {
            if (ticks == 4) snapshot("blocked");
        } else if (ticks == 25) {
            snapshot("ready");
            check(uptime > 0 && network.getCraftingManager().getPattern(NUGGET) != null, "No powered pattern");
            if (MODE.equals("seed")) {
                check(network.insertItem(new ItemStack(Items.IRON_INGOT), TOTAL / 9, Action.PERFORM) == null, "Insertion failed");
                snapshot("seed");
                stop(server, world);
                return;
            }
            check(count(new ItemStack(Items.IRON_INGOT)) == TOTAL / 9, "Seed inputs lost");
            ICraftingTask task = network.getCraftingManager().request(null, NUGGET.copy(), TOTAL);
            check(task != null, "Order rejected");
        } else if (ticks == 29) {
            snapshot("blocked");
            if (MODE.equals("clean") || MODE.equals("force")) {
                stop(server, world);
                return;
            }
        }
        if (ticks == 100) {
            snapshot("crafted");
            chest.setInventorySlotContents(0, ItemStack.EMPTY);
        }
        if (ticks > 100 && ticks % 20 == 0 && count(NUGGET) == 0) {
            snapshot("drained");
            System.out.println("STORAGE PASS " + MODE);
            finished = true;
            server.initiateShutdown();
        }
        check(++ticks < 250, "Export timed out");
    }
}

package dev.nstut.questweft;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.definitions.IBlocks;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.util.AEPartLocation;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.me.helpers.MachineSource;
import appeng.tile.crafting.TileCraftingTile;
import appeng.tile.misc.TileInterface;
import appeng.tile.storage.TileDrive;
import appeng.util.item.AEItemStack;
import java.util.concurrent.Future;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import static dev.nstut.questweft.StorageFixture.*;

/** One root crafting job on the pinned rv6 API. Never submit on resume. */
final class AEOrder {
    private static TileCraftingTile cpu;
    private static Future<ICraftingJob> plan;
    private static int uptime, ticks;
    private static boolean submitted;

    private static ItemStack pattern() {
        ItemStack item = AEApi.instance().definitions().items().encodedPattern().maybeStack(1).get();
        NBTTagCompound nbt = new NBTTagCompound();
        NBTTagList in = new NBTTagList(), out = new NBTTagList();
        in.appendTag(new ItemStack(Items.IRON_INGOT).serializeNBT());
        for (int i = 1; i < 9; i++) in.appendTag(new NBTTagCompound());
        out.appendTag(new ItemStack(Items.IRON_NUGGET, 9).serializeNBT());
        nbt.setTag("in", in);
        nbt.setTag("out", out);
        nbt.setBoolean("crafting", true);
        nbt.setBoolean("substitute", false);
        item.setTagCompound(nbt);
        return item;
    }

    private static void build(MinecraftServer server, WorldServer world) {
        setupQuest("questweft_ae2:completed_job");
        IBlocks blocks = AEApi.instance().definitions().blocks();
        world.setBlockState(POS, blocks.energyCellCreative().maybeBlock().get().getDefaultState());
        world.setBlockState(POS.west(), blocks.drive().maybeBlock().get().getDefaultState());
        world.setBlockState(POS.north(), blocks.craftingStorage1k().maybeBlock().get().getDefaultState());
        world.setBlockState(POS.east(), blocks.iface().maybeBlock().get().getDefaultState());
        world.setBlockState(POS.east(2), blocks.molecularAssembler().maybeBlock().get().getDefaultState());
        TileDrive drive = (TileDrive) world.getTileEntity(POS.west());
        TileInterface iface = (TileInterface) world.getTileEntity(POS.east());
        check(drive.getInternalInventory().insertItem(0,
                AEApi.instance().definitions().items().cell1k().maybeStack(1).get(), false).isEmpty(), "Cell rejected");
        check(iface.getInterfaceDuality().getPatterns().insertItem(0, pattern(), false).isEmpty(), "Pattern rejected");
        check(Bindings.of(server).bind(TEAM, world.getTileEntity(POS.north()), true), "Failed to bind CPU");
    }

    private static IAEItemStack stack(Item item, int count) {
        return AEItemStack.fromItemStack(new ItemStack(item, count));
    }

    private static long count(IMEInventory<IAEItemStack> inventory, Item item, MachineSource source) {
        IAEItemStack stored = inventory.extractItems(stack(item, 1024), Actionable.SIMULATE, source);
        return stored == null ? 0 : stored.getStackSize();
    }

    static void tick(MinecraftServer server, WorldServer world) throws Exception {
        if (cpu == null) {
            check(!world.isBlockLoaded(POS, false), "CPU already loaded");
            world.getChunk(POS);
            if (MODE.equals("seed")) build(server, world);
            cpu = (TileCraftingTile) world.getTileEntity(POS.north());
            check(cpu != null && Bindings.of(server).terminal(TEAM) == cpu, "CPU link missing");
        }
        check(++ticks < 400, "Timeout awaiting grid or job");
        IGridNode node = cpu.getGridNode(AEPartLocation.INTERNAL);
        if (node == null || !node.isActive() || cpu.getCluster() == null) {
            uptime = 0;
            return;
        }
        ++uptime;
        IGrid grid = node.getGrid();
        ICraftingGrid crafting = grid.getCache(ICraftingGrid.class);
        CraftingCPUCluster cluster = (CraftingCPUCluster) cpu.getCluster();
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        IMEInventory<IAEItemStack> inventory = storage.getInventory(
                AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class));
        MachineSource source = new MachineSource(cpu);
        if (uptime < 30 && !MODE.equals("resume")) return;
        if (MODE.equals("seed")) {
            check(inventory.injectItems(stack(Items.IRON_INGOT, TOTAL / 9), Actionable.MODULATE, source) == null,
                    "ME seed inputs rejected");
            check(count(inventory, Items.IRON_INGOT, source) == TOTAL / 9, "ME contents");
            stop(server, world);
            return;
        }
        if (!submitted) {
            if (!MODE.equals("resume")) {
                if (plan == null) {
                    check(count(inventory, Items.IRON_INGOT, source) == TOTAL / 9, "ME inputs lost");
                    plan = crafting.beginCraftingJob(world, grid, source, stack(Items.IRON_NUGGET, TOTAL), null);
                    return;
                }
                if (!plan.isDone()) return;
                ICraftingJob job = plan.get();
                check(!job.isSimulation() && crafting.submitJob(job, null, cluster, false, source) != null, "Submission failed");
            }
            NBTTagCompound checkpoint = new NBTTagCompound();
            cluster.writeToNBT(checkpoint);
            String id = checkpoint.getCompoundTag("link").getString("CraftID");
            System.out.println("STORAGE " + MODE + " task=" + id + " online=" + uptime + " busy=" + cluster.isBusy()
                    + " nuggets=" + count(inventory, Items.IRON_NUGGET, source)
                    + " team=" + progress(TEAM) + " rival=" + progress(RIVAL));
            check(!id.isEmpty() && cluster.isBusy() && progress(TEAM) == 0 && progress(RIVAL) == 0, "Pending job missing");
            submitted = true;
            if (MODE.equals("clean") || MODE.equals("force")) stop(server, world);
            return;
        }
        if (cluster.isBusy() || count(inventory, Items.IRON_NUGGET, source) < TOTAL) return;
        long output = count(inventory, Items.IRON_NUGGET, source);
        System.out.println("STORAGE " + MODE + " online=" + uptime + " nuggets=" + output
                + " team=" + progress(TEAM) + " rival=" + progress(RIVAL));
        check(output == TOTAL && count(inventory, Items.IRON_INGOT, source) == 0
                && progress(TEAM) == 1 && progress(RIVAL) == 0, "CPU ledger mismatch");
        System.out.println("STORAGE PASS " + MODE);
        stop(server, world);
    }
}

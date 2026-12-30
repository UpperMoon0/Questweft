package dev.nstut.questweft;

import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.pathing.ControllerState;
import appeng.api.networking.pathing.IPathingGrid;
import appeng.api.util.AEPartLocation;
import com.refinedmods.refinedstorage.api.storage.disk.IStorageDisk;
import com.refinedmods.refinedstorage.api.storage.disk.IStorageDiskManager;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.apiimpl.API;
import com.refinedmods.refinedstorage.item.StorageDiskItem;
import com.refinedmods.refinedstorage.tile.DiskDriveTile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.components.millstone.MillstoneTileEntity;
import com.simibubi.create.content.contraptions.components.motor.CreativeMotorTileEntity;
import com.simibubi.create.foundation.tileEntity.behaviour.scrollvalue.ScrollValueBehaviour;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.inventory.slot.FactoryInputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.properties.BlockStateProperties;
import net.minecraft.tileentity.BarrelTileEntity;
import net.minecraft.util.Direction;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

import java.util.UUID;

/** Physical sources for the linked, sustained objectives in a disposable server world. */
final class AuthorTargets {
    private static final BlockPos BARREL = new BlockPos(3, 90, 3);
    private static final BlockPos PROXY = BARREL.west(2);
    private static final BlockPos MILL = BARREL.east(4), FACTORY = MILL.east(4);
    private static final BlockPos ME = BARREL.south(5), DRIVE = FACTORY.south(5);
    private static final UUID DISK = UUID.fromString("4e4be9ef-3f15-4326-9d12-b26405542ac0");
    private static boolean installed, running;
    private static int ticks;
    private static ProxyBarrel proxy;

    /** Fixture-only endpoint. Its Forge capability exposes a distinct, unlinked physical inventory. */
    private static final class ProxyBarrel extends BarrelTileEntity {
        private final BarrelTileEntity backing;
        private int resolutions, reads;

        ProxyBarrel(BarrelTileEntity backing) {
            this.backing = backing;
        }

        @Override protected IItemHandler createUnSidedHandler() {
            return new InvWrapper(backing) {
                @Override public IInventory getInv() {
                    resolutions++;
                    return super.getInv();
                }
                @Override public int getSlots() {
                    reads++;
                    return super.getSlots();
                }
                @Override public ItemStack getStackInSlot(int slot) {
                    reads++;
                    return super.getStackInSlot(slot);
                }
            };
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void place(ServerWorld world, BlockPos pos, String id) {
        Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
        check(block != null && block != Blocks.AIR, "Missing " + id);
        world.setBlockAndUpdate(pos, block.defaultBlockState());
    }

    static void setup(ServerWorld world, UUID team) {
        check(!installed && world.getServer().isDedicatedServer() && !world.getServer().usesAuthentication(),
                "Use a fresh disposable offline server");
        world.getChunkAt(BARREL);
        world.setBlockAndUpdate(BARREL, Blocks.CHEST.defaultBlockState());
        world.setBlockAndUpdate(MILL.below(2), AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.UP));
        world.setBlockAndUpdate(MILL.below(), AllBlocks.SHAFT.getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        world.setBlockAndUpdate(MILL, AllBlocks.MILLSTONE.getDefaultState());
        world.setBlockAndUpdate(FACTORY, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SMELTING)
                .getBlock().defaultBlockState());
        // An active ad-hoc network gives a measured zero for controller status.
        place(world, ME, "appliedenergistics2:drive");
        place(world, DRIVE, "refinedstorage:disk_drive");
        Bindings bindings = Bindings.of(world.getServer());
        for (BlockPos pos : new BlockPos[]{BARREL, MILL, FACTORY, ME, DRIVE})
            check(bindings.add(team, world.getBlockEntity(pos)), "Binding rejected at " + pos);
        installed = true;
    }

    static void power(ServerWorld world, UUID team) {
        Bindings bindings = Bindings.of(world.getServer());
        check(bindings.release(world.dimension(), BARREL), "Missing chest link");
        world.setBlockAndUpdate(BARREL, Blocks.BARREL.defaultBlockState());
        BarrelTileEntity backing = (BarrelTileEntity) world.getBlockEntity(BARREL);
        backing.setItem(0, new ItemStack(Items.BREAD, 5));
        bindings.placements.transfer(backing, team);
        world.setBlockAndUpdate(PROXY, Blocks.BARREL.defaultBlockState());
        world.removeBlockEntity(PROXY);
        proxy = new ProxyBarrel(backing);
        world.setBlockEntity(PROXY, proxy);
        check(bindings.add(team, proxy), "Proxy link failed");
        place(world, ME.west(), "appliedenergistics2:creative_energy_cell");
        place(world, DRIVE.west(), "refinedstorage:creative_controller");
        DiskDriveTile drive = (DiskDriveTile) world.getBlockEntity(DRIVE);
        ItemStack stack = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation("refinedstorage:1k_storage_disk")));
        StorageDiskItem item = (StorageDiskItem) stack.getItem();
        IStorageDiskManager manager = API.instance().getStorageDiskManager(world);
        check(manager.get(DISK) == null, "Disk already present");
        manager.set(DISK, API.instance().createDefaultItemDisk(world, item.getCapacity(stack),
                world.getServer().getPlayerList().getPlayer(team)));
        manager.markForSaving();
        item.setId(stack, DISK);
        check(drive.getNode().getDisks().insertItem(0, stack, false).isEmpty(), "Disk rejected");
        ticks = 0;
    }

    static void proxyPhase(ServerWorld world, UUID reader, UUID owner, UUID next, String phase) {
        Bindings bindings = Bindings.of(world.getServer());
        Selection linked = new Selection();
        linked.scope = Selection.Scope.LINKED;
        check(!running && world.getBlockEntity(PROXY) == proxy && world.getBlockEntity(BARREL) == proxy.backing
                && bindings.accepts(reader, proxy, linked) && !bindings.accepts(owner, proxy.backing, linked)
                && owner.equals(Placements.team(proxy.backing)), "Unexpected endpoint or backing owner");
        check(proxy.resolutions > 0 && (reader.equals(owner) ? proxy.reads > 0 : proxy.reads == 0),
                "Unexpected proxy access " + phase + " resolutions=" + proxy.resolutions + " reads=" + proxy.reads);
        System.out.println("WEFT_PROXY " + phase + " endpoint=" + PROXY + " linked=" + reader
                + " backing=" + BARREL + " owner=" + owner + " resolutions=" + proxy.resolutions + " reads=" + proxy.reads);
        proxy.resolutions = proxy.reads = 0;
        if (!owner.equals(next)) bindings.placements.transfer(proxy.backing, next);
    }

    static void activate(ServerWorld world) {
        check(installed && !running, "Unexpected activation");
        report(world);
        ((IInventory) world.getBlockEntity(BARREL)).setItem(0, new ItemStack(Items.BREAD, 12));
        CreativeMotorTileEntity motor = (CreativeMotorTileEntity) world.getBlockEntity(MILL.below(2));
        motor.getBehaviour(ScrollValueBehaviour.TYPE).setValue(64);
        TileEntityFactory<?> machine = (TileEntityFactory<?>) world.getBlockEntity(FACTORY);
        if (machine.isSorting()) machine.toggleSorting();
        machine.getInventorySlots(null).stream().filter(FactoryInputInventorySlot.class::isInstance)
                .findFirst().get().setStack(new ItemStack(Items.IRON_ORE, 16));
        place(world, ME.east(), "appliedenergistics2:controller");
        DiskDriveTile drive = (DiskDriveTile) world.getBlockEntity(DRIVE);
        IStorageDisk<?> disk = drive.getNode().getItemDisks()[0];
        check(disk != null && disk.getStored() == 0 && disk.getCapacity() > 0, "Expected empty mounted disk");
        int amount = disk.getCapacity() * 3 / 4;
        check(drive.getNode().getNetwork().insertItem(new ItemStack(Items.IRON_INGOT), amount, Action.PERFORM).isEmpty(),
                "Drive refused input");
        check(disk.getStored() == amount, "Unexpected disk delta");
        running = true;
        ticks = 0;
    }

    static void tick(ServerWorld world) {
        if (!installed) return;
        TileEntityFactory<?> machine = (TileEntityFactory<?>) world.getBlockEntity(FACTORY);
        machine.getEnergyContainer().setEnergy(machine.getEnergyContainer().getMaxEnergy());
        if (++ticks == 40 || ticks % 200 == 0) report(world);
    }

    private static void report(ServerWorld world) {
        int bread = ((IInventory) world.getBlockEntity(BARREL)).getItem(0).getCount();
        float speed = ((MillstoneTileEntity) world.getBlockEntity(MILL)).getSpeed();
        boolean active = ((TileEntityFactory<?>) world.getBlockEntity(FACTORY)).getActive();
        IGridNode node = ((IGridHost) world.getBlockEntity(ME)).getGridNode(AEPartLocation.INTERNAL);
        IStorageDisk<?> disk = ((DiskDriveTile) world.getBlockEntity(DRIVE)).getNode().getItemDisks()[0];
        int controller = node == null || !node.isActive() ? -1
                : node.getGrid().<IPathingGrid>getCache(IPathingGrid.class).getControllerState() == ControllerState.CONTROLLER_ONLINE ? 1 : 0;
        System.out.println("WEFT_TARGETS tick=" + ticks + " bread=" + bread + " rpm=" + Math.abs(speed)
                + " machine=" + active + " controller=" + controller + " disk="
                + (disk == null ? "absent" : disk.getStored() + "/" + disk.getCapacity()));
    }
}

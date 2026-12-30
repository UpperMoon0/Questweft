package dev.nstut.fixture;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.crafting.CraftingBlockEntity;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.GenericStack;
import appeng.parts.automation.ExportBusPart;
import appeng.me.helpers.BaseActionSource;
import appeng.me.helpers.MachineSource;
import appeng.menu.AutoCraftingMenu;
import com.refinedmods.refinedstorage.RSItems;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.blockentity.CrafterBlockEntity;
import com.refinedmods.refinedstorage.item.PatternItem;
import net.minecraft.world.inventory.TransientCraftingContainer;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Blocks;
import com.refinedmods.refinedstorage.blockentity.ExporterBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;

/** Optional, disposable fixture. Submit only at the initial checkpoint. Never recreate a missing job. */
public final class StorageOrders {
    private static final BlockPos AE = new BlockPos(5, 105, 5), RS = AE.south(4), BARREL = AE.south(2);
    private static final long STICKS = 0x752005, NUGGETS = 0x752006;
    private static final UUID OWNER = new UUID(751, 1), RIVAL = new UUID(751, 2);
    private static final String MODE = System.getProperty("weft.storage", "off");
    private static final boolean ae = !MODE.equals("rs"), rs = !MODE.equals("ae2");
    private static Future<ICraftingPlan> calculation;
    private static int waiting, aeOnlineTicks, rsOnlineTicks;
    private static boolean opened;
    private static UUID requested;

    // Continuous online ticks in this process. Never fetch an unloaded chunk to sample uptime.
    static void sample(ServerLevel level) {
        boolean cpuOnline = ae && level.hasChunkAt(AE)
                && level.getBlockEntity(AE.north()) instanceof CraftingBlockEntity cpu
                && cpu.getCluster() != null && cpu.getCluster().isActive();
        boolean crafterOnline = rs && level.hasChunkAt(RS)
                && level.getBlockEntity(RS.above()) instanceof CrafterBlockEntity machine
                && machine.getNode().isActive() && machine.getNode().getNetwork() != null;
        aeOnlineTicks = cpuOnline ? aeOnlineTicks + 1 : 0;
        rsOnlineTicks = crafterOnline ? rsOnlineTicks + 1 : 0;
    }

    private static int circulated;

    // Reinsert one physical unit in each network. Only its installed exporter can take it back out.
    static void recirculate(ServerLevel level, int tick, int remaining) {
        var sink = (Container) level.getBlockEntity(BARREL);
        var cpu = (CraftingBlockEntity) level.getBlockEntity(AE.north());
        var grid = cpu.getCluster().getGrid().getStorageService().getInventory();
        var network = ((CrafterBlockEntity) level.getBlockEntity(RS.above())).getNode().getNetwork();
        var source = new BaseActionSource();
        if (tick % 30 == 0 && remaining > 180) {
            var stick = take(sink, Items.STICK);
            require(grid.insert(AEItemKey.of(stick), 1, Actionable.MODULATE, source) == 1, "AE loop rejected");
            require(network.insertItem(take(sink, Items.IRON_NUGGET), 1, Action.PERFORM).isEmpty(), "RS loop rejected");
            circulated++;
        }
        long sticks = grid.extract(AEItemKey.of(Items.STICK), 1024, Actionable.SIMULATE, source);
        int nuggets = network.extractItem(new ItemStack(Items.IRON_NUGGET), 1024, Action.SIMULATE).getCount();
        int barrelAE = sink.countItem(Items.STICK), barrelRS = sink.countItem(Items.IRON_NUGGET);
        require(sticks + barrelAE == 64 && nuggets + barrelRS == 81, "Grid/barrel drift at " + tick);
        var file = ServerQuestFile.INSTANCE;
        var owner = file.getOrCreateTeamData(OWNER);
        var rival = file.getOrCreateTeamData(RIVAL);
        require(owner.getProgress(file.getTask(STICKS)) == 1 && owner.getProgress(file.getTask(NUGGETS)) == 1
                && rival.getProgress(file.getTask(STICKS)) == 0 && rival.getProgress(file.getTask(NUGGETS)) == 0,
                "Recirculation altered job credit at " + tick);
        if (remaining == 1) require(sticks == 0 && nuggets == 0 && circulated > 150, "Exporters stalled");
        System.out.printf("WEFT_TRAFFIC %d %d %d %d %d %d%n", tick, circulated, sticks, nuggets, barrelAE, barrelRS);
    }

    private static ItemStack take(Container barrel, Item item) {
        for (int i = 0; i < barrel.getContainerSize(); i++)
            if (barrel.getItem(i).is(item)) return barrel.removeItem(i, 1);
        throw new AssertionError("Missing physical item " + item);
    }

    static void endSoak(MinecraftServer server) throws ReflectiveOperationException {
        require(aeOnlineTicks > 1000 && rsOnlineTicks > 1000, "Storage grids not sustained");
        require(ready(server, "finish"), "Final grid check failed");
        var bindings = Class.forName("dev.nstut.questweft.Bindings");
        var of = bindings.getDeclaredMethod("of", MinecraftServer.class);
        var clear = bindings.getDeclaredMethod("bind", UUID.class, BlockEntity.class);
        of.setAccessible(true);
        clear.setAccessible(true);
        require((boolean) clear.invoke(of.invoke(null, server), OWNER, null), "Storage links retained");
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void bind(MinecraftServer server, Quest quest, BlockEntity target, long id, String adapter, String output)
            throws ReflectiveOperationException {
        var bindings = Class.forName("dev.nstut.questweft.Bindings");
        var of = bindings.getDeclaredMethod("of", MinecraftServer.class);
        var add = bindings.getDeclaredMethod("add", UUID.class, BlockEntity.class);
        of.setAccessible(true);
        add.setAccessible(true);
        require((boolean) add.invoke(of.invoke(null, server), OWNER, target), "Failed to link " + adapter);
        var key = ResourceLocation.parse("questweft_" + adapter + ":completed_job");
        var task = TaskTypes.TYPES.get(key).createTask(id, quest);
        var config = new CompoundTag();
        config.putLong("count", 10);
        config.putString("scope", "LINKED");
        config.putString("output", "minecraft:" + output);
        task.readData(config);
        task.onCreated();
    }

    private static ItemStack encode(ServerLevel level, Item item, int height) {
        var input = new ItemStack[9];
        Arrays.fill(input, ItemStack.EMPTY);
        for (int i = 0; i < height; i++) input[3*i] = new ItemStack(item);
        var grid = new TransientCraftingContainer(new AutoCraftingMenu(), 3, 3);
        for (int i = 0; i < height; i++) grid.setItem(3*i, input[3*i]);
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        return PatternDetailsHelper.encodeCraftingPattern(recipe, input,
                recipe.assemble(grid, level.registryAccess()), false, false);
    }

    public static void prepare(MinecraftServer server, Quest quest) throws ReflectiveOperationException {
        require(List.of("ae2", "rs", "both").contains(MODE), "Unknown weft.storage");
        var level = server.overworld();
        if (ae) {
            level.setBlockAndUpdate(AE, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
            level.setBlockAndUpdate(AE.west(), AEBlocks.DRIVE.block().defaultBlockState());
            level.setBlockAndUpdate(AE.north(), AEBlocks.CRAFTING_STORAGE_1K.block().defaultBlockState());
            level.setBlockAndUpdate(AE.east(), AEBlocks.PATTERN_PROVIDER.block().defaultBlockState());
            level.setBlockAndUpdate(AE.east(2), AEBlocks.MOLECULAR_ASSEMBLER.block().defaultBlockState());
            var drive = (DriveBlockEntity) level.getBlockEntity(AE.west());
            drive.getInternalInventory().addItems(AEItems.ITEM_CELL_1K.stack());
            var inv = ((PatternProviderBlockEntity) level.getBlockEntity(AE.east())).getLogic().getPatternInv();
            inv.addItems(encode(level, Items.OAK_LOG, 1));
            inv.addItems(encode(level, Items.OAK_PLANKS, 2));
            bind(server, quest, level.getBlockEntity(AE.north()), STICKS, "ae2", "stick");
        }
        if (rs) {
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refinedstorage:1k_storage_block"));
            level.setBlockAndUpdate(RS.east(), block.defaultBlockState());
            block.setPlacedBy(level, RS.east(), block.defaultBlockState(), null, new ItemStack(block));
            level.setBlockAndUpdate(RS, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refinedstorage:creative_controller")).defaultBlockState());
            level.setBlockAndUpdate(RS.above(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refinedstorage:crafter")).defaultBlockState());
            var machine = (CrafterBlockEntity) level.getBlockEntity(RS.above());
            var pattern = new ItemStack(RSItems.PATTERN.get());
            PatternItem.setToCurrentVersion(pattern);
            PatternItem.setProcessing(pattern, false);
            PatternItem.setInputSlot(pattern, 0, new ItemStack(Items.IRON_INGOT));
            machine.getNode().getPatternInventory().setStackInSlot(0, pattern);
            bind(server, quest, machine, NUGGETS, "refined_storage", "iron_nugget");
        }
        if (ae && rs) {
            level.setBlockAndUpdate(BARREL, Blocks.BARREL.defaultBlockState());
            var sink = (Container) level.getBlockEntity(BARREL);
            for (int slot = 0; slot < sink.getContainerSize(); slot++)
                sink.setItem(slot, new ItemStack(Items.STONE, 64));

            var host = PartHelper.getOrPlacePartHost(level, AE.south(), true, null);
            require(host != null && host.addPart(AEParts.GLASS_CABLE.item(appeng.api.util.AEColor.TRANSPARENT),
                    null, null) != null, "No cable");
            var bus = host.addPart(AEParts.EXPORT_BUS.asItem(), Direction.SOUTH, null);
            require(bus != null, "No export bus");
            bus.getConfig().setStack(0, new GenericStack(AEItemKey.of(Items.STICK), 1));

            var facing = com.refinedmods.refinedstorage.block.BlockDirection.ANY.getProperty();
            level.setBlockAndUpdate(RS.north(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refinedstorage:exporter"))
                    .defaultBlockState().setValue(facing, Direction.NORTH));
            var exporter = ((ExporterBlockEntity) level.getBlockEntity(RS.north())).getNode();
            exporter.getItemFilters().setStackInSlot(0, new ItemStack(Items.IRON_NUGGET));
        }
        ServerQuestFile.INSTANCE.refreshIDMap();
        ServerQuestFile.INSTANCE.markDirty();
    }

    public static boolean ready(MinecraftServer server, String phase) throws ReflectiveOperationException {
        require(++waiting < 1200, "Timed out waiting for storage " + phase);
        var level = server.overworld();
        var cpu = ae ? (CraftingBlockEntity) level.getBlockEntity(AE.north()) : null;
        var cluster = cpu == null ? null : cpu.getCluster();
        var machine = rs ? (CrafterBlockEntity) level.getBlockEntity(RS.above()) : null;
        var provider = machine == null ? null : machine.getNode();
        if (ae && (cluster == null || !cluster.isActive())
                || rs && (provider == null || !provider.isActive() || provider.getNetwork() == null)) return false;
        var source = new BaseActionSource();
        var sticks = AEItemKey.of(Items.STICK);
        var storage = rs ? provider.getNetwork() : null;
        var nuggets = new ItemStack(Items.IRON_NUGGET);
        boolean before = phase.equals("before");
        if (before && ae && requested == null) {
            var grid = cluster.getGrid();
            var service = grid.getCraftingService();
            if (calculation == null) {
                require(grid.getStorageService().getInventory().insert(AEItemKey.of(Items.OAK_LOG), 8,
                        Actionable.MODULATE, source) == 8, "AE2 input rejected");
                calculation = service.beginCraftingCalculation(level, () -> new MachineSource(grid::getPivot),
                        sticks, 64, CalculationStrategy.REPORT_MISSING_ITEMS);
            }
            if (!calculation.isDone()) return false;
            ICraftingPlan plan;
            try {
                plan = calculation.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            } catch (java.util.concurrent.ExecutionException e) {
                throw new AssertionError(e);
            }
            require(!plan.simulation() && plan.patternTimes().size() == 2, "AE2 missing inputs");
            require(service.submitJob(plan, null, cluster, true, source).successful(), "AE2 rejected job");
            cpu.setChanged();
        }
        if (before && rs && requested == null) {
            require(storage.insertItem(new ItemStack(Items.IRON_INGOT), 9, Action.PERFORM).isEmpty(), "RS input rejected");
            var order = storage.getCraftingManager().request(machine, nuggets, 81);
            require(order != null, "RS rejected job");
            requested = order.getId();
            machine.setChanged();
        }
        // v1.12.4 queues accepted orders until its next crafting-manager update.
        // Save only after the actual task enters the persistent map. Never submit a second request.
        if (before && rs && storage.getCraftingManager().getTask(requested) == null) return false;
        boolean aeBusy = ae && cluster.isBusy(), rsBusy = rs && !storage.getCraftingManager().getTasks().isEmpty();
        String orderId = rsBusy ? storage.getCraftingManager().getTasks().iterator().next().getId().toString() : "";
        long outputAE = ae ? cluster.getGrid().getStorageService().getInventory()
                .extract(sticks, 1024, Actionable.SIMULATE, source) : 0;
        long outputRS = rs ? storage.extractItem(nuggets, 1024, Action.SIMULATE).getCount() : 0;
        var file = ServerQuestFile.INSTANCE;
        var team = file.getOrCreateTeamData(OWNER);
        var rival = file.getOrCreateTeamData(RIVAL);
        long x = ae ? team.getProgress(file.getTask(STICKS)) : 0;
        long y = rs ? team.getProgress(file.getTask(NUGGETS)) : 0;
        long other = (ae ? rival.getProgress(file.getTask(STICKS)) : 0)
                + (rs ? rival.getProgress(file.getTask(NUGGETS)) : 0);
        boolean finished = phase.equals("finish");
        boolean complete = (!ae || outputAE == 64 && !aeBusy) && (!rs || outputRS == 81 && !rsBusy);
        int deliveredAE = 0, deliveredRS = 0;
        if (ae && rs) {
            var sink = (Container) level.getBlockEntity(BARREL);
            var bus = (ExportBusPart) PartHelper.getPart(level, AE.south(), Direction.SOUTH);
            var exporter = ((ExporterBlockEntity) level.getBlockEntity(RS.north())).getNode();
            require(bus != null && bus.getGridNode().isActive() && exporter.isActive()
                    && exporter.getNetwork() == storage, "Disconnected barrel endpoint");
            if (!opened) {
                for (int slot = 0; slot < sink.getContainerSize(); slot++) {
                    var stack = sink.getItem(slot);
                    require(stack.is(Items.STONE) && stack.getCount() == 64, "Destination opened early");
                }
            }
            if (finished && complete && !opened) {
                require(x == 1 && y == 1 && other == 0, "Job credit missing before delivery");
                for (int slot = 0; slot < 3; slot++) sink.setItem(slot, ItemStack.EMPTY);
                opened = true;
            }
            if (opened) {
                // Advance the real exporters, then resample the storage and physical inventories together.
                bus.tickingRequest(bus.getGridNode(), 10);
                for (int i = 0; i < 32; i++) exporter.update();
                deliveredAE = sink.countItem(Items.STICK);
                deliveredRS = sink.countItem(Items.IRON_NUGGET);
                outputAE = deliveredAE + cluster.getGrid().getStorageService().getInventory()
                        .extract(sticks, 1024, Actionable.SIMULATE, source);
                outputRS = deliveredRS + storage.extractItem(nuggets, 1024, Action.SIMULATE).getCount();
                require(outputAE == 64 && outputRS == 81, "Barrel conservation failure");
                complete = deliveredAE == 64 && deliveredRS == 81;
            }
        }
        if (finished && !complete && waiting < 600) return false;
        System.out.printf("QUESTWEFT_STORAGE %s {\"mode\":\"%s\",\"aeBusy\":%b,\"rsBusy\":%b,\"sticks\":%d,\"nuggets\":%d,\"aeCredit\":%d,\"rsCredit\":%d,\"rival\":%d,\"aeUptime\":%d,\"rsUptime\":%d,\"aeDelivered\":%d,\"rsDelivered\":%d,\"rsOrder\":\"%s\"}%n",
                phase, MODE, aeBusy, rsBusy, outputAE, outputRS, x, y, other, aeOnlineTicks, rsOnlineTicks, deliveredAE, deliveredRS, orderId);
        require(other == 0 && outputAE <= 64 && outputRS <= 81, "Storage output duplicated or credit leaked");
        require(x == (ae && !aeBusy && outputAE == 64 ? 1 : 0), "AE2 premature or missing job credit");
        require(y == (rs && !rsBusy && outputRS == 81 ? 1 : 0), "RS premature or missing job credit");
        if (before) require((!ae || aeBusy) && (!rs || rsBusy) && x + y + outputAE + outputRS == 0,
                "Orders not active or premature credit");
        if (finished) {
            require(complete, "Upstream output incomplete. Inspect task state for cancellation or stall");
            require(x == (ae ? 1 : 0) && y == (rs ? 1 : 0), "Completed order credit lost");
        }
        waiting = 0;
        return true;
    }
}

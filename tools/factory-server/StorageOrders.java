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
import appeng.me.helpers.BaseActionSource;
import appeng.me.helpers.MachineSource;
import com.refinedmods.refinedstorage.api.autocrafting.task.TaskImpl;
import com.refinedmods.refinedstorage.api.autocrafting.task.TaskPlan;
import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.impl.node.patternprovider.PatternProviderNetworkNode;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.storage.Actor;
import com.refinedmods.refinedstorage.common.autocrafting.CraftingPatternState;
import com.refinedmods.refinedstorage.common.autocrafting.PatternItem;
import com.refinedmods.refinedstorage.common.autocrafting.PatternState;
import com.refinedmods.refinedstorage.common.autocrafting.autocrafter.AutocrafterBlockEntity;
import com.refinedmods.refinedstorage.common.autocrafting.patterngrid.PatternType;
import com.refinedmods.refinedstorage.common.content.DataComponents;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Future;

/** Optional, disposable fixture. Submit only at the initial checkpoint. Never recreate a missing job. */
@EventBusSubscriber(modid = "weftfixture")
public final class StorageOrders {
    private static final BlockPos AE = new BlockPos(5, 105, 5), RS = AE.east(6);
    private static final long STICKS = 0x752005, NUGGETS = 0x752006;
    private static final UUID OWNER = new UUID(751, 1), RIVAL = new UUID(751, 2);
    private static final String MODE = System.getProperty("weft.storage", "off");
    private static final boolean ae = !MODE.equals("rs"), rs = !MODE.equals("ae2");
    private static Future<ICraftingPlan> calculation;
    private static int waiting, aeOnlineTicks, rsOnlineTicks;

    // Continuous online ticks in this process. Never fetch an unloaded chunk to sample uptime.
    @SubscribeEvent
    public static void sample(ServerTickEvent.Post event) {
        if (MODE.equals("off")) return;
        var level = event.getServer().overworld();
        boolean cpuOnline = ae && level.hasChunkAt(AE)
                && level.getBlockEntity(AE.north()) instanceof CraftingBlockEntity cpu
                && cpu.getCluster() != null && cpu.getCluster().isActive();
        boolean crafterOnline = rs && level.hasChunkAt(RS)
                && level.getBlockEntity(RS.above()) instanceof AutocrafterBlockEntity machine
                && machine.getContainerProvider().getContainers().stream()
                .anyMatch(c -> c.getNode() instanceof PatternProviderNetworkNode node
                        && node.isActive() && node.getNetwork() != null);
        aeOnlineTicks = cpuOnline ? aeOnlineTicks + 1 : 0;
        rsOnlineTicks = crafterOnline ? rsOnlineTicks + 1 : 0;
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
        task.readData(config, server.registryAccess());
        task.onCreated();
    }

    private static ItemStack encode(ServerLevel level, Item item, int height) {
        var input = new ItemStack[9];
        Arrays.fill(input, ItemStack.EMPTY);
        for (int i = 0; i < height; i++) input[3*i] = new ItemStack(item);
        var grid = CraftingInput.of(3, 3, Arrays.asList(input));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        return PatternDetailsHelper.encodeCraftingPattern(recipe, input,
                recipe.value().assemble(grid, level.registryAccess()), false, false);
    }

    private static Container patterns(AutocrafterBlockEntity machine) throws ReflectiveOperationException {
        var getter = AutocrafterBlockEntity.class.getDeclaredMethod("getPatternContainer");
        getter.setAccessible(true);
        return (Container) getter.invoke(machine);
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
            level.setBlockAndUpdate(RS, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refinedstorage:creative_controller")).defaultBlockState());
            level.setBlockAndUpdate(RS.east(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refinedstorage:1k_storage_block")).defaultBlockState());
            level.setBlockAndUpdate(RS.above(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("refinedstorage:autocrafter")).defaultBlockState());
            var machine = (AutocrafterBlockEntity) level.getBlockEntity(RS.above());
            var pattern = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("refinedstorage:pattern")));
            pattern.set(DataComponents.INSTANCE.getPatternState(), new PatternState(new UUID(751, 3), PatternType.CRAFTING));
            pattern.set(DataComponents.INSTANCE.getCraftingPatternState(), new CraftingPatternState(false,
                    CraftingInput.ofPositioned(1, 1, List.of(new ItemStack(Items.IRON_INGOT)))));
            patterns(machine).setItem(0, pattern);
            machine.patternChanged(0);
            bind(server, quest, machine, NUGGETS, "refined_storage", "iron_nugget");
        }
        ServerQuestFile.INSTANCE.markDirty();
    }

    public static boolean ready(MinecraftServer server, String phase) throws ReflectiveOperationException {
        require(++waiting < 1200, "Timed out waiting for storage " + phase);
        var level = server.overworld();
        var cpu = ae ? (CraftingBlockEntity) level.getBlockEntity(AE.north()) : null;
        var cluster = cpu == null ? null : cpu.getCluster();
        var machine = rs ? (AutocrafterBlockEntity) level.getBlockEntity(RS.above()) : null;
        var provider = machine == null ? null : machine.getContainerProvider().getContainers().stream()
                .map(c -> c.getNode()).filter(PatternProviderNetworkNode.class::isInstance)
                .map(PatternProviderNetworkNode.class::cast).findFirst().orElse(null);
        if (ae && (cluster == null || !cluster.isActive())
                || rs && (provider == null || !provider.isActive() || provider.getNetwork() == null)) return false;
        var source = new BaseActionSource();
        var sticks = AEItemKey.of(Items.STICK);
        var storage = rs ? provider.getNetwork().getComponent(StorageNetworkComponent.class) : null;
        var nuggets = new ItemResource(Items.IRON_NUGGET);
        boolean before = phase.equals("before");
        if (before && ae) {
            var grid = cluster.getGrid();
            var service = grid.getCraftingService();
            if (calculation == null) {
                require(grid.getStorageService().getInventory().insert(AEItemKey.of(Items.OAK_LOG), 8,
                        Actionable.MODULATE, source) == 8, "AE2 input rejected");
                calculation = service.beginCraftingCalculation(level, () -> new MachineSource(grid::getPivot),
                        sticks, 64, CalculationStrategy.REPORT_MISSING_ITEMS);
            }
            if (!calculation.isDone()) return false;
            var plan = calculation.resultNow();
            require(!plan.simulation() && plan.patternTimes().size() == 2, "AE2 missing inputs");
            require(service.submitJob(plan, null, cluster, true, source).successful(), "AE2 rejected job");
            cpu.setChanged();
        }
        if (before && rs) {
            var iron = new ItemResource(Items.IRON_INGOT);
            require(storage.insert(iron, 9, Action.EXECUTE, Actor.EMPTY) == 9, "RS input rejected");
            var stack = patterns(machine).getItem(0);
            var pattern = ((PatternItem) stack.getItem()).getPattern(stack, level).orElseThrow();
            var steps = new TaskPlan.PatternPlan(true, 9, Map.of(0, Map.of(iron, 9L)));
            var plan = new TaskPlan(nuggets, 81, pattern, Map.of(pattern, steps), List.of(new ResourceAmount(iron, 9)));
            provider.addTask(new TaskImpl(plan, Actor.EMPTY, false));
            machine.setChanged();
        }
        boolean aeBusy = ae && cluster.isBusy(), rsBusy = rs && !provider.getTasks().isEmpty();
        long outputAE = ae ? cluster.getGrid().getStorageService().getInventory()
                .extract(sticks, 1024, Actionable.SIMULATE, source) : 0;
        long outputRS = rs ? storage.get(nuggets) : 0;
        var file = ServerQuestFile.INSTANCE;
        var team = file.getOrCreateTeamData(OWNER);
        var rival = file.getOrCreateTeamData(RIVAL);
        long x = ae ? team.getProgress(file.getTask(STICKS)) : 0;
        long y = rs ? team.getProgress(file.getTask(NUGGETS)) : 0;
        long other = (ae ? rival.getProgress(file.getTask(STICKS)) : 0)
                + (rs ? rival.getProgress(file.getTask(NUGGETS)) : 0);
        boolean finished = phase.equals("finish");
        boolean complete = (!ae || outputAE == 64 && !aeBusy) && (!rs || outputRS == 81 && !rsBusy);
        if (finished && !complete && waiting < 600) return false;
        System.out.printf("QUESTWEFT_STORAGE %s {\"mode\":\"%s\",\"aeBusy\":%b,\"rsBusy\":%b,\"sticks\":%d,\"nuggets\":%d,\"aeCredit\":%d,\"rsCredit\":%d,\"rival\":%d,\"aeUptime\":%d,\"rsUptime\":%d}%n",
                phase, MODE, aeBusy, rsBusy, outputAE, outputRS, x, y, other, aeOnlineTicks, rsOnlineTicks);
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

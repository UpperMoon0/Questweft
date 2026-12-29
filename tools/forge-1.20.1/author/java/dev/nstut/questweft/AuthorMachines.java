package dev.nstut.questweft;

import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.blockentity.DiskDriveBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.nstut.questweft.api.Metrics;
import mekanism.common.inventory.slot.FactoryInputInventorySlot;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Physical targets for the seven editor drafts. No writes to FTB progress or provider readings. */
final class AuthorMachines {
    private static final String ITEMS = "questweft:items", BARREL = "questweft:infrastructure",
            AE = "questweft_ae2:online", RS = "questweft_refined_storage:online",
            DISK = "questweft_refined_storage:disk_percent", RPM = "questweft_create:rpm",
            ACTIVE = "questweft_mekanism:machine_active";

    private final GameTestHelper test;
    private final ServerLevel level;
    private final TeamData team;
    private final Bindings bindings;
    private final BlockPos base;
    private BlockEntity target;
    private String metric;
    private boolean high;
    private int age;
    private boolean filled;

    AuthorMachines(GameTestHelper test, TeamData team) {
        this.test = test;
        this.level = test.getLevel();
        this.team = team;
        this.bindings = Bindings.of(level.getServer());
        this.base = test.absolutePos(new BlockPos(1, 3, 1));
    }

    private void place(BlockPos pos, String block) {
        var state = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(block)).orElseThrow().defaultBlockState();
        if (block.equals("create:creative_motor")) state = state.setValue(BlockStateProperties.FACING, Direction.UP);
        level.setBlockAndUpdate(pos, state);
    }

    void prepare(String metric, boolean high) {
        if (high) test.assertTrue(metric.equals(this.metric) && !this.high, "Run the low phase first: " + metric);
        this.metric = metric;
        this.high = high;
        age = 0;
        // Separate vertical stations keep the two RS grids apart and the motor below the mill.
        var pos = base.above(switch (metric) {
            case ITEMS -> 0;
            case BARREL -> 3;
            case AE -> 6;
            case RS -> 9;
            case DISK -> 12;
            case RPM -> 15;
            case ACTIVE -> 18;
            default -> throw new IllegalArgumentException(metric);
        });
        if (!high) {
            bindings.bind(team.getTeamId(), null);
            target = null;
            switch (metric) {
                // A dropper holds the bread without also satisfying the infrastructure barrel filter.
                case ITEMS -> place(pos, "minecraft:dropper");
                case BARREL -> { return; } // No matching target is unavailable, never a measured zero.
                case AE -> place(pos, "ae2:drive");
                case RS -> place(pos, "refinedstorage:disk_drive");
                case DISK -> {
                    place(pos.west(), "refinedstorage:creative_controller");
                    place(pos, "refinedstorage:disk_drive");
                    var drive = (DiskDriveBlockEntity) level.getBlockEntity(pos);
                    var stack = new ItemStack(BuiltInRegistries.ITEM.getOptional(
                            ResourceLocation.parse("refinedstorage:1k_storage_disk")).orElseThrow());
                    // RS initializes the disk UUID and disk manager record during a player's inventory tick.
                    var observer = level.getServer().getPlayerList().getPlayers().get(0);
                    stack.getItem().inventoryTick(stack, level, observer, 0, false);
                    test.assertTrue(drive.getNode().getDisks().insertItem(0, stack, false).isEmpty(), "Disk rejected");
                    filled = false;
                }
                case RPM -> {
                    place(pos.below(), "create:creative_motor");
                    place(pos, "create:millstone");
                }
                case ACTIVE -> place(pos, "mekanism:basic_smelting_factory");
            }
        } else {
            switch (metric) {
                case BARREL -> place(pos, "minecraft:barrel");
                case AE -> place(pos.west(), "ae2:creative_energy_cell");
                case RS -> place(pos.west(), "refinedstorage:creative_controller");
                case RPM -> ((CreativeMotorBlockEntity) level.getBlockEntity(pos.below())).generatedSpeed.setValue(64);
                case ACTIVE -> {
                    var factory = (TileEntityFactory<?>) target;
                    if (factory.isSorting()) factory.toggleSorting();
                    factory.getInventorySlots(null).stream().filter(FactoryInputInventorySlot.class::isInstance)
                            .findFirst().orElseThrow().setStack(new ItemStack(Items.RAW_IRON, 64));
                }
            }
        }
        target = level.getBlockEntity(pos);
        test.assertTrue(target != null && bindings.bind(team.getTeamId(), target), "Cannot bind " + metric);
        if (metric.equals(ITEMS)) ((Container) target).setItem(0, new ItemStack(Items.BREAD, high ? 48 : 5));
    }

    void tick() {
        if (metric == null) return;
        age++;
        if (high && target instanceof TileEntityFactory<?> factory) {
            var power = factory.getEnergyContainer();
            power.setEnergy(power.getMaxEnergy());
        }
        if (high && metric.equals(DISK) && !filled) {
            var node = ((DiskDriveBlockEntity) target).getNode();
            var disk = node.getItemDisks()[0];
            if (!node.isActive() || node.getNetwork() == null || disk == null) return;
            int bread = disk.getCapacity() / 2;
            test.assertTrue(disk.getStored() == 0 && bread > 0, "Expected an empty 1k disk");
            var rejected = node.getNetwork().insertItem(new ItemStack(Items.BREAD), bread, Action.PERFORM);
            test.assertTrue(rejected.isEmpty() && disk.getStored() == bread, "RS insertion mismatch");
            System.out.println("AUTHOR_DISK bread=" + disk.getStored() + " capacity=" + disk.getCapacity());
            filled = true;
        }
    }

    Observation.Status expectedStatus() {
        if (high) return Observation.Status.VALUE;
        return switch (metric) {
            case BARREL -> Observation.Status.LINK;
            case AE, RS -> Observation.Status.NETWORK;
            default -> Observation.Status.VALUE;
        };
    }

    long expectedValue() {
        return switch (metric) {
            case ITEMS -> high ? 48 : 5;
            case RPM -> high ? 64 : 16;
            case ACTIVE -> high ? 1 : 0;
            case DISK -> high ? 50 : 0;
            default -> high ? 1 : -1;
        };
    }

    boolean ready() {
        if (age < 5) return false;
        return switch (metric) {
            case BARREL -> high ? target != null : target == null;
            case ITEMS -> ((Container) target).getItem(0).getCount() == expectedValue();
            case AE, RS -> {
                var grid = Metrics.inspect(() -> Metrics.identity(ResourceLocation.parse(metric), target));
                yield high ? grid.value() != null : grid.value() == null && grid.reason() == Metrics.Failure.NETWORK;
            }
            case RPM -> {
                var mill = (MillstoneBlockEntity) target;
                yield mill.hasNetwork() && !mill.networkDirty && Math.abs(mill.getSpeed()) == expectedValue();
            }
            case ACTIVE -> ((TileEntityFactory<?>) target).getActive() == high;
            case DISK -> {
                var node = ((DiskDriveBlockEntity) target).getNode();
                var disk = node.getItemDisks()[0];
                yield node.isActive() && node.getNetwork() != null && disk != null && disk.getCapacity() > 0
                        && (long) disk.getStored() * 100 / disk.getCapacity() == expectedValue();
            }
            default -> throw new IllegalStateException(metric);
        };
    }
}

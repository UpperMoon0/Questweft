package dev.nstut.questweft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Disposable 1.21.1 multiplayer fixture. The second call changes the same linked machine. */
final class EditorTargets {
    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(name)).orElseThrow().defaultBlockState();
    }

    static void select(ServerLevel level, BlockPos origin, UUID team, String metric, boolean above) {
        try {
            BlockEntity target = switch (metric) {
                case "questweft_create:rpm" -> mill(level, origin.offset(0, 3, 0), above);
                case "questweft_mekanism:machine_active" -> factory(level, origin.offset(2, 3, 0), above);
                case "questweft_refined_storage:disk_percent" -> drive(level, origin.offset(0, 3, 2), above);
                default -> throw new IllegalArgumentException("Unknown editor fixture " + metric);
            };
            if (target == null || !Bindings.of(level.getServer()).bind(team, target))
                throw new AssertionError("Cannot bind editor target " + metric);
            System.out.println("QUESTWEFT_EDITOR_TARGET " + metric + " above=" + above);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot configure " + metric, e);
        }
    }

    private static BlockEntity mill(ServerLevel level, BlockPos pos, boolean above) throws ReflectiveOperationException {
        if (!above) {
            level.setBlockAndUpdate(pos.below(), block("create:creative_motor")
                    .setValue(BlockStateProperties.FACING, Direction.UP));
            level.setBlockAndUpdate(pos, block("create:millstone"));
        }
        var motor = level.getBlockEntity(pos.below());
        Object speed = motor.getClass().getField("generatedSpeed").get(motor);
        speed.getClass().getMethod("setValue", int.class).invoke(speed, above ? 64 : 16);
        return level.getBlockEntity(pos);
    }

    private static BlockEntity factory(ServerLevel level, BlockPos pos, boolean above) throws ReflectiveOperationException {
        if (!above) level.setBlockAndUpdate(pos, block("mekanism:basic_smelting_factory"));
        var machine = level.getBlockEntity(pos);
        if (above) {
            var type = machine.getClass();
            if ((boolean) type.getMethod("isSorting").invoke(machine)) type.getMethod("toggleSorting").invoke(machine);
            Object energy = type.getMethod("getEnergyContainer").invoke(machine);
            Object capacity = energy.getClass().getMethod("getMaxEnergy").invoke(energy);
            energy.getClass().getMethod("setEnergy", long.class).invoke(energy, capacity);
            var input = Class.forName("mekanism.common.inventory.slot.FactoryInputInventorySlot");
            var slots = (List<?>) type.getMethod("getInventorySlots", Direction.class).invoke(machine, (Object) null);
            Object slot = slots.stream().filter(input::isInstance).findFirst().orElseThrow();
            input.getMethod("setStack", ItemStack.class).invoke(slot, new ItemStack(Items.RAW_IRON, 16));
        }
        return machine;
    }

    private static BlockEntity drive(ServerLevel level, BlockPos pos, boolean above) throws ReflectiveOperationException {
        if (!above) {
            level.setBlockAndUpdate(pos.east(), block("refinedstorage:creative_controller"));
            level.setBlockAndUpdate(pos, block("refinedstorage:disk_drive"));
        }
        var drive = level.getBlockEntity(pos);
        var inventory = (Container) drive.getClass().getMethod("getDiskInventory").invoke(drive);
        if (!above) {
            var disk = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("refinedstorage:1k_storage_disk")).orElseThrow();
            var stack = new ItemStack(disk);
            // RS assigns storage identity during a player inventory tick.
            disk.inventoryTick(stack, level, level.getServer().getPlayerList().getPlayerByName("WeftReader"), 0, false);
            inventory.setItem(0, stack);
        } else {
            // Resolve the mounted disk itself, so unrelated network storage cannot absorb the test items.
            var disk = (Optional<?>) inventory.getClass().getMethod("resolve", int.class).invoke(inventory, 0);
            String root = "com.refinedmods.refinedstorage.";
            Object stone = Class.forName(root + "common.support.resource.ItemResource")
                    .getConstructor(Item.class).newInstance(Items.STONE);
            var action = Class.forName(root + "api.core.Action");
            var actor = Class.forName(root + "api.storage.Actor");
            var insert = Class.forName(root + "api.storage.InsertableStorage").getMethod("insert",
                    Class.forName(root + "api.resource.ResourceKey"), long.class, action, actor);
            long accepted = (long) insert.invoke(disk.orElseThrow(), stone, 512L,
                    action.getField("EXECUTE").get(null), actor.getField("EMPTY").get(null));
            if (accepted != 512) throw new AssertionError("RS disk accepted " + accepted);
        }
        return drive;
    }
}

package dev.nstut.fixture;

import com.refinedmods.refinedstorage.api.autocrafting.task.TaskImpl;
import com.refinedmods.refinedstorage.api.autocrafting.task.TaskPlan;
import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.impl.node.exporter.ExporterNetworkNode;
import com.refinedmods.refinedstorage.api.network.impl.node.patternprovider.PatternProviderNetworkNode;
import com.refinedmods.refinedstorage.api.network.node.GraphNetworkComponent;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.storage.Actor;
import com.refinedmods.refinedstorage.common.autocrafting.*;
import com.refinedmods.refinedstorage.common.autocrafting.autocrafter.AutocrafterBlockEntity;
import com.refinedmods.refinedstorage.common.autocrafting.patterngrid.PatternType;
import com.refinedmods.refinedstorage.common.content.DataComponents;
import com.refinedmods.refinedstorage.common.storage.DiskInventory;
import com.refinedmods.refinedstorage.common.storage.diskdrive.AbstractDiskDriveBlockEntity;
import com.refinedmods.refinedstorage.common.support.direction.DefaultDirectionType;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.*;

@EventBusSubscriber(modid = "weftrestart")
public final class Restart {
    static final BlockPos POS = new BlockPos(6, 105, 6), SINK = POS.south().above();
    static final UUID A = new UUID(26012, 1), B = new UUID(26012, 2);
    static final ItemResource IRON = new ItemResource(Items.IRON_INGOT), NUGGET = new ItemResource(Items.IRON_NUGGET);
    static final String MODE = System.getProperty("weft.mode", "disabled");
    static int age, uptime, attempts, wait;
    static boolean submitted, checkpoint, retry, done;

    static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    static Identifier id(String tail) { return Identifier.parse("refinedstorage:" + tail); }
    static void place(ServerLevel level, BlockPos at, String id) {
        check(level.setBlockAndUpdate(at, BuiltInRegistries.BLOCK.getValue(id(id)).defaultBlockState()), id);
    }

    static void seed(ServerLevel level) throws ReflectiveOperationException {
        place(level, POS, "creative_controller");
        place(level, POS.east(), "disk_drive");
        place(level, POS.above(), "autocrafter");
        level.setBlockAndUpdate(POS.south(), BuiltInRegistries.BLOCK.getValue(id("exporter")).defaultBlockState()
                .setValue(DefaultDirectionType.FACE_CLICKED.getProperty(), Direction.UP));
        level.setBlockAndUpdate(SINK, Blocks.BARREL.defaultBlockState());
        var sink = (Container) level.getBlockEntity(SINK);
        for (int i = 0; i < sink.getContainerSize(); i++) sink.setItem(i, new ItemStack(Items.STONE, 64));
        var drive = (AbstractDiskDriveBlockEntity) level.getBlockEntity(POS.east());
        var disk = new ItemStack(BuiltInRegistries.ITEM.getValue(id("1k_storage_disk")));
        var owner = new net.neoforged.neoforge.common.util.FakePlayer(level,
                new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(
                        "OfflinePlayer:Weft26".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "Weft26"));
        disk.getItem().inventoryTick(disk, level, owner, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        check(disk.get(DataComponents.INSTANCE.getStorageReference()) != null, "Uninitialized disk");
        drive.getDiskInventory().setItem(0, disk);
        drive.setChanged();
        var machine = (AutocrafterBlockEntity) level.getBlockEntity(POS.above());
        var pattern = new ItemStack(BuiltInRegistries.ITEM.getValue(id("pattern")));
        pattern.set(DataComponents.INSTANCE.getPatternState(), new PatternState(new UUID(26012, 3), PatternType.CRAFTING));
        pattern.set(DataComponents.INSTANCE.getCraftingPatternState(), new CraftingPatternState(false,
                CraftingInput.ofPositioned(1, 1, List.of(new ItemStack(Items.IRON_INGOT)))));
        machine.getPatternContainer().setItem(0, pattern);
        machine.setChanged();
        var bindings = Class.forName("dev.nstut.questweft.Bindings");
        var of = bindings.getDeclaredMethod("of", MinecraftServer.class);
        var bind = bindings.getDeclaredMethod("bind", UUID.class, BlockEntity.class);
        of.setAccessible(true);
        bind.setAccessible(true);
        check((boolean) bind.invoke(of.invoke(null, level.getServer()), A, machine), "Bind");
        var file = ServerQuestFile.getInstance();
        var chapter = new Chapter(62001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quest = new Quest(62002, chapter);
        quest.onCreated();
        for (int i = 0; i < 2; i++) {
            String name = i == 0 ? "completed_job" : "internal_craft";
            var task = TaskTypes.TYPES.get(Identifier.parse("questweft_refined_storage:" + name)).create(62004 + i, quest);
            var config = new Json5Object();
            config.addProperty("count", 100);
            config.addProperty("output", "minecraft:iron_nugget");
            task.readData(config, level.registryAccess());
            task.onCreated();
        }
        file.markDirty();
    }

    static void save(MinecraftServer server) {
        ServerQuestFile.getInstance().saveNow();
        server.saveEverything(true, true, true);
    }

    static void stop(MinecraftServer server) {
        done = true;
        server.halt(false);
    }

    @SubscribeEvent public static void run(ServerTickEvent.Post event) throws Exception {
        var server = event.getServer();
        if (done || MODE.equals("disabled") || !server.isDedicatedServer()) return;
        var level = server.overworld();
        if (++age == 1) level.setChunkForced(0, 0, true);
        check(age < 1600, "timeout " + MODE);
        if (age < 45 || !level.hasChunkAt(POS)) return;
        if (MODE.equals("seed") && !submitted) {
            seed(level);
            submitted = true;
            return;
        }
        var machine = (AutocrafterBlockEntity) level.getBlockEntity(POS.above());
        var node = machine.getContainerProvider().getContainers().stream().map(c -> c.getNode())
                .filter(PatternProviderNetworkNode.class::isInstance).map(PatternProviderNetworkNode.class::cast)
                .findFirst().orElseThrow();
        if (!node.isActive() || node.getNetwork() == null) {
            uptime = 0;
            return;
        }
        uptime++;
        var network = node.getNetwork();
        var exporter = network.getComponent(GraphNetworkComponent.class).getContainers().stream()
                .map(c -> c.getNode()).filter(ExporterNetworkNode.class::isInstance)
                .map(ExporterNetworkNode.class::cast).findFirst().orElse(null);
        if (exporter == null || !exporter.isActive()) return;
        exporter.setFilters(List.of(NUGGET));
        var storage = network.getComponent(StorageNetworkComponent.class);
        if (MODE.equals("seed")) {
            if (uptime < 20) return;
            check(storage.insert(IRON, 9, Action.EXECUTE, Actor.EMPTY) == 9, "Cannot insert iron");
        } else if (!submitted && List.of("control", "clean", "crash").contains(MODE)) {
            if (uptime < 20) return;
            check(storage.get(IRON) == 9 && storage.get(NUGGET) == 0 && node.getTasks().isEmpty(), "Initial contents");
            var stack = machine.getPatternContainer().getItem(0);
            var pattern = ((PatternItem)stack.getItem()).getPattern(stack, level).orElseThrow();
            var steps = new TaskPlan.PatternPlan(true, 9, Map.of(0, Map.of(IRON, 9L)));
            var plan = new TaskPlan(NUGGET, 81, pattern, Map.of(pattern, steps), List.of(new ResourceAmount(IRON, 9)));
            node.addTask(new TaskImpl(plan, Actor.EMPTY, false));
            machine.setChanged();
            submitted = true;
            System.out.println("RS26_SUBMITTED");
        } else if (!submitted && uptime < 2) return;
        var drive = (AbstractDiskDriveBlockEntity) level.getBlockEntity(POS.east());
        var slots = (DiskInventory)drive.getDiskInventory();
        var diskId = slots.getItem(0).get(DataComponents.INSTANCE.getStorageReference());
        var disk = slots.resolve(0).orElseThrow();
        var sink = (Container) level.getBlockEntity(SINK);
        exporter.doWork();
        attempts++;
        long diskIron = storage.get(IRON), diskOut = storage.get(NUGGET);
        int delivered = 0, stones = 0;
        for (int i = 0; i < sink.getContainerSize(); i++) {
            var stack = sink.getItem(i);
            if (stack.is(Items.IRON_NUGGET)) delivered += stack.getCount();
            if (stack.is(Items.STONE)) stones += stack.getCount();
        }
        var file = ServerQuestFile.getInstance();
        var a = file.getOrCreateTeamData(A);
        var b = file.getOrCreateTeamData(B);
        var job = Objects.requireNonNull(file.getTask(62004), "Missing root objective");
        var work = Objects.requireNonNull(file.getTask(62005), "Missing operation objective");
        long credit = a.getProgress(job), operations = a.getProgress(work);
        boolean busy = !node.getTasks().isEmpty();
        var task = busy ? (TaskImpl) node.getTasks().getFirst() : null;
        var snapshot = busy ? task.createSnapshot() : null;
        long pendingIron = busy ? snapshot.internalStorage().get(IRON) : 0;
        long pendingOut = busy ? snapshot.internalStorage().get(NUGGET) : 0;
        String state = busy ? task.getState().toString() : "idle";
        System.out.printf("RS26 %s %d %d %s %s %s %d %d %d %d %d %d %d %d %d %d %d %d%n",
                MODE, age, uptime, diskId, busy ? task.getId() : "-", state, diskIron, diskOut, pendingIron,
                pendingOut, delivered, stones, credit, operations, b.getProgress(job), b.getProgress(work),
                disk.getStored(), attempts);
        check(diskId != null && disk.getStored() == diskIron + diskOut, "Disk total");
        check(b.getProgress(job) == 0 && b.getProgress(work) == 0, "Rival credit");
        check(diskOut + delivered <= 81 && credit <= 1 && operations <= 9 && (!busy || credit == 0),
                "Double or premature credit");
        if (MODE.equals("seed")) {
            save(server);
            stop(server);
            return;
        }
        if (MODE.equals("verify")) {
            check(!busy && credit == 1 && operations == 9 && delivered == 81 && disk.getStored() == 0, "Replay drift");
            if (attempts == 25) stop(server);
            return;
        }
        if (!retry) check(stones == 1728 && delivered == 0, "Full barrel changed");
        if (!checkpoint && !MODE.equals("resume") && busy && operations >= 2) {
            checkpoint = true;
            machine.setChanged();
            save(server);
            System.out.println("RS26_CHECKPOINT");
            if (MODE.equals("crash")) Runtime.getRuntime().halt(71);
            if (MODE.equals("clean")) stop(server);
            return;
        }
        if (busy) return;
        check(credit == 1 && operations == 9 && diskIron == 0 && diskOut + delivered == 81, "Lost output or credit");
        if (!retry && ++wait >= 15) {
            sink.setItem(0, ItemStack.EMPTY);
            sink.setItem(1, ItemStack.EMPTY);
            retry = true;
        }
        if (delivered == 81) {
            check(stones == 1600 && disk.getStored() == 0, "Delivery drift");
            save(server);
            System.out.println("RS26_DELIVERED");
            stop(server);
        }
    }
}

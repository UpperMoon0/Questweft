package dev.nstut.questweft;

import com.refinedmods.refinedstorage.api.autocrafting.*;
import com.refinedmods.refinedstorage.api.autocrafting.task.*;
import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.impl.node.patternprovider.PatternProviderNetworkNode;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.storage.Actor;
import com.refinedmods.refinedstorage.common.autocrafting.autocrafter.AutocrafterBlockEntity;
import com.refinedmods.refinedstorage.common.storage.diskdrive.AbstractDiskDriveBlockEntity;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import java.util.*;

final class Orders {
    private static final ItemResource IRON = new ItemResource(Items.IRON_INGOT);
    private static final ItemResource OUT = new ItemResource(Items.IRON_NUGGET);
    private static final int BATCH = 18;
    private final PatternProviderNetworkNode provider;
    private final StorageNetworkComponent storage;
    private TaskImpl job;
    private static final List<java.lang.ref.WeakReference<Object>> old = new ArrayList<>();

    void retire() {
        old.add(new java.lang.ref.WeakReference<>(provider));
        old.add(new java.lang.ref.WeakReference<>(job));
    }

    static void report(int trial) {
        // Outside measured windows. This is a retention check, not a timing sample.
        System.gc();
        System.out.printf("METER_RETAIN %d observed=%d live=%d heap=%d%n", trial, old.size(),
                old.stream().filter(ref -> ref.get() != null).count(),
                Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory());
    }

    private int busy;
    private final long[] timings;
    private long last = System.nanoTime();

    Orders(ServerLevel level, BlockPos drive, BlockPos machine, ServerPlayer player, int ticks) {
        timings = new long[ticks];
        var disk = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("refinedstorage:1k_storage_disk")));
        disk.getItem().inventoryTick(disk, level, player, 0, false);
        ((AbstractDiskDriveBlockEntity)level.getBlockEntity(drive)).getDiskInventory().setItem(0, disk);
        provider = ((AutocrafterBlockEntity)level.getBlockEntity(machine)).getContainerProvider().getContainers()
                .stream().map(c -> c.getNode()).filter(PatternProviderNetworkNode.class::isInstance)
                .map(PatternProviderNetworkNode.class::cast).findFirst().orElseThrow();
        storage = provider.getNetwork().getComponent(StorageNetworkComponent.class);
    }

    void tick(int age, int trial) {
        long now = System.nanoTime();
        if (age > 0) timings[age-1] = now-last;
        last = now;
        if (age == 10) {
            if (storage.insert(IRON, BATCH, Action.EXECUTE, Actor.EMPTY) != BATCH) throw new AssertionError("Disk offline");
            var pattern = new Pattern(new UUID(111, trial), PatternLayout.internal(
                    List.of(new Ingredient(1, List.of(IRON))), List.of(new ResourceAmount(OUT, 9)), List.of()));
            provider.setPattern(0, pattern);
            var steps = new TaskPlan.PatternPlan(true, BATCH, Map.of(0, Map.of(IRON, (long)BATCH)));
            var plan = new TaskPlan(OUT, 9L*BATCH, pattern, Map.of(pattern, steps), List.of(new ResourceAmount(IRON, BATCH)));
            job = new TaskImpl(plan, Actor.EMPTY, false);
            provider.addTask(job);
        }
        if (job != null && job.getState() != TaskState.COMPLETED) busy++;
    }

    void verify(int trial, String mode, long credit, long rival) {
        Arrays.sort(timings);
        System.out.printf("METER_JOB %d %s busy=%d ticks=%d output=%d credit=%d rival=%d p50ns=%d p99ns=%d heap=%d%n",
                trial, mode, busy, timings.length, storage.get(OUT), credit, rival, timings[timings.length/2],
                timings[timings.length*99/100], Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory());
        if (busy < 2 || job.getState() != TaskState.COMPLETED || storage.get(IRON) != 0 || storage.get(OUT) != BATCH*9
                || credit != (mode.equals("off") ? 0 : 1) || rival != 0) throw new AssertionError("Active job mismatch");
    }
}

package dev.nstut.questweft.api;

import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.LongSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;

/** One synchronous scan of external storage. Never share a scan between teams or ticks. */
public final class ExternalStock {
    private record View(BlockEntity backing, long quantity) {}
    private static final ThreadLocal<ExternalStock> reading = new ThreadLocal<>();
    private final BlockEntity endpoint;
    private final Set<Object> seen;
    private final IdentityHashMap<BlockEntity, Long> mounted = new IdentityHashMap<>();
    private long duplicates, exposed;
    private boolean invalid;

    public ExternalStock(BlockEntity endpoint, Set<Object> seen) {
        this.endpoint = endpoint;
        this.seen = seen;
    }

    /** The supplier must report exactly the contribution of this mount to the upstream sum. */
    public void mount(ServerLevel level, BlockPos pos, Direction face, boolean fluid, LongSupplier amount) {
        if (invalid) return;
        ExternalStock outer = reading.get();
        if (outer != null) {
            outer.invalid = invalid = true;
            return;
        }
        reading.set(this);
        try {
            inspect(level, pos, face, fluid, amount);
        } finally {
            reading.remove();
        }
    }

    private void inspect(ServerLevel level, BlockPos pos, Direction face, boolean fluid, LongSupplier amount) {
        if (level == null || level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            invalid = true;
            return;
        }
        BlockEntity backing = level.getBlockEntity(pos);

        if (backing == endpoint || !Metrics.allowedBacking(endpoint, backing)) {
            invalid = true;
            return;
        }
        if (StockIdentity.registered(backing)) {
            Object view = fluid ? level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face)
                    : level.getCapability(Capabilities.ItemHandler.BLOCK, pos, face);
            if (!(StockIdentity.resolve(backing, view) instanceof BlockEntity canonical)
                    || canonical == endpoint || StockIdentity.registered(canonical)
                    || !Metrics.allowedBacking(endpoint, canonical)) {
                invalid = true;
                return;
            }
            backing = canonical;
        }
        // A paired chest covers two potentially different owners. A network interface
        // can itself expose another set of mounts. Neither is a proven leaf.
        var state = backing.getBlockState();
        String namespace = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace();
        if (namespace.equals("ae2") || namespace.equals("refinedstorage")
                || state.hasProperty(BlockStateProperties.CHEST_TYPE)
                && state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE) {
            invalid = true;
            return;
        }
        long value = amount == null ? 0 : amount.getAsLong();
        Long previous = mounted.putIfAbsent(backing, value);
        if (value < 0 || value > Long.MAX_VALUE - exposed || previous != null && previous != value
                || amount != null && seen.contains(backing) && !seen.contains(new View(backing, value))) {
            invalid = true;
            return;
        }
        exposed += value;
        if (previous != null || seen.contains(backing)) duplicates += value;
    }

    /** Number of distinct loaded, authorized backing entities for this probe. */
    public long targets() {
        if (invalid) return -3;
        long count = 0;
        for (var backing : mounted.keySet()) if (seen.add(backing)) count++;
        return count == 0 && !mounted.isEmpty() ? -2 : count;
    }

    /** Reject stale aggregate data instead of subtracting from an inconsistent total. */
    public long stock(LongSupplier network) {
        if (invalid) return -3;
        long total = network.getAsLong();
        if (total < exposed) return -3;
        mounted.forEach((backing, value) -> {
            seen.add(backing);
            seen.add(new View(backing, value));
        });
        return total - duplicates;
    }
}

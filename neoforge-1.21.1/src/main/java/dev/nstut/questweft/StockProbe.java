package dev.nstut.questweft;

import dev.nstut.questweft.api.Metrics;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Read only the capability selected and authorized by the binding sampler. */
@FunctionalInterface
interface StockProbe extends Metrics.Probe {
    long readView(BlockEntity entity, String filter, Object view);

    @Override
    default long read(BlockEntity entity, String filter) {
        return -1; // No authorized view outside the sampler.
    }
}

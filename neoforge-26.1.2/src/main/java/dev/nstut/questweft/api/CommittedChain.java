package dev.nstut.questweft.api;

import dev.nstut.questweft.ChainLinks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Evidence from a trusted server integration that controls both commits of one transaction.
 * Begin after the first machine commits. Pass the handle with that exact batch, then finish
 * only after another machine consumes the complete intermediate and commits the final output.
 * Equal stacks alone do not establish provenance. Never pair independent inventory events.
 *
 * Both machines must remain loaded and explicitly linked to the same team. Use one stable
 * operation object for all callbacks in this tick. Do not queue or persist the handle.
 */
public interface CommittedChain {
    /** Returns null if the stage is invalid or this token already opened a chain this tick. */
    static CommittedChain begin(BlockEntity first, Object operation, ItemStack input, ItemStack produced) {
        return ChainLinks.begin(first, operation, input, produced);
    }

    /**
     * Consumes the handle even on mismatch. True means valid evidence was submitted,
     * independently of quest availability. Scope is evaluated at the final machine.
     */
    boolean finish(BlockEntity second, ItemStack consumed, ItemStack output);
}

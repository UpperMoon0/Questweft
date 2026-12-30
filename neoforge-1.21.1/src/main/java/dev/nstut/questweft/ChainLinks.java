package dev.nstut.questweft;

import dev.nstut.questweft.api.CommittedChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Server-side proof handle. The integration carries it alongside the batch. */
public final class ChainLinks {
    private static final ResourceLocation START = ResourceLocation.parse("questweft:chain_start");
    static final ResourceLocation OUTPUT = ResourceLocation.parse("questweft:chain_production");

    private ChainLinks() {}

    public static CommittedChain begin(BlockEntity source, Object operation, ItemStack input, ItemStack produced) {
        if (source == null || operation == null || input == null || input.isEmpty()
                || produced == null || produced.isEmpty() || !(source.getLevel() instanceof ServerLevel level)) return null;
        var server = level.getServer();
        if (!server.isSameThread()) return null;
        var state = Bindings.of(server);
        var link = state.explicitLink(source);
        if (link == null) return null;
        var owner = state.owner(source, START, operation, false);
        if (owner == null) return null;
        int tick = server.getTickCount();
        var initial = input.copy();
        var batch = produced.copy();
        return new CommittedChain() {
            private boolean spent;

            @Override public boolean finish(BlockEntity destination, ItemStack consumed, ItemStack output) {
                if (!server.isSameThread() || spent) return false;
                spent = true;
                if (server.getTickCount() != tick || destination == source || destination == null
                        || consumed == null || !ItemStack.matches(batch, consumed) || output == null || output.isEmpty()
                        || state.explicitLink(source) != link || !state.sameOwner(owner, destination)) return false;
                ProcessingTask.chain(destination, operation, initial, output.copy());
                return true;
            }
        };
    }
}

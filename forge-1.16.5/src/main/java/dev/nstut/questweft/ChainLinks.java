package dev.nstut.questweft;

import dev.nstut.questweft.api.CommittedChain;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** Server-side proof handle. The integration carries it alongside the batch. */
public final class ChainLinks {
    private static final ResourceLocation START = new ResourceLocation("questweft:chain_start");
    static final ResourceLocation OUTPUT = new ResourceLocation("questweft:chain_production");

    private ChainLinks() {}

    public static CommittedChain begin(TileEntity source, Object operation, ItemStack input, ItemStack produced) {
        if (source == null || operation == null || input == null || input.isEmpty()
                || produced == null || produced.isEmpty() || !(source.getLevel() instanceof ServerWorld)) return null;
        net.minecraft.server.MinecraftServer server = source.getLevel().getServer();
        if (!server.isSameThread() || OperationLedger.root(operation) != operation) return null;
        Bindings state = Bindings.of(server);
        Object link = state.explicitLink(source);
        if (link == null) return null;
        java.util.UUID owner = state.owner(source, START, operation, false);
        if (owner == null) return null;
        int tick = server.getTickCount();
        ItemStack initial = input.copy();
        ItemStack batch = produced.copy();
        return new CommittedChain() {
            private boolean spent;

            @Override public boolean finish(TileEntity destination, ItemStack consumed, ItemStack output) {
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

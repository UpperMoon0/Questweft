package dev.nstut.questweft;

import dev.nstut.questweft.api.CommittedChain;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;

/** Internal bridge for the chain API. Only explicit live links qualify, even on claimed land. */
public final class ChainLinks implements CommittedChain {
    private final Object operation;
    private final ItemStack input, intermediate;
    private boolean spent;
    private static final ResourceLocation START = new ResourceLocation("questweft:chain_start");
    private final MinecraftServer server;
    private final int tick;
    private final short owner;
    private final TileEntity source;
    private final Bindings.Target link;

    private ChainLinks(MinecraftServer server, short owner, TileEntity source, Bindings.Target link,
                       Object operation, ItemStack input, ItemStack intermediate) {
        this.operation = operation;
        this.input = input.copy();
        this.intermediate = intermediate.copy();
        this.server = server;
        this.tick = server.getTickCounter();
        this.owner = owner;
        this.source = source;
        this.link = link;
    }

    static boolean reserve(Bindings state, int tick, Object operation, short team) {
        return state.first(tick, START, operation, team, false);
    }

    public static CommittedChain begin(TileEntity source, Object operation, ItemStack input, ItemStack produced) {
        if (input == null || input.isEmpty() || produced == null || produced.isEmpty()) return null;
        if (source == null || !(source.getWorld() instanceof WorldServer) || operation == null) return null;
        MinecraftServer server = source.getWorld().getMinecraftServer();
        if (server == null || !server.isCallingFromMinecraftThread() || !live(server, source)) return null;
        Bindings state = Bindings.of(server);
        Short team = state.owner(Bindings.Target.of(source));
        if (team == null) return null;
        Bindings.Target link = find(state, source, team);
        if (link == null || !reserve(state, server.getTickCounter(), operation, team)) return null;
        return new ChainLinks(server, team, source, link, operation, input, produced);
    }

    private static boolean live(MinecraftServer server, TileEntity tile) {
        // Check residency before getBlockType, which can lazily access the world.
        return tile != null && !tile.isInvalid() && tile.getWorld() instanceof WorldServer
                && tile.getWorld().getMinecraftServer() == server
                && tile.getWorld().isBlockLoaded(tile.getPos(), false);
    }

    private static Bindings.Target find(Bindings state, TileEntity tile, short team) {
        for (Bindings.Target target : state.all(team)) {
            if (tile.getWorld().provider.getDimension() == target.dimension && target.pos.equals(tile.getPos())
                    && target.resolve() == tile
                    && Short.valueOf(team).equals(Bindings.validLink(Claims.owner(target), state.owner(target))))
                return target;
        }
        return null;
    }

    @Override public boolean finish(TileEntity destination, ItemStack consumed, ItemStack output) {
        if (!server.isCallingFromMinecraftThread() || spent) return false;
        spent = true;
        if (consumed == null || consumed.isEmpty() || output == null || output.isEmpty()
                || !ItemStack.areItemStacksEqual(intermediate, consumed) || !connects(destination)) return false;
        ProcessingTask.chain(destination, operation, input, output.copy());
        return true;
    }

    private boolean connects(TileEntity destination) {
        if (!server.isCallingFromMinecraftThread() || tick != server.getTickCounter()
                || destination == source || !live(server, source) || !live(server, destination)) return false;
        Bindings state = Bindings.of(server);
        // A removed then re-created link at the same coordinates is a different transaction.
        return find(state, source, owner) == link && find(state, destination, owner) != null;
    }
}

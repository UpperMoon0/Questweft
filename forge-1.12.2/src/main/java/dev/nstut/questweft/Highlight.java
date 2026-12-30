package dev.nstut.questweft;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketParticles;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;

/** One private burst at the eight corners of a verified team link. */
final class Highlight {
    private static final Map<EntityPlayerMP,Integer> LAST = new WeakHashMap<>();

    static boolean show(EntityPlayerMP player, BlockPos pos, int tick) {
        Integer last = LAST.get(player);
        if (last != null && tick - last >= 0 && tick - last < 20) return false;
        if (player.connection == null) return false;
        LAST.put(player, tick);
        for (int corner = 0; corner < 8; corner++) {
            player.connection.sendPacket(new SPacketParticles(EnumParticleTypes.END_ROD, false,
                    pos.getX() + offset(corner, 1), pos.getY() + offset(corner, 2),
                    pos.getZ() + offset(corner, 4), 0, 0, 0, 0, 1));
        }
        return true;
    }

    private static float offset(int corner, int bit) {
        return (corner & bit) == 0 ? -0.05F : 1.05F;
    }
}

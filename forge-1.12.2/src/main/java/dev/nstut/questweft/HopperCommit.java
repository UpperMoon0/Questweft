package dev.nstut.questweft;

import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Share scratch space on the server thread. Keep only registry items and counts between calls. */
public final class HopperCommit {
    private static final ThreadLocal<HopperDelta.Frames> DELTA = ThreadLocal.withInitial(HopperDelta.Frames::new);

    public static void begin(TileEntityHopper hopper) {
        HopperDelta snapshot = DELTA.get().push(hopper.getWorld().getTotalWorldTime(), hopper);
        if (snapshot == null) return;
        for (int i = 0; i < 5; i++) {
            ItemStack stack = hopper.getStackInSlot(i);
            snapshot.capture(i, stack.getItem(), stack.getCount());
        }
    }

    public static boolean finish(TileEntityHopper hopper, boolean success) {
        HopperDelta snapshot = DELTA.get().pop(hopper);
        if (snapshot == null) return success;
        if (success) {
            for (int i = 0; i < 5; i++) {
                ItemStack stack = hopper.getStackInSlot(i);
                snapshot.check(i, stack.getItem(), stack.getCount());
            }
            Item moved = (Item) snapshot.result(true);
            snapshot.close();
            if (moved != null) ResourceEvents.transferred(hopper, new Object(), new ItemStack(moved));
        }
        if (!success) snapshot.close();
        return success;
    }
}

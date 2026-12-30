package dev.nstut.questweft;

import dev.nstut.questweft.api.ResourceEvents;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Share scratch space on the server thread. Keep only registry items and counts between calls. */
public final class HopperCommit {
    private static final ThreadLocal<HopperDelta.Frames> DELTA = ThreadLocal.withInitial(HopperDelta.Frames::new);

    public static void begin(HopperBlockEntity hopper) {
        HopperDelta snapshot = DELTA.get().push(hopper.getLevel().getGameTime(), hopper);
        if (snapshot == null) return;
        for (int i = 0; i < 5; i++) {
            ItemStack stack = hopper.getItem(i);
            snapshot.capture(i, stack.getItem(), stack.getCount());
        }
    }

    public static boolean finish(HopperBlockEntity hopper, boolean success) {
        HopperDelta snapshot = DELTA.get().pop(hopper);
        if (snapshot == null) return success;
        if (success) {
            for (int i = 0; i < 5; i++) {
                ItemStack stack = hopper.getItem(i);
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

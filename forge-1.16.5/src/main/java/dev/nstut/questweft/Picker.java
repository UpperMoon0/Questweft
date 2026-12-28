package dev.nstut.questweft;

import net.minecraft.item.ItemStack;
import net.minecraft.item.BlockItem;
import java.util.function.Consumer;

/** Native selection action. An untouched empty picker never clears a typed ID. */
final class Picker {
    static void item(dev.ftb.mods.ftblibrary.config.ConfigGroup group, String id, boolean block, Consumer<String> apply) {
        Consumer<ItemStack> select = stack -> {
            if (stack == null || stack.isEmpty()) return;
            if (block) {
                if (stack.getItem() instanceof BlockItem) apply.accept(net.minecraft.util.registry.Registry.BLOCK.getKey(((BlockItem)stack.getItem()).getBlock()).toString());
            } else apply.accept(net.minecraft.util.registry.Registry.ITEM.getKey(stack.getItem()).toString());
        };
        group.addItemStack(id, ItemStack.EMPTY, select, ItemStack.EMPTY, true, true).setNameKey("questweft.pick." + id);
    }

    static String withSide(String filter, String id) {
        int at = filter.indexOf('@');
        return at < 0 ? id : id + filter.substring(at);
    }

    static String clock(long ticks) {
        long seconds = Math.max(0L, ticks) / 20;
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}

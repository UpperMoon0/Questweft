package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.IntConfig;
import dev.ftb.mods.ftblibrary.config.LongConfig;
import net.minecraft.item.ItemStack;
import net.minecraft.item.BlockItem;
import java.util.function.Consumer;

/** Native selection action. An untouched empty picker never clears a typed ID. */
final class Picker {
    // Legacy FTB uses Long.decode and narrows to int. Reject overflow and parse leading zeros in base ten.
    static IntConfig integer(int lower, int upper) {
        return new IntConfig(lower, upper) {
            @Override public boolean parse(Consumer<Integer> setter, String text) {
                if (!text.matches("[0-9]+")) return false;
                int parsed;
                try { parsed = Integer.parseInt(text); }
                catch (NumberFormatException overflow) { return false; }
                if (parsed < lower || parsed > upper) return false;
                if (setter != null) setter.accept(parsed);
                return true;
            }
        };
    }

    static LongConfig amount(long lower, long upper) {
        return new LongConfig(lower, upper) {
            @Override public boolean parse(Consumer<Long> setter, String text) {
                if (!text.matches("[0-9]+")) return false;
                long parsed;
                try { parsed = Long.parseLong(text); }
                catch (NumberFormatException overflow) { return false; }
                if (parsed < lower || parsed > upper) return false;
                if (setter != null) setter.accept(parsed);
                return true;
            }
        };
    }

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

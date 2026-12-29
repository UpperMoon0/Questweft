package dev.nstut.questweft;

import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemBlock;
import java.util.function.Consumer;

/** Native selection action. An untouched empty picker never clears a typed ID. */
final class Picker {
    static void item(com.feed_the_beast.ftblib.lib.config.ConfigGroup group, String id, boolean block, Consumer<String> apply) {
        item(group, id, block, false, apply);
    }

    static void item(com.feed_the_beast.ftblib.lib.config.ConfigGroup group, String id, boolean block,
                     boolean metadata, Consumer<String> apply) {
        Consumer<ItemStack> select = stack -> {
            if (stack == null || stack.isEmpty()) return;
            if (block) {
                if (stack.getItem() instanceof ItemBlock) apply.accept(((ItemBlock)stack.getItem()).getBlock().getRegistryName().toString());
            } else apply.accept(stack.getItem().getRegistryName().toString() + (metadata ? "@" + stack.getMetadata() : ""));
        };
        group.add(id, new com.feed_the_beast.ftblib.lib.config.ConfigItemStack.SimpleStack(true, () -> ItemStack.EMPTY, select), null)
                .setDisplayName(new net.minecraft.util.text.TextComponentTranslation("questweft.pick." + id));
    }

    static String withSide(String filter, String id) {
        int at = filter.indexOf('@');
        return at < 0 ? id : id + filter.substring(at);
    }
}

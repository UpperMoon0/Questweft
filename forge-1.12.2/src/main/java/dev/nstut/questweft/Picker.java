package dev.nstut.questweft;

import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemBlock;
import java.util.function.Consumer;

/** Native selection action. An untouched empty picker never clears a typed ID. */
final class Picker {
    static void item(com.feed_the_beast.ftblib.lib.config.ConfigGroup group, String id, boolean block, Consumer<String> apply) {
        item(group, id, block, false, () -> "", apply);
    }

    static void item(com.feed_the_beast.ftblib.lib.config.ConfigGroup group, String id, boolean block,
                     boolean metadata, java.util.function.Supplier<String> filter, Consumer<String> apply) {
        // Retain the selected variant for display while the draft is open. A typed edit
        // invalidates that preview. Legacy block goals persist only the block family.
        class Preview implements java.util.function.Supplier<ItemStack> {
            ItemStack selected = ItemStack.EMPTY;
            String key;
            @Override public ItemStack get() {
                String value = filter.get();
                if (value.equals(key)) return selected;
                key = value;
                selected = ItemStack.EMPTY;
                String name = Face.resource(value);
                if (!name.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) return selected;
                net.minecraft.util.ResourceLocation location = new net.minecraft.util.ResourceLocation(name);
                if (block && !net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS.containsKey(location)) return selected;
                net.minecraft.item.Item item = block
                        ? net.minecraft.item.Item.getItemFromBlock(net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS.getValue(location))
                        : net.minecraftforge.fml.common.registry.ForgeRegistries.ITEMS.getValue(location);
                if (item == null || item == net.minecraft.init.Items.AIR) return selected;
                int meta = 0;
                if (metadata) {
                    if (name.equals(value)) return selected;
                    try { meta = Integer.parseInt(value.substring(name.length() + 1)); }
                    catch (NumberFormatException invalid) { return selected; }
                    if (meta < 0 || meta > 32767) return selected;
                }
                return selected = new ItemStack(item, 1, meta);
            }
        }
        Preview preview = new Preview();
        Consumer<ItemStack> select = stack -> {
            if (stack == null || stack.isEmpty()) return;
            if (block) {
                if (!(stack.getItem() instanceof ItemBlock)) return;
                apply.accept(((ItemBlock)stack.getItem()).getBlock().getRegistryName().toString());
            } else apply.accept(stack.getItem().getRegistryName().toString() + (metadata ? "@" + stack.getMetadata() : ""));
            preview.selected = stack.copy();
            preview.key = filter.get();
        };
        group.add(id, new com.feed_the_beast.ftblib.lib.config.ConfigItemStack.SimpleStack(true, preview, select), null)
                .setDisplayName(new net.minecraft.util.text.TextComponentTranslation("questweft.pick." + id));
    }

    static String withSide(String filter, String id) {
        int at = filter.indexOf('@');
        return at < 0 ? id : id + filter.substring(at);
    }
}

package dev.nstut.questweft.api;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.LinkedHashMap;
import java.util.Objects;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A registry item ID optionally followed by vanilla component assignments or removals.
 * Uses built-in registries only, so editor and server agree without loading a world.
 * Additional components on a stack (such as a storage identity) do not affect matching.
 */
public final class StackFilter {
    private static final LinkedHashMap<String, StackFilter> CACHE = new LinkedHashMap<>();
    private final Item item;
    private final DataComponentPatch required;

    private StackFilter(Item item, DataComponentPatch required) {
        this.item = item;
        this.required = required;
    }

    public Item item() { return item; }

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(item)) return false;
        for (var entry : required.entrySet()) {
            if (!Objects.equals(stack.get(entry.getKey()), entry.getValue().orElse(null))) return false;
        }
        return true;
    }

    /** Returns null for an empty, invalid or unsupported filter. Cache keys never refer to a world. */
    public static synchronized StackFilter parse(String filter) {
        if (filter == null || filter.isEmpty() || filter.length() > 512) return null;
        if (CACHE.containsKey(filter)) return CACHE.get(filter);
        var result = decode(filter);
        if (CACHE.size() >= 128) CACHE.remove(CACHE.keySet().iterator().next());
        CACHE.put(filter, result);
        return result;
    }

    private static StackFilter decode(String filter) {
        if (filter.indexOf('[') < 0) {
            var id = ResourceLocation.tryParse(filter);
            var item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            return item == null || item == Items.AIR ? null : new StackFilter(item, DataComponentPatch.EMPTY);
        }
        // Bound nesting before invoking a recursive component codec.
        if (filter.chars().filter(c -> c == '[' || c == '{' || c == '(').count() > 16) return null;
        try {
            var reader = new StringReader(filter);
            var result = new ItemParser(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)).parse(reader);
            if (reader.canRead() || result.item().value() == Items.AIR || result.components().isEmpty()) return null;
            return new StackFilter(result.item().value(), result.components());
        } catch (CommandSyntaxException | RuntimeException invalid) {
            return null;
        }
    }
}

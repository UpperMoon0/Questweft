package dev.nstut.questweft.api;

import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.ResourceLocation;
import net.minecraft.item.Items;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.Fluids;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/** Register alongside a metric during common setup. Validators must not read a world or create a block entity. */
public final class EditorRules {
    public enum Kind { NONE, ITEM, BLOCK, FLUID, TEXT }

    public static final class Rule {
        private boolean medium;
        public boolean medium() { return medium; }
        private final Kind kind;
        private final boolean optional;
        private final boolean sided;
        private final String error;
        private final Predicate<ResourceLocation> accepts;

        public Rule(Kind kind, boolean optional, boolean sided, String error, Predicate<ResourceLocation> accepts) {
            this.kind = kind;
            this.optional = optional;
            this.sided = sided;
            this.error = error;
            this.accepts = accepts;
        }

        public Kind kind() { return kind; }
        public boolean optional() { return optional; }
        public boolean sided() { return sided; }
        public String error() { return error; }
        public Predicate<ResourceLocation> accepts() { return accepts; }

        /** Returns a translation key or the empty string when the complete draft is valid. */
        public String problem(String filter) {
            // Unregistered third-party probes own their filter syntax, including literal @.
            if (kind == Kind.TEXT) return filter.isEmpty() && !optional ? error : "";
            if (medium && !filter.isEmpty()) {
                if (filter.length() > 512) return error;
                int tag = filter.indexOf('{');
                if (tag >= 0) {
                    if (tag == 0) return error;
                    try { net.minecraft.nbt.JsonToNBT.parseTag(filter.substring(tag)); }
                    catch (com.mojang.brigadier.exceptions.CommandSyntaxException invalid) { return error; }
                    filter = filter.substring(0, tag);
                }
                if (filter.indexOf(':') <= 0) return error;
            }
            int split = filter.indexOf('@');
            if (split >= 0) {
                if (!sided) return "questweft.editor.unsided";
                if (net.minecraft.util.Direction.byName(filter.substring(split + 1).toLowerCase(java.util.Locale.ROOT)) == null)
                    return "questweft.editor.face";
                filter = filter.substring(0, split);
            }
            if (filter.isEmpty()) return optional ? "" : error;
            if (kind == Kind.NONE) return error;
            ResourceLocation id = ResourceLocation.tryParse(filter);
            if (id == null || (kind == Kind.BLOCK && !id.toString().equals(filter))) return error;
            boolean present;
            switch (kind) {
                case ITEM:
                    if (!ForgeRegistries.ITEMS.containsKey(id)) return "questweft.editor.missing_resource";
                    present = Registry.ITEM.get(id) != Items.AIR;
                    break;
                case BLOCK:
                    if (!ForgeRegistries.BLOCKS.containsKey(id)) return "questweft.editor.missing_resource";
                    present = Registry.BLOCK.get(id) != Blocks.AIR;
                    break;
                case FLUID:
                    if (!ForgeRegistries.FLUIDS.containsKey(id)) return "questweft.editor.missing_resource";
                    present = Registry.FLUID.get(id) != Fluids.EMPTY;
                    break;
                default: return error;
            }
            return present && accepts.test(id) ? "" : error;
        }
    }

    private static final Map<ResourceLocation, Rule> RULES = new HashMap<>();
    private static final java.util.Set<ResourceLocation> FLAGS = new java.util.HashSet<>();
    private static final Rule TEXT = new Rule(Kind.TEXT, true, false, "", id -> true);

    static {
        register("questweft:items", Kind.ITEM, true, true, "questweft.editor.item", id -> true);
        register("questweft:fluid", Kind.FLUID, true, true, "questweft.editor.fluid_required", id -> true);
        register("questweft:energy", Kind.NONE, true, true, "questweft.editor.empty", id -> false);
        register("questweft:infrastructure", Kind.BLOCK, true, false, "questweft.editor.infrastructure",
                id -> Registry.BLOCK.get(id).defaultBlockState().hasTileEntity());
        register("questweft:cooking", Kind.BLOCK, true, false, "questweft.editor.cooking",
                id -> Registry.BLOCK.get(id) instanceof net.minecraft.block.AbstractFurnaceBlock);
        flag("questweft:cooking");
        flag("questweft:infrastructure");
    }

    private EditorRules() {}

    public static void register(String key, Kind kind, boolean optional, boolean sided, String error, Predicate<ResourceLocation> accepts) {
        Rule rule = new Rule(Objects.requireNonNull(kind), optional, sided, Objects.requireNonNull(error), Objects.requireNonNull(accepts));
        rule.medium = kind == Kind.ITEM && !sided && (key.matches("questweft_ae2:cell(s|_capacity|_used|_percent)")
                || key.matches("questweft_refined_storage:(network_)?disk(s|_capacity|_used|_percent)"));
        if (RULES.putIfAbsent(new ResourceLocation(key), rule) != null)
            throw new IllegalStateException("Duplicate editor rule " + key);
    }

    /** A probe returns at most one per source. Only a sum over multiple sources may exceed one. */
    public static void flag(String key) { FLAGS.add(new ResourceLocation(key)); }

    public static boolean isFlag(ResourceLocation key) { return FLAGS.contains(key); }

    public static void noFilter(String key) {
        register(key, Kind.NONE, true, false, "questweft.editor.empty", id -> false);
    }

    public static Rule forMetric(ResourceLocation key) {
        return RULES.getOrDefault(key, TEXT);
    }
}

package dev.nstut.questweft.api;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/** Register alongside a metric during common setup. Validators must not read a world or create a block entity. */
public final class EditorRules {
    private static final Map<ResourceLocation, Boolean> WITHOUT_RECIPE = new HashMap<>();

    /** For providers with no stable recipe identity. Call from common setup on both sides. */
    public static void noRecipe(String id, boolean allowItemInput) {
        var key = ResourceLocation.parse(id);
        if (WITHOUT_RECIPE.putIfAbsent(key, allowItemInput) != null)
            throw new IllegalStateException("Duplicate processing rule " + id);
    }

    private static final java.util.Set<ResourceLocation> WITHOUT_INPUT = new java.util.HashSet<>();

    /** The provider can identify a recipe but has no unambiguous consumed item. */
    public static void noInput(String id) {
        WITHOUT_INPUT.add(ResourceLocation.parse(id));
    }

    private static final java.util.Set<ResourceLocation> RECIPE_ONLY = new java.util.HashSet<>();
    private static final Map<ResourceLocation, Predicate<String>> CHEMICALS = new HashMap<>();

    /** Only a committed recipe ID is observable. Never present item selectors. */
    public static void recipeOnly(String id) {
        noInput(id);
        RECIPE_ONLY.add(ResourceLocation.parse(id));
    }

    public static boolean outputSupported(ResourceLocation key) { return !RECIPE_ONLY.contains(key); }

    /** Validate a chemical ID in the provider's registry, independently of the item registry. */
    public static void chemicalOutput(String id, Predicate<String> accepts) {
        if (CHEMICALS.putIfAbsent(ResourceLocation.parse(id), Objects.requireNonNull(accepts)) != null)
            throw new IllegalStateException("Duplicate chemical validator " + id);
    }

    public static boolean validChemical(ResourceLocation key, String id) {
        var validator = CHEMICALS.get(key);
        return validator != null && id != null && !id.isBlank() && validator.test(id);
    }

    public static boolean recipeSupported(ResourceLocation id) { return !WITHOUT_RECIPE.containsKey(id); }
    public static boolean inputSupported(ResourceLocation id) { return !WITHOUT_INPUT.contains(id) && WITHOUT_RECIPE.getOrDefault(id, true); }

    public enum Kind { NONE, ITEM, BLOCK, FLUID, TEXT }

    public record Rule(Kind kind, boolean optional, boolean sided, String error, Predicate<ResourceLocation> accepts) {
        /** Returns a translation key or the empty string when the complete draft is valid. */
        public String problem(String filter) {
            // Third-party probes own their text syntax, including literal @ characters.
            if (kind == Kind.TEXT || TEXT_VALIDATORS.containsKey(this)) {
                if (filter.isEmpty()) return optional ? "" : error;
                int side = filter.indexOf('@');
                int tag = filter.indexOf('{');
                if (kind == Kind.ITEM && side >= 0 && (tag < 0 || side < tag)) return "questweft.editor.unsided";
                var validator = TEXT_VALIDATORS.get(this);
                return validator == null || validator.test(filter) ? "" : error;
            }
            int split = filter.indexOf('@');
            if (split >= 0) {
                if (!sided) return "questweft.editor.unsided";
                if (net.minecraft.core.Direction.byName(filter.substring(split + 1).toLowerCase(java.util.Locale.ROOT)) == null)
                    return "questweft.editor.face";
                filter = filter.substring(0, split);
            }
            if (filter.isEmpty()) return optional ? "" : error;
            if (kind == Kind.NONE) return error;
            ResourceLocation id = ResourceLocation.tryParse(filter);
            // Block probes compare full ID strings. Item and fluid probes parse vanilla shorthand.
            if (id == null || (kind == Kind.BLOCK && !id.toString().equals(filter))) return error;
            boolean registered = switch (kind) {
                case ITEM -> BuiltInRegistries.ITEM.containsKey(id);
                case BLOCK -> BuiltInRegistries.BLOCK.containsKey(id);
                case FLUID -> BuiltInRegistries.FLUID.containsKey(id);
                default -> false;
            };
            if (!registered) return "questweft.editor.missing_resource";
            boolean present = switch (kind) {
                case ITEM -> BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR).isPresent();
                case BLOCK -> BuiltInRegistries.BLOCK.getOptional(id).filter(block -> block != Blocks.AIR).isPresent();
                case FLUID -> BuiltInRegistries.FLUID.getOptional(id).filter(fluid -> fluid != Fluids.EMPTY).isPresent();
                default -> false;
            };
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
                id -> BuiltInRegistries.BLOCK.get(id).defaultBlockState().hasBlockEntity());
        flag("questweft:infrastructure");
    }

    private static final Map<ResourceLocation, java.util.function.Supplier<java.util.Collection<String>>> CHOICES = new HashMap<>();

    /** Supply client-visible filter values lazily on opening the editor. Never reveal team data. */
    public static void choices(String id, java.util.function.Supplier<java.util.Collection<String>> values) {
        if (CHOICES.putIfAbsent(ResourceLocation.parse(id), Objects.requireNonNull(values)) != null)
            throw new IllegalStateException("Duplicate editor choices " + id);
    }

    public static java.util.List<String> choicesFor(ResourceLocation key) {
        var supplier = CHOICES.get(key);
        return supplier == null ? java.util.List.of() : supplier.get().stream().distinct().sorted().toList();
    }

    private EditorRules() {}

    // Keep the existing public Rule constructor and providers with unrestricted text syntax.
    private static final Map<Rule, Predicate<String>> TEXT_VALIDATORS = new java.util.IdentityHashMap<>();

    /** Validate a provider-specific filter as a whole, including any literal @ characters. */
    public static void textFilter(String key, boolean optional, String error, Predicate<String> accepts) {
        Objects.requireNonNull(accepts);
        register(key, Kind.TEXT, optional, false, error, id -> true);
        TEXT_VALIDATORS.put(forMetric(ResourceLocation.parse(key)), accepts);
    }

    /** Keep the item picker and delegate validation of the complete text, including tags.
     * The provider must check registration, allowed items and bounds on the tag syntax. */
    public static void itemFilter(String key, boolean optional, String error, Predicate<String> accepts) {
        Objects.requireNonNull(accepts);
        register(key, Kind.ITEM, optional, false, error, id -> true);
        TEXT_VALIDATORS.put(forMetric(ResourceLocation.parse(key)), accepts);
    }

    public static void register(String key, Kind kind, boolean optional, boolean sided, String error, Predicate<ResourceLocation> accepts) {
        Rule rule = new Rule(Objects.requireNonNull(kind), optional, sided, Objects.requireNonNull(error), Objects.requireNonNull(accepts));
        if (RULES.putIfAbsent(ResourceLocation.parse(key), rule) != null)
            throw new IllegalStateException("Duplicate editor rule " + key);
    }

    /** A probe returns at most one per source. Only a sum over multiple sources may exceed one. */
    public static void flag(String key) {
        FLAGS.add(ResourceLocation.parse(key));
    }

    public static boolean isFlag(ResourceLocation key) {
        return FLAGS.contains(key);
    }

    public static void noFilter(String key) {
        register(key, Kind.NONE, true, false, "questweft.editor.empty", id -> false);
    }

    public static Rule forMetric(ResourceLocation key) {
        return RULES.getOrDefault(key, TEXT);
    }
}

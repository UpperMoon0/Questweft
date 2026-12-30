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
    public enum Kind { NONE, ITEM, BLOCK, FLUID, TEXT }

    public record Rule(Kind kind, boolean optional, boolean sided, String error, Predicate<ResourceLocation> accepts) {
        /** Returns a translation key or the empty string when the complete draft is valid. */
        public String problem(String filter) {
            // Third-party probes own their text syntax, including literal @ characters.
            if (kind == Kind.TEXT) {
                if (filter.isEmpty()) return optional ? "" : error;
                var syntax = TEXT_SYNTAX.get(this);
                return syntax == null || syntax.test(filter) ? "" : error;
            }
            int bracket = filter.indexOf('[');
            if (bracket >= 0 && kind == Kind.ITEM) {
                var validator = COMPONENTS.get(this);
                if (validator != null) {
                    if (bracket == 0) return error;
                    var problem = problem(filter.substring(0, bracket));
                    if (!problem.isEmpty()) return problem;
                    return validator.test(filter) ? "" : error;
                }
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

    private static final Map<ResourceLocation, java.util.function.Supplier<Map<String, net.minecraft.network.chat.Component>>> CHOICES = new HashMap<>();

    /** Supply a fresh client catalog on editor open. Do not include a blank key or private server data. */
    public static void choices(String id, java.util.function.Supplier<Map<String, net.minecraft.network.chat.Component>> options) {
        if (CHOICES.putIfAbsent(ResourceLocation.parse(id), Objects.requireNonNull(options)) != null)
            throw new IllegalStateException("Duplicate choices for " + id);
    }

    public static Map<String, net.minecraft.network.chat.Component> choices(ResourceLocation id) {
        var source = CHOICES.get(id);
        if (source == null) return null;
        var result = Map.copyOf(source.get());
        if (result.containsKey("")) throw new IllegalArgumentException("Blank option " + id);
        return result;
    }

    private static final Map<Rule, Predicate<String>> TEXT_SYNTAX = new java.util.IdentityHashMap<>();

    /** Opt a registered text rule into validation of complete nonempty drafts. Keep validators pure. */
    public static void textSyntax(String metric, Predicate<String> syntax) {
        Rule rule = RULES.get(ResourceLocation.parse(metric));
        if (rule == null || rule.kind() != Kind.TEXT) throw new IllegalArgumentException("Expected text rule " + metric);
        if (TEXT_SYNTAX.putIfAbsent(rule, Objects.requireNonNull(syntax)) != null)
            throw new IllegalStateException("Duplicate text syntax for " + metric);
    }

    private static final Map<Rule, Predicate<String>> COMPONENTS = new java.util.IdentityHashMap<>();

    /**
     * Opt a registered unsided item metric into provider-owned component syntax.
     * Plain filters still use the item picker. With a bracket suffix the provider
     * receives the entire filter after registry and item applicability checks.
     */
    public static void itemComponents(String metric, Predicate<String> syntax) {
        Rule rule = forMetric(ResourceLocation.parse(metric));
        if (rule.kind() != Kind.ITEM || rule.sided()) throw new IllegalArgumentException("Expected unsided item rule " + metric);
        if (COMPONENTS.putIfAbsent(rule, Objects.requireNonNull(syntax)) != null)
            throw new IllegalStateException("Duplicate component syntax for " + metric);
    }

    private EditorRules() {}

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

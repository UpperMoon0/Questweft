package dev.nstut.questweft.api;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;

/** Optional hints registered alongside a provider's task types on both sides. */
public final class Objective {
    public enum Picker { TEXT, ITEM, BLOCK, DISK, NONE }
    public enum Problem { UNKNOWN, LINK, CLAIM, UNLOADED, REPLACED, OFFLINE, STRUCTURE, LOCKED, FILTER, WAITING, DIMENSION }

    private boolean flag;
    private java.util.function.Supplier<Map<String, String>> choices;
    private java.util.function.LongFunction<String> presentation;

    /** Register on both sides after register(). Evaluated only when the client opens the picker.
     * Return stable filter IDs mapped to translated search labels. Raw IDs remain editable. */
    public static void choices(String id, java.util.function.Supplier<Map<String, String>> options) {
        Objective rule = Objects.requireNonNull(RULES.get(id), id);
        if (rule.choices != null) throw new IllegalStateException("Duplicate choices " + id);
        rule.choices = Objects.requireNonNull(options);
    }

    public boolean hasChoices() { return choices != null; }

    public Map<String, String> options() {
        return choices == null ? java.util.Collections.emptyMap() : choices.get();
    }

    /** Format an authorized current reading on the client. Use the registered base unit for thresholds. */
    public static void presentation(String id, java.util.function.LongFunction<String> format) {
        Objective rule = Objects.requireNonNull(RULES.get(id), id);
        if (rule.presentation != null) throw new IllegalStateException("Duplicate presentation " + id);
        rule.presentation = Objects.requireNonNull(format);
    }

    public String display(long reading, String fallback) {
        return presentation == null ? fallback : presentation.apply(reading);
    }
    private Predicate<Block> compatible;
    private String incompatible;

    /** Restrict a block picker using the provider's own classes, without creating a tile. */
    public static void blockFilter(String id, Predicate<Block> accepts, String error) {
        Objective rule = Objects.requireNonNull(RULES.get(id), id);
        if (rule.picker != Picker.BLOCK || rule.compatible != null)
            throw new IllegalStateException("Unexpected block filter for " + id);
        rule.incompatible = Objects.requireNonNull(error);
        rule.compatible = Objects.requireNonNull(accepts);
    }

    public String blockProblem(Block block) {
        if (compatible != null && !compatible.test(block)) return incompatible;
        return "";
    }

    /** Each source returns zero or one. Only sums across sources can exceed one. */
    public static void flag(String key) {
        Objects.requireNonNull(RULES.get(key), key).flag = true;
    }

    public boolean isFlag() { return flag; }

    private java.util.function.Predicate<String> accepts = filter -> false;
    private static final Map<String, Objective> RULES = new HashMap<>();
    private static final Objective DEFAULT = new Objective(Picker.TEXT, "", tile -> Problem.UNKNOWN);

    public final Picker picker;
    public final String unit;
    private final Function<TileEntity, Problem> unavailable;

    private Objective(Picker picker, String unit, Function<TileEntity, Problem> unavailable) {
        this.picker = Objects.requireNonNull(picker);
        this.unit = Objects.requireNonNull(unit);
        this.unavailable = Objects.requireNonNull(unavailable);
    }

    /** Called only for an authorized loaded target that returned no reading. Do not load chunks. */
    public Problem problem(TileEntity tile) { return unavailable.apply(tile); }

    public static void register(String id, Picker picker, String unit, Function<TileEntity, Problem> unavailable) {
        if (RULES.putIfAbsent(id, new Objective(picker, unit, unavailable)) != null)
            throw new IllegalStateException("Duplicate objective " + id);
    }

    public static void disk(String id, String unit, Function<TileEntity, Problem> unavailable,
                            java.util.function.Predicate<String> accepts) {
        register(id, Picker.DISK, unit, unavailable);
        get(id).accepts = Objects.requireNonNull(accepts);
    }

    private String textError;

    /** Supply a pure validator for the editable filter on both sides, after register.
     * It must work without a player, server, world or loaded tile. Runtime providers
     * still need to reject invalid data read from externally edited quest files. */
    public static void textFilter(String id, Predicate<String> accepts, String problem) {
        Objective rule = Objects.requireNonNull(RULES.get(id), id);
        if (rule.picker != Picker.TEXT || rule.textError != null)
            throw new IllegalStateException("Unexpected text filter for " + id);
        if (problem == null || problem.trim().isEmpty()) throw new IllegalArgumentException("Missing filter hint");
        rule.accepts = Objects.requireNonNull(accepts);
        rule.textError = problem;
    }

    public String textProblem(String filter) {
        return textError == null || accepts.test(filter) ? "" : textError;
    }

    public boolean accepts(String filter) { return accepts.test(filter); }

    public static Objective get(String id) { return RULES.getOrDefault(id, DEFAULT); }

    static {
        register("questweft:items", Picker.ITEM, "items", tile -> Problem.UNKNOWN);
        register("questweft:infrastructure", Picker.BLOCK, "blocks", tile -> Problem.UNKNOWN);
        flag("questweft:infrastructure");
        register("questweft:furnace_active", Picker.NONE, "active", tile -> Problem.FILTER);
        flag("questweft:furnace_active");
        register("questweft:energy", Picker.TEXT, "FE", tile -> Problem.UNKNOWN);
        register("questweft:fluid", Picker.TEXT, "mB", tile -> Problem.UNKNOWN);
    }
}

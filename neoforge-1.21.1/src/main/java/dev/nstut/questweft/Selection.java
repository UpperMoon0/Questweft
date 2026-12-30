package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

final class Selection {
    enum Scope { SINGLE, LINKED, RADIUS, AREA, CLAIMED, DIMENSION, PLAYER, TEAM, INVALID }
    enum Aggregate { SUM, HIGHEST, LOWEST, INVALID }
    Scope scope = Scope.SINGLE;
    Aggregate aggregation = Aggregate.SUM;
    int radius = 16;
    String dimension = "", corners = "";

    boolean inventory() { return scope == Scope.PLAYER || scope == Scope.TEAM; }
    boolean dimensionMatches(ResourceLocation id) { return dimension.isEmpty() || dimension.equals(id.toString()); }

    record Region(Scope scope, String dimension, int radius, String corners) {}
    Region region() { return new Region(scope, dimension, radius, corners); }

    private String parsed;
    private int[] bounds;
    private int[] bounds() {
        if (!corners.equals(parsed)) {
            parsed = corners;
            bounds = parseBounds(corners);
        }
        return bounds;
    }

    private static int[] parseBounds(String corners) {
        String[] fields = corners.trim().split("[,\\s]+", 7);
        if (fields.length != 6) return null;
        try { return Arrays.stream(fields).mapToInt(Integer::parseInt).toArray(); }
        catch (NumberFormatException ignored) { return null; }
    }

    boolean overlaps(ResourceLocation dim, int x, int z, BlockPos center) {
        if (!dimensionMatches(dim)) return false;
        if (scope == Scope.RADIUS) {
            return center != null && x >= ((center.getX() - radius) >> 4) && x <= ((center.getX() + radius) >> 4)
                    && z >= ((center.getZ() - radius) >> 4) && z <= ((center.getZ() + radius) >> 4);
        }
        if (scope == Scope.AREA) {
            int[] v = bounds();
            return v != null && !dimension.isEmpty() && between(x, v[0] >> 4, v[3] >> 4)
                    && between(z, v[2] >> 4, v[5] >> 4);
        }
        return scope == Scope.CLAIMED || scope == Scope.DIMENSION && !dimension.isEmpty();
    }

    boolean inside(BlockPos pos, BlockPos anchor) {
        return switch (scope) {
            case SINGLE -> pos.equals(anchor);
            case RADIUS -> anchor != null && radius >= 0 && radius <= 256 && pos.distSqr(anchor) <= (double)radius * radius;
            case AREA -> {
                if (dimension.isEmpty()) yield false;
                int[] v = bounds();
                yield v != null && between(pos.getX(), v[0], v[3]) && between(pos.getY(), v[1], v[4])
                        && between(pos.getZ(), v[2], v[5]);
            }
            case DIMENSION -> !dimension.isEmpty();
            case LINKED, CLAIMED -> true;
            default -> false;
        };
    }

    private static boolean between(int value, int a, int b) {
        return value >= Math.min(a,b) && value <= Math.max(a,b);
    }

    long combine(long a, long b) {
        if (a < 0) return b;
        return switch (aggregation) {
            case HIGHEST -> Math.max(a,b);
            case LOWEST -> Math.min(a,b);
            case SUM -> a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
            case INVALID -> -1;
        };
    }

    static boolean validDimension(Scope selected, String dim) {
        if (dim.isEmpty()) return selected != Scope.AREA && selected != Scope.DIMENSION;
        var parsed = ResourceLocation.tryParse(dim);
        return parsed != null && parsed.toString().equals(dim);
    }

    record Draft(ConfigValue<Scope> scope, ConfigValue<Aggregate> aggregation, ConfigValue<String> dimension,
                 ConfigValue<String> corners, boolean stock) {
        boolean inventory() { return scope.getValue() == Scope.PLAYER || scope.getValue() == Scope.TEAM; }
        boolean sumsMany() { return scope.getValue() != Scope.SINGLE && aggregation.getValue() == Aggregate.SUM; }

        String problem() {
            Scope selected = scope.getValue();
            if (selected == Scope.INVALID || inventory() && !stock) return "questweft.editor.bad_scope";
            if (aggregation != null && aggregation.getValue() == Aggregate.INVALID) return "questweft.editor.bad_aggregation";
            if (!validDimension(selected, dimension.getValue())) return "questweft.editor.bad_dimension";
            if (selected == Scope.AREA && (corners == null || parseBounds(corners.getValue()) == null))
                return "questweft.editor.bad_corners";
            return "";
        }
    }

    Draft edit(ConfigGroup group, boolean stock, boolean measurement) {
        return edit(group, stock, measurement, false);
    }

    Draft edit(ConfigGroup group, boolean stock, boolean measurement, boolean exclusive) {
        Scope[] options = exclusive ? new Scope[]{Scope.SINGLE, Scope.LINKED} : Arrays.stream(Scope.values()).filter(s -> s == scope || (s != Scope.INVALID &&
                (stock || (s != Scope.PLAYER && s != Scope.TEAM)))).toArray(Scope[]::new);
        var selected = group.addEnum("scope", scope, v -> scope = v, NameMap.of(Scope.SINGLE, options)
                .name(v -> Component.translatable("questweft.scope." + v)).create()).setNameKey("questweft.editor.scope");
        var aggregate = measurement ? group.addEnum("aggregation", aggregation, v -> aggregation = v,
                NameMap.of(Aggregate.SUM, aggregation == Aggregate.INVALID ? Aggregate.values() :
                        new Aggregate[]{Aggregate.SUM, Aggregate.HIGHEST, Aggregate.LOWEST})
                        .name(v -> Component.translatable("questweft.aggregate." + v)).create()).setNameKey("questweft.editor.aggregation") : null;
        var dim = group.addString("dimension", dimension, v -> dimension = v, "", null).setNameKey("questweft.editor.dimension");
        if (exclusive) return new Draft(selected, aggregate, dim, null, stock);
        group.add("radius", Picker.integer(0, 256), radius, v -> radius = v, 16).setNameKey("questweft.editor.radius");
        var area = group.addString("corners", corners, v -> corners = v, "", null).setNameKey("questweft.editor.corners");
        return new Draft(selected, aggregate, dim, area, stock);
    }

    void write(CompoundTag tag) {
        tag.putString("scope", scope.name());
        tag.putString("aggregation", aggregation.name());
        tag.putString("dimension", dimension);
        tag.putInt("radius", radius);
        tag.putString("corners", corners);
    }
    void read(CompoundTag tag) {
        try { scope = tag.contains("scope") ? Scope.valueOf(tag.getString("scope")) : Scope.SINGLE; }
        catch (IllegalArgumentException ignored) { scope = Scope.INVALID; }
        try { aggregation = tag.contains("aggregation") ? Aggregate.valueOf(tag.getString("aggregation")) : Aggregate.SUM; }
        catch (IllegalArgumentException ignored) { aggregation = Aggregate.INVALID; }
        dimension = tag.getString("dimension");
        radius = tag.contains("radius") ? tag.getInt("radius") : 16;
        corners = tag.getString("corners");
    }
    void write(RegistryFriendlyByteBuf buf) {
        buf.writeEnum(scope);
        buf.writeEnum(aggregation);
        buf.writeUtf(dimension);
        buf.writeInt(radius);
        buf.writeUtf(corners);
    }
    void read(RegistryFriendlyByteBuf buf) {
        scope = buf.readEnum(Scope.class);
        aggregation = buf.readEnum(Aggregate.class);
        dimension = buf.readUtf();
        radius = buf.readInt();
        corners = buf.readUtf();
    }
}

package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.ResourceLocation;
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

    static final class Region {
        final Scope scope;
        final String dimension;
        final int radius;
        final String corners;
        Region(Scope scope, String dimension, int radius, String corners) {
            this.scope = scope;
            this.dimension = dimension;
            this.radius = radius;
            this.corners = corners;
        }
        Scope scope() { return scope; }
        String dimension() { return dimension; }
        int radius() { return radius; }
        String corners() { return corners; }
        @Override public int hashCode() { return java.util.Objects.hash(scope, dimension, radius, corners); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Region)) return false;
            Region o = (Region)other;
            return java.util.Objects.equals(scope, o.scope) && java.util.Objects.equals(dimension, o.dimension) && java.util.Objects.equals(radius, o.radius) && java.util.Objects.equals(corners, o.corners);
        }
}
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
        switch (scope) {
            case SINGLE: return pos.equals(anchor);
            case RADIUS: return anchor != null && radius >= 0 && radius <= 256 && distanceSquared(pos, anchor) <= (double)radius * radius;
            case AREA: {
                if (dimension.isEmpty()) return false;
                int[] v = bounds();
                return v != null && between(pos.getX(), v[0], v[3]) && between(pos.getY(), v[1], v[4])
                        && between(pos.getZ(), v[2], v[5]);
            }
            case DIMENSION: return !dimension.isEmpty();
            case LINKED: case CLAIMED: return true;
            default: return false;
        }
    }

    private static double distanceSquared(BlockPos a, BlockPos b) {
        double x = (double)a.getX() - b.getX();
        double y = (double)a.getY() - b.getY();
        double z = (double)a.getZ() - b.getZ();
        return x*x + y*y + z*z;
    }

    private static boolean between(int value, int a, int b) {
        return value >= Math.min(a,b) && value <= Math.max(a,b);
    }

    long combine(long a, long b) {
        if (a < 0) return b;
        switch (aggregation) {
            case HIGHEST: return Math.max(a,b);
            case LOWEST: return Math.min(a,b);
            case SUM: return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
            default: return -1;
        }
    }

    static boolean validDimension(Scope selected, String dim) {
        if (dim.isEmpty()) return selected != Scope.AREA && selected != Scope.DIMENSION;
        ResourceLocation parsed = ResourceLocation.tryParse(dim);
        return parsed != null && !parsed.getPath().isEmpty() && parsed.toString().equals(dim);
    }

    static final class Draft {
        final ConfigValue<Scope> scope;
        final ConfigValue<Aggregate> aggregation;
        final ConfigValue<String> dimension, corners;
        final boolean stock;

        Draft(ConfigValue<Scope> scope, ConfigValue<Aggregate> aggregation, ConfigValue<String> dimension,
              ConfigValue<String> corners, boolean stock) {
            this.scope = scope;
            this.aggregation = aggregation;
            this.dimension = dimension;
            this.corners = corners;
            this.stock = stock;
        }

        boolean inventory() { return scope.value == Scope.PLAYER || scope.value == Scope.TEAM; }
        boolean sumsMany() { return scope.value != Scope.SINGLE && aggregation != null && aggregation.value == Aggregate.SUM; }

        String problem() {
            Scope selected = scope.value;
            if (selected == Scope.INVALID || inventory() && !stock
                    || corners == null && selected != Scope.SINGLE && selected != Scope.LINKED) return "questweft.editor.bad_scope";
            if (aggregation != null && aggregation.value == Aggregate.INVALID) return "questweft.editor.bad_aggregation";
            if (!validDimension(selected, dimension.value)) return "questweft.editor.bad_dimension";
            if (selected == Scope.AREA && parseBounds(corners.value) == null) return "questweft.editor.bad_corners";
            return "";
        }
    }

    Draft edit(ConfigGroup group, boolean stock, boolean measurement) {
        return edit(group, stock, measurement, false);
    }

    Draft edit(ConfigGroup group, boolean stock, boolean measurement, boolean exclusive) {
        Scope[] options = exclusive ? new Scope[]{Scope.SINGLE, Scope.LINKED} : Arrays.stream(Scope.values()).filter(s -> s == scope || (s != Scope.INVALID &&
                (stock || (s != Scope.PLAYER && s != Scope.TEAM)))).toArray(Scope[]::new);
        ConfigValue<Scope> selected = group.addEnum("scope", scope, v -> scope = v, NameMap.of(Scope.SINGLE, options)
                .name(v -> new net.minecraft.util.text.TranslationTextComponent("questweft.scope." + v)).create()).setNameKey("questweft.editor.scope");
        ConfigValue<Aggregate> aggregate = measurement ? group.addEnum("aggregation", aggregation, v -> aggregation = v,
                NameMap.of(Aggregate.SUM, aggregation == Aggregate.INVALID ? Aggregate.values() :
                        new Aggregate[]{Aggregate.SUM, Aggregate.HIGHEST, Aggregate.LOWEST})
                        .name(v -> new net.minecraft.util.text.TranslationTextComponent("questweft.aggregate." + v)).create()).setNameKey("questweft.editor.aggregation") : null;
        ConfigValue<String> dim = group.addString("dimension", dimension, v -> dimension = v, "", null).setNameKey("questweft.editor.dimension");
        if (!exclusive) group.add("radius", Picker.integer(0, 256), radius, v -> radius = v, 16).setNameKey("questweft.editor.radius");
        ConfigValue<String> area = exclusive ? null : group.addString("corners", corners, v -> corners = v, "", null).setNameKey("questweft.editor.corners");
        return new Draft(selected, aggregate, dim, area, stock);
    }

    void write(CompoundNBT tag) {
        tag.putString("scope", scope.name());
        tag.putString("aggregation", aggregation.name());
        tag.putString("dimension", dimension);
        tag.putInt("radius", radius);
        tag.putString("corners", corners);
    }
    void read(CompoundNBT tag) {
        try { scope = tag.contains("scope") ? Scope.valueOf(tag.getString("scope")) : Scope.SINGLE; }
        catch (IllegalArgumentException ignored) { scope = Scope.INVALID; }
        try { aggregation = tag.contains("aggregation") ? Aggregate.valueOf(tag.getString("aggregation")) : Aggregate.SUM; }
        catch (IllegalArgumentException ignored) { aggregation = Aggregate.INVALID; }
        dimension = tag.getString("dimension");
        radius = tag.contains("radius") ? tag.getInt("radius") : 16;
        corners = tag.getString("corners");
    }
    void write(PacketBuffer buf) {
        buf.writeEnum(scope);
        buf.writeEnum(aggregation);
        buf.writeUtf(dimension);
        buf.writeInt(radius);
        buf.writeUtf(corners);
    }
    void read(PacketBuffer buf) {
        scope = buf.readEnum(Scope.class);
        aggregation = buf.readEnum(Aggregate.class);
        dimension = buf.readUtf();
        radius = buf.readInt();
        corners = buf.readUtf();
    }
}

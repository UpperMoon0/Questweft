package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.ConfigGroup;
import com.feed_the_beast.ftblib.lib.util.misc.NameMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

final class Selection {
    enum Scope { SINGLE, LINKED, RADIUS, AREA, DIMENSION, CLAIMED, PLAYER, TEAM, INVALID }
    enum Aggregate { SUM, LOWEST, HIGHEST, INVALID }
    Scope scope = Scope.SINGLE;
    Aggregate aggregation = Aggregate.SUM;
    String dimension = "", corners = "";
    int radius = 16;
    private int[] bounds;

    private void setCorners(String value) {
        corners = value;
        bounds = null;
        String[] fields = corners.trim().split("[,\\s]+", 7);
        if (fields.length != 6) return;
        int[] parsed = new int[6];
        try {
            for (int i = 0; i < 6; i++) parsed[i] = Integer.parseInt(fields[i]);
            bounds = parsed;
        } catch (NumberFormatException ignored) { }
    }

    boolean sumsMany() {
        return aggregation == Aggregate.SUM && scope != Scope.SINGLE && scope != Scope.INVALID;
    }

    String problem(boolean items) {
        if (scope == Scope.INVALID || aggregation == Aggregate.INVALID) return "Choose a valid scope and aggregation";
        if (!items && (scope == Scope.PLAYER || scope == Scope.TEAM)) return "Inventory scope needs item stock";
        if (dimension.isEmpty() && (scope == Scope.DIMENSION || scope == Scope.AREA)) return "Enter a dimension number";
        if (!dimension.isEmpty()) {
            try {
                if (!matchesDimension(Integer.parseInt(dimension))) return "Use a dimension number like 0 or -1";
            } catch (NumberFormatException invalid) { return "Use a dimension number like 0 or -1"; }
        }
        if (scope == Scope.AREA && bounds == null) return "Enter both corners as x y z x y z";
        if (scope == Scope.RADIUS && (radius < 0 || radius > 256)) return "Use a radius of 0 to 256 blocks";
        return "";
    }

    boolean matchesDimension(int id) {
        return dimension.isEmpty() || Integer.toString(id).equals(dimension);
    }

    boolean includes(Bindings.Target anchor, Bindings.Target target) {
        if (!matchesDimension(target.dimension)) return false;
        BlockPos pos = target.pos;
        switch (scope) {
            case SINGLE: return anchor == target;
            case CLAIMED: case LINKED: return true;
            case DIMENSION: return !dimension.isEmpty();
            case RADIUS: return anchor.dimension == target.dimension && radius >= 0 && radius <= 256
                    && anchor.pos.distanceSq(pos) <= radius * radius;
            case AREA: return !dimension.isEmpty() && bounds != null && inside(pos.getX(), 0)
                    && inside(pos.getY(), 1) && inside(pos.getZ(), 2);
            default: return false;
        }
    }

    private boolean inside(int value, int i) {
        return value >= Math.min(bounds[i], bounds[i+3]) && value <= Math.max(bounds[i], bounds[i+3]);
    }

    long combine(long total, long value) {
        if (aggregation == Aggregate.INVALID) return -1;
        if (total < 0) return value;
        if (aggregation == Aggregate.LOWEST) return Math.min(total, value);
        if (aggregation == Aggregate.HIGHEST) return Math.max(total, value);
        return total > Long.MAX_VALUE - value ? Long.MAX_VALUE : total + value;
    }

    NBTTagCompound write(NBTTagCompound tag) {
        tag.setString("scope", scope.name());
        tag.setString("aggregation", aggregation.name());
        tag.setString("dimension", dimension);
        tag.setString("corners", corners);
        tag.setInteger("radius", radius);
        return tag;
    }

    void read(NBTTagCompound tag) {
        try { scope = tag.hasKey("scope") ? Scope.valueOf(tag.getString("scope")) : Scope.SINGLE; }
        catch (IllegalArgumentException ignored) { scope = Scope.INVALID; }
        try { aggregation = tag.hasKey("aggregation") ? Aggregate.valueOf(tag.getString("aggregation")) : Aggregate.SUM; }
        catch (IllegalArgumentException ignored) { aggregation = Aggregate.INVALID; }
        dimension = tag.getString("dimension").trim();
        setCorners(tag.getString("corners"));
        radius = tag.hasKey("radius") ? tag.getInteger("radius") : 16;
    }

    @SideOnly(Side.CLIENT)
    void edit(ConfigGroup config, boolean items, boolean measurement) {
        edit(config, items, measurement, false);
    }

    void edit(ConfigGroup config, boolean items, boolean measurement, boolean exclusive) {
        config.addEnum("scope", () -> scope, v -> scope = v, exclusive
                ? NameMap.create(Scope.SINGLE, Scope.SINGLE, Scope.LINKED) : items
                ? NameMap.create(Scope.SINGLE, Scope.SINGLE, Scope.LINKED, Scope.RADIUS, Scope.AREA,
                        Scope.DIMENSION, Scope.CLAIMED, Scope.PLAYER, Scope.TEAM)
                : NameMap.create(Scope.SINGLE,
                Scope.SINGLE, Scope.LINKED, Scope.RADIUS, Scope.AREA, Scope.DIMENSION, Scope.CLAIMED))
                .setDisplayName(new TextComponentTranslation("questweft.scope"));
        if (measurement) config.addEnum("aggregation", () -> aggregation, v -> aggregation = v, NameMap.create(Aggregate.SUM,
                Aggregate.SUM, Aggregate.LOWEST, Aggregate.HIGHEST))
                .setDisplayName(new TextComponentTranslation("questweft.aggregation"));
        config.addString("dimension", () -> dimension, v -> dimension = v.trim(), "")
                .setDisplayName(new TextComponentTranslation("questweft.dimension"));
        if (!exclusive) config.addString("corners", () -> corners, this::setCorners, "")
                .setDisplayName(new TextComponentTranslation("questweft.corners"));
        if (!exclusive) config.addInt("radius", () -> radius, v -> radius = v, 16, 0, 256)
                .setDisplayName(new TextComponentTranslation("questweft.radius"));
    }
}

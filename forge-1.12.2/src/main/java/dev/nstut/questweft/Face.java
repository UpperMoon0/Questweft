package dev.nstut.questweft;

/** Optional @face on block stock filters. Never aggregate several faces of the same device. */
final class Face {
    static String resource(String filter) {
        int at = filter.indexOf('@');
        return at < 0 ? filter : filter.substring(0, at);
    }

    static String name(String filter) {
        int at = filter.indexOf('@');
        if (at < 0) return null;
        String name = filter.substring(at + 1).toUpperCase(java.util.Locale.ROOT);
        switch (name) {
            case "DOWN": case "UP": case "NORTH": case "SOUTH": case "EAST": case "WEST":
                return name;
            default: throw new IllegalArgumentException("Invalid stock face");
        }
    }

    static net.minecraft.util.EnumFacing of(String filter) {
        String name = name(filter);
        return name == null ? null : net.minecraft.util.EnumFacing.valueOf(name);
    }
}

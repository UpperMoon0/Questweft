package dev.nstut.questweft;

record Condition(long threshold, Comparison comparison, int duration) {
    enum Comparison {
        MINIMUM, MAXIMUM, EXACT, INVALID;

        static Comparison parse(String name) {
            for (Comparison mode : values()) {
                if (mode.name().equalsIgnoreCase(name)) return mode;
            }
            return INVALID;
        }
    }

    long maximum() {
        if (duration > 0) return duration;
        return comparison == Comparison.MINIMUM ? Math.max(1, threshold) : 1;
    }

    long progress(long reading, long previous, boolean consecutive) {
        if (reading < 0) return 0;
        boolean matches = switch (comparison) {
            case MINIMUM -> reading >= threshold;
            case MAXIMUM -> reading <= threshold;
            case EXACT -> reading == threshold;
            case INVALID -> false;
        };
        if (duration == 0) {
            if (matches) return maximum();
            return comparison == Comparison.MINIMUM ? reading : 0;
        }
        if (!matches) return 0;
        return consecutive ? Math.min(previous, duration - 1L) + 1 : 1;
    }
}

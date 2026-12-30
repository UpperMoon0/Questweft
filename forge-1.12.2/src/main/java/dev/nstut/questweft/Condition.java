package dev.nstut.questweft;

enum Condition {
    MINIMUM, MAXIMUM, EXACT, INVALID;

    static Condition parse(String value) {
        for (Condition condition : values()) if (condition.name().equalsIgnoreCase(value)) return condition;
        return INVALID;
    }

    long maximum(long threshold, int duration) {
        if (duration > 0) return duration;
        return this == MINIMUM ? Math.max(1, threshold) : 1;
    }

    long progress(long reading, long threshold, int duration, long previous, boolean consecutive) {
        if (reading < 0) return 0;
        boolean ok = (this == MINIMUM && reading >= threshold) || (this == MAXIMUM && reading <= threshold)
                || (this == EXACT && reading == threshold);
        if (duration == 0) return ok ? maximum(threshold, 0) : this == MINIMUM ? reading : 0;
        if (!ok) return 0;
        return consecutive ? Math.min(previous, duration - 1L) + 1 : 1;
    }
}

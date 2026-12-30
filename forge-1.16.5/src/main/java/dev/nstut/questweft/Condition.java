package dev.nstut.questweft;

final class Condition {
        final long threshold;
        final Comparison comparison;
        final int duration;
        Condition(long threshold, Comparison comparison, int duration) {
            this.threshold = threshold;
            this.comparison = comparison;
            this.duration = duration;
        }
        long threshold() { return threshold; }
        Comparison comparison() { return comparison; }
        int duration() { return duration; }
        @Override public int hashCode() { return java.util.Objects.hash(threshold, comparison, duration); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Condition)) return false;
            Condition o = (Condition)other;
            return java.util.Objects.equals(threshold, o.threshold) && java.util.Objects.equals(comparison, o.comparison) && java.util.Objects.equals(duration, o.duration);
        }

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

    long progress(long reading, long previous, boolean consecutive,
                  dev.nstut.questweft.api.Metrics.Policy policy, String filter) {
        if (reading < 0) return 0;
        try {
            if (!policy.problem(filter).isEmpty() || !policy.accepts(reading, filter)) return 0;
        } catch (RuntimeException invalid) {
            return 0;
        }
        return progress(reading, previous, consecutive);
    }

    long progress(long reading, long previous, boolean consecutive) {
        if (reading < 0) return 0;
        boolean matches;
        switch (comparison) {
            case MINIMUM: matches = reading >= threshold; break;
            case MAXIMUM: matches = reading <= threshold; break;
            case EXACT: matches = reading == threshold; break;
            default: matches = false; break;
        };
        if (duration == 0) {
            if (matches) return maximum();
            return comparison == Comparison.MINIMUM ? reading : 0;
        }
        if (!matches) return 0;
        return consecutive ? Math.min(previous, duration - 1L) + 1 : 1;
    }
}

package dev.nstut.questweft;

/** Saturating arithmetic for a committed quantity, never one callback per unit. */
final class Quantity {
    static long add(long progress, long amount, long target) {
        if (progress < 0 || amount <= 0 || progress >= target) return progress;
        return amount >= target - progress ? target : progress + amount;
    }

    static long efficiency(long useful, long supplied) {
        if (supplied <= 0 || useful < 0 || useful > supplied) return -1;
        if (useful <= Long.MAX_VALUE / 10000) return useful * 10000 / supplied;
        return java.math.BigInteger.valueOf(useful).multiply(java.math.BigInteger.valueOf(10000))
                .divide(java.math.BigInteger.valueOf(supplied)).longValueExact();
    }

    static long credit(long progress, long amount, long target, boolean peak) {
        if (!peak) return add(progress, amount, target);
        if (target > 10000 || amount > 10000 || amount < 0) return progress;
        return Math.max(progress, Math.min(target, amount));
    }
}

package dev.nstut.questweft;

/** A completed receipt is final. Never carry excess into a new order. */
final class PersonalOrder {
    private PersonalOrder() {}

    static long next(long paid, long target, int offered, int held, int xp) {
        if (paid < 0 || target <= paid || offered <= 0 || offered > held || offered > target - paid
                || xp < 0 || xp > 1000000) return -1;
        return paid + offered;
    }
}

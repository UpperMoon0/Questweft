package dev.nstut.questweft;

/** Count consecutive misses with a valid reading. Never credit an unobserved tick. */
final class Grace {
    static int pause(int duration, int grace, boolean consecutive, long reading,
                     long previous, long next, int misses) {
        if (duration <= 0 || !consecutive || reading < 0 || previous <= 0 || next != 0
                || grace < 1 || grace > Window.LIMIT || misses >= grace) return 0;
        return misses + 1;
    }
}

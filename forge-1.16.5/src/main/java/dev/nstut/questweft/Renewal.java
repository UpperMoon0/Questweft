package dev.nstut.questweft;

import java.util.List;
import java.util.function.Predicate;

/** Forge 1.16 has no native repeat control. Only reset a fully paid, single-task team order. */
final class Renewal {
    static <R> boolean allowed(boolean enabled, boolean completed, int taskCount,
                               List<R> rewards, Predicate<R> paidTeamReward) {
        return enabled && completed && taskCount == 1 && !rewards.isEmpty()
                && rewards.stream().allMatch(paidTeamReward);
    }
}

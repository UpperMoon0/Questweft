package dev.nstut.questweft;

import java.util.List;
import java.util.function.Predicate;

/** Forge 1.16 has no native repeat control. Only reset a fully paid, single-task team order. */
final class Renewal {
    // Seconds since the native team completion. A missing timestamp or a clock
    // rollback must never make a configured repeat payable early.
    static long remaining(Iterable<String> tags, java.util.Date completion, long now) {
        String prefix = "questweft_cooldown_";
        long delay = 0;
        for (String tag : tags) {
            if (!tag.startsWith(prefix)) continue;
            String seconds = tag.substring(prefix.length());
            if (delay != 0 || !seconds.matches("[1-9][0-9]{0,8}")) return -1;
            delay = Long.parseLong(seconds) * 1000;
        }
        if (delay == 0) return 0;
        if (completion == null || completion.getTime() <= 0 || now < completion.getTime()) return -1;
        return Math.max(0, delay - (now - completion.getTime()));
    }

    static <R> boolean allowed(boolean enabled, boolean completed, int taskCount,
                               List<R> rewards, Predicate<R> paidTeamReward) {
        return enabled && completed && taskCount == 1 && !rewards.isEmpty()
                && rewards.stream().allMatch(paidTeamReward);
    }
}

package dev.nstut.questweft;

import org.junit.Test;
import static org.junit.Assert.*;

public class IdleSubscriptionsTest {
    @Test public void repeatedSamplesShareOneCleanupAndOtherTeamsStayActive() {
        IdleSubscriptions subscriptions = new IdleSubscriptions();
        int[] cleanups = new int[2];
        Runnable first = () -> cleanups[0]++;
        Runnable second = () -> cleanups[1]++;
        for (int i = 0; i < 100; i++) subscriptions.touch(first, 12);
        subscriptions.touch(second, 12);
        subscriptions.expire(12);
        assertEquals(2, subscriptions.size());
        assertArrayEquals(new int[]{0, 0}, cleanups);

        subscriptions.touch(second, 13);
        subscriptions.expire(13);
        assertEquals(1, subscriptions.size());
        assertArrayEquals(new int[]{1, 0}, cleanups);

        subscriptions.expire(14);
        subscriptions.expire(15);
        assertEquals(0, subscriptions.size());
        assertArrayEquals(new int[]{1, 1}, cleanups);
    }

    @Test public void idleTickAfterCounterWrapClearsAndAllowsResubscription() {
        IdleSubscriptions subscriptions = new IdleSubscriptions();
        int[] cleanups = {0};
        Runnable release = () -> cleanups[0]++;
        subscriptions.touch(release, Integer.MAX_VALUE);
        subscriptions.expire(Integer.MIN_VALUE);
        assertEquals(1, cleanups[0]);
        assertEquals(0, subscriptions.size());

        subscriptions.touch(release, Integer.MIN_VALUE + 1);
        subscriptions.expire(Integer.MIN_VALUE + 1);
        assertEquals(1, subscriptions.size());
        subscriptions.expire(Integer.MIN_VALUE + 2);
        assertEquals(2, cleanups[0]);
        assertEquals(0, subscriptions.size());
    }
}

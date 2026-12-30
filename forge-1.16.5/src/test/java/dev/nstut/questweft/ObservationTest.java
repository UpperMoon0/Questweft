package dev.nstut.questweft;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ObservationTest {
    private final Observation observations = new Observation();
    private final UUID viewer = new UUID(1, 1);
    private final UUID team = new UUID(2, 2);
    private final UUID rival = new UUID(3, 3);

    @Test void onlyTheRequestedPlayerTeamAndTaskCanConsumeOneReading() {
        observations.watch(viewer, team, 1, 10, 25);
        assertNull(observations.consume(rival, team, 1));
        assertNull(observations.consume(viewer, rival, 1));
        assertNull(observations.consume(viewer, team, 2));
        assertNotNull(observations.consume(viewer, team, 1));
        assertNull(observations.consume(viewer, team, 1));
    }

    @Test void hoverChangesReplaceTheOldSubscriptionAndIdleWatchesExpire() {
        observations.watch(viewer, team, 1, 10, 25);
        observations.watch(viewer, rival, 2, 30, 25);
        assertNull(observations.consume(viewer, team, 1));
        observations.expire(50);
        assertNotNull(observations.consume(viewer, rival, 2));

        observations.watch(viewer, team, 3, Integer.MAX_VALUE - 5, 25);
        observations.expire(Integer.MIN_VALUE + 20);
        assertNull(observations.consume(viewer, team, 3));
    }

    @Test void viewersAreIndexedByExactTaskAndTeamUntilReplacedConsumedOrExpired() {
        observations.watch(viewer, team, 1, 10, 25);
        observations.watch(rival, team, 1, 11, 26);
        assertTrue(observations.requested(team, 1));
        assertFalse(observations.requested(team, 2));
        assertFalse(observations.requested(rival, 1));
        observations.watch(viewer, rival, 3, 12, 27);
        assertTrue(observations.requested(team, 1));
        assertTrue(observations.requested(rival, 3));
        assertEquals(26, observations.consume(rival, team, 1).generation);
        assertFalse(observations.requested(team, 1));
        observations.expire(37);
        assertTrue(observations.requested(rival, 3));
        observations.expire(38);
        assertFalse(observations.requested(rival, 3));
    }

    @Test void rollingInspectionIsLimitedToOnePerPlayerPerTick() {
        assertTrue(observations.allowRate(viewer, 40));
        assertFalse(observations.allowRate(viewer, 40));
        assertTrue(observations.allowRate(rival, 40));
        assertTrue(observations.allowRate(viewer, 41));
    }

    @Test void idleTickReleasesLastRateViewersEvenWithoutAStockWatch() throws Exception {
        observations.allowRate(viewer, 40);
        java.lang.reflect.Field field = Observation.class.getDeclaredField("rateViewers");
        field.setAccessible(true);
        java.util.Set<?> viewers = (java.util.Set<?>) field.get(observations);
        observations.expire(40);
        assertTrue(viewers.contains(viewer));
        observations.expire(41);
        assertTrue(viewers.isEmpty());
    }

    @Test void recentTrendIsBoundedAndCannotSurvivePermissionLossOrTeamChanges() {
        Observation.Hover hover = new Observation.Hover();
        long generation = hover.begin(42, team).generation;
        for (long value : new long[]{7,0,Long.MAX_VALUE,4,4,6,8})
            hover.receive(new Observation.Reply(42, team, Observation.Status.VALUE, value, 0, 0, generation));
        assertEquals("↑↓→↑↑", hover.history());
        hover.receive(new Observation.Reply(42, team, Observation.Status.DENIED, -1, 0, 0, generation));
        assertEquals("", hover.history());
        for (int i=0;i<2;i++)
            hover.receive(new Observation.Reply(42, team, Observation.Status.VALUE, i, 0, 0, generation));
        assertEquals("↑", hover.history());
        hover.begin(42, rival);
        assertEquals("", hover.history());
    }

    @Test void editRejectsDelayedReplyAndTeamChange() {
        Observation.Hover hover = new Observation.Hover();
        UUID team = this.team;
        Observation.Ask request = hover.begin(42, team);
        Observation.Reply old = new Observation.Reply(42, team, Observation.Status.VALUE, 0, 39, 1, request.generation);
        hover.receive(old);
        assertEquals(old, hover.fresh(System.nanoTime()));
        assertNull(hover.fresh(System.nanoTime() + 3_000_000_000L));
        hover.clear();
        hover.receive(old);
        assertNull(hover.fresh(System.nanoTime()));
        Observation.Ask next = hover.begin(42, team);
        hover.receive(old);
        assertNull(hover.fresh(System.nanoTime()));
        hover.receive(new Observation.Reply(42, rival, Observation.Status.VALUE, 99, 80, 0, next.generation));
        assertNull(hover.fresh(System.nanoTime()));
        Observation.Reply current = new Observation.Reply(42, team, Observation.Status.NETWORK, -1, 0, 0, next.generation);
        hover.receive(current);
        assertEquals(current, hover.fresh(System.nanoTime()));
    }
}

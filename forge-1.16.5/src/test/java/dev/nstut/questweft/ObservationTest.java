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

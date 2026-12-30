package dev.nstut.questweft;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class HoverTest {
    @Test void historyDropsStaleForeignAndDeniedData() {
        var team = UUID.randomUUID();
        var hover = new Observation.Hover();
        long g = hover.begin(10, team).generation();
        for (int i = 1; i <= 8; i++)
            hover.receive(new Observation.Reply(10, team, Observation.Status.VALUE, i, 0, 0, g));
        hover.receive(new Observation.Reply(10, UUID.randomUUID(), Observation.Status.VALUE, 99, 0, 0, g));
        assertEquals("5 → 6 → 7 → 8", hover.recent());
        hover.receive(new Observation.Reply(10, team, Observation.Status.DENIED, -1, 0, 0, g));
        assertEquals("", hover.recent());
        hover.receive(new Observation.Reply(10, team, Observation.Status.VALUE, 0, 0, 0, g));
        hover.receive(new Observation.Reply(10, team, Observation.Status.VALUE, 7, 0, 0, g));
        assertEquals("0 → 7", hover.recent());
        hover.begin(10, UUID.randomUUID());
        assertEquals("", hover.recent());
    }

    @Test void watchesFollowThePlayerAndExpireIndependently() {
        var observations = new Observation();
        var team = UUID.randomUUID();
        var other = UUID.randomUUID();
        var a = UUID.randomUUID();
        var b = UUID.randomUUID();
        assertTrue(observations.allowRate(a, 10));
        assertFalse(observations.allowRate(a, 10));
        assertTrue(observations.allowRate(b, 10));
        assertTrue(observations.allowRate(a, 11));
        observations.watch(a, new Observation.Watch(team, 7, 10, 1));
        observations.watch(b, new Observation.Watch(team, 7, 11, 2));
        observations.watch(a, new Observation.Watch(other, 8, 12, 3));
        assertTrue(observations.requested(team, 7));
        assertFalse(observations.requested(other, 7));
        assertFalse(observations.requested(team, 8));
        observations.expire(37);
        assertFalse(observations.requested(team, 7));
        assertTrue(observations.requested(other, 8));
        observations.expire(38);
        assertFalse(observations.requested(other, 8));
    }

    @Test void editRejectsDelayedReplyAndTeamChange() {
        var hover = new Observation.Hover();
        var team = UUID.randomUUID();
        var request = hover.begin(42, team);
        var old = new Observation.Reply(42, team, Observation.Status.VALUE, 0, 39, 1, request.generation());
        hover.receive(old);
        assertEquals(old, hover.fresh(System.nanoTime()));
        assertNull(hover.fresh(System.nanoTime() + 3_000_000_000L));
        hover.clear();
        hover.receive(old);
        assertNull(hover.fresh(System.nanoTime()));
        var next = hover.begin(42, team);
        hover.receive(old);
        assertNull(hover.fresh(System.nanoTime()));
        hover.receive(new Observation.Reply(42, UUID.randomUUID(), Observation.Status.VALUE, 99, 80, 0, next.generation()));
        assertNull(hover.fresh(System.nanoTime()));
        var current = new Observation.Reply(42, team, Observation.Status.NETWORK, -1, 0, 0, next.generation());
        hover.receive(current);
        assertEquals(current, hover.fresh(System.nanoTime()));
    }

    @Test void wireCarriesActualGraceAndGeneration() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var ask = new Observation.Ask(52, 987);
            Observation.Ask.CODEC.encode(buf, ask);
            assertEquals(ask, Observation.Ask.CODEC.decode(buf));
            var reply = new Observation.Reply(52, UUID.randomUUID(), Observation.Status.VALUE, 0, 39, 1, 987);
            Observation.Reply.CODEC.encode(buf, reply);
            var decoded = Observation.Reply.CODEC.decode(buf);
            assertEquals(reply, decoded);
            assertEquals(61, decoded.remaining(100));
            assertEquals(59, decoded.graceLeft(60));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }
}

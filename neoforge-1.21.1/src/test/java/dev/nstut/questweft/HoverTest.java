package dev.nstut.questweft;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class HoverTest {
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

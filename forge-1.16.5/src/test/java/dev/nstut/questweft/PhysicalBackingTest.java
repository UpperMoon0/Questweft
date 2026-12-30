package dev.nstut.questweft;

import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketBuffer;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PhysicalBackingTest {
    private final UUID team = new UUID(1, 2);

    @Test void foreignAndUnownedInventoriesAreDeniedBeforeResolution() {
        for (UUID owner : new UUID[]{new UUID(3, 4), null}) {
            assertEquals(Observation.Status.DENIED, Observation.physicalStatus(team, owner,
                    () -> fail("Resolved an unauthorized backing")));
        }
    }

    @Test void denialReplacesTheLastReadingWithoutSendingAnInventoryOrOwner() {
        Observation.Hover hover = new Observation.Hover();
        long generation = hover.begin(42L, team).generation;
        hover.receive(new Observation.Reply(42L, team, Observation.Status.VALUE, 5, 0, 0, generation));
        assertEquals(5, hover.fresh(System.nanoTime()).value);
        Observation.Status status = Observation.physicalStatus(team, new UUID(3, 4), () -> true);
        PacketBuffer wire = new PacketBuffer(Unpooled.buffer());
        try {
            new Observation.Reply(42L, team, status, -1, 0, 0, generation).encode(wire);
            // Task, requesting team, status, unavailable sentinel, progress, misses, generation.
            assertEquals(8 + 16 + 1 + 8 + 8 + 1 + 8, wire.readableBytes());
            hover.receive(Observation.Reply.decode(wire));
            assertFalse(wire.isReadable());
        } finally {
            wire.release();
        }
        Observation.Reply denied = hover.fresh(System.nanoTime());
        assertEquals(team, denied.team);
        assertEquals(Observation.Status.DENIED, denied.status);
        assertEquals(-1, denied.value);
        assertEquals(0, denied.progress);
    }

    @Test void staleOwnedBackingIsUnknownAndRestorationAllowsReading() {
        assertEquals(Observation.Status.UNKNOWN, Observation.physicalStatus(team, team, () -> false));
        assertEquals(Observation.Status.VALUE, Observation.physicalStatus(team, team, () -> true));
    }
}

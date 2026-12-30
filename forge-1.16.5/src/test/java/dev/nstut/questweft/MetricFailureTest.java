package dev.nstut.questweft;

import dev.nstut.questweft.api.Metrics;
import org.junit.jupiter.api.Test;
import static dev.nstut.questweft.api.Metrics.Failure.*;
import static org.junit.jupiter.api.Assertions.*;

class MetricFailureTest {
    @Test void identityAndReadKeepExistingContracts() {
        assertNull(Metrics.absent(NETWORK));
        assertEquals(-1, Metrics.unavailable(FILTER));
        assertEquals(UNKNOWN, Metrics.inspect(() -> -1L).reason());
        Metrics.Result<Object> missing = Metrics.inspect(() -> Metrics.absent(STRUCTURE));
        assertNull(missing.value());
        assertEquals(STRUCTURE, missing.reason());
        Metrics.Result<Long> result = Metrics.inspect(() -> Metrics.unavailable(FILTER));
        assertEquals(-1L, result.value().longValue());
        assertEquals(FILTER, result.reason());
        assertEquals(UNKNOWN, Metrics.inspect(() -> 0L).reason());
    }

    @Test void nestedOrThrowingFiltersDoNotChangeTheNextObservation() {
        Metrics.Result<Long> outer = Metrics.inspect(() -> {
            Metrics.absent(NETWORK);
            assertEquals(FILTER, Metrics.inspect(() -> Metrics.unavailable(FILTER)).reason());
            assertThrows(IllegalArgumentException.class, () -> Metrics.inspect(() -> {
                Metrics.absent(STRUCTURE);
                throw new IllegalArgumentException();
            }));
            return -1L;
        });
        assertEquals(NETWORK, outer.reason());
        assertEquals(UNKNOWN, Metrics.inspect(() -> -1L).reason());
    }
}

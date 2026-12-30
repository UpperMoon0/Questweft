package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class KubeEventsTest {
    @org.junit.jupiter.api.Test void exactDurations() {
        var api = new KubeEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1200, api.ticks(60));
        for (double invalid : new double[]{-1, .1, Double.NaN, 107374183})
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> api.ticks(invalid));
    }

    @Test public void exactAmountsAndOperationIdentityWithoutKubeRuntime() {
        KubeEvents bridge = new KubeEvents();
        assertNotSame(bridge.token(), bridge.token());
        assertEquals(9007199254740991L, bridge.units(9007199254740991D));
        for (double bad : new double[]{-1, 0.1, Double.NaN, Double.POSITIVE_INFINITY, 9007199254740992D}) {
            try {
                bridge.units(bad);
                fail("Accepted unsafe amount");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("integer"));
            }
        }
    }
}

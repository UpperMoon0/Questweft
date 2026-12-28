package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class KubeEventsTest {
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

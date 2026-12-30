package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class BestWindowTest {
    @Test public void peakSurvivesExpiryAndRestartWithoutReusingExpiredUnits() {
        WindowStore store = new WindowStore(() -> {});
        assertEquals(9, store.measure("team", 7, 10, 20, 0, 9, 20, false, 0, true));
        assertEquals(9, store.measure("team", 17, 10, 20, 9, 4, 20, false, 0, true));
        assertEquals(4, store.current("team", 18, 10, 20, 9, 0, true));
        assertEquals(0, store.current("other", 18, 10, 20, 9, 0, true));
        WindowStore restored = new WindowStore(() -> {});
        restored.load(store.save(18));
        assertEquals(11, restored.measure("team", 19, 10, 20, 9, 7, 20, false, 0, true));
        assertEquals(0, restored.current("team", 29, 10, 20, 11, 0, true));
        restored.prune(30);
        assertEquals(11, restored.measure("team", 31, 10, 20, 11, 0, 20, false, 0, true));
        assertEquals(20, restored.measure("team", 32, 10, 20, 11, Long.MAX_VALUE, 20, false, 0, true));
    }

    @Test public void resetAndInvalidModes() {
        WindowStore store = new WindowStore(() -> {});
        store.measure("a", 0, 10, 10, 0, 9, 10, false, 0, true);
        assertEquals(1, store.measure("a", 1, 10, 10, 0, 1, 10, false, 0, true));
        assertEquals(0, store.measure("a", 2, 10, 10, 1, 9, 10, true, 0, true));
        assertEquals(0, store.measure("a", 2, 10, 10, 1, 9, 10, false, 1, true));
    }

    @Test public void statusDoesNotAdvanceOrMutateSustainedOrders() {
        WindowStore store = new WindowStore(() -> {});
        store.measure("b", 1, 5, 8, 0, 6, 8, false, 4, false);
        byte[] before = store.save(1);
        assertEquals(6, store.current("b", 4, 5, 8, 1, 4, false));
        assertEquals(0, store.current("b", 6, 5, 8, 1, 4, false));
        assertArrayEquals(before, store.save(1));
    }
}

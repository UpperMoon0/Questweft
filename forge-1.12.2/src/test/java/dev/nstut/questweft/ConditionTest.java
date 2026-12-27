package dev.nstut.questweft;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ConditionTest {
    @Test public void negativeReadingNeverMeansEmpty() {
        for (Condition comparison : Condition.values()) {
            assertEquals(0, comparison.progress(-1, 0, 0, 0, false));
            assertEquals(0, comparison.progress(-1, 0, 30, 29, true));
        }
    }

    @Test public void zeroAndBoundsAreDistinct() {
        assertEquals(1, Condition.EXACT.progress(0, 0, 0, 0, false));
        assertEquals(0, Condition.EXACT.progress(1, 0, 0, 0, false));
        assertEquals(1, Condition.MAXIMUM.progress(2, 3, 0, 0, false));
        assertEquals(0, Condition.MAXIMUM.progress(4, 3, 0, 0, false));
        assertEquals(2, Condition.MINIMUM.progress(2, 3, 0, 0, false));
        assertEquals(3, Condition.MINIMUM.progress(5, 3, 0, 0, false));
        assertEquals(0, Condition.parse("bad").progress(0, 0, 0, 0, false));
    }

    @Test public void consecutiveTicksResetAfterDiscontinuity() {
        assertEquals(30, Condition.MINIMUM.progress(8, 8, 30, 29, true));
        assertEquals(1, Condition.MINIMUM.progress(8, 8, 30, 29, false));
        assertEquals(0, Condition.MINIMUM.progress(7, 8, 30, 29, true));
    }
}

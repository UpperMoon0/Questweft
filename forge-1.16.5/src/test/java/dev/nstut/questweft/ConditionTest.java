package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.nstut.questweft.Condition.Comparison.*;

class ConditionTest {
    @Test void unknownModeFailsClosed() {
        assertEquals(MAXIMUM, Condition.Comparison.parse("maximum"));
        assertEquals(0, new Condition(0, Condition.Comparison.parse("bogus"), 0).progress(0, 0, false));
    }

    @Test void absenceCannotSatisfyEvenZero() {
        for (Condition.Comparison mode : new Condition.Comparison[]{MINIMUM, MAXIMUM, EXACT}) {
            Condition condition = new Condition(0, mode, 0);
            assertEquals(0, condition.progress(-1, 1, true));
            assertEquals(1, condition.progress(0, 0, false));
        }
    }

    @Test void storageIsNeverAccumulated() {
        Condition c = new Condition(100, MINIMUM, 0);
        long progress = 0;
        for (int i = 0; i < 100000; i++) progress = c.progress(i % 2 * 50, progress, true);
        assertEquals(50, progress);
        assertEquals(0, c.progress(0, progress, true));
        assertEquals(100, c.progress(Long.MAX_VALUE, progress, true));
    }

    @Test void missingTicksAndResetsBreakContinuity() {
        Condition c = new Condition(4, EXACT, 6000);
        assertEquals(0, c.progress(5, 5999, true));
        assertEquals(0, c.progress(-1, 5999, true));
        assertEquals(1, c.progress(4, 5999, false));
        assertEquals(1, c.progress(4, 0, true));
        assertEquals(6000, c.progress(4, 5999, true));
    }

    @Test void maximumIsInclusive() {
        Condition c = new Condition(42, MAXIMUM, 0);
        assertEquals(1, c.progress(42, 0, false));
        assertEquals(0, c.progress(43, 0, false));
    }
}

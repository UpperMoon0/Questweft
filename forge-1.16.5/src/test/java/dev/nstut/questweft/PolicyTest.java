package dev.nstut.questweft;

import dev.nstut.questweft.api.Metrics;
import org.junit.jupiter.api.Test;

import static dev.nstut.questweft.Condition.Comparison.*;
import static org.junit.jupiter.api.Assertions.*;

class PolicyTest {
    private static final Metrics.Policy EVEN = new Metrics.Policy() {
        @Override public boolean accepts(long reading, String filter) { return reading % 2 == 0; }
        @Override public String problem(String filter) { return "even".equals(filter) ? "" : "example.invalid"; }
    };

    @Test void partialOverlapUsesEqualityAndNeverRetainsAnotherEvaluation() {
        Metrics.MultiProbe parts = (entity, filter, seen) -> {
            long units = 0;
            for (String key : filter.split(",")) if (seen.add(new String(key))) units += 12;
            return units == 0 ? -2 : units;
        };
        java.util.Set<Object> seen = new java.util.HashSet<>();
        assertEquals(24, parts.readUnique(null, "A,B", seen));
        assertEquals(12, parts.readUnique(null, "B,C", seen));
        assertEquals(-2, parts.readUnique(null, "C,A", seen));
        assertEquals(24, parts.read(null, "C,A"));
        assertEquals(24, parts.read(null, "C,A"));
    }

    @Test void rejectionNeverSatisfiesAnUpperBoundOrAnExactZero() {
        Condition upper = new Condition(20, MAXIMUM, 0);
        assertEquals(0, upper.progress(19, 0, false, EVEN, "even"));
        assertEquals(0, upper.progress(18, 0, false, EVEN, "bad"));
        assertEquals(1, upper.progress(20, 0, false, EVEN, "even"));
        assertEquals(0, upper.progress(22, 0, false, EVEN, "even"));
        Condition zero = new Condition(0, EXACT, 0);
        assertEquals(0, zero.progress(-1, 0, false, EVEN, "even"));
        assertEquals(0, zero.progress(0, 0, false, EVEN, "bad"));
        assertEquals(1, zero.progress(0, 0, false, EVEN, "even"));
    }

    @Test void sustainedAndInstantObjectivesKeepTheirContracts() {
        Condition hold = new Condition(2, MINIMUM, 4);
        assertEquals(0, hold.progress(3, 3, true, EVEN, "even"));
        assertEquals(4, hold.progress(4, 3, true, EVEN, "even"));
        assertEquals(1, hold.progress(4, 3, false, EVEN, "even"));
        Condition instant = new Condition(5, MINIMUM, 0);
        assertEquals(4, instant.progress(4, 0, false, EVEN, "even"));
        assertEquals(0, instant.progress(5, 0, false, EVEN, "even"));
        assertEquals(5, instant.progress(6, 0, false, EVEN, "even"));
        assertEquals(5, instant.progress(5, 0, false, Metrics.DEFAULT, ""));
    }

    @Test void throwingPolicyFailsClosedAndBadIntervalsAreRejectedBeforeRegistration() {
        Metrics.Policy broken = new Metrics.Policy() {
            @Override public boolean accepts(long reading, String filter) { throw new IllegalArgumentException(); }
        };
        assertEquals(0, new Condition(1, EXACT, 0).progress(1, 0, false, broken, ""));
        for (int ticks : new int[]{-1, 0, 21, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> Metrics.register("example:probe", "test",
                    (target, filter) -> 1, t -> t, new Metrics.Policy() {
                        @Override public int interval() { return ticks; }
                    }));
        }
    }

    @Test void unavailablePresentationBlocksInvalidDraftsAndKeepsNativeFormatting() {
        Metrics.Policy broken = new Metrics.Policy() {
            @Override public String filterLabel() { return null; }
            @Override public String problem(String filter) {
                if (filter.isEmpty()) return null;
                throw new IllegalArgumentException(filter);
            }
            @Override public net.minecraft.util.text.ITextComponent quantity(long amount) {
                throw new IllegalStateException();
            }
            @Override public String formatProgress(long progress, long maximum) {
                throw new IllegalStateException();
            }
        };
        MeasurementTask.Presentation display = new MeasurementTask.Presentation(broken, 1);
        assertEquals("", display.filterLabel());
        assertEquals("questweft.editor.missing_resource", display.problem(""));
        assertEquals("questweft.editor.missing_resource", display.problem("partial"));
        assertNull(display.quantity(5));
        assertNull(display.formatProgress(2, 5));
        MeasurementTask.Presentation valid = new MeasurementTask.Presentation(EVEN, 20);
        assertEquals("", valid.problem("even"));
        assertEquals("example.invalid", valid.problem("bad"));
        assertThrows(IllegalArgumentException.class, () -> new MeasurementTask.Presentation(EVEN, 0));
        assertThrows(IllegalArgumentException.class, () -> new MeasurementTask.Presentation(EVEN, 21));
        assertThrows(NullPointerException.class, () -> new MeasurementTask.Presentation(null, 1));
    }
}

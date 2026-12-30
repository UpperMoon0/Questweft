package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class CompoundSelectionTest {
    @Test void selectionOrderAndThresholdSurviveHexSerialization() {
        Compound all = new Compound("FF a 10", 0, 16);
        assertEquals(Arrays.asList(255L, 10L, 16L), new ArrayList<>(all.members()));
        assertThrows(UnsupportedOperationException.class, () -> all.members().clear());
        assertEquals(3, all.target);
        assertEquals(2, all.progress(id -> id == 16 ? 0 : 1));
        assertTrue(all.valid(id -> true));
        assertEquals(1, new Compound("FF a 10", 1, 16).progress(id -> id == 16 ? 1 : 0));
    }

    @Test void invalidAndMissingMembersCannotBecomeEasierObjectives() {
        for (String invalid : new String[]{"", "0", "1 0", "f 0f", "1 -1", "1 nothex", "10000000000000000"})
            assertFalse(new Compound(invalid, 1, 16).valid(id -> true));
        assertFalse(new Compound("1 2", 3, 16).valid(id -> true));
        assertFalse(new Compound("1 2", 1, 16).valid(id -> id == 1));
        assertEquals(0, new Compound("1 2", 1, 16).progress(id -> id == 2 ? -1 : 1));
        StringBuilder ids = new StringBuilder();
        for (int i = 1; i <= 64; i++) ids.append(i).append(' ');
        assertTrue(new Compound(ids.toString(), 64, 16).valid(id -> true));
        assertFalse(new Compound(ids.append(65).toString(), 1, 16).valid(id -> true));
    }

    @Test void missingAdapterInvalidatesEvenAnAlreadySatisfiedAlternative() {
        assertTrue(CompoundTask.available(MeasurementTask.class));
        assertTrue(CompoundTask.available(ProcessingTask.class));
        assertFalse(CompoundTask.available(CompoundTask.class));
        assertFalse(CompoundTask.available(StoredObjective.class));
        Compound either = new Compound("1 2", 1, 16);
        assertEquals(0, either.progress(id -> id == 1 || CompoundTask.available(StoredObjective.class) ? 1 : -1));
        assertEquals(1, either.progress(id -> id == 1 || CompoundTask.available(MeasurementTask.class) ? 1 : -1));
    }
}

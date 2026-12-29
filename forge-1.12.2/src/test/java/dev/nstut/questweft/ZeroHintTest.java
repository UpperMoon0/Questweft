package dev.nstut.questweft;

import org.junit.Test;
import static org.junit.Assert.*;

public class ZeroHintTest {
    @Test public void suggestTheRelevantActionForMeasuredZero() {
        String[] keys = {"questweft_create:rpm", "questweft_mekanism:machine_active",
                "questweft_ae2:item_stock", "questweft_refined_storage:disks",
                "questweft_refined_storage:item_stock", "questweft:items"};
        String[] expected = {"rotational power", "recipe inputs", "ME storage", "matching disks",
                "network storage", "input side"};
        for (int i = 0; i < keys.length; i++) {
            String text = ZeroHint.forReading(keys[i], 0, 1, Condition.MINIMUM);
            assertTrue(keys[i], text.contains(expected[i]));
            assertEquals(text, ZeroHint.forReading(keys[i], 0, 1, Condition.EXACT));
            assertEquals(i == 5, text.contains("input side"));
        }
    }

    @Test public void noFalseAdviceForSatisfiedUnavailableOrUnsupportedReadings() {
        String id = "questweft_create:rpm";
        assertEquals("", ZeroHint.forReading(id, 0, 1, Condition.MAXIMUM));
        assertEquals("", ZeroHint.forReading(id, 0, 0, Condition.EXACT));
        assertEquals("", ZeroHint.forReading(id, -1, 1, Condition.MINIMUM));
        assertEquals("", ZeroHint.forReading(id, 1, 2, Condition.MINIMUM));
        assertEquals("", ZeroHint.forReading("other:measurement", 0, 2, Condition.MINIMUM));
    }
}

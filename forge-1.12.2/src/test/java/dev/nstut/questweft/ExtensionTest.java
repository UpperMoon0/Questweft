package dev.nstut.questweft;

import dev.nstut.questweft.api.Objective;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class ExtensionTest {
    @Test public void memberPickerUsesUnsignedIdsAndRejectsMalformedLists() {
        assertEquals("ffffffff", Compound.toggle("00000001 ffffffff", "1"));
        assertEquals("1 2", Compound.toggle("1","00000002"));
        assertEquals("1 1", Compound.toggle("1 1", "1"));
        assertEquals("", Compound.toggle("00000001", "1"));
    }

    @Test public void sampleIntervalDefaultsAndBounds() {
        assertEquals(20, MeasurementTask.interval(0));
        assertEquals(20, MeasurementTask.interval(21));
        assertEquals(3, MeasurementTask.interval(3));
    }

    @Test public void extensionRegistrationIsExplicit() {
        String id = "sample:coolant";
        Objective.register(id, Objective.Picker.TEXT, "mB", t -> Objective.Problem.UNKNOWN);
        Objective rule = Objective.get(id);
        assertEquals("value", rule.display(1, "value"));
        Objective.choices(id, () -> Collections.singletonMap("water", "Water"));
        Objective.presentation(id, v -> v + " mB");
        assertEquals("Water", rule.options().get("water"));
        assertEquals("5 mB", rule.display(5, "unused"));
        assertThrows(IllegalStateException.class, () -> Objective.choices(id, Collections::emptyMap));
    }
}

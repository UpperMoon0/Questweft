package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class PickerTest {
    @Test public void itemChoiceRetainsTheSelectedCapabilityFace() {
        assertEquals("minecraft:bread@north", Picker.withSide("minecraft:apple@north", "minecraft:bread"));
        assertEquals("minecraft:bread", Picker.withSide("", "minecraft:bread"));
        assertEquals("minecraft:bread@west", Picker.withSide("@west", "minecraft:bread"));
        assertEquals("minecraft:bread@inside", Picker.withSide("minecraft:stick@inside", "minecraft:bread"));
    }

    @Test public void fractionalGoalsDoNotLookCompleteBeforeTheLastTick() {
        assertEquals("0:00.00", Picker.clock(-1, 1));
        assertEquals("0:00.05", Picker.clock(1, 1));
        assertEquals("0:00.95", Picker.clock(19, 19));
        assertEquals("0:01.00", Picker.clock(20, 21));
        assertEquals("0:01.05", Picker.clock(21, 21));
        assertEquals("0:59", Picker.clock(1199, 1200));
    }

    @Test public void displayCountsCompletedSecondsWithoutHourWrap() {
        assertEquals("0:00", Picker.clock(-1));
        assertEquals("0:59", Picker.clock(1199));
        assertEquals("5:00", Picker.clock(6000));
        assertEquals("60:01", Picker.clock(72020));
    }
}

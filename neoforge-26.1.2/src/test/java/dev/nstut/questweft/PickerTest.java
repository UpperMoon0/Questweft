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

    @Test public void elapsedAndLimitUseTheSameTimeUnit() {
        assertEquals("0:16", Picker.elapsed(324, 6000));
        assertEquals("5:00", Picker.elapsed(6000, 6000));
        assertEquals("7t", Picker.elapsed(7, 9));
        assertEquals("9t", Picker.elapsed(9, 9));
    }

    @Test public void displayCountsCompletedSecondsWithoutHourWrap() {
        assertEquals("0:00", Picker.clock(-1));
        assertEquals("0:59", Picker.clock(1199));
        assertEquals("5:00", Picker.clock(6000));
        assertEquals("60:01", Picker.clock(72020));
    }
}

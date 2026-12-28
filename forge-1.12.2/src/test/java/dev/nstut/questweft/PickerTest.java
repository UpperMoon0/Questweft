package dev.nstut.questweft;

import org.junit.Test;
import static org.junit.Assert.*;

public class PickerTest {
    @Test public void itemChoiceRetainsTheSelectedCapabilityFace() {
        assertEquals("minecraft:bread@north", Picker.withSide("minecraft:apple@north", "minecraft:bread"));
        assertEquals("minecraft:bread", Picker.withSide("", "minecraft:bread"));
        assertEquals("minecraft:bread@west", Picker.withSide("@west", "minecraft:bread"));
        assertEquals("minecraft:bread@inside", Picker.withSide("minecraft:stick@inside", "minecraft:bread"));
    }
}

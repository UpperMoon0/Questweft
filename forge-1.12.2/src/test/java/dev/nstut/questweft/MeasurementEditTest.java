package dev.nstut.questweft;

import net.minecraft.nbt.NBTTagCompound;
import org.junit.Test;
import static org.junit.Assert.*;

public class MeasurementEditTest {
    @Test public void loweringTargetCannotPromotePartialWorkAndCompletedMilestonesStayComplete() {
        assertEquals(0, MeasurementTask.progressAfterEdit(80, 100, 10));
        assertEquals(0, MeasurementTask.progressAfterEdit(80, 100, 100));
        assertEquals(0, MeasurementTask.progressAfterEdit(0, 1, 1));
        assertEquals(200, MeasurementTask.progressAfterEdit(100, 100, 200));
        assertEquals(1, MeasurementTask.progressAfterEdit(100, 100, 1));
    }

    @Test public void everyMeasurementTermParticipatesInTheSnapshot() {
        Selection s = new Selection();
        NBTTagCompound base = snapshot(s);
        assertEquals(base, snapshot(new Selection()));
        assertNotEquals(base, MeasurementTask.settings(s, "minecraft:stone", Condition.MINIMUM, 5, 40, 2, 20));
        assertNotEquals(base, MeasurementTask.settings(s, "", Condition.EXACT, 5, 40, 2, 20));
        assertNotEquals(base, MeasurementTask.settings(s, "", Condition.MINIMUM, 6, 40, 2, 20));
        assertNotEquals(base, MeasurementTask.settings(s, "", Condition.MINIMUM, 5, 41, 2, 20));
        assertNotEquals(base, MeasurementTask.settings(s, "", Condition.MINIMUM, 5, 40, 3, 20));
        assertNotEquals(base, MeasurementTask.settings(s, "", Condition.MINIMUM, 5, 40, 2, 19));
        for (String key : new String[]{"scope", "aggregation", "radius", "dimension", "corners"}) {
            NBTTagCompound changed = base.copy();
            switch (key) {
                case "scope": changed.setString(key, "LINKED"); break;
                case "aggregation": changed.setString(key, "HIGHEST"); break;
                case "radius": changed.setInteger(key, 32); break;
                case "dimension": changed.setString(key, "-1"); break;
                default: changed.setString(key, "0 1 2 3 4 5");
            }
            s.read(changed);
            assertNotEquals(key, base, snapshot(s));
        }
        base.setString("title", "Rename");
        s.read(base);
        assertEquals(snapshot(new Selection()), snapshot(s));
    }

    private static NBTTagCompound snapshot(Selection selection) {
        return MeasurementTask.settings(selection, "", Condition.MINIMUM, 5, 40, 2, 20);
    }
}

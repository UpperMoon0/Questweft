package dev.nstut.questweft.api;

import org.junit.Test;
import static org.junit.Assert.*;

public class FluidEvidenceTest {
    @Test public void requireRealForgeNameBeforeReservingAnOperation() {
        for (String invalid : new String[]{null, "", " ", "Water", "water ", "empty", "minecraft:empty",
                "a:", ":water", "mod:water:other", "water@up"}) {
            assertFalse(ResourceEvents.validFluid(invalid, id -> { throw new AssertionError(id); }));
        }
        assertFalse(ResourceEvents.validFluid("absent:oil", id -> false));
        assertTrue(ResourceEvents.validFluid("water", "water"::equals));
        assertTrue(ResourceEvents.validFluid("example:light_oil", "example:light_oil"::equals));
    }
}

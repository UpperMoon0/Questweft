package dev.nstut.questweft;

import net.minecraft.nbt.CompoundNBT;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StoredObjectiveTest {
    @Test void onlyShippedProvidersAreHandled() {
        assertEquals("Create", StoredObjective.provider("questweft_create:milling"));
        assertEquals("AE2", StoredObjective.provider("questweft_ae2:online"));
        assertEquals("Mekanism", StoredObjective.provider("questweft_mekanism:machine_active"));
        assertEquals("Refined Storage", StoredObjective.provider("questweft_refined_storage:controller"));
        for (String id : new String[]{"questweft_ae2_other:online", "other:questweft_create", "questweft:items", "questweft_create:", "custom"})
            assertNull(StoredObjective.provider(id));
    }

    @Test void measurementsRetainTheirMaximumEvenWhenProvidersAreRemoved() {
        CompoundNBT saved = new CompoundNBT();
        saved.putLong("threshold", 5000);
        assertEquals(5000, StoredObjective.maximum(saved));
        saved.putString("comparison", "MAXIMUM");
        assertEquals(1, StoredObjective.maximum(saved));
        saved.putInt("duration", 1200);
        assertEquals(1200, StoredObjective.maximum(saved));
    }

    @Test void operationMaximumIncludesBatchesOrStreakMarker() {
        CompoundNBT saved = new CompoundNBT();
        saved.putLong("count", 90);
        assertEquals(90, StoredObjective.maximum(saved));
        saved.putInt("batches", 4);
        assertEquals(360, StoredObjective.maximum(saved));
        saved.putInt("sustain", 1200);
        assertEquals(1201, StoredObjective.maximum(saved));
    }

    @Test void missingGeneratorHintsAreScopedToTheOptionalModule() {
        for (String id : new String[]{"fission_burn_rate", "fusion_case", "turbine_coils"})
            assertTrue(StoredObjective.restoreTitle("questweft_mekanism:" + id).contains("Mekanism Generators"));
        assertEquals("Restore Mekanism and its Questweft add-on", StoredObjective.restoreTitle("questweft_mekanism:matrix_formed"));
    }
}

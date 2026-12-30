package dev.nstut.questweft;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProcessingFiltersTest {
    private static final String RECIPE = "minecraft:stick", ITEM = "minecraft:stone";

    @Test public void staleChemicalTermsBlockUntilClearedWithoutDroppingOxidizerInput() {
        ProcessingFilters crystal = new ProcessingFilters("questweft_mekanism:chemical_consumption", false);
        assertEquals("Clear unsupported recipe filter", crystal.problem(RECIPE, ITEM, "oxygen"));
        assertEquals("Clear unsupported input filter", crystal.problem("", ITEM, "oxygen"));
        assertEquals("", crystal.problem("", "", "oxygen"));
        ProcessingFilters oxidation = new ProcessingFilters("questweft_mekanism:chemical_production", false);
        assertEquals("Clear unsupported recipe filter", oxidation.problem(RECIPE, ITEM, "oxygen"));
        assertEquals("", oxidation.problem("", ITEM, "oxygen"));
    }

    @Test public void siblingProducersRejectTermsMissingFromTheirEvidence() {
        for (String kind : new String[]{"questweft_ae2:completed_job", "questweft_refined_storage:completed_job",
                "questweft:item_delivery", "questweft:item_throughput", "questweft:hand_in", "questweft:personal_hand_in",
                "questweft:energy_generation", "questweft:energy_consumption", "questweft:efficiency"}) {
            ProcessingFilters filters = new ProcessingFilters(kind, kind.endsWith("hand_in"));
            assertFalse(kind, filters.problem(RECIPE, "", "").isEmpty());
            assertFalse(kind, filters.problem("", ITEM, "").isEmpty());
            boolean power = kind.contains("energy_") || kind.endsWith("efficiency");
            assertEquals(kind, !power, filters.problem("", "", ITEM).isEmpty());
            assertTrue(kind, filters.problem("", "", "").isEmpty());
        }
        for (String kind : new String[]{"questweft_create:cutting", "questweft_mekanism:machine_processing", "questweft_mekanism:factory_processing",
                "questweft_refined_storage:internal_craft", "questweft:chain_production"}) {
            ProcessingFilters filters = new ProcessingFilters(kind, false);
            assertFalse(kind, filters.problem(RECIPE, ITEM, ITEM).isEmpty());
            assertTrue(kind, filters.problem("", ITEM, ITEM).isEmpty());
        }
    }

    @Test public void supportedRecipesAndExternalProvidersRemainUsable() {
        for (String kind : new String[]{"questweft_ae2:assembly", "questweft_ae2:requested_assembly",
                "questweft:item_production", "external:crusher"}) {
            ProcessingFilters filters = new ProcessingFilters(kind, false);
            assertTrue(kind, filters.problem(RECIPE, ITEM, ITEM).isEmpty());
            assertEquals(kind.startsWith("questweft_ae2:"), filters.crafting);
        }
        ProcessingFilters fluid = new ProcessingFilters("questweft:fluid_production", false);
        assertFalse(fluid.problem(RECIPE, ITEM, "water").isEmpty());
        assertTrue(fluid.problem(RECIPE, "", "water").isEmpty());
        assertFalse(new ProcessingFilters("external:payment", true).problem(RECIPE, "", ITEM).isEmpty());
    }
}

package dev.nstut.questweft;

import org.junit.Test;
import static org.junit.Assert.*;

public class EventUnitsTest {
    @Test public void operationCounterCannotImpersonateQuantityEvidence() {
        for (String name : new String[]{"chain_production","fluid_production","item_production","item_delivery",
                "item_throughput","energy_generation","energy_consumption","efficiency"})
            assertFalse(EventUnits.operation("questweft:"+name));
        assertFalse(EventUnits.operation("questweft_mekanism:chemical_production"));
        assertFalse(EventUnits.operation("questweft_mekanism:chemical_consumption"));
        assertFalse(EventUnits.operation("questweft_mekanism:miner_output"));
        assertFalse(EventUnits.valid("questweft_mekanism:miner_output",1,null,true,1,false));
        String infusion = "questweft_mekanism:infusion_consumption";
        assertFalse(EventUnits.operation(infusion));
        assertTrue(EventUnits.valid(infusion, 5, "carbon", true, 0, false));
        assertFalse(EventUnits.valid(infusion, 5, "carbon", false, 0, false));
        assertFalse(new ProcessingFilters(infusion,false).input);
        ProcessingFilters miner = new ProcessingFilters("questweft_mekanism:miner_output", false);
        assertTrue(miner.output && !miner.input && !miner.recipe);
        assertTrue(EventUnits.operation("questweft_create:milling"));
        assertTrue(EventUnits.operation("other:custom"));
    }

    @Test public void onlyAcceptMatchingUnits() {
        assertFalse(EventUnits.valid("questweft:item_throughput",4,null,true,1,false));
        assertTrue(EventUnits.valid("questweft:item_throughput",4,null,true,4,false));
        assertFalse(EventUnits.valid("questweft:energy_generation",4,"water",true,0,false));
        assertFalse(EventUnits.valid("questweft:efficiency",10001,null,true,0,false));
        assertFalse(EventUnits.valid("questweft_mekanism:chemical_consumption",12,"oxygen",false,0,false));
        assertTrue(EventUnits.valid("questweft_mekanism:chemical_production",12,"oxygen",false,0,false));
        assertFalse(EventUnits.valid("questweft_create:milling",5,null,false,5,false));
    }

    @Test public void storageEvidenceHasDistinctChannels() {
        String jobs = "questweft_refined_storage:fluid_jobs";
        String flow = "questweft_refined_storage:fluid_order";
        for (String key : new String[]{jobs, flow}) {
            assertTrue(EventUnits.fluid(key));
            assertFalse(EventUnits.operation(key));
            assertTrue(EventUnits.valid(key,1,"water",true,0,false));
            assertFalse(EventUnits.valid(key,1,null,true,1,false));
            ProcessingFilters filters = new ProcessingFilters(key,false);
            assertTrue(filters.output && !filters.input && !filters.recipe);
        }
        assertFalse(EventUnits.valid(jobs,500,"water",true,0,false));
        assertTrue(EventUnits.valid(flow,500,"water",true,0,false));
        for (String key : new String[]{"questweft_ae2:delivered_items","questweft_ae2:assembled_items",
                "questweft_refined_storage:internal_units"}) {
            assertFalse(EventUnits.operation(key));
            assertTrue(EventUnits.valid(key,8,null,true,8,false));
            assertFalse(EventUnits.valid(key,7,null,true,8,false));
            assertFalse(EventUnits.valid(key,8,"water",true,8,false));
        }
    }
}

package dev.nstut.questweft;

/** Match the evidence supplied by each legacy producer. Preserve stale fields for repair. */
final class ProcessingFilters {
    final boolean recipe, input, output, crafting;

    ProcessingFilters(String kind, boolean exclusive) {
        output = !kind.equals("questweft:efficiency") && !kind.startsWith("questweft:energy_");
        boolean processing = !exclusive && output && !kind.equals("questweft:item_throughput")
                && !kind.equals("questweft:item_delivery");
        // Oxidation supplies its consumed item. Crystallization consumes only gas.
        input = processing && !kind.equals("questweft_mekanism:miner_output")
                && !EventUnits.fluid(kind)
                && !kind.equals("questweft_ae2:delivered_items")
                && !kind.equals("questweft_refined_storage:processing_order")
                && !kind.equals("questweft_mekanism:chemical_consumption")
                && !kind.equals("questweft_mekanism:infusion_consumption")
                && !kind.equals("questweft_ae2:completed_job")
                && !kind.equals("questweft_refined_storage:completed_job");
        crafting = processing && (kind.equals("questweft_ae2:assembly") || kind.equals("questweft_ae2:assembled_items")
                || kind.equals("questweft_ae2:requested_assembly"));
        recipe = crafting || processing && !kind.equals("questweft:chain_production")
                && !kind.startsWith("questweft_mekanism:") && !kind.startsWith("questweft_create:")
                && !kind.startsWith("questweft_ae2:") && !kind.startsWith("questweft_refined_storage:");
    }

    String problem(String recipeId, String item, String result) {
        if (!recipe && !recipeId.isEmpty()) return "Clear unsupported recipe filter";
        if (!input && !item.isEmpty()) return "Clear unsupported input filter";
        if (!output && !result.isEmpty()) return "Clear unsupported output filter";
        return "";
    }
}

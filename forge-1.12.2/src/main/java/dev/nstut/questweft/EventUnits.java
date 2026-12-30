package dev.nstut.questweft;

/** Reject the wrong evidence channel before it can consume an operation token. */
final class EventUnits {
    private EventUnits() {}

    static boolean fluid(String key) {
        return "questweft:fluid_production".equals(key)
                || "questweft_refined_storage:fluid_order".equals(key)
                || "questweft_refined_storage:fluid_jobs".equals(key);
    }

    static boolean operation(String key) {
        switch (key) {
            case "questweft_mekanism:miner_output":
            case "questweft:chain_production":
            case "questweft:fluid_production":
            case "questweft_refined_storage:fluid_jobs":
            case "questweft_refined_storage:fluid_order":
            case "questweft_refined_storage:internal_units":
            case "questweft_ae2:delivered_items":
            case "questweft_ae2:assembled_items":
            case "questweft:item_production":
            case "questweft:item_delivery":
            case "questweft:item_throughput":
            case "questweft:energy_generation":
            case "questweft:energy_consumption":
            case "questweft:efficiency":
            case "questweft_mekanism:chemical_production":
            case "questweft_mekanism:infusion_consumption":
            case "questweft_mekanism:chemical_consumption":
                return false;
            default: return true;
        }
    }

    static boolean valid(String key, long amount, String resource, boolean emptyInput, int items, boolean recipe) {
        if (amount <= 0) return false;
        switch (key) {
            case "questweft_mekanism:miner_output":
            case "questweft:chain_production": return false;
            case "questweft_refined_storage:fluid_jobs":
                if (amount != 1) return false;
                // fall through
            case "questweft_refined_storage:fluid_order":
                if (recipe) return false;
                // fall through
            case "questweft:fluid_production": return resource != null && emptyInput && items == 0;
            case "questweft_mekanism:infusion_consumption":
            case "questweft_mekanism:chemical_consumption":
                if (!emptyInput) return false;
                // fall through
            case "questweft_mekanism:chemical_production":
                return !recipe && items == 0 && resource != null && !resource.trim().isEmpty();
            case "questweft_ae2:delivered_items":
            case "questweft:item_delivery":
            case "questweft:item_throughput":
                if (!emptyInput || recipe) return false;
                // fall through
            case "questweft_refined_storage:internal_units":
                if (recipe) return false;
                // fall through
            case "questweft_ae2:assembled_items":
            case "questweft:item_production": return resource == null && items == amount;
            case "questweft:efficiency":
                if (amount > 10000) return false;
                // fall through
            case "questweft:energy_generation":
            case "questweft:energy_consumption":
                return emptyInput && items == 0 && resource == null && !recipe;
            default: return resource == null && amount == 1;
        }
    }
}

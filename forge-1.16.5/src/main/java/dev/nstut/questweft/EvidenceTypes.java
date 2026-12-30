package dev.nstut.questweft;

/** Units are part of a task's contract. A recipe event is never a quantity measurement. */
final class EvidenceTypes {
    private EvidenceTypes() {}

    static boolean chemical(String key) {
        switch (key) {
            case "questweft_mekanism:chemical_production":
            case "questweft_mekanism:chemical_consumption":
            case "questweft_mekanism:sps_antimatter_produced":
            case "questweft_mekanism:sps_polonium_consumed":
                return true;
            default: return false;
        }
    }

    static String fixedChemical(String key) {
        switch (key) {
            case "questweft_mekanism:sps_polonium_consumed": return "mekanism:polonium";
            case "questweft_mekanism:sps_antimatter_produced": return "mekanism:antimatter";
            default: return "";
        }
    }

    static boolean incompatibleChemical(String key, String output) {
        String fixed = fixedChemical(key);
        return !fixed.isEmpty() && !output.isEmpty() && !fixed.equals(output);
    }

    static boolean quantity(String key) {
        switch (key) {
            case "questweft:chain_production":
            case "questweft:item_production":
            case "questweft:item_throughput":
            case "questweft:item_delivery":
            case "questweft:fluid_production":
            case "questweft:energy_generation":
            case "questweft:energy_consumption":
            case "questweft:efficiency":
            case "questweft_create:fluid_throughput":
            case "questweft_ae2:accepted_output":
            case "questweft_refined_storage:fluid_job":
                return true;
            default: return chemical(key);
        }
    }

    static boolean recipe(String key) {
        if (chemical(key)) return false;
        switch (key) {
            case "questweft:item_throughput":
            case "questweft:item_delivery":
            case "questweft_create:mechanical_crafting":
            case "questweft_create:fluid_throughput":
            case "questweft_create:washing":
            case "questweft_create:smoking":
            case "questweft_create:blasting":
            case "questweft_create:filling":
            case "questweft_create:draining":
                return false;
            default: return true;
        }
    }

    static boolean output(String key) {
        return !key.equals("questweft_create:mixing") && !key.equals("questweft_create:compacting");
    }

    static boolean input(String key) {
        if (chemical(key)) return key.equals("questweft_mekanism:chemical_production");
        switch (key) {
            case "questweft:item_throughput":
            case "questweft:item_delivery":
            case "questweft:fluid_production":
            case "questweft_ae2:accepted_output":
            case "questweft_ae2:completed_job":
            case "questweft_create:mechanical_crafting":
            case "questweft_create:fluid_throughput":
            case "questweft_refined_storage:processing_job":
            case "questweft_refined_storage:completed_job":
            case "questweft_refined_storage:fluid_job":
                return false;
            default: return output(key);
        }
    }

    static boolean unsupported(String key, String recipe, String input) {
        return chemical(key) && (!recipe.isEmpty() ||
                !input.isEmpty() && !key.equals("questweft_mekanism:chemical_production"));
    }
}

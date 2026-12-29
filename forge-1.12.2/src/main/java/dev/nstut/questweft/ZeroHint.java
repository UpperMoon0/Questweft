package dev.nstut.questweft;

/** A measured zero is distinct from an unavailable reading. Avoid guessing its cause. */
final class ZeroHint {
    static String forReading(String id, long reading, long threshold, Condition comparison) {
        if (reading != 0 || threshold <= 0 || comparison == Condition.MAXIMUM || comparison == Condition.INVALID)
            return "";
        switch (id) {
            case "questweft_create:rpm":
            case "questweft_create:turning":
                return "Check rotational power and shaft connections.";
            case "questweft_create:positive_rpm":
            case "questweft_create:negative_rpm":
                return "Check rotational power and direction.";
            case "questweft_create:generator_rpm":
                return "Check the generator's power source.";
            case "questweft_mekanism:machine_active":
                return "Check machine power, recipe inputs and output space.";
            case "questweft_ae2:item_stock":
                return "Add matching items to ME storage.";
            case "questweft_refined_storage:item_stock":
                return "Add matching items to network storage.";
            case "questweft_refined_storage:disks":
                return "Install matching disks in a connected drive.";
            case "questweft:items":
                return "Check the filter and input side.";
            default:
                return "";
        }
    }
}

package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Display a native task editor with a transient quest in an isolated client run. */
@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class EditorFixture {
    private static int ticks, capture;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (capture != 0) {
            if (++capture == 30 || capture == 90) {
                int scale = capture == 30 ? 2 : 3;
                mc.options.guiScale().set(scale);
                mc.resizeDisplay();
            }
            if (capture == 75 || capture == 140) {
                String name = "objective-" + mc.options.guiScale().get() + ".png";
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(),
                        message -> System.out.println("Questweft layout " + message.getString()));
            }
            if (capture == 145) EditorInteraction.showInvalidNumber(mc);
            if (capture == 160) {
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "invalid-number-3.png", mc.getMainRenderTarget(),
                        message -> System.out.println("Questweft numeric error " + message.getString()));
            }
            if (capture == 180) mc.stop();
            return;
        }
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null || ++ticks != 30) return;
        var file = new ClientQuestFile();
        var chapter = new Chapter(10002, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        if (!chapter.getQuests().isEmpty()) throw new AssertionError("Expected blank chapter");
        EditorInteraction.run(chapter);
        checkCatalog(chapter);
        var quest = new Quest(10001, chapter);
        quest.onCreated();
        checkSustained(quest);
        var type = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items"));
        var task = type.createTask(10004, quest);
        CompoundTag config = new CompoundTag();
        config.putLong("threshold", 64);
        config.putString("filter", "minecraft:apple@north");
        config.putInt("duration", 1200);
        config.putInt("grace", 40);
        task.readData(config, net.minecraft.core.RegistryAccess.EMPTY);
        var group = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
        var fields = task.createSubGroup(group);
        task.fillConfigGroup(fields);
        if (fields.getValues().stream().noneMatch(v -> v.getPath().endsWith(".grace")))
            throw new AssertionError("Missing grace period control");
        var value = fields.getValues().stream().filter(v -> v.getPath().endsWith(".threshold"))
                .map(dev.ftb.mods.ftblibrary.config.LongConfig.class::cast).findFirst().orElseThrow();
        value.setCurrentValue(96L);
        group.save(false);
        var check = new CompoundTag();
        task.writeData(check, net.minecraft.core.RegistryAccess.EMPTY);
        if (check.getLong("threshold") != 64) throw new AssertionError("Cancel committed changes");
        var selected = fields.getValues().stream().filter(v -> v.getPath().endsWith(".choose_item"))
                .map(dev.ftb.mods.ftblibrary.config.ItemStackConfig.class::cast).findFirst().orElseThrow();
        selected.setCurrentValue(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD));
        value.setCurrentValue(128L);
        var preview = fields.getValues().stream().filter(v -> v.id.equals("preview"))
                .map(dev.ftb.mods.ftblibrary.config.StringConfig.class::cast).findFirst().orElseThrow();
        var duration = fields.getValues().stream().filter(v -> v.id.equals("duration"))
                .map(dev.ftb.mods.ftblibrary.config.IntConfig.class::cast).findFirst().orElseThrow();
        var sampling = fields.getValues().stream().filter(v -> v.id.equals("sampling"))
                .map(dev.ftb.mods.ftblibrary.config.IntConfig.class::cast).findFirst().orElseThrow();
        if (duration.parse(null, "") || duration.parse(null, "-") || duration.parse(null, "-1") || duration.parse(null, "2147483648")
                || value.parse(null, "128 RPM") || duration.getValue() != 1200 || value.getValue() != 128L)
            throw new AssertionError("Invalid fields accepted or draft lost");
        for (var text : java.util.List.of("", "+", "-", "-1", " 1", "9223372036854775808"))
            if (duration.parse(null, text) || value.parse(null, text)) throw new AssertionError("Accepted " + text);
        if (!duration.parse(duration::setCurrentValue, "010") || duration.getValue() != 10
                || !value.parse(value::setCurrentValue, "010") || value.getValue() != 10L
                || duration.scrollValue(Integer.MAX_VALUE, true).isPresent()
                || value.scrollValue(Long.MAX_VALUE, true).isPresent())
            throw new AssertionError("Decimal parsing or scroll bounds");
        value.setCurrentValue(128L);
        duration.setCurrentValue(0);
        sampling.setCurrentValue(7);
        if (!preview.getStringForGUI("").getString().contains("every 7 ticks"))
            throw new AssertionError("Interval preview");
        duration.setCurrentValue(1200);
        if (Picker.error(fields).isEmpty()) throw new AssertionError("Sparse timed sample");
        sampling.setCurrentValue(0);
        duration.setCurrentValue(0);
        System.out.println("Questweft cadence preview every 7 ticks, sparse timed draft rejected");
        String instant = preview.getStringForGUI("").getString();
        if (!instant.contains("once") || !instant.contains("bread@north") || !instant.contains("128 items"))
            throw new AssertionError("One-time preview " + instant);
        duration.setCurrentValue(1200);
        String sustained = preview.getStringForGUI("").getString();
        if (!sustained.contains("1200 ticks") || sustained.contains("once"))
            throw new AssertionError("Sustained preview " + sustained);
        group.save(true);
        task.writeData(check, net.minecraft.core.RegistryAccess.EMPTY);
        var restored = type.createTask(10005, quest);
        try {
            var path = java.nio.file.Files.createTempFile("questweft-editor-", ".nbt");
            try {
                net.minecraft.nbt.NbtIo.write(check, path);
                restored.readData(java.util.Objects.requireNonNull(net.minecraft.nbt.NbtIo.read(path)),
                        net.minecraft.core.RegistryAccess.EMPTY);
            } finally {
                java.nio.file.Files.deleteIfExists(path);
            }
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        var after = new CompoundTag();
        restored.writeData(after, net.minecraft.core.RegistryAccess.EMPTY);
        if (after.getLong("threshold") != 128 || after.getInt("duration") != 1200
                || after.getInt("grace") != 40
                || !"minecraft:bread@north".equals(after.getString("filter"))) throw new AssertionError("Editor reload failed");
        var info = new dev.ftb.mods.ftblibrary.util.TooltipList();
        preview.addInfo(info);
        if (!restored.getAltTitle().getString().equals(info.getLines().getFirst().getString())
                || !restored.getAltTitle().getString().endsWith(sustained))
            throw new AssertionError("Preview differs from reopened objective");
        System.out.println("Questweft editor cancel, save and reload passed with 40 ticks of grace");
        restored.onEditButtonClicked(mc::stop, restored.getAltTitle());
        if ("1".equals(System.getenv("QUESTWEFT_CAPTURE_EDITOR"))) capture = 1;
    }

    @SuppressWarnings("unchecked")
    private static void checkCatalog(Chapter chapter) {
        var parent = new Quest(10120, chapter);
        parent.onCreated();
        for (String id : java.util.List.of("questweft:hand_in", "questweft:personal_hand_in")) {
            var payment = TaskTypes.TYPES.get(ResourceLocation.parse(id)).createTask(10130, parent);
            var controls = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
            var draft = payment.createSubGroup(controls);
            payment.fillConfigGroup(draft);
            draft.getValues().removeIf(v -> v.getPath().endsWith(".title"));
            var typed = (dev.ftb.mods.ftblibrary.config.StringConfig) draft.getValues().stream().filter(v -> v.getPath().endsWith(".output")).findFirst().orElseThrow();
            var picker = (dev.ftb.mods.ftblibrary.config.ItemStackConfig) draft.getValues().stream().filter(v -> v.getPath().endsWith(".choose_output")).findFirst().orElseThrow();
            for (var bad : java.util.List.of("", "minecraft:air", "bad id", "bread", "absent:test")) {
                typed.setCurrentValue(bad);
                if (Picker.error(controls).isEmpty()) throw new AssertionError("Accepted payment " + bad);
            }
            typed.setCurrentValue("minecraft:bread");
            if (Picker.error(controls).isPresent()) throw new AssertionError("Rejected payment");
            typed.setCurrentValue("minecraft:air");
            picker.setCurrentValue(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD));
            if (Picker.error(controls).isPresent()) throw new AssertionError("Picker must override typed air");
            controls.save(true);
            if (!payment.getAltTitle().getString().contains("minecraft:bread")) throw new AssertionError("Lost selected payment");
            System.out.println("Questweft " + id + " validated effective payment item");
        }
        for (String type : java.util.List.of("internal_craft", "completed_job", "completed_fluid_job")) {
            var storageKey = ResourceLocation.parse("questweft_refined_storage:" + type);
            if (!TaskTypes.TYPES.containsKey(storageKey)) continue;
            var storage = TaskTypes.TYPES.get(storageKey).createTask(10129, parent);
            var legacy = new CompoundTag();
            legacy.putString("recipe", "missing:stale_recipe");
            legacy.putString("input", "minecraft:bread");
            storage.readData(legacy, net.minecraft.core.RegistryAccess.EMPTY);
            var storageGroup = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
            var storageFields = storage.createSubGroup(storageGroup);
            storage.fillConfigGroup(storageFields);
            var shown = storage.getAltTitle().getString();
            if (shown.contains("stale_recipe") || shown.contains("minecraft:bread") != type.equals("internal_craft")
                    || storageFields.getValues().stream().anyMatch(v -> v.getPath().endsWith(".recipe") ||
                        v.getPath().endsWith(".choose_recipe"))) throw new AssertionError("Stale storage terms " + type + " " + shown);
            System.out.println("Questweft storage " + type + " no recipe, stale filter correction passed");
        }
        String smelt = "minecraft:iron_ingot_from_smelting_raw_iron";
        RecipeChoices.labels = java.util.Map.of(smelt, net.minecraft.network.chat.Component.literal("Smelt iron"));
        try {
            var made = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:item_production")).createTask(10128, parent);
            var cfg = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
            var options = made.createSubGroup(cfg);
            made.fillConfigGroup(options);
            options.getValues().removeIf(v -> v.getPath().endsWith(".title"));
            var recipe = (dev.ftb.mods.ftblibrary.config.EnumConfig<String>) options.getValues().stream()
                    .filter(v -> v.getPath().endsWith(".choose_recipe")).findFirst().orElseThrow();
            recipe.setCurrentValue(smelt);
            cfg.save(false);
            if (made.getAltTitle().getString().contains(smelt)) throw new AssertionError("Cancelled recipe");
            recipe.setCurrentValue(smelt);
            cfg.save(true);
            if (!made.getAltTitle().getString().contains(smelt)) throw new AssertionError("Lost selected recipe");
            System.out.println("Questweft recipe choice cancel and save passed");
        } finally {
            RecipeChoices.labels = java.util.Map.of();
        }
        var item = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items")).createTask(10121, parent);
        item.onCreated();
        var other = new Quest(10122, chapter);
        other.onCreated();
        var furnace = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:furnace_lit")).createTask(10123, other);
        furnace.onCreated();
        var goal = new Quest(10124, chapter);
        goal.onCreated();
        var compound = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:compound")).createTask(10125, goal);
        compound.onCreated();
        var group = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
        var fields = compound.createSubGroup(group);
        compound.fillConfigGroup(fields);
        fields.getValues().removeIf(v -> v.getPath().endsWith(".title"));
        var entries = fields.getValues().stream().filter(v -> v.getPath().contains(".member_"))
                .map(v -> (dev.ftb.mods.ftblibrary.config.EnumConfig<String>) v).toList();
        if (entries.size() != 4 || Picker.error(group).isEmpty()) throw new AssertionError("Blank compound accepted");
        entries.get(0).setCurrentValue(item.getCodeString());
        entries.get(1).setCurrentValue(item.getCodeString());
        if (Picker.error(group).isEmpty()) throw new AssertionError("Duplicate task");
        entries.get(1).setCurrentValue(furnace.getCodeString());
        if (Picker.error(group).isPresent()) throw new AssertionError("Distinct members rejected " + Picker.error(group));
        group.save(false);
        if (compound.getMaxProgress() != 1) throw new AssertionError("Compound cancel changed original");
        entries.get(0).setCurrentValue(item.getCodeString());
        entries.get(1).setCurrentValue(furnace.getCodeString());
        group.save(true);
        if (compound.getMaxProgress() != 2) throw new AssertionError("Compound save lost choices");
        System.out.println("Questweft compound catalog rejected blank and duplicate, cancelled, saved two members");
        var key = ResourceLocation.parse("questweft_mekanism:chemical_stock");
        if (dev.nstut.questweft.api.EditorRules.choices(key) != null) {
            var metric = TaskTypes.TYPES.get(key).createTask(10126, parent);
            var controls = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
            var draft = metric.createSubGroup(controls);
            metric.fillConfigGroup(draft);
            draft.getValues().removeIf(v -> v.getPath().endsWith(".title"));
            if (Picker.error(controls).isEmpty()) throw new AssertionError("Blank chemical accepted");
            var pick = (dev.ftb.mods.ftblibrary.config.EnumConfig<String>) draft.getValues().stream().filter(v -> v.getPath().endsWith(".choose_resource")).findFirst().orElseThrow();
            pick.setCurrentValue("mekanism:hydrogen");
            if (Picker.error(controls).isPresent()) throw new AssertionError("Hydrogen rejected");
            controls.save(true);
            if (!metric.getAltTitle().getString().contains("hydrogen")) throw new AssertionError("Missing chemical");
            System.out.println("Questweft chemical selector rejected blank, saved hydrogen");
            for (String resource : java.util.List.of("antimatter", "polonium")) {
                String type = resource.equals("antimatter") ? "sps_antimatter_produced" : "sps_polonium_consumed";
                var task = TaskTypes.TYPES.get(ResourceLocation.parse("questweft_mekanism:" + type)).createTask(10127, parent);
                var legacy = new CompoundTag();
                legacy.putString("recipe", "missing:stale_recipe");
                legacy.putString("input", "minecraft:bread");
                task.readData(legacy, net.minecraft.core.RegistryAccess.EMPTY);
                var corrected = new CompoundTag();
                task.writeData(corrected, net.minecraft.core.RegistryAccess.EMPTY);
                if (!corrected.getString("input").isEmpty() || !corrected.getString("recipe").isEmpty())
                    throw new AssertionError("Stale SPS terms survived");
                var config = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
                var spsFields = task.createSubGroup(config);
                task.fillConfigGroup(spsFields);
                spsFields.getValues().removeIf(v -> v.getPath().endsWith(".title"));
                if (spsFields.getValues().stream().anyMatch(v -> java.util.Set.of("input", "recipe", "choose_input",
                        "choose_output").contains(v.id))) throw new AssertionError("Unexpected SPS item or recipe");
                var choice = (dev.ftb.mods.ftblibrary.config.EnumConfig<String>) spsFields.getValues().stream()
                        .filter(v -> v.getPath().endsWith(".choose_chemical")).findFirst().orElseThrow();
                choice.setCurrentValue("mekanism:" + resource);
                if (Picker.error(config).isPresent()) throw new AssertionError("Valid SPS resource rejected");
                config.save(true);
                if (!task.getAltTitle().getString().contains(resource)) throw new AssertionError("Lost SPS resource");
                System.out.println("Questweft chemical SPS saved " + resource + " without recipe or item fields");
            }
        }
    }

    private static void checkSustained(Quest quest) {
        var type = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:item_production"));
        var task = type.createTask(10006, quest);
        CompoundTag config = new CompoundTag();
        config.putInt("sustain", 0);
        config.putBoolean("consecutive", true);
        config.putString("output", "minecraft:bread");
        config.putInt("window", 1200);
        task.readData(config, net.minecraft.core.RegistryAccess.EMPTY);
        var group = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
        var fields = task.createSubGroup(group);
        task.fillConfigGroup(fields);
        var value = fields.getValues().stream().filter(v -> v.getPath().endsWith(".sustain"))
                .map(dev.ftb.mods.ftblibrary.config.IntConfig.class::cast).findFirst().orElseThrow();
        value.setCurrentValue(200);
        group.save(false);
        var check = new CompoundTag();
        task.writeData(check, net.minecraft.core.RegistryAccess.EMPTY);
        if (check.getInt("sustain") != 0) throw new AssertionError("Cancel committed changes");
        value.setCurrentValue(6000);
        var validator = (Picker.Preview) fields.getValues().stream().filter(v -> v.id.equals("validation"))
                .findFirst().orElseThrow();
        var summary = validator.getStringForGUI("").getString();
        if (!summary.contains("rolling 60 s") || !summary.contains("for 300 s"))
            throw new AssertionError("Stale duration preview " + summary);
        var entered = (dev.ftb.mods.ftblibrary.config.StringConfig) fields.getValues().stream().filter(v -> v.id.equals("input")).findFirst().orElseThrow();
        entered.setCurrentValue("missing:ore");
        if (Picker.error(fields).isEmpty()) throw new AssertionError("Unknown ingredient");
        entered.setCurrentValue("");
        if (Picker.error(fields).isPresent()) throw new AssertionError("Cleared ingredient");
        System.out.println("Questweft converted preview " + summary + " unknown input rejected");
        group.save(true);
        task.writeData(check, net.minecraft.core.RegistryAccess.EMPTY);
        var restored = type.createTask(10007, quest);
        try {
            var path = java.nio.file.Files.createTempFile("questweft-editor-", ".nbt");
            try {
                net.minecraft.nbt.NbtIo.write(check, path);
                restored.readData(java.util.Objects.requireNonNull(net.minecraft.nbt.NbtIo.read(path)),
                        net.minecraft.core.RegistryAccess.EMPTY);
            } finally {
                java.nio.file.Files.deleteIfExists(path);
            }
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        var after = new CompoundTag();
        restored.writeData(after, net.minecraft.core.RegistryAccess.EMPTY);
        if (restored.getMaxProgress() != 6001 || after.getBoolean("consecutive") || after.getInt("window") != 1200)
            throw new AssertionError("Sustained rate reload failed");
        System.out.println("Questweft sustained editor cancel, save and reload passed");
    }
}

package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftblibrary.json5.Json5Util;
import net.minecraft.resources.Identifier;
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
                mc.resizeGui();
            }
            if (capture == 75 || capture == 140) {
                String name = "objective-" + mc.getWindow().getGuiScale() + ".png";
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1,
                        message -> System.out.println("Questweft layout " + message.getString()));
            }
            if (capture == 145) EditorInteraction.showInvalidNumber(mc);
            if (capture == 160) {
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "invalid-number-" + mc.getWindow().getGuiScale() + ".png",
                        mc.getMainRenderTarget(), 1,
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
        var type = TaskTypes.TYPES.get(Identifier.parse("questweft:items"));
        var task = type.create(10004, quest);
        Json5Object config = new Json5Object();
        config.addProperty("threshold", 64);
        config.addProperty("filter", "minecraft:apple@north");
        config.addProperty("duration", 1200);
        config.addProperty("grace", 40);
        task.readData(config, net.minecraft.core.RegistryAccess.EMPTY);
        var group = new dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup("ftbquests");
        var fields = task.createSubGroup(group);
        task.fillConfigGroup(fields);
        // FTB 26 posts the unchanged translation to the server when the title setter runs.
        // This title-screen fixture has no network connection. Keep the task controls only.
        fields.getValues().removeIf(v -> v.getPath().endsWith(".title"));
        if (fields.getValues().stream().noneMatch(v -> v.getPath().endsWith(".grace")))
            throw new AssertionError("Missing grace period control");
        var value = fields.getValues().stream().filter(v -> v.getPath().endsWith(".threshold"))
                .map(dev.ftb.mods.ftblibrary.client.config.editable.EditableLong.class::cast).findFirst().orElseThrow();
        value.updateValue(96L);
        group.save(false);
        var check = new Json5Object();
        task.writeData(check, net.minecraft.core.RegistryAccess.EMPTY);
        if (Json5Util.getLong(check, "threshold").orElseThrow() != 64) throw new AssertionError("Cancel committed changes");
        var selected = fields.getValues().stream().filter(v -> v.getPath().endsWith(".choose_item"))
                .map(dev.ftb.mods.ftblibrary.client.config.editable.EditableItemStack.class::cast).findFirst().orElseThrow();
        // The title screen has no world registry components. Use a local holder without mutating the registry.
        var bread = new net.minecraft.core.Holder.Direct<net.minecraft.world.item.Item>(
                net.minecraft.world.item.Items.BREAD, net.minecraft.core.component.DataComponentMap.EMPTY);
        selected.updateValue(new net.minecraft.world.item.ItemStack(bread, 1));
        value.updateValue(128L);
        var duration = fields.getValues().stream().filter(v -> v.id.equals("duration"))
                .map(dev.ftb.mods.ftblibrary.client.config.editable.EditableInt.class::cast).findFirst().orElseThrow();
        var sampling = fields.getValues().stream().filter(v -> v.id.equals("sampling"))
                .map(dev.ftb.mods.ftblibrary.client.config.editable.EditableInt.class::cast).findFirst().orElseThrow();
        var preview = fields.getValues().stream().filter(v -> v.id.equals("preview"))
                .map(dev.ftb.mods.ftblibrary.client.config.editable.EditableString.class::cast).findFirst().orElseThrow();
        for (var text : java.util.List.of("", "+", "-", "-1", " 1", "9223372036854775808"))
            if (duration.parse(null, text) || value.parse(null, text)) throw new AssertionError("Accepted " + text);
        if (!duration.parse(duration::updateValue, "010") || duration.getValue() != 10
                || !value.parse(value::updateValue, "010") || value.getValue() != 10L
                || duration.scrollValue(Integer.MAX_VALUE, true).isPresent()
                || value.scrollValue(Long.MAX_VALUE, true).isPresent())
            throw new AssertionError("Decimal parsing or scroll bounds");
        value.updateValue(128L);
        duration.updateValue(0);
        sampling.updateValue(7);
        if (!preview.getStringForGUI("").getString().contains("every 7 ticks"))
            throw new AssertionError("Interval preview");
        duration.updateValue(1200);
        if (Picker.error(fields).isEmpty()) throw new AssertionError("Sparse timed sample");
        sampling.updateValue(0);
        duration.updateValue(0);
        System.out.println("Questweft cadence preview every 7 ticks, sparse timed draft rejected");
        String instant = preview.getStringForGUI("").getString();
        if (!instant.contains("once") || !instant.contains("bread@north") || !instant.contains("128 items"))
            throw new AssertionError("One-time preview " + instant);
        duration.updateValue(1200);
        String sustained = preview.getStringForGUI("").getString();
        if (!sustained.contains("1200 ticks") || sustained.contains("once"))
            throw new AssertionError("Sustained preview " + sustained);
        group.save(true);
        task.writeData(check, net.minecraft.core.RegistryAccess.EMPTY);
        var restored = type.create(10005, quest);
        try {
            var path = java.nio.file.Files.createTempFile("questweft-editor-", ".json5");
            try {
                Json5Util.save(path, check);
                restored.readData(java.util.Objects.requireNonNull(Json5Util.load(path)),
                        net.minecraft.core.RegistryAccess.EMPTY);
            } finally {
                java.nio.file.Files.deleteIfExists(path);
            }
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        var after = new Json5Object();
        restored.writeData(after, net.minecraft.core.RegistryAccess.EMPTY);
        if (Json5Util.getLong(after, "threshold").orElseThrow() != 128 || Json5Util.getInt(after, "duration").orElseThrow() != 1200
                || Json5Util.getInt(after, "grace").orElseThrow() != 40
                || !"minecraft:bread@north".equals(Json5Util.getString(after, "filter").orElseThrow())) throw new AssertionError("Editor reload failed");
        if (!restored.getAltTitle().getString().endsWith(sustained)) throw new AssertionError("Reloaded preview");
        System.out.println("Questweft editor cancel, save and reload passed with 40 ticks of grace");
        restored.onEditButtonClicked(mc::stop, restored.getAltTitle());
        if ("1".equals(System.getenv("QUESTWEFT_CAPTURE_EDITOR"))) capture = 1;
    }

    @SuppressWarnings("unchecked")
    private static void checkCatalog(Chapter chapter) {
        var parent = new Quest(10120, chapter);
        parent.onCreated();
        for (String id : java.util.List.of("questweft:hand_in", "questweft:personal_hand_in")) {
            var payment = TaskTypes.TYPES.get(Identifier.parse(id)).create(10130, parent);
            var controls = new dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup("ftbquests");
            var draft = payment.createSubGroup(controls);
            payment.fillConfigGroup(draft);
            draft.getValues().removeIf(v -> v.getPath().endsWith(".title"));
            var typed = (dev.ftb.mods.ftblibrary.client.config.editable.EditableString) draft.getValues().stream().filter(v -> v.getPath().endsWith(".output")).findFirst().orElseThrow();
            var picker = (dev.ftb.mods.ftblibrary.client.config.editable.EditableItemStack) draft.getValues().stream().filter(v -> v.getPath().endsWith(".choose_output")).findFirst().orElseThrow();
            for (var bad : java.util.List.of("", "minecraft:air", "bad id", "bread", "absent:test")) {
                typed.updateValue(bad);
                if (Picker.error(controls).isEmpty()) throw new AssertionError("Accepted payment " + bad);
            }
            typed.updateValue("minecraft:bread");
            if (Picker.error(controls).isPresent()) throw new AssertionError("Rejected payment");
            typed.updateValue("minecraft:air");
            var loaf = new net.minecraft.core.Holder.Direct<net.minecraft.world.item.Item>(
                    net.minecraft.world.item.Items.BREAD, net.minecraft.core.component.DataComponentMap.EMPTY);
            picker.updateValue(new net.minecraft.world.item.ItemStack(loaf, 1));
            if (Picker.error(controls).isPresent()) throw new AssertionError("Picker must override typed air");
            controls.save(true);
            if (!payment.getAltTitle().getString().contains("minecraft:bread")) throw new AssertionError("Lost selected payment");
            System.out.println("Questweft " + id + " validated effective payment item");
        }
        for (String type : java.util.List.of("internal_craft", "completed_job", "completed_fluid_job")) {
            var storageKey = Identifier.parse("questweft_refined_storage:" + type);
            if (!TaskTypes.TYPES.containsKey(storageKey)) continue;
            var storage = TaskTypes.TYPES.get(storageKey).create(10129, parent);
            var legacy = new Json5Object();
            legacy.addProperty("recipe", "missing:stale_recipe");
            legacy.addProperty("input", "minecraft:bread");
            storage.readData(legacy, net.minecraft.core.RegistryAccess.EMPTY);
            var storageGroup = new dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup("ftbquests");
            var storageFields = storage.createSubGroup(storageGroup);
            // FTB FluidStack requires a connected registry on 26.1.2. Check migration alone at title.
            if (!type.equals("completed_fluid_job")) storage.fillConfigGroup(storageFields);
            var shown = storage.getAltTitle().getString();
            if (shown.contains("stale_recipe") || shown.contains("minecraft:bread") != type.equals("internal_craft")
                    || storageFields.getValues().stream().anyMatch(v -> v.getPath().endsWith(".recipe") ||
                        v.getPath().endsWith(".choose_recipe"))) throw new AssertionError("Stale storage terms " + type + " " + shown);
            System.out.println("Questweft storage " + type + " stale filter correction passed");
        }
        String smelt = "minecraft:iron_ingot_from_smelting_raw_iron";
        RecipeChoices.labels = java.util.Map.of(smelt, net.minecraft.network.chat.Component.literal("Smelt iron"));
        try {
            var made = TaskTypes.TYPES.get(Identifier.parse("questweft:item_production")).create(10128, parent);
            var cfg = new dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup("ftbquests");
            var options = made.createSubGroup(cfg);
            made.fillConfigGroup(options);
            options.getValues().removeIf(v -> v.getPath().endsWith(".title"));
            var recipe = (dev.ftb.mods.ftblibrary.client.config.editable.EditableEnum<String>) options.getValues().stream()
                    .filter(v -> v.getPath().endsWith(".choose_recipe")).findFirst().orElseThrow();
            recipe.updateValue(smelt);
            cfg.save(false);
            if (made.getAltTitle().getString().contains(smelt)) throw new AssertionError("Cancelled recipe");
            recipe.updateValue(smelt);
            cfg.save(true);
            if (!made.getAltTitle().getString().contains(smelt)) throw new AssertionError("Lost selected recipe");
            System.out.println("Questweft recipe choice cancel and save passed");
        } finally {
            RecipeChoices.labels = java.util.Map.of();
        }
        var item = TaskTypes.TYPES.get(Identifier.parse("questweft:items")).create(10121, parent);
        item.onCreated();
        var other = new Quest(10122, chapter);
        other.onCreated();
        var furnace = TaskTypes.TYPES.get(Identifier.parse("questweft:furnace_lit")).create(10123, other);
        furnace.onCreated();
        var goal = new Quest(10124, chapter);
        goal.onCreated();
        var compound = TaskTypes.TYPES.get(Identifier.parse("questweft:compound")).create(10125, goal);
        compound.onCreated();
        var group = new dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup("ftbquests");
        var fields = compound.createSubGroup(group);
        compound.fillConfigGroup(fields);
        fields.getValues().removeIf(v -> v.getPath().endsWith(".title"));
        var entries = fields.getValues().stream().filter(v -> v.getPath().contains(".member_"))
                .map(v -> (dev.ftb.mods.ftblibrary.client.config.editable.EditableEnum<String>) v).toList();
        if (entries.size() != 4 || Picker.error(group).isEmpty()) throw new AssertionError("Blank compound accepted");
        entries.get(0).updateValue(item.getCodeString());
        entries.get(1).updateValue(item.getCodeString());
        if (Picker.error(group).isEmpty()) throw new AssertionError("Duplicate task");
        entries.get(1).updateValue(furnace.getCodeString());
        if (Picker.error(group).isPresent()) throw new AssertionError("Distinct members rejected " + Picker.error(group));
        group.save(false);
        if (compound.getMaxProgress() != 1) throw new AssertionError("Compound cancel changed original");
        entries.get(0).updateValue(item.getCodeString());
        entries.get(1).updateValue(furnace.getCodeString());
        group.save(true);
        if (compound.getMaxProgress() != 2) throw new AssertionError("Compound save lost choices");
        System.out.println("Questweft compound catalog rejected blank and duplicate, cancelled, saved two members");

    }

    private static void checkSustained(Quest quest) {
        var type = TaskTypes.TYPES.get(Identifier.parse("questweft:item_production"));
        var task = type.create(10006, quest);
        Json5Object config = new Json5Object();
        config.addProperty("sustain", 0);
        config.addProperty("output", "minecraft:bread");
        config.addProperty("window", 1200);
        task.readData(config, net.minecraft.core.RegistryAccess.EMPTY);
        var group = new dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup("ftbquests");
        var fields = task.createSubGroup(group);
        task.fillConfigGroup(fields);
        // FTB 26 posts the unchanged translation to the server when the title setter runs.
        // This title-screen fixture has no network connection. Keep the task controls only.
        fields.getValues().removeIf(v -> v.getPath().endsWith(".title"));
        var value = fields.getValues().stream().filter(v -> v.getPath().endsWith(".sustain"))
                .map(dev.ftb.mods.ftblibrary.client.config.editable.EditableInt.class::cast).findFirst().orElseThrow();
        value.updateValue(200);
        group.save(false);
        var check = new Json5Object();
        task.writeData(check, net.minecraft.core.RegistryAccess.EMPTY);
        if (Json5Util.getInt(check, "sustain").orElseThrow() != 0) throw new AssertionError("Cancel committed changes");
        value.updateValue(6000);
        var validator = (Picker.Preview) fields.getValues().stream().filter(v -> v.id.equals("validation"))
                .findFirst().orElseThrow();
        var summary = validator.getStringForGUI("").getString();
        if (!summary.contains("rolling 60 s") || !summary.contains("for 300 s"))
            throw new AssertionError("Stale duration preview " + summary);
        var entered = (dev.ftb.mods.ftblibrary.client.config.editable.EditableString) fields.getValues().stream().filter(v -> v.id.equals("input")).findFirst().orElseThrow();
        entered.updateValue("missing:ore");
        if (Picker.error(fields).isEmpty()) throw new AssertionError("Unknown ingredient");
        entered.updateValue("");
        if (Picker.error(fields).isPresent()) throw new AssertionError("Cleared ingredient");
        System.out.println("Questweft converted preview " + summary + " unknown input rejected");
        group.save(true);
        task.writeData(check, net.minecraft.core.RegistryAccess.EMPTY);
        var restored = type.create(10007, quest);
        try {
            var path = java.nio.file.Files.createTempFile("questweft-editor-", ".json5");
            try {
                Json5Util.save(path, check);
                restored.readData(java.util.Objects.requireNonNull(Json5Util.load(path)),
                        net.minecraft.core.RegistryAccess.EMPTY);
            } finally {
                java.nio.file.Files.deleteIfExists(path);
            }
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        var after = new Json5Object();
        restored.writeData(after, net.minecraft.core.RegistryAccess.EMPTY);
        if (restored.getMaxProgress() != 6001 || Json5Util.getInt(after, "window").orElseThrow() != 1200)
            throw new AssertionError("Sustained rate reload failed");
        System.out.println("Questweft sustained editor cancel, save and reload passed");
    }
}

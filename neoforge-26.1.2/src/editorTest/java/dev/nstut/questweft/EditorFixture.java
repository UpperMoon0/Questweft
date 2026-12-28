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
    private static int ticks;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null || ++ticks != 30) return;
        var file = new ClientQuestFile();
        var quest = new Quest(10001, new Chapter(10002, file, new ChapterGroup(10003, file)));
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
        System.out.println("Questweft editor cancel, save and reload passed with 40 ticks of grace");
        restored.onEditButtonClicked(mc::stop, restored.getAltTitle());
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

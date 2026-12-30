package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent.ClientTickEvent;

/** Display a native task editor with a transient quest in an isolated client run. */
@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class EditorFixture {
    private static int ticks, capture;
    @SubscribeEvent public static void tick(ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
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
        task.readData(config);
        var group = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
        var fields = task.createSubGroup(group);
        task.fillConfigGroup(fields);
        if (fields.getValues().stream().noneMatch(v -> v.getPath().endsWith(".grace")))
            throw new AssertionError("Missing grace period control");
        var value = fields.getValues().stream().filter(v -> v.getPath().endsWith(".threshold"))
                .map(dev.ftb.mods.ftblibrary.config.LongConfig.class::cast).findFirst().orElseThrow();
        @SuppressWarnings("unchecked")
        var scope = (dev.ftb.mods.ftblibrary.config.ConfigValue<Selection.Scope>) fields.getValues().stream()
                .filter(v -> v.id.equals("scope")).findFirst().orElseThrow();
        for (var inventory : java.util.List.of(Selection.Scope.PLAYER, Selection.Scope.TEAM)) {
            scope.setCurrentValue(inventory);
            if (Picker.error(group).isEmpty()) throw new AssertionError("Accepted a sided inventory");
        }
        scope.setCurrentValue(Selection.Scope.SINGLE);
        if (Picker.error(group).isPresent()) throw new AssertionError("Rejected a sided block inventory");
        value.setCurrentValue(96L);
        group.save(false);
        var check = new CompoundTag();
        task.writeData(check);
        if (check.getLong("threshold") != 64) throw new AssertionError("Cancel committed changes");
        var selected = fields.getValues().stream().filter(v -> v.getPath().endsWith(".choose_item"))
                .map(dev.ftb.mods.ftblibrary.config.ItemStackConfig.class::cast).findFirst().orElseThrow();
        selected.setCurrentValue(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD));
        value.setCurrentValue(128L);
        var preview = fields.getValues().stream().filter(v -> v.id.equals("preview"))
                .map(dev.ftb.mods.ftblibrary.config.StringConfig.class::cast).findFirst().orElseThrow();
        var duration = fields.getValues().stream().filter(v -> v.id.equals("duration"))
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
        String instant = preview.getStringForGUI("").getString();
        if (!instant.contains("once") || !instant.contains("bread@north") || !instant.contains("128 items"))
            throw new AssertionError("One-time preview " + instant);
        duration.setCurrentValue(1200);
        String sustained = preview.getStringForGUI("").getString();
        if (!sustained.contains("1200 ticks") || sustained.contains("once"))
            throw new AssertionError("Sustained preview " + sustained);
        group.save(true);
        task.writeData(check);
        var restored = type.createTask(10005, quest);
        try {
            var path = java.nio.file.Files.createTempFile("questweft-editor-", ".nbt");
            try {
                net.minecraft.nbt.NbtIo.write(check, path.toFile());
                restored.readData(java.util.Objects.requireNonNull(net.minecraft.nbt.NbtIo.read(path.toFile())));
            } finally {
                java.nio.file.Files.deleteIfExists(path);
            }
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        var after = new CompoundTag();
        restored.writeData(after);
        if (after.getLong("threshold") != 128 || after.getInt("duration") != 1200
                || after.getInt("grace") != 40
                || !"minecraft:bread@north".equals(after.getString("filter"))) throw new AssertionError("Editor reload failed");
        var info = new dev.ftb.mods.ftblibrary.util.TooltipList();
        preview.addInfo(info);
        if (!restored.getAltTitle().getString().equals(info.getLines().get(0).getString())
                || !restored.getAltTitle().getString().endsWith(sustained))
            throw new AssertionError("Preview differs from reopened objective");
        System.out.println("Questweft editor cancel, save and reload passed with 40 ticks of grace");
        restored.onEditButtonClicked(mc::stop);
        if ("1".equals(System.getenv("QUESTWEFT_CAPTURE_EDITOR"))) capture = 1;
    }

    private static void checkSustained(Quest quest) {
        var type = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:item_production"));
        var task = type.createTask(10006, quest);
        CompoundTag config = new CompoundTag();
        config.putInt("sustain", 0);
        config.putBoolean("consecutive", true);
        config.putString("output", "minecraft:bread");
        config.putInt("window", 1200);
        task.readData(config);
        var group = new dev.ftb.mods.ftblibrary.config.ConfigGroup("ftbquests");
        var fields = task.createSubGroup(group);
        task.fillConfigGroup(fields);
        var value = fields.getValues().stream().filter(v -> v.getPath().endsWith(".sustain"))
                .map(dev.ftb.mods.ftblibrary.config.IntConfig.class::cast).findFirst().orElseThrow();
        value.setCurrentValue(200);
        group.save(false);
        var check = new CompoundTag();
        task.writeData(check);
        if (check.getInt("sustain") != 0) throw new AssertionError("Cancel committed changes");
        value.setCurrentValue(6000);
        group.save(true);
        task.writeData(check);
        var restored = type.createTask(10007, quest);
        try {
            var path = java.nio.file.Files.createTempFile("questweft-editor-", ".nbt");
            try {
                net.minecraft.nbt.NbtIo.write(check, path.toFile());
                restored.readData(java.util.Objects.requireNonNull(net.minecraft.nbt.NbtIo.read(path.toFile())));
            } finally {
                java.nio.file.Files.deleteIfExists(path);
            }
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
        var after = new CompoundTag();
        restored.writeData(after);
        if (restored.getMaxProgress() != 6001 || after.getBoolean("consecutive") || after.getInt("window") != 1200)
            throw new AssertionError("Sustained rate reload failed");
        System.out.println("Questweft sustained editor cancel, save and reload passed");
    }
}

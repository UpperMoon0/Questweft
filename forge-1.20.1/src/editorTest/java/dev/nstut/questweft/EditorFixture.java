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
    private static int ticks;
    @SubscribeEvent public static void tick(ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null || ++ticks != 30) return;
        var file = new ClientQuestFile();
        var quest = new Quest(10001, new Chapter(10002, file, new ChapterGroup(10003, file)));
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
        value.setCurrentValue(96L);
        group.save(false);
        var check = new CompoundTag();
        task.writeData(check);
        if (check.getLong("threshold") != 64) throw new AssertionError("Cancel committed changes");
        var selected = fields.getValues().stream().filter(v -> v.getPath().endsWith(".choose_item"))
                .map(dev.ftb.mods.ftblibrary.config.ItemStackConfig.class::cast).findFirst().orElseThrow();
        selected.setCurrentValue(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD));
        value.setCurrentValue(128L);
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
        System.out.println("Questweft editor cancel, save and reload passed with 40 ticks of grace");
        restored.onEditButtonClicked(mc::stop);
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

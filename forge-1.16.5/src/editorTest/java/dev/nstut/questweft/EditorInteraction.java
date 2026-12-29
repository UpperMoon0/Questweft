package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.*;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigFromStringScreen;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigScreen;
import dev.ftb.mods.ftblibrary.config.ui.SelectItemStackScreen;
import dev.ftb.mods.ftblibrary.ui.*;
import dev.ftb.mods.ftblibrary.ui.input.Key;
import dev.ftb.mods.ftblibrary.ui.input.KeyModifiers;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.api.EditorRules;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Exercise FTB's creation callback locally, before the quest tree would send its edit packet. */
final class EditorInteraction {
    private static final Key ENTER = new Key(GLFW.GLFW_KEY_ENTER, 0, 0);

    static void run(Chapter chapter) throws Exception {
        if (!EditorRules.forMetric(new ResourceLocation("example:custom")).problem("a@b@c").isEmpty()
                || !EditorRules.forMetric(new ResourceLocation("questweft:items")).problem("bread@north").isEmpty())
            throw new AssertionError("Shorthand or third-party syntax");
        checkAdvice(new Quest(chapter));
        check(chapter, "questweft:items", "minecraft:bread@invalid", "choose_item", "minecraft:bread");
        check(chapter, "questweft:infrastructure", "minecraft:stone@north", "choose_block", "minecraft:stone");
        if ("1".equals(System.getenv("QUESTWEFT_EDITOR_PACK"))) {
            check(chapter, "questweft_ae2:online", "minecraft:bread", "", "");
            check(chapter, "questweft_refined_storage:disk_percent", "minecraft:bread", "choose_item", "refinedstorage:1k_storage_disk");
            check(chapter, "questweft_create:rpm", "create:millstone@north", "choose_block", "create:millstone");
            check(chapter, "questweft_mekanism:machine_active", "mekanism:basic_smelting_factory@north", "choose_block", "mekanism:basic_smelting_factory");
        }
    }

    private static void checkAdvice(Quest quest) throws Exception {
        MeasurementTask task = (MeasurementTask) TaskType.createTask(quest, "questweft:items");
        Observation.Reply reading = new Observation.Reply(task.id, new UUID(0, 0), Observation.Status.VALUE, 2, 0, 0, 1);
        for (String mode : new String[]{"MINIMUM", "MAXIMUM", "EXACT"}) {
            CompoundNBT tag = new CompoundNBT();
            tag.putLong("threshold", 4);
            tag.putString("comparison", mode);
            task.readData(tag);
            TooltipList tips = new TooltipList();
            task.appendReading(tips, reading);
            if (field(tips, "lines", List.class).size() != (mode.equals("MINIMUM") ? 2 : 1))
                throw new AssertionError("Unexpected advice for " + mode);
        }
        System.out.println("QUESTWEFT_LOW_ADVICE_OK");
    }

    private static void check(Chapter chapter, String metric, String invalid, String picker, String expected) throws Exception {
        TaskType type = TaskTypes.TYPES.get(new ResourceLocation(metric));
        List<Task> created = new ArrayList<>();
        type.getGuiProvider().openCreationGui(() -> {}, new Quest(chapter), created::add);
        EditConfigScreen editor = (EditConfigScreen) screen();
        ConfigGroup group = field(editor, "group", ConfigGroup.class);
        while (group.getValues().stream().noneMatch(v -> "threshold".equals(v.id)))
            group = group.getGroups().iterator().next();
        EditorDraft preview = (EditorDraft) value(group, "preview");
        edit(editor, preview.amount, "33 RPM", "033");
        edit(editor, preview.ticks, "-", "1200");
        StringConfig target = (StringConfig) value(group, "filter");
        edit(editor, target, null, invalid);
        Button save = field(editor, "buttonAccept", Button.class);
        if (metric.equals("questweft:items")) {
            edit(editor, target, null, "absent_provider:bread");
            save.onClicked(MouseButton.LEFT);
            if (!created.isEmpty() || !"questweft.editor.provider".equals(preview.problem())
                    || preview.amount.value != 33L || preview.ticks.value != 1200)
                throw new AssertionError("Unavailable target provider");
            System.out.println("QUESTWEFT_MISSING_RESOURCE_PROVIDER_OK");
            edit(editor, target, null, invalid);
        }
        save.onClicked(MouseButton.LEFT);
        if (!created.isEmpty() || preview.amount.value != 33L || preview.ticks.value != 1200 || preview.problem().isEmpty())
            throw new AssertionError("Invalid draft " + metric);
        edit(editor, target, null, "");
        if (!picker.isEmpty()) {
            value(group, picker).onClicked(MouseButton.LEFT, changed -> editor.openGui());
            SelectItemStackScreen select = (SelectItemStackScreen) screen();
            String name = new ItemStack(Registry.ITEM.get(new ResourceLocation(expected))).getHoverName().getString();
            TextBox search = field(select, "searchBox", TextBox.class);
            for (char c : name.toCharArray()) search.charTyped(c, KeyModifiers.NONE);
            if (!search.getText().equals(name)) throw new AssertionError("Search field " + name);
            // Resolve the native search synchronously instead of waiting for the refresh timer.
            List<Widget> results = select.getItems(search.getText().toLowerCase(Locale.ROOT), field(select, "panelStacks", Panel.class));
            Button hit = (Button) results.stream().filter(w -> w.getTitle().getString().equals(name)).findFirst()
                    .orElseThrow(() -> new AssertionError("No result for " + name));
            hit.onClicked(MouseButton.LEFT);
            field(select, "buttonAccept", Button.class).onClicked(MouseButton.LEFT);
        }
        String terms = preview.fullPreview().getString();
        save.onClicked(MouseButton.LEFT);
        if (created.size() != 1) throw new AssertionError("Callback " + metric + " " + terms);
        CompoundNBT data = new CompoundNBT();
        created.get(0).writeData(data);
        Task copy = TaskType.createTask(new Quest(chapter), metric);
        copy.readData(data);
        if (!expected.equals(data.getString("filter")) || data.getLong("threshold") != 33 || data.getInt("duration") != 1200
                || !copy.getAltTitle().getString().endsWith(terms))
            throw new AssertionError(metric + " " + terms + " " + data);
        if (!"1:00".equals(copy.formatMaxProgress()) || !"0:30".equals(copy.formatProgress(null, 600)))
            throw new AssertionError("Mixed clock and tick units");
        if (metric.endsWith(":online") && !((MeasurementTask) copy).terms(
                Condition.Comparison.MINIMUM, 1, "", 1200).getString().equals(">= 1 network for 1200 ticks"))
            throw new AssertionError("Single network units");
        System.out.println("QUESTWEFT_NATIVE_EDITOR_OK " + metric + " " + terms);
    }

    private static void edit(EditConfigScreen editor, ConfigValue<?> value, String invalid, String valid) throws Exception {
        value.onClicked(MouseButton.LEFT, changed -> editor.openGui());
        EditConfigFromStringScreen<?> overlay = (EditConfigFromStringScreen<?>) screen();
        TextBox box = field(overlay, "textBox", TextBox.class);
        if (invalid != null) {
            box.setText(invalid);
            box.keyPressed(ENTER);
            if (box.isTextValid() || screen() != overlay) throw new AssertionError("Accepted " + invalid);
        }
        box.setText(valid);
        box.keyPressed(ENTER);
        if (screen() != editor) throw new AssertionError("Failed to enter " + valid);
    }

    private static BaseScreen screen() {
        return ((ScreenWrapper) Minecraft.getInstance().screen).getGui();
    }

    private static ConfigValue<?> value(ConfigGroup group, String key) {
        return group.getValues().stream().filter(v -> key.equals(v.id)).findFirst().orElseThrow(AssertionError::new);
    }

    // The 1605 screens do not expose their fields or action buttons.
    private static <T> T field(Object object, String name, Class<T> type) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(object));
    }
}

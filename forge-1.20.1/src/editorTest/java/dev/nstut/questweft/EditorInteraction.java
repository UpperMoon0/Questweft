package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.*;
import dev.ftb.mods.ftblibrary.config.ui.*;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.ui.Button;
import dev.ftb.mods.ftblibrary.ui.TextBox;
import dev.ftb.mods.ftblibrary.ui.ScreenWrapper;
import dev.ftb.mods.ftblibrary.ui.input.Key;
import dev.ftb.mods.ftblibrary.ui.input.KeyModifiers;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.nstut.questweft.api.EditorRules;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.ArrayList;

/** Drive native FTB editors in the transient client chapter, without a server connection. */
final class EditorInteraction {
    private static final Key ACCEPT = new Key(GLFW.GLFW_KEY_ENTER, 0, GLFW.GLFW_MOD_SHIFT);
    private static long nextId = 10100;

    static void run(Chapter chapter) {
        // No player at the title screen, so FTB cannot populate a creative-tab search index.
        // Feed the real selector registry stacks from the loaded pack for this fixture only.
        SelectItemStackScreen.KNOWN_MODES.prependMode(new ResourceSearchMode<ItemStack>() {
            @Override public dev.ftb.mods.ftblibrary.icon.Icon getIcon() { return Icons.COMPASS; }
            @Override public net.minecraft.network.chat.MutableComponent getDisplayName() { return Component.literal("Registry"); }
            @Override public List<SelectableResource<ItemStack>> getAllResources() {
                return BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(s -> !s.isEmpty())
                        .map(SelectableResource::item).toList();
            }
        });
        var custom = EditorRules.forMetric(ResourceLocation.parse("example:custom"));
        var stock = EditorRules.forMetric(ResourceLocation.parse("questweft:items"));
        if (!custom.problem("attribute@custom@text").isEmpty()
                || !stock.problem("bread").isEmpty() || !stock.problem("bread@north").isEmpty()
                || stock.problem("bread@invalid").isEmpty())
            throw new AssertionError("Opaque text or shorthand stock syntax changed");
        System.out.println("Questweft editor opaque text and shorthand stock checks passed");
        checkAdvice(new Quest(0L, chapter));
        check(chapter, "questweft:items", "minecraft:bread@invalid", "choose_item", "minecraft:bread");
        check(chapter, "questweft:infrastructure", "minecraft:stone@north", "choose_block", "minecraft:stone");
        if ("1".equals(System.getenv("QUESTWEFT_EDITOR_PACK"))) {
            check(chapter, "questweft_ae2:online", "minecraft:bread", "", "");
            check(chapter, "questweft_refined_storage:disk_percent", "minecraft:bread", "choose_item", "refinedstorage:1k_storage_disk");
            check(chapter, "questweft_create:rpm", "create:millstone@north", "choose_block", "create:millstone");
            check(chapter, "questweft_mekanism:machine_active", "mekanism:basic_smelting_factory@north", "choose_block", "mekanism:basic_smelting_factory");
        }
    }

    private static void checkAdvice(Quest quest) {
        var task = (MeasurementTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items")).createTask(nextId++, quest);
        var reply = new Observation.Reply(task.id, new java.util.UUID(0, 0), Observation.Status.VALUE, 2, 0, 0);
        for (String mode : List.of("MINIMUM", "MAXIMUM", "EXACT")) {
            var tag = new CompoundTag();
            tag.putLong("threshold", 4);
            tag.putString("comparison", mode);
            task.readData(tag);
            var tips = new TooltipList();
            task.appendReading(tips, reply);
            if (tips.getLines().size() != (mode.equals("MINIMUM") ? 2 : 1))
                throw new AssertionError("Unexpected " + mode + " tooltip: " + tips.getLines());
        }
        System.out.println("Questweft editor low advice only for MINIMUM");
    }

    private static void check(Chapter chapter, String metric, String invalid, String picker, String expected) {
        if (!chapter.getQuests().isEmpty()) throw new AssertionError("Expected blank chapter");
        var type = TaskTypes.TYPES.get(ResourceLocation.parse(metric));
        var created = new ArrayList<Task>();
        // QuestPanel uses an ID-zero quest and sends the callback's task to the server.
        // Supply an offline return screen and capture the callback before network dispatch.
        var parent = new EditConfigScreen(new ConfigGroup("ftbquests"));
        type.getGuiProvider().openCreationGui(parent, new Quest(0L, chapter), created::add);
        var editor = (EditConfigScreen) ((ScreenWrapper) Minecraft.getInstance().screen).getGui();
        var fields = draft(editor);
        var amount = (LongConfig) field(fields, "threshold");
        var duration = (IntConfig) field(fields, "duration");
        edit(editor, amount, "33 RPM", "033");
        edit(editor, duration, "-", "1200");
        var filter = (StringConfig) field(fields, "filter");
        edit(editor, filter, null, invalid);
        if (!editor.keyPressed(ACCEPT)
                || !(Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.ConfirmScreen error)
                || !created.isEmpty()
                || amount.getValue() != 33L || duration.getValue() != 1200)
            throw new AssertionError("Invalid draft not intercepted: " + metric);
        if (!error.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)
                || ((ScreenWrapper) Minecraft.getInstance().screen).getGui() != editor
                || amount.getValue() != 33L || duration.getValue() != 1200)
            throw new AssertionError("Invalid draft did not reopen intact: " + metric);
        edit(editor, filter, null, "");
        if (!picker.isEmpty()) {
            var select = (ItemStackConfig) field(fields, picker);
            var id = ResourceLocation.parse(expected);
            var stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
            select.onClicked(editor, MouseButton.LEFT, changed -> editor.openGui());
            var screen = (SelectItemStackScreen) ((ScreenWrapper) Minecraft.getInstance().screen).getGui();
            String search = stack.getHoverName().getString();
            for (char c : search.toCharArray())
                if (!screen.charTyped(c, KeyModifiers.NONE)) throw new AssertionError("Search input failed");
            screen.keyPressed(new Key(GLFW.GLFW_KEY_ENTER, 0, 0)); // leave search field
            // Resolve on this thread instead of waiting on the asynchronous refresh timer.
            var results = screen.makeResourceWidgets(search);
            var button = results.stream().map(Button.class::cast)
                    .filter(b -> b.getTitle().getString().equals(stack.getHoverName().getString()))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing search result " + id));
            button.onClicked(MouseButton.LEFT);
            if (!screen.keyPressed(ACCEPT) || !select.getValue().is(stack.getItem()))
                throw new AssertionError("Selection failed " + id);
        }
        var preview = (StringConfig) field(fields, "preview");
        String text = preview.getStringForGUI("").getString();
        if (!text.contains("1200 ticks")) throw new AssertionError("Missing sustained duration: " + text);
        if (!editor.keyPressed(ACCEPT) || created.size() != 1) throw new AssertionError("Save failed " + metric);
        var saved = new CompoundTag();
        created.get(0).writeData(saved);
        if (saved.getLong("threshold") != 33 || !expected.equals(saved.getString("filter"))
                || saved.getInt("duration") != 1200) throw new AssertionError("Wrong committed values: " + saved);
        var reopened = type.createTask(nextId++, new Quest(0L, chapter));
        reopened.readData(saved);
        String title = reopened.getAltTitle().getString();
        if (!title.endsWith(text)) throw new AssertionError("Reload mismatch: " + title + " vs " + text);
        System.out.println("Questweft creation " + metric + " rejected " + invalid + ", callback=1, reopened " + title);
    }

    private static void edit(EditConfigScreen editor, ConfigFromString<?> field, String invalid, String valid) {
        field.onClicked(editor, MouseButton.LEFT, changed -> {});
        var input = topModal(editor).getWidgets().stream()
                .filter(TextBox.class::isInstance).map(TextBox.class::cast).findFirst().orElseThrow();
        var enter = new Key(GLFW.GLFW_KEY_ENTER, 0, 0);
        if (invalid != null) {
            input.setText(invalid);
            input.keyPressed(enter);
            if (!editor.anyModalPanelOpen() || input.isTextValid()) throw new AssertionError("Accepted " + invalid);
        }
        input.setText(valid);
        input.keyPressed(enter);
        if (editor.anyModalPanelOpen()) throw new AssertionError("Failed to apply " + valid);
    }

    // FTB Library 2001.2.13 exposes push/pop but no accessor for the active text input.
    private static dev.ftb.mods.ftblibrary.ui.ModalPanel topModal(EditConfigScreen editor) {
        try {
            var panels = dev.ftb.mods.ftblibrary.ui.BaseScreen.class.getDeclaredField("modalPanels");
            panels.setAccessible(true);
            return (dev.ftb.mods.ftblibrary.ui.ModalPanel) ((java.util.Deque<?>) panels.get(editor)).getFirst();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Unexpected FTB modal layout", e);
        }
    }

    // FTB exposes neither the screen's ConfigGroup nor a public field lookup on its entry buttons.
    private static ConfigGroup draft(EditConfigScreen screen) {
        try {
            var group = EditConfigScreen.class.getDeclaredField("group");
            group.setAccessible(true);
            // Task.createSubGroup nests task / namespace / metric.
            var fields = (ConfigGroup) group.get(screen);
            while (fields.getValues().stream().noneMatch(v -> v.id.equals("threshold"))) {
                if (fields.getSubgroups().size() != 1) throw new AssertionError("Expected a single task draft");
                fields = fields.getSubgroups().iterator().next();
            }
            return fields;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Unexpected FTB editor layout", e);
        }
    }

    private static ConfigValue<?> field(ConfigGroup group, String key) {
        return group.getValues().stream().filter(v -> key.equals(v.id)).findFirst().orElseThrow();
    }
}

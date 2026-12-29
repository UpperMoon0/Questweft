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

    static void run(Chapter chapter) { run(chapter, task -> {}); }

    static void run(Chapter chapter, java.util.function.Consumer<Task> submit) {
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
        checkRates(new Quest(0L, chapter));
        check(submit, chapter, "questweft:items", "minecraft:bread@invalid", "choose_item", "minecraft:bread");
        check(submit, chapter, "questweft:infrastructure", "minecraft:stone", "choose_block", "minecraft:barrel");
        if ("1".equals(System.getenv("QUESTWEFT_EDITOR_PACK"))) {
            check(submit, chapter, "questweft_ae2:online", "minecraft:bread", "", "");
            check(submit, chapter, "questweft_refined_storage:online", "minecraft:bread", "", "");
            check(submit, chapter, "questweft_refined_storage:disk_percent", "minecraft:bread", "choose_item", "refinedstorage:1k_storage_disk");
            check(submit, chapter, "questweft_create:rpm", "create:millstone@north", "choose_block", "create:millstone");
            check(submit, chapter, "questweft_mekanism:machine_active", "mekanism:basic_smelting_factory@north", "choose_block", "mekanism:basic_smelting_factory");
        }
    }

    private static void expect(ConfigGroup group, String key) {
        var error = Picker.error(group).map(Component::getString).orElse("");
        var expected = key.isEmpty() ? "" : Component.translatable("questweft.editor." + key).getString();
        if (!error.equals(expected)) throw new AssertionError("Expected " + expected + ", got " + error);
    }

    private static void checkRates(Quest quest) {
        var task = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:item_production")).createTask(nextId++, quest);
        var fields = task.createSubGroup(new ConfigGroup("ftbquests"));
        task.fillConfigGroup(fields);
        ((BooleanConfig) field(fields, "best")).setCurrentValue(true);
        expect(fields, "invalid_interval");
        ((IntConfig) field(fields, "window")).setCurrentValue(20);
        expect(fields, "");
        ((IntConfig) field(fields, "sustain")).setCurrentValue(100);
        expect(fields, "invalid_interval");
        ((IntConfig) field(fields, "sustain")).setCurrentValue(0);
        ((BooleanConfig) field(fields, "consecutive")).setCurrentValue(true);
        expect(fields, "invalid_interval");
        ((BooleanConfig) field(fields, "best")).setCurrentValue(false);
        ((IntConfig) field(fields, "batches")).setCurrentValue(2);
        ((LongConfig) field(fields, "count")).setCurrentValue(Long.MAX_VALUE);
        expect(fields, "bad_total");
        ((LongConfig) field(fields, "count")).setCurrentValue(Long.MAX_VALUE / 2);
        expect(fields, "");
        System.out.println("Questweft editor blocked incompatible best modes and overflowing batch total");
    }

    @SuppressWarnings("unchecked")
    private static void checkScope(ConfigGroup fields, StringConfig filter, boolean flag) {
        var scope = (ConfigValue<Selection.Scope>) field(fields, "scope");
        var aggregation = (ConfigValue<Selection.Aggregate>) field(fields, "aggregation");
        var dim = (StringConfig) field(fields, "dimension");
        var corners = (StringConfig) field(fields, "corners");
        if (flag) {
            expect(fields, "flag");
            scope.setCurrentValue(Selection.Scope.LINKED);
            expect(fields, "");
            aggregation.setCurrentValue(Selection.Aggregate.HIGHEST);
            expect(fields, "flag");
            aggregation.setCurrentValue(Selection.Aggregate.SUM);
        } else {
            filter.setCurrentValue("bread@north");
            for (var selected : List.of(Selection.Scope.PLAYER, Selection.Scope.TEAM)) {
                scope.setCurrentValue(selected);
                expect(fields, "inventory_side");
            }
            filter.setCurrentValue("bread");
            expect(fields, "");
            scope.setCurrentValue(Selection.Scope.DIMENSION);
            expect(fields, "bad_dimension");
            dim.setCurrentValue("overworld");
            expect(fields, "bad_dimension");
            dim.setCurrentValue("minecraft:overworld");
            expect(fields, "");
            scope.setCurrentValue(Selection.Scope.AREA);
            expect(fields, "bad_corners");
            corners.setCurrentValue("0 1 2 3 4 2147483648");
            expect(fields, "bad_corners");
            corners.setCurrentValue("-5, 1, 2, 3, 4, 5");
            expect(fields, "");
            dim.setCurrentValue("");
            expect(fields, "bad_dimension");
            corners.setCurrentValue("");
            filter.setCurrentValue("");
            System.out.println("Questweft editor checked PLAYER/TEAM faces, DIMENSION ID and AREA coordinates");
        }
        scope.setCurrentValue(Selection.Scope.SINGLE);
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

    private static void check(java.util.function.Consumer<Task> submit, Chapter chapter, String metric, String invalid, String picker, String expected) {
        if (!chapter.getQuests().isEmpty()) throw new AssertionError("Expected blank chapter");
        var type = TaskTypes.TYPES.get(ResourceLocation.parse(metric));
        var created = new ArrayList<Task>();
        // QuestPanel uses an ID-zero quest and sends the callback's task to the server.
        // Supply an offline return screen and capture the callback before network dispatch.
        var parent = new EditConfigScreen(new ConfigGroup("ftbquests"));
        type.getGuiProvider().openCreationGui(parent, new Quest(0L, chapter), task -> {
            created.add(task);
            submit.accept(task);
        });
        var editor = (EditConfigScreen) ((ScreenWrapper) Minecraft.getInstance().screen).getGui();
        var fields = draft(editor);
        var amount = (LongConfig) field(fields, "threshold");
        var duration = (IntConfig) field(fields, "duration");
        edit(editor, amount, "33 RPM", "033");
        edit(editor, duration, "-", "1200");
        var filter = (StringConfig) field(fields, "filter");
        boolean flag = switch (metric) {
            case "questweft:infrastructure", "questweft_ae2:online", "questweft_refined_storage:online",
                 "questweft_mekanism:machine_active" -> true;
            default -> false;
        };
        if (flag || metric.equals("questweft:items")) checkScope(fields, filter, flag);
        if (metric.equals("questweft:items")) {
            edit(editor, (IntConfig) field(fields, "grace"), null, "100");
            edit(editor, filter, null, "absent_provider:bread");
            expect(fields, "missing_resource");
            reject(editor, created, metric, amount, 33L, duration);
            if (!filter.getValue().equals("absent_provider:bread"))
                throw new AssertionError("Missing provider did not preserve the draft");
            System.out.println("Questweft missing provider rejected and draft preserved");
        }
        if (flag) {
            reject(editor, created, metric, amount, 33L, duration);
            edit(editor, amount, "9223372036854775808", "1");
            System.out.println("Questweft editor " + metric + " rejected single threshold 33 and accepted linked sum");
        }
        long threshold = flag ? 1L : 33L;
        edit(editor, filter, null, invalid);
        reject(editor, created, metric, amount, threshold, duration);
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
        if (metric.endsWith(":online") && !text.contains("1 network for 1200 ticks"))
            throw new AssertionError("Singular network preview: " + text);
        if (!text.contains("1200 ticks")) throw new AssertionError("Missing sustained duration: " + text);
        if (!editor.keyPressed(ACCEPT) || created.size() != 1) throw new AssertionError("Save failed " + metric);
        var saved = new CompoundTag();
        created.get(0).writeData(saved);
        if (saved.getLong("threshold") != threshold || !expected.equals(saved.getString("filter"))
                || saved.getInt("duration") != 1200) throw new AssertionError("Wrong committed values: " + saved);
        var reopened = type.createTask(nextId++, new Quest(0L, chapter));
        reopened.readData(saved);
        if (!"1:00".equals(reopened.formatMaxProgress()) || !"0:30".equals(reopened.formatProgress(null, 600)))
            throw new AssertionError("Mixed clock and tick units");
        String title = reopened.getAltTitle().getString();
        if (!title.endsWith(text)) throw new AssertionError("Reload mismatch: " + title + " vs " + text);
        if (metric.equals("questweft:items") && System.getenv("QUESTWEFT_DRAFT") != null) {
            if (saved.getInt("grace") != 100) throw new AssertionError("Grace lost during correction");
            var destination = java.nio.file.Path.of(System.getenv("QUESTWEFT_DRAFT"));
            try {
                java.nio.file.Files.createDirectories(destination);
                net.minecraft.nbt.NbtIo.writeCompressed(saved, destination.resolve("stock.nbt").toFile());
                java.nio.file.Files.writeString(destination.resolve("stock.txt"), title);
            } catch (java.io.IOException error) {
                throw new java.io.UncheckedIOException(error);
            }
        }
        System.out.println("Questweft creation " + metric + " rejected " + invalid + ", callback=1, reopened " + title);
    }

    // FTB Library 2001 uses a separate confirmation screen and reopens the original editor on Escape.
    private static void reject(EditConfigScreen editor, List<Task> created, String metric, LongConfig amount,
                               long threshold, IntConfig duration) {
        if (!editor.keyPressed(ACCEPT)
                || !(Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.ConfirmScreen error)
                || !created.isEmpty() || amount.getValue() != threshold || duration.getValue() != 1200)
            throw new AssertionError("Invalid draft not intercepted: " + metric);
        if (!error.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)
                || ((ScreenWrapper) Minecraft.getInstance().screen).getGui() != editor
                || amount.getValue() != threshold || duration.getValue() != 1200)
            throw new AssertionError("Invalid draft did not reopen intact: " + metric);
    }

    static void showInvalidNumber(Minecraft mc) {
        var editor = (EditConfigScreen) ((ScreenWrapper) mc.screen).getGui();
        var amount = (LongConfig) field(draft(editor), "threshold");
        amount.onClicked(editor, MouseButton.LEFT, changed -> {});
        var overlay = (Picker.NumericOverlay<?>) topModal(editor);
        overlay.setPos((editor.getWidth() - overlay.getWidth()) / 2, (editor.getHeight() - overlay.getHeight()) / 2);
        var input = overlay.getWidgets().stream().filter(TextBox.class::isInstance)
                .map(TextBox.class::cast).findFirst().orElseThrow();
        input.setText("33 RPM");
        if (!overlay.invalid()) throw new AssertionError("Numeric overlay accepted units");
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
            if (!(topModal(editor) instanceof Picker.NumericOverlay<?> overlay) || !overlay.invalid())
                throw new AssertionError("Missing numeric error on " + field.id);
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

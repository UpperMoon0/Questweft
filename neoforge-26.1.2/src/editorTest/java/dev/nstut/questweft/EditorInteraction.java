package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.client.config.editable.*;
import dev.ftb.mods.ftblibrary.client.config.gui.EditConfigScreen;
import dev.ftb.mods.ftblibrary.client.config.gui.resource.*;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.client.gui.widget.Button;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.util.SearchTerms;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftblibrary.client.gui.widget.TextBox;
import dev.ftb.mods.ftblibrary.client.gui.widget.ScreenWrapper;
import dev.ftb.mods.ftblibrary.client.gui.input.Key;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.nstut.questweft.api.EditorRules;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftblibrary.json5.Json5Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.ArrayList;

/** Drive native FTB editors in the transient client chapter, without a server connection. */
final class EditorInteraction {
    private static final Key ACCEPT = new Key(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, GLFW.GLFW_MOD_SHIFT));
    private static long nextId = 10100;

    static void run(Chapter chapter) {
        // No player at the title screen, so FTB cannot populate a creative-tab search index.
        // Feed the real selector registry stacks from the loaded pack for this fixture only.
        SelectItemStackScreen.KNOWN_MODES.prependMode(new ResourceSearchMode.SearchMode<ItemStack>(
                Component.literal("Registry"), () -> Icons.COMPASS) {
            @Override public List<SelectableResource<ItemStack>> getAllResources() {
                return List.of("minecraft:bread", "minecraft:barrel", "minecraft:stone", "refinedstorage:1k_storage_disk")
                        .stream().map(Identifier::parse).filter(BuiltInRegistries.ITEM::containsKey)
                        .map(BuiltInRegistries.ITEM::getValue).map(EditorInteraction::stack)
                        .map(SelectableResource::item).toList();
            }
        });
        var custom = EditorRules.forMetric(Identifier.parse("example:custom"));
        var stock = EditorRules.forMetric(Identifier.parse("questweft:items"));
        var infrastructure = EditorRules.forMetric(Identifier.parse("questweft:infrastructure"));
        if (!infrastructure.problem("minecraft:barrel@north").equals("questweft.editor.unsided")
                || !infrastructure.problem("minecraft:stone").equals("questweft.editor.infrastructure"))
            throw new AssertionError("Infrastructure must reject sides and non-machine blocks");
        if (!custom.problem("attribute@custom@text").isEmpty()
                || !stock.problem("bread").isEmpty() || !stock.problem("bread@north").isEmpty()
                || stock.problem("bread@invalid").isEmpty())
            throw new AssertionError("Opaque text or shorthand stock syntax changed");
        System.out.println("Questweft editor opaque text and shorthand stock checks passed");
        checkAdvice(new Quest(0L, chapter));
        checkRates(new Quest(0L, chapter));
        check(chapter, "questweft:items", "minecraft:bread@invalid", "choose_item", "minecraft:bread");
        check(chapter, "questweft:infrastructure", "minecraft:stone", "choose_block", "minecraft:barrel");
        if ("1".equals(System.getenv("QUESTWEFT_EDITOR_PACK"))) {
            var disk = EditorRules.forMetric(Identifier.parse("questweft_refined_storage:disk_percent"));
            if (!disk.problem("refinedstorage:1k_storage_disk@north").equals("questweft.editor.unsided")
                    || !disk.problem("minecraft:bread").equals("questweft.editor.disk"))
                throw new AssertionError("Disk filter validation");
            check(chapter, "questweft_refined_storage:online", "minecraft:bread", "", "");
            check(chapter, "questweft_refined_storage:disk_percent", "minecraft:bread", "choose_item", "refinedstorage:1k_storage_disk");
        }
    }

    // The title screen has no server registry components. Bind translated item names
    // on local holders only, without changing a registry or the loaded pack.
    private static ItemStack stack(net.minecraft.world.item.Item item) {
        var data = net.minecraft.core.component.DataComponentMap.builder()
                .set(net.minecraft.core.component.DataComponents.ITEM_NAME, Component.translatable(item.getDescriptionId()))
                .build();
        return new ItemStack(new net.minecraft.core.Holder.Direct<>(item, data), 1);
    }

    private static void expect(EditableConfigGroup group, String key) {
        var error = Picker.error(group).map(Component::getString).orElse("");
        var expected = key.isEmpty() ? "" : Component.translatable("questweft.editor." + key).getString();
        if (!error.equals(expected)) throw new AssertionError("Expected " + expected + ", got " + error);
    }

    private static void checkRates(Quest quest) {
        var task = TaskTypes.TYPES.get(Identifier.parse("questweft:item_production")).create(nextId++, quest);
        var fields = task.createSubGroup(new EditableConfigGroup("ftbquests"));
        task.fillConfigGroup(fields);
        ((EditableBoolean) field(fields, "best")).updateValue(true);
        expect(fields, "invalid_interval");
        ((EditableInt) field(fields, "window")).updateValue(20);
        expect(fields, "");
        ((EditableInt) field(fields, "sustain")).updateValue(100);
        expect(fields, "invalid_interval");
        ((EditableInt) field(fields, "sustain")).updateValue(0);
        ((EditableBoolean) field(fields, "consecutive")).updateValue(true);
        expect(fields, "invalid_interval");
        ((EditableBoolean) field(fields, "best")).updateValue(false);
        ((EditableInt) field(fields, "batches")).updateValue(2);
        ((EditableLong) field(fields, "count")).updateValue(Long.MAX_VALUE);
        expect(fields, "bad_total");
        ((EditableLong) field(fields, "count")).updateValue(Long.MAX_VALUE / 2);
        expect(fields, "");
        System.out.println("Questweft editor blocked incompatible best modes and overflowing batch total");
    }

    @SuppressWarnings("unchecked")
    private static void checkScope(EditableConfigGroup fields, EditableString filter, boolean flag) {
        var scope = (EditableConfigValue<Selection.Scope>) field(fields, "scope");
        var aggregation = (EditableConfigValue<Selection.Aggregate>) field(fields, "aggregation");
        var dim = (EditableString) field(fields, "dimension");
        var corners = (EditableString) field(fields, "corners");
        if (flag) {
            expect(fields, "flag");
            scope.updateValue(Selection.Scope.LINKED);
            expect(fields, "");
            aggregation.updateValue(Selection.Aggregate.HIGHEST);
            expect(fields, "flag");
            aggregation.updateValue(Selection.Aggregate.SUM);
        } else {
            filter.updateValue("bread@north");
            for (var selected : List.of(Selection.Scope.PLAYER, Selection.Scope.TEAM)) {
                scope.updateValue(selected);
                expect(fields, "inventory_side");
            }
            filter.updateValue("bread");
            expect(fields, "");
            scope.updateValue(Selection.Scope.DIMENSION);
            expect(fields, "bad_dimension");
            dim.updateValue("overworld");
            expect(fields, "bad_dimension");
            dim.updateValue("minecraft:overworld");
            expect(fields, "");
            scope.updateValue(Selection.Scope.AREA);
            expect(fields, "bad_corners");
            corners.updateValue("0 1 2 3 4 2147483648");
            expect(fields, "bad_corners");
            corners.updateValue("-5, 1, 2, 3, 4, 5");
            expect(fields, "");
            dim.updateValue("");
            expect(fields, "bad_dimension");
            corners.updateValue("");
            filter.updateValue("");
            System.out.println("Questweft editor checked PLAYER/TEAM faces, DIMENSION ID and AREA coordinates");
        }
        scope.updateValue(Selection.Scope.SINGLE);
    }

    private static void checkAdvice(Quest quest) {
        var task = (MeasurementTask) TaskTypes.TYPES.get(Identifier.parse("questweft:items")).create(nextId++, quest);
        var reply = new Observation.Reply(task.id, new java.util.UUID(0, 0), Observation.Status.VALUE, 2, 0, 0);
        for (String mode : List.of("MINIMUM", "MAXIMUM", "EXACT")) {
            var tag = new Json5Object();
            tag.addProperty("threshold", 4);
            tag.addProperty("comparison", mode);
            task.readData(tag, RegistryAccess.EMPTY);
            var tips = new TooltipList();
            task.appendReading(tips, reply);
            if (tips.getLines().size() != (mode.equals("MINIMUM") ? 2 : 1))
                throw new AssertionError("Unexpected " + mode + " tooltip: " + tips.getLines());
        }
        System.out.println("Questweft editor low advice only for MINIMUM");
    }

    private static void check(Chapter chapter, String metric, String invalid, String picker, String expected) {
        if (!chapter.getQuests().isEmpty()) throw new AssertionError("Expected blank chapter");
        var type = TaskTypes.TYPES.get(Identifier.parse(metric));
        var created = new ArrayList<Task>();
        // QuestPanel uses an ID-zero quest and sends the callback's task to the server.
        // Supply an offline return screen and capture the callback before network dispatch.
        var parent = new EditConfigScreen(new EditableConfigGroup("ftbquests"));
        type.getGuiProviderOrThrow().openCreationGui(parent, new Quest(0L, chapter), created::add);
        var editor = (EditConfigScreen) ((ScreenWrapper) Minecraft.getInstance().screen).getGui();
        var fields = draft(editor);
        // FTB posts the title translation via a server packet, even when unchanged.
        fields.getValues().removeIf(v -> v.getPath().endsWith(".title"));
        var amount = (EditableLong) field(fields, "threshold");
        var duration = (EditableInt) field(fields, "duration");
        boolean flag = EditorRules.isFlag(Identifier.parse(metric));
        edit(editor, amount, "33 RPM", "033");
        edit(editor, duration, "-", "1200");
        var filter = (EditableString) field(fields, "filter");
        if (flag || metric.equals("questweft:items")) checkScope(fields, filter, flag);
        if (metric.equals("questweft:items")) {
            edit(editor, filter, null, "absent_provider:bread");
            expect(fields, "missing_resource");
            if (!editor.keyPressed(ACCEPT) || !editor.anyModalPanelOpen() || !created.isEmpty()
                    || !filter.getValue().equals("absent_provider:bread") || amount.getValue() != 33L
                    || duration.getValue() != 1200) throw new AssertionError("Lost draft for missing resource");
            editor.popModalPanel();
            System.out.println("Questweft editor rejected absent_provider:bread and retained filter, target and duration");
        }
        if (flag) {
            if (!editor.keyPressed(ACCEPT) || !editor.anyModalPanelOpen() || !created.isEmpty())
                throw new AssertionError("Accepted single-source flag threshold 33 for " + metric);
            editor.popModalPanel();
            edit(editor, amount, "9223372036854775808", "1");
            System.out.println("Questweft editor " + metric + " rejected single threshold 33 and accepted linked sum");
        }
        long threshold = flag ? 1L : 33L;
        edit(editor, filter, null, invalid);
        if (!editor.keyPressed(ACCEPT) || !editor.anyModalPanelOpen() || !created.isEmpty()
                || amount.getValue() != threshold || duration.getValue() != 1200)
            throw new AssertionError("Invalid draft not intercepted: " + metric);
        editor.popModalPanel();
        edit(editor, filter, null, "");
        if (!picker.isEmpty()) {
            var select = (EditableItemStack) field(fields, picker);
            var id = Identifier.parse(expected);
            var stack = stack(BuiltInRegistries.ITEM.getValue(id));
            // At the title screen FTB's empty search button tries to read the world-bound
            // AirItem name. Exclude only that button, leaving real items on the native path.
            new SelectItemStackScreen(select, changed -> editor.openGui()) {
                @Override protected ResourceButton makeEmptyResourceButton(Panel panel) {
                    return new ResourceButton(panel, SelectableResource.item(ItemStack.EMPTY)) {
                        @Override public boolean shouldAdd(SearchTerms search) { return false; }
                    };
                }
            }.openGui();
            var screen = (SelectItemStackScreen) ((ScreenWrapper) Minecraft.getInstance().screen).getGui();
            String search = "@" + id.getNamespace() + " " + stack.getHoverName().getString();
            for (char c : search.toCharArray())
                if (!screen.charTyped(new CharacterEvent(c))) throw new AssertionError("Search input failed");
            screen.keyPressed(new Key(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0))); // leave search field
            // Resolve on this thread instead of waiting on the asynchronous refresh timer.
            var results = screen.makeResourceWidgets(search);
            var button = results.stream().map(Button.class::cast)
                    .filter(b -> b.getTitle().getString().equals(stack.getHoverName().getString()))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing search result " + id));
            button.onClicked(MouseButton.LEFT);
            if (!screen.keyPressed(ACCEPT) || select.getValue().getItem() != stack.getItem())
                throw new AssertionError("Selection failed " + id);
        }
        var preview = (EditableString) field(fields, "preview");
        String text = preview.getStringForGUI("").getString();
        if (metric.endsWith(":online") && !text.contains("1 network for 1200 ticks"))
            throw new AssertionError("Singular network preview: " + text);
        if (!text.contains("1200 ticks")) throw new AssertionError("Missing sustained duration: " + text);
        if (!editor.keyPressed(ACCEPT) || created.size() != 1) throw new AssertionError("Save failed " + metric);
        var saved = new Json5Object();
        created.getFirst().writeData(saved, RegistryAccess.EMPTY);
        if (Json5Util.getLong(saved, "threshold").orElseThrow() != threshold || !expected.equals(Json5Util.getString(saved, "filter").orElseThrow())
                || Json5Util.getInt(saved, "duration").orElseThrow() != 1200) throw new AssertionError("Wrong committed values: " + saved);
        var reopened = type.create(nextId++, new Quest(0L, chapter));
        reopened.readData(saved, RegistryAccess.EMPTY);
        String title = reopened.getAltTitle().getString();
        if (!title.endsWith(text)) throw new AssertionError("Reload mismatch: " + title + " vs " + text);
        System.out.println("Questweft creation " + metric + " rejected " + invalid + ", callback=1, reopened " + title);
    }

    static void showInvalidNumber(Minecraft mc) {
        var editor = (EditConfigScreen) ((ScreenWrapper) mc.screen).getGui();
        var amount = (EditableLong) field(draft(editor), "threshold");
        amount.onClicked(editor, MouseButton.LEFT, changed -> {});
        var overlay = (Picker.NumericOverlay<?>) editor.getTopModalPanel().orElseThrow();
        overlay.setPos((editor.getWidth() - overlay.getWidth()) / 2, (editor.getHeight() - overlay.getHeight()) / 2);
        var input = overlay.getWidgets().stream().filter(TextBox.class::isInstance)
                .map(TextBox.class::cast).findFirst().orElseThrow();
        input.setText("33 RPM");
        if (!overlay.invalid()) throw new AssertionError("Numeric overlay accepted units");
    }

    private static void edit(EditConfigScreen editor, EditableStringifiedConfig<?> field, String invalid, String valid) {
        field.onClicked(editor, MouseButton.LEFT, changed -> {});
        var input = editor.getTopModalPanel().orElseThrow().getWidgets().stream()
                .filter(TextBox.class::isInstance).map(TextBox.class::cast).findFirst().orElseThrow();
        var enter = new Key(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0));
        if (invalid != null) {
            input.setText(invalid);
            input.keyPressed(enter);
            if (!editor.anyModalPanelOpen() || input.isTextValid()) throw new AssertionError("Accepted " + invalid);
            if (!(editor.getTopModalPanel().orElseThrow() instanceof Picker.NumericOverlay<?> overlay) || !overlay.invalid())
                throw new AssertionError("Missing numeric error on " + field.id);
        }
        input.setText(valid);
        input.keyPressed(enter);
        if (editor.anyModalPanelOpen()) throw new AssertionError("Failed to apply " + valid);
    }

    // FTB exposes neither the screen's EditableConfigGroup nor a public field lookup on its entry buttons.
    private static EditableConfigGroup draft(EditConfigScreen screen) {
        try {
            var group = EditConfigScreen.class.getDeclaredField("group");
            group.setAccessible(true);
            // Task.createSubGroup nests task / namespace / metric.
            var fields = (EditableConfigGroup) group.get(screen);
            while (fields.getValues().stream().noneMatch(v -> v.id.equals("threshold"))) {
                if (fields.getSubgroups().size() != 1) throw new AssertionError("Expected a single task draft");
                fields = fields.getSubgroups().iterator().next();
            }
            return fields;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Unexpected FTB editor layout", e);
        }
    }

    private static EditableConfigValue<?> field(EditableConfigGroup group, String key) {
        return group.getValues().stream().filter(v -> key.equals(v.id)).findFirst().orElseThrow();
    }
}

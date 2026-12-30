package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.client.config.editable.*;
import dev.ftb.mods.ftblibrary.client.config.gui.EditConfigScreen;
import dev.ftb.mods.ftblibrary.client.config.gui.resource.*;
import dev.ftb.mods.ftblibrary.client.gui.widget.Button;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftblibrary.client.gui.widget.TextBox;
import dev.ftb.mods.ftblibrary.client.gui.widget.ScreenWrapper;
import dev.ftb.mods.ftblibrary.client.gui.input.Key;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;


import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import java.nio.file.*;
import static dev.nstut.questweft.Author.*;
import static dev.nstut.questweft.Loopback.ROOT;

/** Native QuestPanel placement, edit and server dispatch, then fresh client readback. */
final class AuthorClient {
    private static final Key ACCEPT = new Key(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, GLFW.GLFW_MOD_SHIFT));
    private static int index, step, ticks;
    private static QuestScreen book;
    private static boolean capture;

    static void run(Minecraft mc, ClientQuestFile file) throws Exception {
        var chapter = file.getChapter(ID);
        if (chapter == null) return;
        if (!Files.exists(ROOT.resolve("joined"))) Files.createFile(ROOT.resolve("joined"));
        if (chapter.getQuests().size() == METRICS.length) {
            if (!Files.exists(ROOT.resolve("synced"))) {
                for (int i = 0; i < METRICS.length; i++) {
                    var task = find(chapter, i);
                    String expected = Files.readString(preview(i));
                    var title = task.getAltTitle().getString();
                    if (!title.endsWith(expected) || task.getMaxProgress() != 1200)
                        throw new AssertionError("Preview mismatch " + expected + " vs " + title);
                    System.out.println("EDIT_RECEIVED " + mc.getUser().getName() + " " + METRICS[i] + " " + title);
                }
                if (OBSERVER) checkStorageFluid(chapter);
                workshop(chapter, mc.level.registryAccess());
            Files.createFile(ROOT.resolve("synced"));
            }
            if (OBSERVER) observe(file, chapter);
            return;
        }
        if (OBSERVER || !Files.exists(ROOT.resolve("editor")) || !file.canEdit()) return;
        if (chapter.getQuests().size() != index) return;
        if (ticks++ < 8 || capture) return;
        ticks = 0;
        String metric = METRICS[index];
        System.out.println("EDIT_STAGE " + index + " " + step + " " + mc.screen);
        switch (step) {
            case 0 -> {
                book = ClientQuestFile.openGui();
                book.selectChapter(chapter);
            }
            case 1 -> {
                if (index == 1 && !checkAddTask(mc, chapter)) return;
                var win = mc.getWindow();
                var move = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
                move.setAccessible(true);
                double x = win.getScreenWidth() * (index % 2 == 0 ? 0.44 : 0.70);
                double y = win.getScreenHeight() * (index < 2 ? 0.31 : 0.69);
                move.invoke(mc.mouseHandler, win.handle(), x, y);
            }
            case 2 -> {
                if (!book.questPanel.isMouseOver() || !book.questPanel.mousePressed(MouseButton.RIGHT))
                    throw new AssertionError("Quest panel is not interactive");
                book.questPanel.mouseReleased(MouseButton.RIGHT);
            }
            case 3 -> {
                if (index == 0) shot(mc, "chapter-menu");
            }
            case 4 -> {
                var id = Identifier.parse(metric);
                String provider = Component.translatable("questweft.menu." + id.getNamespace()).getString();
                String name = TaskTypes.TYPES.get(id).getDisplayName().getString();
                if (!clickMenu(mc, provider, name, Component.translatable("book.page_button.next").getString()).equals(name)) return;
            }
            case 5 -> {
                var editor = (EditConfigScreen) ((ScreenWrapper) mc.screen).getGui();
                var fields = draft(editor);
                edit(editor, (EditableLong)field(fields, "threshold"), "33 RPM", "033");
                edit(editor, (EditableInt)field(fields, "duration"), "-", "1200");
                var filter = (EditableString)field(fields, "filter");
                if (index == 0) {
                    edit(editor, filter, null, "absent_provider:bread");
                    expect(fields, "missing_resource");
                    if (!editor.keyPressed(ACCEPT) || !editor.anyModalPanelOpen()) throw new AssertionError("Missing provider accepted");
                }
            }
            case 6 -> {
                if (index == 0) shot(mc, "missing-provider");
            }
            case 7 -> {
                var editor = (EditConfigScreen) ((ScreenWrapper) mc.screen).getGui();
                var fields = draft(editor);
                var amount = (EditableLong)field(fields, "threshold");
                var filter = (EditableString)field(fields, "filter");
                if (index == 0) {
                    if (!filter.getValue().equals("absent_provider:bread") || amount.getValue() != 33L
                            || ((EditableInt)field(fields, "duration")).getValue() != 1200)
                        throw new AssertionError("Missing resource erased draft");
                    editor.popModalPanel();
                    System.out.println("EDIT_RETAINED absent_provider:bread 33 1200");
                }
                if (index == 1 || index == 2) {
                    expect(fields, "flag");
                    if (!editor.keyPressed(ACCEPT) || !editor.anyModalPanelOpen()) throw new AssertionError("Flag accepted");
                    editor.popModalPanel();
                    edit(editor, amount, "9223372036854775808", "1");
                }
                String invalid = switch (index) {
                    case 0 -> "minecraft:bread@invalid";
                    case 1 -> "minecraft:stone";
                    default -> "minecraft:bread";
                };
                edit(editor, filter, null, invalid);
                if (!editor.keyPressed(ACCEPT) || !editor.anyModalPanelOpen()) throw new AssertionError("Accepted " + invalid);
                editor.popModalPanel();
                edit(editor, filter, null, "");
                System.out.println("EDIT_REJECTED " + metric + " " + invalid);
                if (index != 2) {
                    var picker = (EditableItemStack)field(fields, index == 1 ? "choose_block" : "choose_item");
                    picker.onClicked(editor, MouseButton.LEFT, changed -> editor.openGui());
                }
            }
            case 8 -> {
                if (index != 2) {
                    var screen = (SelectItemStackScreen) ((ScreenWrapper) mc.screen).getGui();
                    String expected = index == 0 ? "minecraft:bread" : index == 1 ? "minecraft:barrel" : "refinedstorage:1k_storage_disk";
                    var id = Identifier.parse(expected);
                    var stack = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
                    String search = "@" + id.getNamespace() + " " + stack.getHoverName().getString();
                    for (char c : search.toCharArray())
                        if (!screen.charTyped(new CharacterEvent(c))) throw new AssertionError("Search input failed");
                    screen.keyPressed(new Key(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0)));
                    var results = screen.makeResourceWidgets(search);
                    var button = results.stream().map(Button.class::cast)
                            .filter(b -> b.getTitle().getString().equals(stack.getHoverName().getString()))
                            .findFirst().orElseThrow(() -> new AssertionError("Missing catalog entry " + id));
                    button.onClicked(MouseButton.LEFT);
                    if (!screen.keyPressed(ACCEPT)) throw new AssertionError("Failed catalog selection");
                    System.out.println("EDIT_CATALOG " + search + " " + expected);
                }
            }
            case 9 -> {
                var editor = (EditConfigScreen) ((ScreenWrapper) mc.screen).getGui();
                var fields = draft(editor);
                expect(fields, "");
                String text = ((EditableString)field(fields,"preview")).getStringForGUI("").getString();
                if (!text.contains("1200 ticks")) throw new AssertionError("Missing duration " + text);
                Files.createDirectories(ROOT.resolve("previews"));
                Files.writeString(preview(index), text, StandardOpenOption.CREATE_NEW);
                System.out.println("EDIT_PREVIEW " + metric + " " + text);
                shot(mc, "objective-" + index);
            }
            case 10 -> {
                var editor = (EditConfigScreen) ((ScreenWrapper) mc.screen).getGui();
                if (!editor.keyPressed(ACCEPT) || editor.anyModalPanelOpen()) throw new AssertionError("Save failed");
                index++;
                step = -1;
            }
        }
        step++;
    }

    private static Button pending;
    private static int pointerAttempts;
    private static int navigation;
    private static final String[] STEPS = {"questweft.menu.ftbquests", "book.page_button.next", "book.page_button.previous", "gui.back"};

    private static boolean checkAddTask(Minecraft mc, Chapter chapter) throws Exception {
        if (navigation == 0 && pending == null) {
            new dev.ftb.mods.ftbquests.client.gui.quests.AddTaskButton(book.questPanel, chapter.getQuests().getFirst())
                    .onClicked(MouseButton.LEFT);
        }
        if (navigation == STEPS.length) {
            if (book.getContextMenu().orElseThrow().getWidgets().stream().noneMatch(b ->
                    b.getTitle().getString().equals(Component.translatable("questweft.menu.questweft").getString())))
                throw new AssertionError("Back did not restore the provider list");
            book.closeContextMenu();
            return true;
        }
        if (!clickMenu(mc, Component.translatable(STEPS[navigation]).getString()).isEmpty()) navigation++;
        return false;
    }

    private static String clickMenu(Minecraft mc, String... labels) throws Exception {
        var menu = book.getContextMenu().orElseThrow();
        var win = mc.getWindow();
        var choices = menu.getWidgets().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
        var titles = choices.stream().map(b -> b.getTitle().getString()).toList();
        if (titles.contains(Component.translatable("ftbquests.task.questweft.unavailable").getString()))
            throw new AssertionError("Unavailable task listed");
        for (var b : choices) {
            if (b.getX() < 0 || b.getY() < 0 || b.getX() + b.getWidth() > win.getGuiScaledWidth()
                    || b.getY() + b.getHeight() > win.getGuiScaledHeight())
                throw new AssertionError("Off-screen menu " + titles);
        }
        for (var label : labels) {
            if (!titles.contains(label)) continue;
            var choice = choices.get(titles.indexOf(label));
            double x = choice.getX() + choice.getWidth() / 2.0;
            double y = choice.getY() + choice.getHeight() / 2.0;
            if (pending == null || choice != pending || !choice.isMouseOver()) {
                if (++pointerAttempts > 5) throw new AssertionError("Pointer never reached " + label);
                System.out.println("EDIT_POINT " + label + " attempt=" + pointerAttempts + " x=" + x + " y=" + y);
                org.lwjgl.glfw.GLFW.glfwSetCursorPos(win.handle(), x * win.getScreenWidth() / win.getGuiScaledWidth(),
                        y * win.getScreenHeight() / win.getGuiScaledHeight());
                pending = choice;
                if (labels.length > 1 && label.equals(labels[1])) {
                    if (index == 0) shot(mc, "stock-page");
                    if (index == 1) shot(mc, "infrastructure-page");
                }
                var move = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
                move.setAccessible(true);
                move.invoke(mc.mouseHandler, win.handle(), x * win.getScreenWidth() / win.getGuiScaledWidth(),
                        y * win.getScreenHeight() / win.getGuiScaledHeight());
                return "";
            }
            pointerAttempts = 0;
            if (!book.mousePressed(MouseButton.LEFT)) throw new AssertionError("Menu rejected click on " + label);
            book.mouseReleased(MouseButton.LEFT);
            pending = null;
            System.out.println("EDIT_MENU " + label + " cursor " + x + "," + y + " choices " + titles);
            return label;
        }
        throw new AssertionError("Missing " + java.util.Arrays.toString(labels) + " in " + titles);
    }

    static void shot(Minecraft mc, String label) {
        capture = true;
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, label + ".png", mc.getMainRenderTarget(), 1, text -> capture = false);
    }

    static void observe(ClientQuestFile file, Chapter chapter) throws Exception {
        for (int i = 0; i < 8; i++) {
            var seen = ROOT.resolve("seen-" + i);
            if (!Files.exists(ROOT.resolve("active-" + i)) || Files.exists(seen)) continue;
            var task = find(chapter, i / 2);
            long progress = file.selfTeamData.getProgress(task);
            if (i % 2 == 0 ? progress != 0 : progress == 0) return;
            var tooltip = new TooltipList();
            task.addMouseOverText(tooltip, file.selfTeamData);
            var lines = tooltip.getLines().stream().map(Component::getString).toList();
            String expected = switch (i) {
                case 0 -> "Current 32 ";
                case 1 -> "Current 34 ";
                case 2 -> "No reading.";
                case 4 -> "Network unavailable.";
                case 6 -> "Current 0%";
                case 7 -> "Current 50%";
                default -> "Current 1 ";
            };
            if (lines.stream().noneMatch(l -> l.startsWith(expected))) {
                if (++ticks % 40 == 0) System.out.println("EDIT_WAIT " + i + " " + lines);
                return;
            }
            System.out.println("EDIT_READING " + METRICS[i / 2] + " phase=" + i + " progress=" + progress + " " + lines);
            Files.createFile(seen);
        }
    }
    private static void expect(EditableConfigGroup group, String key) {
        var error = Picker.error(group).map(Component::getString).orElse("");
        var expected = key.isEmpty() ? "" : Component.translatable("questweft.editor." + key).getString();
        if (!error.equals(expected)) throw new AssertionError("Expected " + expected + ", got " + error);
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

    private static void checkStorageFluid(Chapter chapter) {
        var type = TaskTypes.TYPES.get(Identifier.parse("questweft_refined_storage:completed_fluid_job"));
        var task = type.create(0x7FFA98, chapter.getQuests().getFirst());
        var draft = new EditableConfigGroup("ftbquests");
        var fields = task.createSubGroup(draft);
        task.fillConfigGroup(fields);
        fields.getValues().removeIf(v -> v.getPath().endsWith(".title"));
        if (fields.getValues().stream().anyMatch(v -> java.util.Set.of(
                "input", "choose_input", "recipe", "choose_recipe", "choose_output").contains(v.id)))
            throw new AssertionError("Unsupported fluid job selector");
        var water = new dev.ftb.mods.ftblibrary.platform.fluid.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000);
        var selector = (EditableConfigValue<dev.ftb.mods.ftblibrary.platform.fluid.FluidStack>) field(fields, "choose_fluid");
        selector.updateValue(water);
        draft.save(false);
        if (task.getAltTitle().getString().contains("minecraft:water")) throw new AssertionError("Cancelled fluid");
        selector.updateValue(water);
        draft.save(true);
        if (!task.getAltTitle().getString().contains("minecraft:water")) throw new AssertionError("Missing fluid");
        System.out.println("EDIT_FLUID completed_fluid_job cancel=empty save=minecraft:water unsupported=0");
    }

    private static EditableConfigValue<?> field(EditableConfigGroup group, String key) {
        return group.getValues().stream().filter(v -> key.equals(v.id)).findFirst().orElseThrow();
    }

    private static void workshop(dev.ftb.mods.ftbquests.quest.Chapter chapter, net.minecraft.core.RegistryAccess access) {
        var type = dev.ftb.mods.ftbquests.quest.task.TaskTypes.TYPES.get(net.minecraft.resources.Identifier.parse("weftworkshop:occupied_slot"));
        if (type == null) return;
        var quest = chapter.getQuests().getFirst();
        var task = type.create(0x7F00B, quest);
        var root = new dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup("ftbquests");
        var fields = task.createSubGroup(root);
        task.fillConfigGroup(fields);
        fields.getValues().removeIf(v -> v.getPath().endsWith(".title"));
        var choice = (dev.ftb.mods.ftblibrary.client.config.editable.EditableEnum<String>) fields.getValues().stream()
                .filter(v -> v.id.equals("choose_resource")).findFirst().orElseThrow();
        var sample = (dev.ftb.mods.ftblibrary.client.config.editable.EditableInt) fields.getValues().stream()
                .filter(v -> v.id.equals("sampling")).findFirst().orElseThrow();
        if (Picker.error(fields).isEmpty()) throw new AssertionError("Missing slot validated");
        choice.updateValue("27");
        sample.updateValue(7);
        if (Picker.error(fields).isPresent()) throw new AssertionError("Valid slot rejected");
        root.save(false);
        if (task.autoSubmitOnPlayerTick() != 10) throw new AssertionError("Cancelled sampling persisted");
        choice.updateValue("27");
        sample.updateValue(7);
        root.save(true);
        var tag = new de.marhali.json5.Json5Object();
        task.writeData(tag, access);
        var copy = type.create(0x7F00C, quest);
        copy.readData(tag, access);
        if (copy.autoSubmitOnPlayerTick() != 7 || !copy.getAltTitle().getString().contains("27"))
            throw new AssertionError("Lost custom config " + copy.getAltTitle());
        System.out.println("EDIT_WORKSHOP slot=27 blank=rejected cancel=10 save=7 reload=7");
    }
}

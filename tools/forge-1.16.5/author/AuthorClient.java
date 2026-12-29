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
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.gui.quests.TaskButton;
import dev.ftb.mods.ftbquests.net.CreateTaskAtMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.nstut.questweft.Author.*;

/** Uses FTB's native creation callback, request and server-generated IDs in the disposable authoring run. */
@Mod.EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class AuthorClient {
    private static final Key ENTER = new Key(GLFW.GLFW_KEY_ENTER, 0, 0);
    private static final String STAGE = System.getProperty("weft.client", "");
    private static final String[] METRIC = {"questweft:items", "questweft_create:rpm",
            "questweft_mekanism:machine_active", "questweft_ae2:controller", "questweft_refined_storage:disk_percent",
            "questweft:infrastructure", "questweft_ae2:online", "questweft_refined_storage:online",
            "questweft_refined_storage:controller"};
    private static final String[] FILTER = {"minecraft:bread", "create:millstone", "mekanism:basic_smelting_factory",
            "", "refinedstorage:1k_storage_disk", "minecraft:barrel", "", "", ""};
    private static final String[] INVALID = {"minecraft:bread@invalid", "create:millstone@north",
            "mekanism:basic_smelting_factory@north", "minecraft:bread", "minecraft:bread",
            "minecraft:stone", "minecraft:bread", "minecraft:bread", "minecraft:bread"};
    private static final int DURATION = 1200, OFFLINE_START = 5;
    private static final int[] GOAL = {10, 32, 1, 1, 50, 1, 1, 1, 1};
    private static final String OFFLINE = "Network unavailable. Check power and reconnect the device.";
    private static final String[] BELOW = {"Current 5 items · Target 10 items", "Current 16 RPM · Target 32 RPM",
            "Current 0 active machines · Target 1 active machine", "Current 0 · Target 1", "Current 0% · Target 50%",
            "No reading. Check the target, filter and input side.", OFFLINE, OFFLINE, OFFLINE};
    private static final String[] ABOVE = {"Current 12 items · Target 10 items", "Current 64 RPM · Target 32 RPM",
            "Current 1 active machine · Target 1 active machine", "Current 1 · Target 1", "Current 75% · Target 50%",
            "Current 1 · Target 1", "Current 1 network · Target 1 network",
            "Current 1 network · Target 1 network", "Current 1 · Target 1"};
    private static int sent, offline = OFFLINE_START, hovered, live, stable, ticks;
    private static final java.util.concurrent.atomic.AtomicInteger captures = new java.util.concurrent.atomic.AtomicInteger();
    private static long showing;
    private static boolean cancelled, probed, done;

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || STAGE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (seen("stop-" + STAGE)) { mc.stop(); return; }
        ClientQuestFile file = ClientQuestFile.INSTANCE;
        if (done || mc.player == null || mc.level == null || file == null || file.self == null || file.self.isLocked()) return;
        Chapter chapter = file.getChapter(CHAPTER);
        if (chapter == null) return;
        if (++ticks % 100 == 0) System.out.println("AUTHOR_WAIT " + STAGE + " canEdit=" + file.self.getCanEdit()
                + " quests=" + chapter.quests.size() + " sent=" + sent + " offline=" + offline + " powered=" + seen("powered")
                + " hovered=" + hovered + " activated=" + seen("activated") + " live=" + live + " captures=" + captures);
        if (STAGE.equals("first")) {
            check(mc.getUser().getName().equals("WeftA"), "Expected author");
            if (!file.self.getCanEdit()) return;
            if (!cancelled) {
                check(chapter.quests.isEmpty(), "Author needs blank chapter");
                create(chapter, 0, true);
                cancelled = true;
                mc.player.chat("/weft_cancel");
                return;
            }
            if (!seen("cancelled") || chapter.quests.size() < sent) return;
            check(chapter.quests.size() == sent, "Extra quest after cancel or invalid draft");
            if (sent > 0) {
                Task synced = find(chapter, sent - 1);
                if (synced == null) return;
                verify(synced, sent - 1);
            }
            if (sent < METRIC.length) {
                create(chapter, sent, false);
                sent++;
            } else {
                mark("authored");
                done = true;
            }
            return;
        }
        check(STAGE.equals("restart") && mc.getUser().getName().equals("WeftB"), "Expected second player");
        check(!file.self.getCanEdit() && !mc.player.hasPermissions(2), "Unexpected editing privilege");
        check(chapter.quests.size() == METRIC.length, "Wrong quest count after restart or unauthorized request");
        if (!probed) {
            for (int i = 0; i < METRIC.length; ++i) verify(find(chapter, i), i);
            new CreateTaskAtMessage(chapter, METRIC.length * 2, 0, find(chapter, 0)).sendToServer();
            mc.player.chat("/weft_ack");
            System.out.println("AUTHOR_PERMISSION non-editor sent tenth quest request then /weft_ack");
            probed = true;
            return;
        }
        if (offline < METRIC.length) {
            if (hover(mc, file, find(chapter, offline), offline, false) && ++offline == METRIC.length) mark("offline");
            return;
        }
        if (!seen("powered")) return;
        if (hovered < OFFLINE_START) {
            if (hover(mc, file, find(chapter, hovered), hovered, false) && ++hovered == OFFLINE_START) mark("below");
            return;
        }
        if (!seen("activated")) return;
        if (live < METRIC.length) {
            Task task = find(chapter, live);
            long progress = file.self.getProgress(task);
            if (progress < 20) {
                if (ticks % 100 == 0) System.out.println("AUTHOR_PROGRESS_WAIT " + METRIC[live] + " progress=" + progress);
                return;
            }
            if (hover(mc, file, task, live, true)) live++;
            return;
        }
        for (int i = 0; i < METRIC.length; ++i) {
            Task task = find(chapter, i);
            if (!file.self.isCompleted(task) || file.self.getProgress(task) != DURATION) {
                if (ticks % 100 == 0) System.out.println("AUTHOR_COMPLETION_WAIT " + METRIC[i]
                        + " progress=" + file.self.getProgress(task) + " completed=" + file.self.isCompleted(task));
                return;
            }
        }
        if (captures.get() != METRIC.length * 2) return;
        System.out.println("AUTHOR_COMPLETE all nine restored tasks reached 1200/1200");
        mark("above");
        done = true;
    }

    private static Task find(Chapter chapter, int i) {
        TaskType type = TaskTypes.TYPES.get(new ResourceLocation(METRIC[i]));
        for (Quest quest : chapter.quests) {
            check(quest.tasks.size() <= 1, "Expected one task per quest");
            for (Task task : quest.tasks) if (task.getType() == type) return task;
        }
        return null;
    }

    private static void verify(Task task, int i) {
        check(task instanceof MeasurementTask && task.id != 0, "No server task " + METRIC[i]);
        ConfigGroup fields = task.createSubGroup(new ConfigGroup("ftbquests"));
        task.getConfig(fields);
        EditorDraft draft = (EditorDraft) value(fields, "preview");
        String terms = draft.fullPreview().getString();
        check(draft.problem().isEmpty() && draft.amount.value == GOAL[i] && draft.ticks.value == DURATION
                && draft.mode.value == Condition.Comparison.MINIMUM && FILTER[i].equals(draft.resource())
                && value(fields, "scope").value == Selection.Scope.LINKED
                && value(fields, "aggregation").value == Selection.Aggregate.SUM
                && task.getAltTitle().getString().endsWith(terms) && "1:00".equals(task.formatMaxProgress()),
                "Reopened terms " + METRIC[i] + " " + terms);
        System.out.println("AUTHOR_REOPEN " + STAGE + " " + METRIC[i] + " quest=" + task.quest.getCodeString()
                + " task=" + task.getCodeString() + " LINKED SUM MINIMUM " + terms);
    }

    private static void create(Chapter chapter, int i, boolean cancel) throws Exception {
        TaskType type = TaskTypes.TYPES.get(new ResourceLocation(METRIC[i]));
        int[] callbacks = {0};
        type.getGuiProvider().openCreationGui(() -> {}, new Quest(chapter), task -> {
            check(!cancel && ++callbacks[0] == 1, "Unexpected create callback");
            new CreateTaskAtMessage(chapter, i * 2, 0, task).sendToServer();
        });
        EditConfigScreen editor = (EditConfigScreen) screen();
        ConfigGroup group = field(editor, "group", ConfigGroup.class);
        while (group.getValues().stream().noneMatch(v -> "threshold".equals(v.id)))
            group = group.getGroups().iterator().next();
        EditorDraft preview = (EditorDraft) value(group, "preview");
        value(group, "scope").onClicked(MouseButton.LEFT, changed -> editor.openGui());
        check(value(group, "scope").value == Selection.Scope.LINKED, "Expected linked scope");
        edit(editor, preview.amount, "33 RPM", Integer.toString(GOAL[i]));
        edit(editor, preview.ticks, "-", Integer.toString(DURATION));
        StringConfig target = (StringConfig) value(group, "filter");
        Button save = field(editor, "buttonAccept", Button.class);
        if (i == 0 && !cancel) {
            edit(editor, target, null, "absent_provider:bread");
            save.onClicked(MouseButton.LEFT);
            check(callbacks[0] == 0 && "questweft.editor.missing_resource".equals(preview.problem())
                    && "absent_provider:bread".equals(target.value) && preview.amount.value == GOAL[i]
                    && preview.ticks.value == DURATION && value(group, "scope").value == Selection.Scope.LINKED,
                    "Missing provider changed draft");
            System.out.println("AUTHOR_MISSING absent_provider:bread retained LINKED 10 1200 " + preview.fullPreview().getString());
        }
        edit(editor, target, null, INVALID[i]);
        save.onClicked(MouseButton.LEFT);
        check(callbacks[0] == 0 && !preview.problem().isEmpty() && preview.amount.value == GOAL[i]
                && preview.ticks.value == DURATION, "Invalid submission " + METRIC[i]);
        System.out.println("AUTHOR_REJECT " + METRIC[i] + " numeric suffix, lone minus and " + INVALID[i]
                + " retained draft " + preview.problem());
        edit(editor, target, null, "");
        String expected = FILTER[i];
        String picker = i == 1 || i == 2 || i == 5 ? "choose_block" : "choose_item";
        if (!expected.isEmpty()) {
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
            System.out.println("AUTHOR_SEARCH " + METRIC[i] + " " + name + " -> " + expected);
            field(select, "buttonAccept", Button.class).onClicked(MouseButton.LEFT);
        }
        check(preview.problem().isEmpty() && expected.equals(preview.resource()), "Selection " + METRIC[i]);
        String terms = preview.fullPreview().getString();
        if (cancel) field(editor, "buttonCancel", Button.class).onClicked(MouseButton.LEFT);
        else save.onClicked(MouseButton.LEFT);
        check(callbacks[0] == (cancel ? 0 : 1), "Callback count " + METRIC[i]);
        System.out.println((cancel ? "AUTHOR_CANCEL " : "AUTHOR_SEND ") + METRIC[i] + " " + terms);
    }

    private static boolean hover(Minecraft mc, ClientQuestFile file, Task task, int i, boolean above) throws Exception {
        long progress = file.self.getProgress(task);
        check(!file.self.isCompleted(task) && (above ? progress >= 20 && progress < DURATION : progress == 0),
                "Unexpected progress while reading " + METRIC[i] + " above=" + above + " progress=" + progress);
        if (showing != task.id) {
            if (showing == 0) file.openQuestGui();
            file.questScreen.open(task.quest, true);
            showing = task.id;
            stable = 0;
            return false;
        }
        for (Widget widget : file.questScreen.viewQuestPanel.panelTasks.widgets) {
            if (!(widget instanceof TaskButton) || ((TaskButton) widget).task.id != task.id) continue;
            TaskButton button = (TaskButton) widget;
            double scale = mc.getWindow().getGuiScale();
            java.lang.reflect.Method move = mc.mouseHandler.getClass().getDeclaredMethod(
                    "onMove", long.class, double.class, double.class);
            move.setAccessible(true);
            move.invoke(mc.mouseHandler, mc.getWindow().getWindow(), scale * (button.getX() + button.width / 2),
                    scale * (button.getY() + button.height / 2));
            List<String> lines = new ArrayList<>();
            button.addMouseOverText(new TooltipList() {
                @Override public void add(ITextComponent text) { lines.add(text.getString()); }
            });
            String expected = above ? ABOVE[i] : BELOW[i];
            if (ticks % 100 == 0) System.out.println("AUTHOR_HOVER_WAIT " + METRIC[i] + " hover="
                    + button.isMouseOver() + " expected=" + expected + " progress=" + progress + " " + lines);
            if (!button.isMouseOver() || !lines.contains(expected)) {
                stable = 0;
                return false;
            }
            if (!above && i >= OFFLINE_START) check(lines.stream().noneMatch(line -> line.startsWith("Current ")),
                    "Unexpected current reading on missing or offline target " + lines);
            if (++stable < 5) return false;
            System.out.println((above ? "AUTHOR_ABOVE " : "AUTHOR_HOVER ") + METRIC[i]
                    + " hovered=true progress=" + progress + "/" + DURATION + " " + lines);
            String name = (above ? "above-" : "below-") + i + ".png";
            net.minecraft.util.ScreenShotHelper.grab(mc.gameDirectory, name,
                    mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getMainRenderTarget(),
                    message -> {
                        check(message.getString().contains(name), "Screenshot failed " + message.getString());
                        System.out.println("AUTHOR_CAPTURE " + message.getString());
                        captures.incrementAndGet();
                    });
            return true;
        }
        if (ticks % 100 == 0) System.out.println("AUTHOR_WIDGET_WAIT " + METRIC[i] + " task=" + task.getCodeString());
        return false;
    }

    private static void edit(EditConfigScreen editor, ConfigValue<?> value, String invalid, String valid) throws Exception {
        value.onClicked(MouseButton.LEFT, changed -> editor.openGui());
        EditConfigFromStringScreen<?> overlay = (EditConfigFromStringScreen<?>) screen();
        TextBox box = textBox(overlay);
        if (invalid != null) {
            box.setText(invalid);
            box.keyPressed(ENTER);
            if (box.isTextValid() || screen() != overlay) throw new AssertionError("Accepted " + invalid);
        }
        box.setText(valid);
        box.keyPressed(ENTER);
        if (screen() != editor) throw new AssertionError("Failed to enter " + valid);
    }

    private static TextBox textBox(EditConfigFromStringScreen<?> screen) {
        return screen.widgets.stream().filter(TextBox.class::isInstance).map(TextBox.class::cast)
                .findFirst().orElseThrow(AssertionError::new);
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

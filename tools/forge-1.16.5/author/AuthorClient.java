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
import dev.ftb.mods.ftbquests.util.ConfigQuestObject;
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
        if (seen("selectors")) {
            selectors(mc, file, chapter);
            return;
        }
        if (seen("payment")) {
            payment(mc, file, chapter);
            return;
        }
        if (STAGE.equals("first")) {
            check(mc.getUser().getName().equals("WeftA"), "Expected author");
            if (!file.self.getCanEdit()) return;
            if (treeStep < 14) {
                exerciseTree(mc, file, chapter);
                return;
            }
            if (!seen("cancelled") || chapter.quests.size() < sent) return;
            check(chapter.quests.size() == sent, "Extra quest after cancel or invalid draft");
            if (sent > 0) {
                Task synced = find(chapter, sent - 1);
                if (synced == null) return;
                if (sent == 1) {
                    check(synced.quest.x == treeX && synced.quest.y == treeY, "Wrong native placement");
                    System.out.println("AUTHOR_TREE_SYNC quest=" + synced.quest.getCodeString()
                            + " task=" + synced.getCodeString() + " x=" + treeX + " y=" + treeY);
                }
                verify(synced, sent - 1);
            }
            if (sent < METRIC.length) {
                create(chapter, sent, false);
                sent++;
            } else {
                verifyCompound(chapter);
                verifyPayments(chapter);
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
        if (!seen("denied-view")) {
            if (seen("proxy-denied") && hover(mc, file, find(chapter, 0), 0, false, "proxy-denied"))
                mark("denied-view");
            return;
        }
        if (!seen("restored-view")) {
            if (seen("proxy-restored") && hover(mc, file, find(chapter, 0), 0, false, "proxy-restored"))
                mark("restored-view");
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
        if (captures.get() != METRIC.length * 2 + 2) return;
        System.out.println("AUTHOR_COMPLETE all nine restored tasks reached 1200/1200");
        mark("above");
        done = true;
    }

    private static EditConfigScreen selectorEditor;
    private static ConfigValue<?> selectorField;
    private static int selectorStep;
    private static boolean cancelChecked;

    private static void selectors(Minecraft mc, ClientQuestFile file, Chapter chapter) throws Exception {
        boolean first = STAGE.equals("first");
        if (ticks < 120 || !seen(first ? "editor" : "reader") || first && !file.self.getCanEdit()) return;
        if (!first || sent == TYPES.length) {
            if (chapter.quests.size() < TYPES.length || first && treeImages.get() < 4) return;
            for (Quest quest : chapter.quests) selected(quest.tasks.iterator().next(), first ? "echo" : "reader");
            if (first) mark("authored");
            else {
                check(!file.self.getCanEdit(), "Editor permission");
                mc.player.chat("/questweft highlight");
                mc.player.chat("/weft_ack");
            }
            done = true;
            return;
        }
        if (chapter.quests.size() != sent) return;
        if (selectorStep == 0) {
            TaskType type = TaskTypes.TYPES.get(new ResourceLocation(TYPES[sent]));
            type.getGuiProvider().openCreationGui(() -> {}, new Quest(chapter), task -> {
                selected(task, "send");
                new CreateTaskAtMessage(chapter, sent * 2, 1, task).sendToServer();
                sent++;
            });
            selectorEditor = (EditConfigScreen)screen();
            ConfigGroup group = field(selectorEditor, "group", ConfigGroup.class);
            String fieldName = sent == 0 ? "recipe" : "filter";
            while (group.getValues().stream().noneMatch(v -> fieldName.equals(v.id)))
                group = group.getGroups().iterator().next();
            selectorField = value(group, fieldName);
            if (sent == 3) {
                edit(selectorEditor, selectorField, null, "odd");
                check(EditorDraft.invalid(group), "Invalid provider setting accepted");
                System.out.println("WEFT_SELECTOR invalid=blocked");
            }
            selectorStep++;
        }
        if (selectorStep == 1) {
            selectorField.onClicked(MouseButton.LEFT, changed -> selectorEditor.openGui());
            EditConfigFromStringScreen<?> overlay = (EditConfigFromStringScreen<?>)screen();
            TextBox box = textBox(overlay);
            box.setText("");
            String query = new String[]{"minecraft:brea","mekanism:hydroge","induction_cas","pairs"}[sent];
            for (char ch : query.toCharArray()) box.charTyped(ch, KeyModifiers.NONE);
            check(box.getText().equals(query), "Keyboard input");
            if (sent < 3) ((IdSuggestions)overlay).update();
            selectorStep++;
            return;
        }
        if (selectorStep == 2) {
            EditConfigFromStringScreen<?> overlay = (EditConfigFromStringScreen<?>)screen();
            if (sent < 3) {
                IdSuggestions.Row row = overlay.widgets.stream().filter(IdSuggestions.Row.class::isInstance)
                        .map(IdSuggestions.Row.class::cast).filter(r -> r.id.equals(IDS[sent]))
                        .findFirst().orElseThrow(() -> new AssertionError("Missing suggestion "+IDS[sent]));
                if (!point(mc,row.getX()+32,row.getY()+8) || !row.isMouseOver()) return;
                if (!cancelChecked) {
                    textBox(overlay).keyPressed(new Key(GLFW.GLFW_KEY_ESCAPE,0,0));
                    if (screen() == overlay) overlay.onClosedByKey(new Key(GLFW.GLFW_KEY_ESCAPE,0,0));
                    check(selectorField.value.equals(""),"Cancelled recipe changed");
                    System.out.println("WEFT_SELECTOR cancelled=unchanged");
                    cancelChecked = true;
                    selectorStep = 1;
                    return;
                }
                photo(mc, "selector-"+sent+".png");
                click(mc,0);
                check(textBox(overlay).getText().equals(IDS[sent]), "Row click failed");
                System.out.println("WEFT_SELECTOR row="+sent+" value="+IDS[sent]);
            } else {
                if (!point(mc,overlay.getX()+12,overlay.getY()+12)) return;
                photo(mc,"selector-3.png");
            }
            textBox(overlay).keyPressed(ENTER);
            check(selectorField.value.equals(IDS[sent]),"Lost selected value");
            selectorStep++;
            return;
        }
        Button action = field(selectorEditor, "buttonAccept", Button.class);
        if (!point(mc,action.getX()+action.width/2,action.getY()+8) || !action.isMouseOver()) return;
        int before = sent;
        click(mc,0);
        check(sent==before+1,"Save failed");
        selectorStep=0;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void payment(Minecraft mc, ClientQuestFile file, Chapter chapter) throws Exception {
        boolean first = STAGE.equals("first");
        if (!seen(first ? "editor" : "reader") || first && !file.self.getCanEdit()) return;
        if (first && sent == 0) {
            check(chapter.quests.isEmpty(), "Nonempty chapter");
            verifyPayments(chapter);
            for (String id : new String[]{"questweft_ae2:cells", "questweft_refined_storage:disks"}) {
                dev.nstut.questweft.api.EditorRules.Rule rule =
                        dev.nstut.questweft.api.EditorRules.forMetric(new ResourceLocation(id));
                String item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKeys().stream()
                        .filter(k -> k.getNamespace().equals(id.contains("ae2") ? "appliedenergistics2" : "refinedstorage"))
                        .filter(rule.accepts()).map(Object::toString).sorted().findFirst().orElseThrow(AssertionError::new);
                String tagged = item + "{owner:\"player@home\"}";
                check(rule.medium() && rule.problem(tagged).isEmpty() && !rule.problem(item+"{").isEmpty()
                        && !rule.problem("minecraft:bread").isEmpty(), "Invalid media rules " + id);
                Task media = TaskType.createTask(new Quest(chapter), id);
                ConfigGroup fields = compoundFields(media);
                net.minecraft.item.ItemStack stack = new net.minecraft.item.ItemStack(
                        net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new ResourceLocation(item)));
                stack.getOrCreateTag().putString("owner", "player@home");
                ConfigValue choice = value(fields, "choose_item");
                choice.value = stack;
                check(((EditorDraft)value(fields,"preview")).resource().equals(tagged), "Lost tag " + id);
                System.out.println("AUTHOR_MEDIA " + id + " " + tagged);
            }
            TaskType type = TaskTypes.TYPES.get(new ResourceLocation("questweft:hand_in"));
            type.getGuiProvider().openCreationGui(() -> {}, new Quest(chapter), task -> {
                paymentTerms(task, "submit");
                new CreateTaskAtMessage(chapter, 2, 1, task).sendToServer();
                sent++;
            });
            EditConfigScreen editor = (EditConfigScreen) screen();
            ConfigGroup group = field(editor, "group", ConfigGroup.class);
            while (group.getValues().stream().noneMatch(v -> "choose_output".equals(v.id)))
                group = group.getGroups().iterator().next();
            ConfigValue pick = value(group, "choose_output");
            pick.value = new net.minecraft.item.ItemStack(net.minecraft.item.Items.BREAD);
            ConfigValue count = value(group, "count");
            count.value = 3L;
            check(!EditorDraft.invalid(group), "Payment rejected");
            field(editor, "buttonAccept", Button.class).onClicked(MouseButton.LEFT);
            check(sent == 1, "Payment callback");
            return;
        }
        if (chapter.quests.isEmpty()) return;
        Task task = chapter.quests.iterator().next().tasks.iterator().next();
        if (first) {
            paymentTerms(task, "echo");
            mark("authored");
        } else {
            check(!file.self.getCanEdit(), "Unexpected editor");
            String command = "/questweft deliver 3 21795aac-9790-4b7c-94d3-2e3dae000019";
            if (sent == 0) {
                if (mc.player.getMainHandItem().getCount() != 5) return;
                paymentTerms(task, "reader");
                check(value(compoundFields(task), "output").value.equals("minecraft:bread"), "Missing output");
                check(file.self.getProgress(task) == 0, "Unpaid progress");
                mc.player.chat(command);
                sent++;
                return;
            }
            if (file.self.getProgress(task) != 3 || mc.player.getMainHandItem().getCount() != 2) return;
            System.out.println("WEFT_HAND_IN client progress=3 remaining=2");
            mc.player.chat(command);
            mc.player.chat("/weft_ack");
        }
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

    private static ConfigGroup compoundFields(Task task) {
        ConfigGroup fields = task.createSubGroup(new ConfigGroup("ftbquests"));
        task.getConfig(fields);
        return fields;
    }

    @SuppressWarnings("unchecked")
    private static ListConfig<Task, ConfigQuestObject<Task>> members(ConfigGroup fields) {
        return (ListConfig<Task, ConfigQuestObject<Task>>) value(fields, "choose_members");
    }

    // Keep this draft local. Use real synchronized IDs without adding a tenth objective.
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void verifyPayments(Chapter chapter) {
        for (String id : new String[]{"questweft:hand_in", "questweft:personal_hand_in"}) {
            Task task = TaskType.createTask(new Quest(chapter), id);
            for (String bad : new String[]{"", "bread", "BAD:id", "minecraft:air", "questweft:unknown", "minecraft:bread@north"}) {
                ConfigGroup fields = compoundFields(task);
                ConfigValue text = value(fields,"output");
                text.value = bad;
                check(EditorDraft.invalid(fields),"Bad payment accepted " + bad);
                fields.save(true);
                check(value(compoundFields(task),"output").value.equals(""),"Invalid edit saved");
            }
            ConfigGroup fields = compoundFields(task);
            ConfigValue text = value(fields,"output");
            text.value = "minecraft:stick";
            check(!EditorDraft.invalid(fields),"Typed payment");
            text.value = "BAD:id";
            ConfigValue picked = value(fields,"choose_output");
            picked.value = new net.minecraft.item.ItemStack(net.minecraft.item.Items.BREAD);
            check(!EditorDraft.invalid(fields),"Picker did not override text");
            fields.save(false);
            check(value(compoundFields(task),"output").value.equals(""),"Cancelled payment saved");
            fields = compoundFields(task);
            text = value(fields,"output");
            text.value = "BAD:id";
            picked = value(fields,"choose_output");
            picked.value = new net.minecraft.item.ItemStack(net.minecraft.item.Items.BREAD);
            fields.save(true);
            check(value(compoundFields(task),"output").value.equals("minecraft:bread"),"Payment picker lost");
            System.out.println("AUTHOR_PAYMENT " + id + " invalid=6 typed picker cancel reopen");
        }
    }

    private static void verifyCompound(Chapter chapter) {
        Quest local = new Quest(chapter);
        Task task = TaskType.createTask(local, "questweft:compound");
        Task same = TaskType.createTask(local, "questweft:items");
        Task a = find(chapter, 0);
        Task b = find(chapter, 1);
        ConfigGroup fields = compoundFields(task);
        ListConfig<Task, ConfigQuestObject<Task>> picker = members(fields);
        check(!picker.type.predicate.test(task) && !picker.type.predicate.test(same)
                && picker.type.predicate.test(a) && picker.type.predicate.test(b), "Compound scope");
        picker.value.add(a);
        fields.save(false);
        fields = compoundFields(task);
        check(members(fields).value.isEmpty(), "Compound Cancel changed members");
        members(fields).value.addAll(java.util.Arrays.asList(a, b));
        check(!EditorDraft.invalid(fields), "Valid members rejected");
        fields.save(true);
        fields = compoundFields(task);
        check(members(fields).value.equals(java.util.Arrays.asList(a, b)) && task.getMaxProgress() == 2,
                "Compound did not reopen both tasks");
        members(fields).value.add(a);
        check(EditorDraft.invalid(fields), "Duplicate member accepted");
        fields.save(true);
        check(members(compoundFields(task)).value.size() == 2, "Invalid compound changed saved draft");
        System.out.println("AUTHOR_COMPOUND scope cancel save reopen duplicate-rejected " + a.getCodeString() + " " + b.getCodeString());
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
                && ((MeasurementTask) task).fullObjective().getString().endsWith(terms) && "1:00".equals(task.formatMaxProgress()),
                "Reopened terms " + METRIC[i] + " " + terms);
        System.out.println("AUTHOR_REOPEN " + STAGE + " " + METRIC[i] + " quest=" + task.quest.getCodeString()
                + " task=" + task.getCodeString() + " LINKED SUM MINIMUM " + terms);
    }

    // Drive the registered screens across render ticks. Panel only applies its
    // scroll offset temporarily during layout, mouse dispatch and rendering.
    private static int treeStep, treeTicks, cursorTicks, wheelEvents;
    private static int cursorX = -1, cursorY = -1;
    private static final java.util.concurrent.atomic.AtomicInteger treeImages = new java.util.concurrent.atomic.AtomicInteger();
    private static double treeX, treeY;
    private static String stockTerms;

    private static void nextTreeStep(int step) {
        treeStep = step;
        treeTicks = cursorTicks = 0;
    }

    private static boolean point(Minecraft mc, int x, int y) throws Exception {
        check(x >= 0 && x < mc.getWindow().getGuiScaledWidth() && y >= 0 && y < mc.getWindow().getGuiScaledHeight(),
                "Offscreen pointer " + x + "," + y + " step=" + treeStep);
        if (x != cursorX || y != cursorY) cursorTicks = 0;
        cursorX = x;
        cursorY = y;
        java.lang.reflect.Method move = mc.mouseHandler.getClass().getDeclaredMethod(
                "onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        double scale = mc.getWindow().getGuiScale();
        move.invoke(mc.mouseHandler, mc.getWindow().getWindow(), x * scale, y * scale);
        // A slow frame can run several client ticks before FTB draws once.
        return ++cursorTicks >= 6 && Math.abs(screen().getMouseX() - x) <= 1
                && Math.abs(screen().getMouseY() - y) <= 1;
    }

    private static void click(Minecraft mc, int button) {
        net.minecraft.client.gui.screen.Screen initial = mc.screen;
        initial.mouseClicked(cursorX, cursorY, button);
        if (initial == mc.screen) initial.mouseReleased(cursorX, cursorY, button);
    }

    private static void photo(Minecraft mc, String name) {
        net.minecraft.util.ScreenShotHelper.grab(mc.gameDirectory, name,
                mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getMainRenderTarget(),
                message -> {
                    check(message.getString().contains(name), "Screenshot failed " + message.getString());
                    System.out.println("AUTHOR_MENU_CAPTURE " + message.getString());
                    treeImages.incrementAndGet();
                });
    }

    private static void checkMenu(ContextMenu menu, boolean tree) {
        List<String> rows = new ArrayList<>();
        for (Widget w : menu.widgets) if (w instanceof ContextMenu.CButton) rows.add(w.getTitle().getString());
        int other = 0;
        for (TaskType type : TaskTypes.TYPES.values()) {
            String name = type.getDisplayName().getString();
            check(rows.remove(name), "Missing task row " + name);
            if (!type.id.getNamespace().startsWith("questweft")) other++;
        }
        check(other > 0 && rows.size() == (tree ? 1 : 0), "Native task rows changed " + rows);
        check(menu.height < menu.getContentHeight(), "Expected overflowing task menu");
        System.out.println("AUTHOR_MENU_ROWS tree=" + tree + " rows=" + menu.widgets.size()
                + " other=" + other + " height=" + menu.height + " content=" + menu.getContentHeight());
    }

    private static boolean wheelTo(Minecraft mc, ContextMenu menu, Widget row) throws Exception {
        int top = row.getY() - (int) menu.getScrollY();
        int bottom = top + row.height;
        if (top >= menu.getY() && bottom <= menu.getY() + menu.height) {
            return point(mc, row.getX() + row.width / 2, top + row.height / 2) && row.isMouseOver();
        }
        if (!point(mc, menu.getX() + menu.width / 2, menu.getY() + menu.height / 2) || !menu.isMouseOver())
            return false;
        for (int n = 0; n < 6; n++) {
            top = row.getY() - (int) menu.getScrollY();
            int direction = top < menu.getY() ? 1 : -1;
            if (top >= menu.getY() && top + row.height <= menu.getY() + menu.height) break;
            double before = menu.getScrollY();
            mc.screen.mouseScrolled(cursorX, cursorY, direction);
            check(menu.getScrollY() != before, "Wheel stuck at " + before + " rowY=" + top + " menuY=" + menu.getY());
            wheelEvents++;
        }
        return false;
    }

    private static void exerciseTree(Minecraft mc, ClientQuestFile file, Chapter chapter) throws Exception {
        if (++treeTicks % 60 == 0) System.out.println("AUTHOR_TREE_WAIT step=" + treeStep + " cursor=" + cursorX
                + "," + cursorY + " wheel=" + wheelEvents + " captures=" + treeImages);
        if (treeStep == 0) {
            if (ticks < 200) return; // Let the multiplayer tutorial toast expire before capturing controls.
            file.openQuestGui();
            file.questScreen.selectChapter(chapter);
            nextTreeStep(1);
            return;
        }
        dev.ftb.mods.ftbquests.gui.quests.QuestScreen book = file.questScreen;
        if (treeStep == 1) {
            check(chapter.quests.isEmpty() && book.selectedChapter == chapter, "Expected blank selected chapter");
            if (!point(mc, mc.getWindow().getGuiScaledWidth() / 2 + 55,
                    mc.getWindow().getGuiScaledHeight() / 2 + 35) || !book.questPanel.isMouseOver()) return;
            treeX = book.questPanel.questX;
            treeY = book.questPanel.questY;
            if (treeX == 0 && treeY == 0) {
                if (treeTicks % 20 == 0) System.out.println("AUTHOR_WAIT_GRID mouse=" + book.getMouseX() + "," + book.getMouseY());
                return;
            }
            check(book.questPanel.mouseOverQuest == null, "Expected blank space");
            click(mc, 1);
            check(book.contextMenu instanceof ContextMenu, "Missing blank-space menu");
            checkMenu((ContextMenu) book.contextMenu, true);
            System.out.println("AUTHOR_TREE_SELECT right-click x=" + treeX + " y=" + treeY + " cancel=" + !cancelled);
            nextTreeStep(cancelled ? 4 : 2);
            return;
        }
        if (treeStep == 2 || treeStep == 3 || treeStep == 10) {
            ContextMenu menu = (ContextMenu) book.contextMenu;
            Widget row = menu.widgets.get(treeStep == 3 ? 0 : menu.widgets.size() - 1);
            if (!wheelTo(mc, menu, row)) return;
            check(wheelEvents > 0, "Expected wheel input");
            System.out.println("AUTHOR_MENU_EDGE step=" + treeStep + " title=" + row.getTitle().getString()
                    + " scroll=" + menu.getScrollY() + " wheel=" + wheelEvents);
            photo(mc, treeStep == 2 ? "menu-last.png" : treeStep == 3 ? "menu-first.png" : "add-task.png");
            nextTreeStep(treeStep + 1);
            return;
        }
        if (treeStep == 4) {
            ContextMenu menu = (ContextMenu) book.contextMenu;
            String title = TaskTypes.TYPES.get(new ResourceLocation(METRIC[0])).getDisplayName().getString();
            ContextMenu.CButton stock = menu.widgets.stream().filter(ContextMenu.CButton.class::isInstance)
                    .map(ContextMenu.CButton.class::cast).filter(b -> title.equals(b.getTitle().getString()))
                    .findFirst().orElseThrow(() -> new AssertionError("No menu entry " + title));
            if (!wheelTo(mc, menu, stock)) return;
            if (cancelled) photo(mc, "placement.png");
            System.out.println("AUTHOR_MENU_HIT x=" + cursorX + " y=" + cursorY + " hover=true scroll=" + menu.getScrollY());
            click(mc, 0);
            check(screen() instanceof EditConfigScreen && book.contextMenu == null, "Stock menu did not dismiss into editor");
            create(chapter, 0, !cancelled);
            nextTreeStep(5);
            return;
        }
        if (treeStep == 5) {
            Button action = field(screen(), cancelled ? "buttonAccept" : "buttonCancel", Button.class);
            if (!point(mc, action.getX() + action.width / 2, action.getY() + action.height / 2) || !action.isMouseOver()) return;
            photo(mc, cancelled ? "draft.png" : "cancel-action.png");
            System.out.println("AUTHOR_MENU_ACTION " + (cancelled ? "accept" : "cancel") + " x=" + cursorX + " y=" + cursorY);
            click(mc, 0);
            check(screen() == file.questScreen, "Native action did not return to tree");
            System.out.println((cancelled ? "AUTHOR_SEND " : "AUTHOR_CANCEL ") + METRIC[0] + " " + stockTerms);
            if (cancelled) {
                sent = 1;
                nextTreeStep(8);
            } else {
                mc.player.chat("/weft_cancel");
                nextTreeStep(6);
            }
            return;
        }
        if (treeStep == 6) {
            if (!seen("cancelled") || treeTicks < 8) return;
            check(chapter.quests.isEmpty() && book.contextMenu == null, "Cancel left a quest or menu");
            photo(mc, "cancelled.png");
            cancelled = true;
            nextTreeStep(1);
            return;
        }
        if (treeStep == 8) {
            Task stock = find(chapter, 0);
            if (stock == null) return;
            if (!point(mc, mc.getWindow().getGuiScaledWidth() / 2 + 55, mc.getWindow().getGuiScaledHeight() / 2 + 35)
                    || treeTicks < 12) return;
            check(chapter.quests.size() == 1 && book.contextMenu == null, "Unexpected placement");
            photo(mc, "saved.png");
            book.open(stock.quest, true);
            nextTreeStep(9);
            return;
        }
        if (treeStep == 9) {
            for (Widget widget : book.viewQuestPanel.panelTasks.widgets) {
                if (!(widget instanceof dev.ftb.mods.ftbquests.gui.quests.AddTaskButton)) continue;
                if (!point(mc, widget.getX() + widget.width / 2, widget.getY() + widget.height / 2)
                        || !widget.isMouseOver()) return;
                click(mc, 0);
                check(book.contextMenu instanceof ContextMenu, "Missing add-task menu");
                checkMenu((ContextMenu) book.contextMenu, false);
                nextTreeStep(10);
                return;
            }
            return;
        }
        if (treeStep == 11) {
            ContextMenu menu = (ContextMenu) book.contextMenu;
            if (!point(mc, menu.getX() + menu.width - 4, menu.getY() + 2)) return;
            click(mc, 0);
            check(book.contextMenu == menu && menu.getScrollY() == 0, "Track click did not return to top");
            System.out.println("AUTHOR_MENU_TRACK top");
            nextTreeStep(12);
            return;
        }
        if (treeStep == 12) {
            ContextMenu menu = (ContextMenu) book.contextMenu;
            int outside = menu.getX() > 1 ? 1 : mc.getWindow().getGuiScaledWidth() - 1;
            if (!point(mc, outside, 5)) return;
            check(!menu.isMouseOver(), "Expected cursor outside menu");
            click(mc, 0);
            check(book.contextMenu == null, "Add-task menu stayed open");
            book.closeQuest();
            nextTreeStep(13);
            return;
        }
        if (treeImages.get() == 8) {
            System.out.println("AUTHOR_TREE_PASS captures=8 wheel=" + wheelEvents);
            nextTreeStep(14);
        }
    }

    private static void create(Chapter chapter, int i, boolean cancel) throws Exception {
        TaskType type = TaskTypes.TYPES.get(new ResourceLocation(METRIC[i]));
        int[] callbacks = {0};
        boolean fromTree = i == 0;
        if (!fromTree) type.getGuiProvider().openCreationGui(() -> {}, new Quest(chapter), task -> {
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
        if (fromTree) {
            stockTerms = terms;
            return;
        }
        save.onClicked(MouseButton.LEFT);
        check(callbacks[0] == 1, "Callback count " + METRIC[i]);
        System.out.println("AUTHOR_SEND " + METRIC[i] + " " + terms);
    }

    private static boolean hover(Minecraft mc, ClientQuestFile file, Task task, int i, boolean above) throws Exception {
        return hover(mc, file, task, i, above, null);
    }

    private static boolean hover(Minecraft mc, ClientQuestFile file, Task task, int i, boolean above, String proxy) throws Exception {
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
            boolean denied = "proxy-denied".equals(proxy);
            String expected = denied ? "Access blocked. Ask the team owner to check permissions." : above ? ABOVE[i] : BELOW[i];
            if (ticks % 100 == 0) System.out.println("AUTHOR_HOVER_WAIT " + METRIC[i] + " hover="
                    + button.isMouseOver() + " expected=" + expected + " progress=" + progress + " " + lines);
            if (!button.isMouseOver() || !lines.contains(expected)) {
                stable = 0;
                return false;
            }
            if (!above && i >= OFFLINE_START) check(lines.stream().noneMatch(line -> line.startsWith("Current ")),
                    "Unexpected current reading on missing or offline target " + lines);
            if (above && i == 0 && lines.stream().noneMatch(line -> line.startsWith("Recent readings ")))
                return false;
            if (++stable < 12) return false;
            stable = 0;
            dev.ftb.mods.ftbquests.gui.quests.ViewQuestPanel panel = file.questScreen.viewQuestPanel;
            int width = mc.getWindow().getGuiScaledWidth();
            check(panel.getX() >= 0 && panel.getX() + panel.width <= width && panel.buttonClose.getX() >= 0
                    && panel.buttonClose.getX() + panel.buttonClose.width <= width, "Clipped panel " + METRIC[i]);
            String full = ((MeasurementTask) task).fullObjective().getString();
            String heading = task.quest.getTitle().getString();
            check(lines.contains(full) || lines.stream().anyMatch(line -> (heading + " " + line).equals(full)),
                    "Incomplete objective " + lines);
            if (denied) check(lines.size() == 4 && lines.get(0).equals(full) && lines.get(1).equals("0:00 / 1:00 [0%]")
                    && lines.get(2).equals("1200 of 1200 ticks left · Grace remaining 0 ticks")
                    && lines.get(3).equals(expected), "Denial disclosed extra data " + lines);
            System.out.println("AUTHOR_LAYOUT " + METRIC[i] + " width=" + width + " panel=" + panel.getX() + "+"
                    + panel.width + " close=" + panel.buttonClose.getX() + "+" + panel.buttonClose.width + " title=" + heading);
            System.out.println((proxy != null ? "AUTHOR_PROXY " + proxy + " " : above ? "AUTHOR_ABOVE " : "AUTHOR_HOVER ") + METRIC[i]
                    + " hovered=true progress=" + progress + "/" + DURATION + " " + lines);
            String name = (proxy != null ? proxy : (above ? "above-" : "below-") + i) + ".png";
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

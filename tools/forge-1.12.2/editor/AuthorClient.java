package dev.nstut.questweft;

import static dev.nstut.questweft.EditorChecks.*;
import com.feed_the_beast.ftblib.lib.config.ConfigGroup;
import com.feed_the_beast.ftblib.lib.gui.*;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfig;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfigValue;
import com.feed_the_beast.ftbquests.client.ClientQuestFile;
import com.feed_the_beast.ftbquests.gui.tree.ButtonTask;
import com.feed_the_beast.ftbquests.gui.tree.GuiQuestTree;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.task.Task;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** No local creation callback. FTB must assign and echo each task ID. */
@Mod.EventBusSubscriber(modid="questweft", value=Side.CLIENT)
public final class AuthorClient {
    static File root;
    static GuiQuestTree tree;
    static boolean reader, missing, cancelled;
    static int ticks, goal, phase, since, stable;
    static final String[] targets = {"64","16","1","128","2"};
    static int extra;
    static final String[][] searches = {
        {"questweft:fluid", "choose_fluid", "water", "Water", "filter", "water"},
        {"questweft_mekanism:chemical_consumption", "choose_filter", "oxygen", "[oxygen]", "output", "oxygen"},
        {"questweft_ae2:assembly", "choose_recipe", "stick", "[minecraft:stick]", "recipe", "minecraft:stick"},
        {"questweft:compound", "choose_member", "", "items", "members", ""},
        {"questweft_ae2:fluid_stock", "choose_fluid", "water", "Water", "filter", "water"},
        {"questweft_refined_storage:fluid_stock", "choose_fluid", "water", "Water", "filter", "water"},
        {"questweft_mekanism:chemical_stock", "choose_filter", "oxygen", "[oxygen]", "filter", "oxygen"}
    };
    static final int[] steps = {0,6,8,10,12};
    static final String[] lows = {"63 items","0 RPM","0 active","0 items","0 disks"};
    static final String[] highs = {"65 items","16 RPM","1 active","192 items","3 disks"};

    public static void start() {
        root = new File(System.getProperty("questweft.diagnosticRoot"));
        reader = flag("reader");
        missing = flag("missing");
        Minecraft mc = Minecraft.getMinecraft();
        mc.gameSettings.guiScale = reader ? 2 : 1;
        mc.gameSettings.pauseOnLostFocus = false;
        mc.displayGuiScreen(new GuiConnecting(mc.currentScreen, mc, "127.0.0.1", 25594));
    }
    static boolean flag(String name) { return new File(root, name).isFile(); }
    static void mark(String name) throws Exception { new File(root, name).createNewFile(); }
    // A slow renderer can run several client ticks before FTBLib gets a draw event.
    // Wait for the real menu viewport and field overlays before clicking or capturing.
    static boolean drawn;
    @SubscribeEvent public static void drew(net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Post event) {
        drawn = true;
    }
    static void next(int n) { phase = n; since = ticks; drawn = false; }
    static void shot(String label) {
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, "author-" + label + ".png", mc.displayWidth,
                mc.displayHeight, mc.getFramebuffer());
    }
    static void finish(String outcome) {
        System.out.println("AUTHOR_SUCCESS " + outcome);
        root = null;
        Minecraft.getMinecraft().shutdown();
    }

    private static void search(int elapsed) throws Exception {
        String[] args = searches[extra];
        switch (phase) {
            case 0:
                AuthorClicks.open(tree, args[0], goal);
                next(1);
                break;
            case 1:
                AuthorClicks.choose(tree, args[0], goal);
                next(2);
                break;
            case 2:
                editor = (GuiEditConfig)screen();
                fields = ((ConfigGroup)field(editor, "group")).getValueTree().get(0).getGroup();
                row(args[1]);
                next(3);
                break;
            case 3:
                type(args[2]);
                next(4);
                break;
            case 4:
                if (elapsed < 15) return;
                java.lang.reflect.Field panel = com.feed_the_beast.ftblib.lib.gui.misc.GuiButtonListBase.class.getDeclaredField("panelButtons");
                panel.setAccessible(true);
                Panel list = (Panel)panel.get(screen());
                shot("search-" + extra);
                for (Widget row : list.widgets) {
                    String label = ((SimpleTextButton)row).getTitle();
                    System.out.println("AUTHOR_MATCH " + label);
                    if (extra == 3 || label.contains(args[3])) {
                        click(row);
                        next(5);
                        return;
                    }
                }
                throw new AssertionError("Missing choice " + args[3]);
            case 5:
                String selected = fields.getValue(args[4]).getString();
                check(!selected.isEmpty() && (extra == 3 || selected.equals(args[5])) && EditorDraft.valid(fields), selected);
                System.out.println("AUTHOR_SELECTED " + args[0] + " " + selected + " " + editor.getTitle());
                shot("selection-" + extra);
                button("buttonCancel");
                extra++;
                next(0);
        }
    }

    static Task find() {
        for (Quest q : tree.selectedChapter.quests) for (Task t : q.tasks) {
            if (test[0].equals(t.getType().getRegistryName().toString())) {
                NBTTagCompound tag = state(t);
                check(t.id != 0 && tag.getString("filter").equals(test[3])
                        && tag.getLong("threshold") == Long.parseLong(targets[goal])
                        && tag.getInteger("duration") == 100, tag);
                return t;
            }
        }
        return null;
    }

    @SubscribeEvent public static void drive(TickEvent.ClientTickEvent event) throws Exception {
        if (root == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (++ticks > 2200 || ticks - since > 600) throw new AssertionError("Author timeout " + goal + "/" + phase);
        if (mc.player == null || !ClientQuestFile.existsWithTeam()) return;
        ClientQuestFile file = ClientQuestFile.INSTANCE;
        if (file.canEdit() == reader) return;
        if (goal == CASES.length) {
            if (flag(reader ? "complete" : "saved")) finish(reader ? "reader" : "writer");
            return;
        }
        test = CASES[goal];
        if (tree == null) {
            tree = file.questTreeGui;
            tree.openGui();
            tree.selectChapter(file.chapters.get(0));
            check(tree.selectedChapter.quests.size() == (reader || missing ? 5 : 0), "Initial chapter");
            next(0);
            return;
        }
        int elapsed = ticks - since;
        if (reader) { observe(mc, file); return; }
        if (elapsed < 5 || !drawn) return;
        if (!missing && cancelled && extra < searches.length && (extra != 3 || goal > 0)) {
            search(elapsed);
            return;
        }
        switch (phase) {
            case 0:
                if (!cancelled && !missing) shot("blank");
                AuthorClicks.open(tree, test[0], missing ? 5 : goal);
                next(1);
                break;
            case 1:
                if (!cancelled && !missing) shot("menu");
                AuthorClicks.choose(tree, test[0], missing ? 5 : goal);
                next(2);
                break;
            case 2:
                editor = (GuiEditConfig)screen();
                fields = ((ConfigGroup)field(editor, "group")).getValueTree().get(0).getGroup();
                number("threshold", targets[goal]);
                if (!cancelled) {
                    check(editor.getTitle().contains("64 items (once)"), editor.getTitle());
                    System.out.println("AUTHOR_ONCE " + editor.getTitle());
                }
                if (!cancelled) {
                    enterNumber("duration", "100");
                    next(14);
                    break;
                }
                number("duration", "100");
                if (goal == 1 || goal == 2) {
                    row("filter");
                    type("minecraft:stone");
                    next(12);
                    break;
                }
                chooseTarget();
                break;
            case 12:
            case 13:
                String invalid = phase == 12 ? "minecraft:stone" : "minecraft:chest";
                String reason = FieldHint.message(screen());
                check(reason.contains(goal == 1 ? "Create" : "Mekanism"), reason);
                shot("blocked-" + goal + "-" + phase);
                screen().keyPressed(Keyboard.KEY_RETURN, '\r');
                check(fields.getValue("filter").getString().equals(invalid), invalid);
                button("buttonAccept");
                editor.onClosedByKey(Keyboard.KEY_ESCAPE);
                check(screen() == editor && !EditorDraft.valid(fields) && editor.getTitle().contains(reason),
                        "Accepted incompatible " + invalid);
                System.out.println("AUTHOR_INCOMPATIBLE " + test[0] + " " + invalid + " " + reason);
                if (phase == 12) {
                    row("filter");
                    for (int i = 0; i < invalid.length(); i++) screen().keyPressed(Keyboard.KEY_BACK, '\b');
                    type("minecraft:chest");
                    next(13);
                } else chooseTarget();
                break;
            case 14:
                hint("duration-time", "5 seconds");
                finishNumber("duration", "100", true);
                enterNumber("interval", "4");
                next(15);
                break;
            case 15:
                hint("interval", "0.2 seconds");
                finishNumber("interval", "4", true);
                enterNumber("duration", "-1");
                next(9);
                break;
            case 9:
                hint("duration", "whole ticks");
                finishNumber("duration", "-1", false);
                enterNumber("threshold", "7mB");
                next(10);
                break;
            case 10:
                hint("threshold", "without units");
                finishNumber("threshold", "7mB", false);
                check(editor.getTitle().contains("64 items for 100 ticks"), editor.getTitle());
                System.out.println("AUTHOR_PRESERVED " + editor.getTitle());
                if (missing) {
                    check(!Loader.isModLoaded("refinedstorage"), "RS loaded");
                    row("filter");
                    check(screen() instanceof GuiEditConfigValue, "No filter dialog");
                    type("refinedstorage:storage_disk");
                    next(11);
                } else next(3);
                break;
            case 11:
                hint("filter", "registered item");
                screen().keyPressed(Keyboard.KEY_RETURN, '\r');
                check(fields.getValue("filter").getString().equals("refinedstorage:storage_disk"), "Filter not typed");
                button("buttonAccept");
                check(screen() == editor && !EditorDraft.valid(fields), "Missing resource accepted");
                System.out.println("AUTHOR_REJECT " + editor.getTitle());
                next(3);
                break;
            case 3:
                check(editor.getTitle().contains(missing ? "registered item" : "100 ticks"), editor.getTitle());
                shot(missing ? "missing" : "cancel");
                button("buttonCancel");
                next(7);
                break;
            case 4:
                if (elapsed >= 14 && select()) {
                    Mouse.setCursorPosition(4,4);
                    next(5);
                }
                break;
            case 5:
                check(editor.getTitle().contains(targets[goal] + " " + test[4] + " for 100 ticks"), editor.getTitle());
                shot("draft-" + goal);
                button("buttonAccept");
                next(6);
                break;
            case 6:
                Task echo = find();
                if (echo != null) {
                    check(tree.selectedChapter.quests.size() == goal + 1, "Unexpected creation");
                    System.out.println("AUTHOR_ECHO " + echo.getCodeString() + " " + test[0] + " " + state(echo));
                    goal++;
                    next(0);
                }
                break;
            case 7:
                if (elapsed >= 20) { mark("cancel"); next(8); }
                break;
            case 8:
                if (flag("cancel-ok")) {
                    if (missing) finish("missing");
                    else { cancelled = true; next(0); }
                }
        }
    }

    static void chooseTarget() throws Exception {
        row(test[1]);
        query = test[2].toLowerCase(Locale.ROOT);
        type(query);
        next(4);
    }

    static void hint(String field, String expected) {
        String message = FieldHint.message(screen());
        check(message.contains(expected), field + " explanation: " + message);
        System.out.println("AUTHOR_HINT " + field + " " + message);
        shot("hint-" + field);
    }

    static void observe(Minecraft mc, ClientQuestFile file) throws Exception {
        Task t = find();
        check(t != null, "No saved task");
        if (tree.getViewedQuest() != t.quest) {
            tree.viewQuest(t.quest);
            return;
        }
        long progress = file.self.getTaskData(t).progress;
        if (phase == 2) {
            if (progress < 100) return;
            check(progress == 100, "Excess progress");
            System.out.println("AUTHOR_HELD " + t.getCodeString() + " " + test[0] + " progress=" + progress);
            mark("step-" + (steps[goal] + 1));
            goal++;
            next(0);
            return;
        }
        for (Widget w : tree.viewQuestPanel.panelTasks.widgets) {
            if (!(w instanceof ButtonTask) || ((ButtonTask)w).task != t) continue;
            int scale = new ScaledResolution(mc).getScaleFactor();
            Mouse.setCursorPosition((w.getX()+w.width/2)*scale, mc.displayHeight-(w.getY()+w.height/2)*scale);
            List<String> lines = new ArrayList<>();
            ((ButtonTask)w).addMouseOverText(lines);
            String text = TextFormatting.getTextWithoutFormattingCodes(String.join(" | ", lines));
            if (ticks % 40 == 0) System.out.println("AUTHOR_POLL " + text);
            if (!text.contains("Current: " + (phase == 0 ? lows : highs)[goal])) { stable = 0; return; }
            if (phase == 0 && goal > 0) {
                String[] hints = {"", "rotational power", "recipe inputs", "ME storage", "matching disks"};
                check(text.contains(hints[goal]) && !text.contains("input side"), text);
            }
            if (++stable < 12) return;
            if (phase == 1 && progress == 0) return;
            check((phase == 0 ? progress == 0 : progress > 0 && progress < 100), text);
            System.out.println("AUTHOR_PROGRESS " + t.getCodeString() + " " + test[0] + " phase=" + phase
                    + " progress=" + progress + " " + text);
            shot("watch-" + goal + "-" + phase);
            if (phase == 0) mark("step-" + steps[goal]);
            stable = 0;
            next(phase + 1);
            return;
        }
    }
}

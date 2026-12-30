package dev.nstut.questweft;

import com.feed_the_beast.ftblib.lib.config.ConfigGroup;
import com.feed_the_beast.ftblib.lib.config.ConfigValueInstance;
import com.feed_the_beast.ftblib.lib.gui.*;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfig;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiEditConfigValue;
import com.feed_the_beast.ftblib.lib.gui.misc.GuiSelectItemStack;
import com.feed_the_beast.ftblib.lib.io.DataIn;
import com.feed_the_beast.ftblib.lib.io.DataOut;
import com.feed_the_beast.ftblib.lib.util.misc.MouseButton;
import com.feed_the_beast.ftbquests.client.ClientQuestFile;
import com.feed_the_beast.ftbquests.quest.Chapter;
import com.feed_the_beast.ftbquests.quest.Quest;
import com.feed_the_beast.ftbquests.quest.task.Task;
import com.feed_the_beast.ftbquests.quest.task.TaskType;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.File;
import java.lang.reflect.Field;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;

/** Test-only client. Dispatch keys and hit-tested mouse presses through FTBLib 5.4.7.2. */
@Mod.EventBusSubscriber(modid = "questweft", value = Side.CLIENT)
public final class EditorChecks {
    static final String[][] CASES = {
            {"questweft:items", "choose_item", "Bread", "minecraft:bread", "items"},
            {"questweft_create:rpm", "choose_block", "Millstone", "create:millstone", "RPM"},
            {"questweft_mekanism:machine_active", "choose_block", "Crusher", "mekanism:machineblock", "active"},
            {"questweft_ae2:item_stock", "choose_item", "Iron Ingot", "minecraft:iron_ingot", "items"},
            {"questweft_refined_storage:disks", "choose_disk", "4k Storage Disk", "refinedstorage:storage_disk@1", "disks"}
    };
    static int index = -1, frame, saves;
    static GuiEditConfig editor;
    static ConfigGroup fields;
    static Task task;
    static String[] test;
    static String query;
    static String threshold;
    static NBTTagCompound original;
    static File folder;
    static boolean restart;

    public static void start() {
        Minecraft mc = Minecraft.getMinecraft();
        folder = new File(mc.gameDir, "editor-fixture");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new AssertionError("No fixture directory");
        restart = new File(folder, "reopen").isFile();
        mc.gameSettings.pauseOnLostFocus = false;
        index = 0;
    }

    static void check(boolean ok, Object message) {
        if (!ok) throw new AssertionError(test[0] + " frame=" + frame + " " + message);
    }

    static Object field(Object gui, String name) throws Exception {
        Field member = gui.getClass().getDeclaredField(name);
        member.setAccessible(true);
        return member.get(gui);
    }

    static GuiBase screen() {
        return ((GuiWrapper) Minecraft.getMinecraft().currentScreen).getGui();
    }

    static void click(Widget button) {
        GuiBase gui = screen();
        int x = button.getX() + button.width / 2;
        int y = button.getY() + button.height / 2;
        gui.updateGui(x, y, 0);
        check(button.isMouseOver(), "Not under cursor at " + x + "," + y);
        check(gui.mousePressed(MouseButton.LEFT), "Missed click " + button);
        gui.mouseReleased(MouseButton.LEFT);
    }

    static void button(String name) throws Exception {
        click((Widget) field(screen(), name));
    }

    static void row(String key) throws Exception {
        Panel rows = (Panel) field(editor, "configPanel");
        for (Widget row : rows.widgets) {
            if (row.getClass().getName().endsWith("$ButtonConfigEntry")
                    && ((ConfigValueInstance) field(row, "inst")).getValue() == fields.getValue(key)) {
                click(row);
                return;
            }
        }
        throw new AssertionError("Missing " + key);
    }

    static void type(String text) {
        for (char c : text.toCharArray()) {
            int key = c == ' ' ? Keyboard.KEY_SPACE : c == '-' ? Keyboard.KEY_MINUS
                    : Keyboard.getKeyIndex(String.valueOf(c).toUpperCase(Locale.ROOT));
            check(screen().keyPressed(key, c), "Ignored key " + c);
        }
    }

    static void number(String key, String text) throws Exception {
        enterNumber(key, text);
        boolean valid = text.matches("[0-9]+");
        finishNumber(key, text, valid);
    }

    static void enterNumber(String key, String text) throws Exception {
        row(key);
        check(screen() instanceof GuiEditConfigValue, "No number editor");
        TextBox box = (TextBox) field(screen(), "textBox");
        int length = box.getText().length();
        for (int i = 0; i < length; i++) screen().keyPressed(Keyboard.KEY_BACK, '\b');
        type(text);
        boolean valid = text.matches("[0-9]+");
        check(text.equals(box.getText()) && valid == box.isTextValid(), "Validation " + box.getText());
    }

    static void finishNumber(String key, String text, boolean valid) throws Exception {
        screen().keyPressed(Keyboard.KEY_RETURN, '\r');
        if (!valid) {
            check(screen() != editor, "Invalid value accepted " + text);
            button("buttonCancel");
            System.out.println("FULL_EDITOR_INVALID_NUMBER " + test[0] + " " + key + "=" + text);
        }
        check(screen() == editor, "Did not return from " + key);
    }

    static void capture(String label) {
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, "full-" + index + "-" + label + ".png",
                mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    static NBTTagCompound state(Task current) {
        NBTTagCompound tag = new NBTTagCompound();
        current.writeData(tag);
        return tag;
    }

    static void open(Task current) {
        task = current;
        saves = 0;
        ConfigGroup root = ConfigGroup.newGroup("ftbquests");
        fields = task.createSubGroup(root);
        task.getConfig(fields);
        editor = new GuiEditConfig(root, (group, sender) -> saves++);
        editor.openGui();
        org.lwjgl.input.Mouse.setCursorPosition(5, 5);
    }

    static void verifyPreviousProcess() throws Exception {
        NBTTagCompound stored = CompressedStreamTools.read(new File(folder, index + ".nbt"));
        Task loaded = TaskType.createTask(new Quest(new Chapter(new ClientQuestFile())), test[0]);
        loaded.readData(stored);
        open(loaded);
        check(state(loaded).equals(stored) && test[3].equals(stored.getString("filter"))
                && stored.getLong("threshold") == Long.parseLong(threshold) && stored.getInteger("duration") == 1200
                && editor.getTitle().contains(threshold + " " + test[4] + " for 1200 ticks"), stored);
        System.out.println("FULL_EDITOR_REOPEN " + test[0] + " " + editor.getTitle() + " " + test[3]);
        button("buttonCancel");
        check(stored.equals(state(loaded)), "Cancel changed previous process task");
    }

    static void reopen() throws Exception {
        NBTTagCompound saved = state(task);
        check(saved.getString("filter").equals(test[3]), saved);
        check(saved.getLong("threshold") == Long.parseLong(threshold) && saved.getInteger("duration") == 1200, saved);
        File file = new File(folder, index + ".nbt");
        CompressedStreamTools.write(saved, file);
        Quest quest = new Quest(new Chapter(new ClientQuestFile()));
        Task disk = TaskType.createTask(quest, test[0]);
        disk.readData(CompressedStreamTools.read(file));
        check(saved.equals(state(disk)), "Disk mismatch " + state(disk));
        Task copy = TaskType.createTask(quest, test[0]);
        ByteBuf bytes = Unpooled.buffer();
        try {
            disk.writeNetData(new DataOut(bytes));
            copy.readNetData(new DataIn(bytes));
            check(!bytes.isReadable() && saved.equals(state(copy)), "Network mismatch " + state(copy));
        } finally {
            bytes.release();
        }
        open(copy);
        check(editor.getTitle().contains(threshold + " " + test[4] + " for 1200 ticks"), editor.getTitle());
        original = state(copy);
    }

    static boolean select() throws Exception {
        GuiSelectItemStack picker = (GuiSelectItemStack) screen();
        Panel results = (Panel) field(picker, "panelStacks");
        if (results.widgets.isEmpty() || results.widgets.size() > 45) return false;
        for (Widget result : results.widgets) {
            ItemStack stack = (ItemStack) field(result, "stack");
            if (!stack.getDisplayName().toLowerCase(Locale.ROOT).contains(query)) return false;
        }
        for (Widget result : results.widgets) {
            ItemStack stack = (ItemStack) field(result, "stack");
            String key = String.valueOf(stack.getItem().getRegistryName());
            if (test[1].equals("choose_disk")) key += "@" + stack.getMetadata();
            if (!key.equals(test[3])) continue;
            if (task != null) capture("search");
            click(result);
            button("buttonAccept");
            check(screen() == editor && fields.getValue("filter").getString().equals(key), key);
            System.out.println("FULL_EDITOR_PICK " + test[0] + " query=" + query + " selected=" + key);
            return true;
        }
        throw new AssertionError("No " + test[3] + " in results for " + query);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) throws Exception {
        if (index < 0 || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        switch (++frame) {
            case 1:
                test = CASES[index];
                query = test[2].toLowerCase(Locale.ROOT);
                threshold = new String[]{"64", "16", "1", "128", "2"}[index];
                mc.gameSettings.guiScale = 2;
                if (restart) verifyPreviousProcess();
                open(TaskType.createTask(new Quest(new Chapter(new ClientQuestFile())), test[0]));
                check(editor.getTitle().contains("(once)") || !EditorDraft.valid(fields), editor.getTitle());
                if (index == 2) {
                    number("threshold", "33");
                    check(!EditorDraft.valid(fields) && editor.getTitle().contains("0 or 1"), editor.getTitle());
                    button("buttonAccept");
                    check(screen() == editor && saves == 0, "Single machine accepted 33");
                    System.out.println("FULL_EDITOR_FLAG rejected single machine target 33");
                }
                number("threshold", threshold);
                number("duration", "1200");
                number("duration", "-1");
                number("threshold", "7mB");
                check(state(task).getInteger("duration") == 1200, "Invalid duration changed draft");
                fields.getValue("filter").setValueFromString(null, test[1].equals("choose_disk")
                        ? "refinedstorage:storage_disk@7" : "unavailable:missing", false);
                check(!EditorDraft.valid(fields) && editor.getTitle().contains("§c"), editor.getTitle());
                button("buttonAccept");
                editor.onClosedByKey(Keyboard.KEY_ESCAPE);
                check(screen() == editor && saves == 0, "Invalid filter saved");
                check(state(task).getLong("threshold") == Long.parseLong(threshold), "Lost threshold");
                org.lwjgl.input.Mouse.setCursorPosition(5, 5);
                System.out.println("FULL_EDITOR_REJECT " + test[0] + " " + editor.getTitle());
                break;
            case 6:
                capture("invalid");
                row(test[1]);
                check(screen() instanceof GuiSelectItemStack, "No item selector");
                type(query);
                check(query.equals(((TextBox) field(screen(), "searchBox")).getText()), "Search input lost");
                break;
            case 17:
                if (!select()) break;
                frame = 400;
                break;
            case 399:
                throw new AssertionError("Search timeout for " + query);
            case 406:
                check(editor.getTitle().contains(threshold + " " + test[4] + " for 1200 ticks"), editor.getTitle());
                capture("scale2");
                button("buttonAccept");
                check(saves == 1, "Valid draft refused");
                mc.gameSettings.guiScale = 1;
                reopen();
                break;
            case 402:
            case 408:
                org.lwjgl.input.Mouse.setCursorPosition(5, 5);
                break;
            case 412:
                capture("scale1");
                number("duration", "0");
                check(editor.getTitle().contains(" (once)"), editor.getTitle());
                button("buttonCancel");
                check(original.equals(state(task)), "Cancel changed saved objective " + state(task));
                System.out.println("FULL_EDITOR_OK " + test[0] + " " + original);
                frame = 0;
                if (++index == CASES.length) {
                    index = -1;
                    System.out.println("FULL_EDITOR_COMPLETE");
                    mc.shutdown();
                }
                break;
            default:
                if (frame > 17 && frame < 399 && select()) frame = 400;
        }
    }
}

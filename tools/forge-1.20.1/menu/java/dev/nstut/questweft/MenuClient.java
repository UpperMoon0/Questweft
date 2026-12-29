package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.config.ConfigValue;
import dev.ftb.mods.ftblibrary.config.ui.EditConfigScreen;
import dev.ftb.mods.ftblibrary.ui.*;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import org.lwjgl.glfw.GLFW;
import java.nio.file.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class MenuClient {
    private static int step, ticks;
    private static boolean saved, backwards;
    private static final java.util.List<String> seen = new java.util.ArrayList<>();
    private static double qx, qy;
    private static QuestScreen book;
    private static final Path ROOT = Path.of(System.getProperty("questweft.loopbackDir"));
    private static final Minecraft MC = Minecraft.getInstance();

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        var field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static void move(int x, int y) throws ReflectiveOperationException {
        var window = MC.getWindow();
        check(x >= 0 && y >= 0 && x < window.getGuiScaledWidth() && y < window.getGuiScaledHeight(),
                "Offscreen pointer " + x + "," + y);
        var move = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        move.invoke(MC.mouseHandler, window.getWindow(),
                x * (double) window.getScreenWidth() / window.getGuiScaledWidth(),
                y * (double) window.getScreenHeight() / window.getGuiScaledHeight());
    }

    private static void click(int x, int y, int button) throws ReflectiveOperationException {
        move(x, y);
        var press = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
        press.setAccessible(true);
        long handle = MC.getWindow().getWindow();
        System.out.println("MENU_CLICK step=" + step + " x=" + x + " y=" + y + " button=" + button);
        press.invoke(MC.mouseHandler, handle, button, GLFW.GLFW_PRESS, 0);
        press.invoke(MC.mouseHandler, handle, button, GLFW.GLFW_RELEASE, 0);
    }

    private static void click(Widget w) throws ReflectiveOperationException {
        click(w.getX() + w.getWidth() / 2, w.getY() - (int) w.getParent().getScrollY() + w.getHeight() / 2, 0);
    }

    private static EditConfigScreen editor() {
        return (EditConfigScreen) ((ScreenWrapper) MC.screen).getGui();
    }

    private static void capture(String name) {
        Screenshot.grab(MC.gameDirectory, name + ".png", MC.getMainRenderTarget(),
                msg -> System.out.println("MENU_CAPTURE " + msg.getString()));
    }

    private static Widget entry(String id) throws ReflectiveOperationException {
        for (var w : editor().getWidgets()) {
            if (!(w instanceof Panel panel)) continue;
            for (var child : panel.getWidgets()) {
                if (child.getClass().getSimpleName().equals("ConfigEntryButton")
                        && ((ConfigValue<?>) field(child, "configValue")).id.equals(id)) return child;
            }
        }
        throw new AssertionError("No editor field " + id);
    }

    private static void input(String id, String value) throws Exception {
        var row = entry(id);
        var panel = row.getParent();
        int y = row.getY() + row.getHeight() / 2 - (int) panel.getScrollY();
        check(y >= panel.getY() && y < panel.getY() + panel.getHeight(), "Clipped field " + id + " at " + y);
        click(row);
        check(editor().anyModalPanelOpen(), "No text input for " + id);
        MC.screen.keyPressed(GLFW.GLFW_KEY_A, 0, GLFW.GLFW_MOD_CONTROL);
        for (char c : value.toCharArray()) MC.screen.charTyped(c, 0);
        MC.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        check(!editor().anyModalPanelOpen(), "Failed to enter " + id);
        var result = ((ConfigValue<?>) field(row, "configValue")).getValue();
        check(String.valueOf(result).equals(value), "Wanted " + value + " got " + result);
    }

    private static ContextMenu.CButton stock() {
        var menu = book.getContextMenu().orElseThrow();
        String title = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items")).getDisplayName().getString();
        return menu.getWidgets().stream().filter(ContextMenu.CButton.class::isInstance)
                .map(ContextMenu.CButton.class::cast).filter(b -> title.equals(b.getTitle().getString()))
                .findFirst().orElse(null);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || MC.player == null || ++ticks % 12 != 0) return;
        var file = ClientQuestFile.INSTANCE;
        if (file == null || !file.canEdit() || step == 20) return;
        var chapter = file.getChapter(0x201378);
        if (chapter == null) return;
        int w = MC.getWindow().getGuiScaledWidth(), h = MC.getWindow().getGuiScaledHeight();
        System.out.println("MENU_STEP " + step + " viewport=" + w + "x" + h);
        switch (step) {
            case 0 -> {
                check(chapter.getQuests().isEmpty(), "Expected blank chapter");
                book = ClientQuestFile.openGui();
                book.selectChapter(chapter);
                move(w / 2, h / 2);
            }
            case 1 -> {
                check(book.questPanel.isMouseOver(), "Quest panel not hovered");
                check(field(book, "selectedChapter") == chapter, "Selected chapter lost");
                qx = (double) field(book.questPanel, "questX");
                qy = (double) field(book.questPanel, "questY");
                click(w / 2, h / 2, 1);
            }
            case 2 -> {
                var menu = book.getContextMenu().orElseThrow();
                System.out.println("MENU_BOUNDS x=" + menu.getX() + " y=" + menu.getY() + " w=" + menu.getWidth()
                        + " h=" + menu.getHeight() + " rows=" + menu.getWidgets().size());
                check(menu.getX() >= 0 && menu.getY() >= 0 && menu.getX() + menu.getWidth() <= w
                        && menu.getY() + menu.getHeight() <= h, "Clipped menu");
                if (seen.isEmpty()) capture("menu");
                ContextMenu.CButton previous = null, next = null;
                for (var child : menu.getWidgets()) {
                    check(child.getX() >= 0 && child.getY() >= 0 && child.getX() + child.getWidth() <= w
                            && child.getY() + child.getHeight() <= h, "Clipped menu entry");
                    if (!(child instanceof ContextMenu.CButton row)) continue;
                    var title = row.getTitle().getString();
                    if (title.startsWith("Next page")) next = row;
                    else if (title.startsWith("Previous page")) previous = row;
                    else if (!backwards && !saved) seen.add(title);
                }
                if (!saved && !backwards) {
                    if (next != null) { click(next); return; }
                    var expected = TaskTypes.TYPES.values().stream().map(t -> t.getDisplayName().getString()).toList();
                    check(seen.size() == expected.size() + 1 && seen.subList(0, expected.size()).equals(expected),
                            "Lost, reordered, or duplicated a task");
                    System.out.println("MENU_ALL tasks=" + expected.size() + " plus Image");
                    capture("last");
                    backwards = true;
                }
                var b = stock();
                if (b == null) {
                    var arrow = saved ? next : previous;
                    check(arrow != null, "No path to stock");
                    click(arrow);
                    return;
                }
                System.out.println("MENU_STOCK x=" + b.getX() + " y=" + b.getY() + " w=" + b.getWidth());
                move(b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2);
            }
            case 3 -> {
                var b = stock();
                check(b.isMouseOver(), "Stock button not hovered");
                capture("placement");
                click(b);
            }
            case 4 -> input("threshold", saved ? "33" : "55");
            case 5 -> input("duration", "1200");
            case 6 -> input("filter", "minecraft:bread");
            case 7 -> {
                capture(saved ? "save" : "cancel");
                var bottom = editor().getWidgets().stream().filter(x -> x.getClass().getSimpleName().equals("BottomPanel")).findFirst().orElseThrow();
                click((Widget) field(bottom, saved ? "buttonAccept" : "buttonCancel"));
                if (saved) { step = 10; return; }
            }
            case 8 -> {
                check(MC.screen instanceof ConfirmScreen, "No confirmation");
                var yes = MC.screen.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                        .map(net.minecraft.client.gui.components.Button.class::cast)
                        .filter(b -> b.getMessage().getString().equals("Yes")).findFirst().orElseThrow();
                capture("confirm");
                click(yes.getX() + yes.getWidth() / 2, yes.getY() + yes.getHeight() / 2, 0);
            }
            case 9 -> {
                check(chapter.getQuests().isEmpty(), "Cancel submitted task");
                check(MC.screen instanceof ScreenWrapper wrapper && wrapper.getGui() == book
                        && field(book, "selectedChapter") == chapter, "Cancel lost the selected chapter");
                if (!Files.exists(ROOT.resolve("cancelled"))) {
                    capture("cancelled");
                    Files.createFile(ROOT.resolve("cancelled"));
                }
                if (!Files.exists(ROOT.resolve("blank"))) return;
                System.out.println("MENU_RETAINED chapter=" + chapter.getCodeString() + " quests=0");
                saved = true;
                move(w / 2, h / 2);
                step = 1;
                return;
            }
            case 10 -> {
                if (chapter.getQuests().isEmpty()) return;
                var quest = chapter.getQuests().iterator().next();
                if (quest.getTasks().isEmpty()) return;
                var task = quest.getTasks().iterator().next();
                check(qx == quest.getX() && qy == quest.getY(), "Incorrect placement");
                System.out.println("MENU_SYNC " + task.getCodeString() + " " + task.getAltTitle().getString());
                ClientQuestFile.openGui(quest, true);
            }
            case 11 -> capture("objective");
            case 12 -> {
                Files.createFile(ROOT.resolve("synced"));
                step = 20;
                return;
            }
        }
        step++;
    }
}

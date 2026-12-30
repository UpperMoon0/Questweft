package dev.nstut.questweft;

import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.client.gui.quests.TaskButton;
import dev.ftb.mods.ftbquests.quest.task.Task;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

import java.nio.file.Files;
import java.util.stream.Collectors;

import static dev.nstut.questweft.ObserverGameTest.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class ObserverClient {
    private static QuestScreen book;
    private static int phase, stable, ticks;
    private static long showing;
    private static volatile boolean saved;
    private static boolean capturing;

    private static TaskButton find(Panel panel, long id) throws ReflectiveOperationException {
        for (var widget : panel.getWidgets()) {
            if (widget instanceof TaskButton button) {
                var field = TaskButton.class.getDeclaredField("task");
                field.setAccessible(true);
                if (((Task) field.get(button)).id == id) return button;
            } else if (widget instanceof Panel child) {
                var found = find(child, id);
                if (found != null) return found;
            }
        }
        return null;
    }

    @SubscribeEvent public static void client(TickEvent.ClientTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || phase == 14) return;
        if (capturing) {
            if (saved) {
                Files.createFile(marker("seen-" + phase++));
                saved = capturing = false;
                stable = ticks = 0;
            }
            return;
        }
        var file = ClientQuestFile.INSTANCE;
        if (file == null || file.selfTeamData == null || !Files.exists(marker("ready-" + phase))) return;
        var row = Files.readString(marker("ready-" + phase)).split(" ");
        long id = Long.parseUnsignedLong(row[0], 16);
        var task = file.getTask(id);
        if (task == null) throw new AssertionError("Missing synchronized task " + row[0]);
        ticks++;
        if (showing != id) {
            String objective = row[0] + " " + task.getAltTitle().getString();
            if (!Files.readAllLines(marker("synced")).contains(objective)) throw new AssertionError(objective);
            System.out.println("OBSERVER_TITLE " + objective);
            mc.getToasts().clear();
            book = ClientQuestFile.openGui(file.getTask(id).getQuest(), true);
            showing = id;
            return;
        }
        var button = find(book.viewQuestPanel, id);
        if (button == null) {
            if (ticks % 100 == 0) System.out.println("OBSERVER_WAIT no task widget " + phase);
            return;
        }
        var window = mc.getWindow();
        double x = (button.getX() + button.getWidth() * 0.5) * window.getScreenWidth() / window.getGuiScaledWidth();
        double y = (button.getY() + button.getHeight() * 0.5) * window.getScreenHeight() / window.getGuiScaledHeight();
        var move = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        move.invoke(mc.mouseHandler, window.getWindow(), x, y);
        var list = new TooltipList();
        button.addMouseOverText(list);
        String text = list.getLines().stream().map(Component::getString).collect(Collectors.joining(" / "));
        if (ticks % 100 == 0) System.out.println("OBSERVER_WAIT " + phase + " hovered=" + button.isMouseOver() + " " + text);
        long progress = file.selfTeamData.getProgress(task);
        boolean value = row[1].equals("VALUE");
        String expected = value ? "Current " + row[2]
                : Component.translatable("questweft.observe." + row[1].toLowerCase(java.util.Locale.ROOT)).getString();
        boolean matches = value ? java.util.regex.Pattern.compile(expected + "(?![0-9])").matcher(text).find() : text.contains(expected);
        if (!button.isMouseOver() || !matches || (phase % 2 == 1) != (progress > 0)) {
            stable = 0;
            return;
        }
        if (++stable < 10) return;
        System.out.println("OBSERVER_VIEW " + phase + " " + text);
        capturing = true;
        Screenshot.grab(mc.gameDirectory, "observer-" + phase + ".png", mc.getMainRenderTarget(), message -> {
            System.out.println("OBSERVER_CAPTURE " + message.getString());
            saved = true;
        });
    }
}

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

import static dev.nstut.questweft.DiagnosticsGameTest.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class DiagnosticsClient {
    private static QuestScreen book;
    private static int phase, stable, ticks;
    private static long showing;
    private static int remaining;
    private static final java.util.regex.Pattern TIMERS = java.util.regex.Pattern.compile(
            "([0-9]+) of 1200 ticks left · Grace remaining ([0-9]+) ticks");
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
        if (mc.level == null || mc.player == null || phase == EXPECT.length
                || (phase == 10 && !Boolean.getBoolean("questweft.diagnosticPack"))) return;
        if (++ticks > 1800) throw new AssertionError("Timed out at " + phase);
        if (capturing) {
            if (saved) {
                Files.createFile(marker(phase++));
                saved = capturing = false;
                stable = ticks = 0;
            }
            return;
        }
        var file = ClientQuestFile.INSTANCE;
        long id = phase < 10 ? STOCK : phase < 12 ? GRID : MATRIX;
        if (file == null || file.selfTeamData == null || file.selfTeamData.isLocked() || file.getTask(id) == null) return;
        if (showing != id) {
            String draft = System.getenv("QUESTWEFT_DRAFT");
            if (id == STOCK && draft != null) {
                String title = file.getTask(id).getAltTitle().getString();
                if (!title.equals(Files.readString(java.nio.file.Path.of(draft, "stock.txt"))))
                    throw new AssertionError("Client objective differs from editor: " + title);
                System.out.println("DIAG_TITLE " + title);
            }
            mc.getToasts().clear();
            book = ClientQuestFile.openGui(file.getTask(id).getQuest(), true);
            showing = id;
            return;
        }
        var button = find(book.viewQuestPanel, id);
        if (button == null) {
            if (ticks % 100 == 0) System.out.println("DIAG_WAIT no task widget " + phase);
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
        if (ticks % 100 == 0) System.out.println("DIAG_WAIT " + phase + " hovered=" + button.isMouseOver() + " " + text);
        if (!button.isMouseOver() || !text.contains(EXPECT[phase])) {
            stable = 0;
            return;
        }
        if (++stable < 12) return;
        if (phase == 4) {
            var details = new TooltipList();
            file.getTask(id).addMouseOverText(details, file.selfTeamData);
            var lines = details.getLines().stream().map(Component::getString).toList();
            if (!lines.equals(java.util.List.of(
                    Component.translatable("questweft.observe.remaining", 1200, 1200, 100).getString(),
                    Component.translatable("questweft.observe.denied").getString())))
                throw new AssertionError("Denied observation revealed unexpected details: " + lines);
        }
        if (EXPECT[phase].startsWith("Current ")) {
            if (id == STOCK && !text.contains(EXPECT[phase] + " · Target 33 items"))
                throw new AssertionError("Stock target mismatch: " + text);
            for (String reason : java.util.List.of("link", "denied", "unloaded", "network", "structure",
                    "blocked", "filter", "waiting", "unknown")) {
                if (text.contains(Component.translatable("questweft.observe." + reason).getString()))
                    throw new AssertionError("Stale diagnostic after repair: " + text);
            }
            if ((phase == 7 || phase == 9) && text.contains(
                    Component.translatable("questweft.metric.questweft.items.low").getString()))
                throw new AssertionError("Low-stock advice persisted above target: " + text);
        }
        if (phase >= 7 && phase <= 9) {
            var timer = TIMERS.matcher(text);
            if (!timer.find()) throw new AssertionError("Missing sustained timers: " + text);
            int left = Integer.parseInt(timer.group(1)), grace = Integer.parseInt(timer.group(2));
            if (left <= 0 || left >= 1200
                    || phase == 7 && grace != 100
                    || phase == 8 && (grace <= 0 || grace >= 100 || left > remaining)
                    || phase == 9 && (grace != 100 || left >= remaining))
                throw new AssertionError("Stale grace or reset progress after " + remaining + ": " + text);
            remaining = left;
        }
        System.out.println("DIAG_VIEW " + phase + " " + text);
        capturing = true;
        Screenshot.grab(mc.gameDirectory, "diagnostic-" + phase + ".png", mc.getMainRenderTarget(), message -> {
            System.out.println("DIAG_CAPTURE " + message.getString());
            saved = true;
        });
    }
}

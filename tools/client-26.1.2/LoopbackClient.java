package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class LoopbackClient {
    private static int phase, stable;
    private static long current;
    private static dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen book;
    private static dev.ftb.mods.ftbquests.client.gui.quests.TaskButton findButton(
            dev.ftb.mods.ftblibrary.client.gui.widget.Panel panel) throws ReflectiveOperationException {
        for (var widget : panel.getWidgets()) {
            if (widget instanceof dev.ftb.mods.ftbquests.client.gui.quests.TaskButton button) {
                var field = dev.ftb.mods.ftbquests.client.gui.quests.TaskButton.class.getDeclaredField("task");
                field.setAccessible(true);
                if (((dev.ftb.mods.ftbquests.quest.task.Task) field.get(button)).id == current) return button;
            } else if (widget instanceof dev.ftb.mods.ftblibrary.client.gui.widget.Panel child) {
                var found = findButton(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    static boolean initialized;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !ClientQuestFile.exists()) return;
        var file = ClientQuestFile.getInstance();
        if (file.selfTeamData == null || mc.player.tickCount < 40) return;
        if (!Loopback.ABSENT && !Loopback.MODE.equals("diag")) { AuthorClient.run(mc, file); return; }
        if (!initialized) {
            phase = Loopback.ABSENT ? 11 : mc.getUser().getName().equals("WeftB") ? 14 : Files.exists(Loopback.ROOT.resolve("seen-15")) ? 16 : 0;
            Files.createFile(Loopback.ROOT.resolve("ready-" + (phase < 14 ? 0 : phase == 14 ? 1 : 2)));
            initialized = true;
        }
        if (phase >= (Loopback.ABSENT ? 14 : Loopback.STATES.length) || phase != (Loopback.ABSENT ? 11 : 0) && !Files.exists(Loopback.ROOT.resolve("seen-" + (phase - 1)))) return;
        if ((phase == 14 || phase == 15) != mc.getUser().getName().equals("WeftB")) return;
        current = Loopback.ABSENT && phase == 11 ? file.getChapter(0x721001).getQuests().stream()
                .flatMap(q -> q.getTasks().stream()).filter(UnavailableTask.class::isInstance).findFirst().orElseThrow().id
                : Loopback.task(phase);
        var task = file.getTask(current);
        if (task == null) return;
        if (Loopback.ABSENT && phase == 11 && book == null) {
            var paste = new dev.ftb.mods.ftbquests.client.gui.quests.AddTaskButton.PasteTaskMenuItem(task, ignored -> {});
            if (paste.isEnabled() || !task.hideProgressNumbers()) throw new AssertionError("Editable placeholder");
            System.out.println("DIAG_INERT paste=false progressNumbers=false");
        }
        if (book == null) {
            book = ClientQuestFile.openGui(task.getQuest(), true);
            return;
        }
        if (!(mc.screen instanceof dev.ftb.mods.ftblibrary.client.gui.widget.ScreenWrapper wrapper) || wrapper.getGui() != book) return;
        if (book.viewQuestPanel.getViewedQuest() != task.getQuest()) {
            book.viewQuest(task.getQuest());
            return;
        }
        var button = findButton(book.viewQuestPanel);
        if (button == null) return;
        var window = mc.getWindow();
        double x = (button.getX() + button.getWidth() * 0.5) * window.getScreenWidth() / window.getGuiScaledWidth();
        double y = (button.getY() + button.getHeight() * 0.5) * window.getScreenHeight() / window.getGuiScaledHeight();
        var move = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        move.setAccessible(true);
        move.invoke(mc.mouseHandler, window.handle(), x, y);
        var tooltip = new dev.ftb.mods.ftblibrary.util.TooltipList();
        button.addMouseOverText(tooltip);
        var lines = tooltip.getLines().stream().map(net.minecraft.network.chat.Component::getString).toList();
        String expected = switch (phase) {
            case 0, 14 -> "Missing target.";
            case 1 -> "Current 0 items";
            case 2 -> "Access blocked.";
            case 4, 6 -> "Current 9 items";
            case 5 -> "Target unloaded.";
            case 7, 9 -> "Current 1 network";
            case 8 -> "Network unavailable.";
            case 11 -> Loopback.ABSENT ? "Restore the missing Questweft" : "Current 8 items";
            case 10 -> "Complete the earlier tasks";
            case 12 -> "Last 600 ticks: 0 / 2 items";
            case 13 -> "Last 600 ticks: 1 / 2 items";
            case 15 -> "Current 3 items";
            case 17 -> "Current 12 items";
            case 18, 19 -> "Current 2 items";
            case 20 -> "Current 7 items";
            case 21 -> "Waiting for a reading";
            case 22 -> "Current 13 items";
            default -> "Current 8 items";
        };
        if (mc.player.tickCount % 50 == 0) System.out.println("DIAG_WAIT " + phase + " " + lines);
        if (lines.stream().anyMatch(l -> l.contains("Current 59 "))) throw new AssertionError("Rival stock disclosure");
        if (!button.isMouseOver()
                || phase == 18 && lines.stream().noneMatch(s -> s.contains("Grace remaining ") && !s.contains("remaining 200 ticks"))
                || phase == 19 && lines.stream().noneMatch(s -> s.contains("6000 of 6000 ticks left"))
                || phase == 20 && file.selfTeamData.getProgress(task) <= 0
                || lines.stream().noneMatch(s -> s.startsWith(expected))
                || phase == 5 && !Files.exists(Loopback.ROOT.resolve("unloaded"))
                || !expected.startsWith("Current") && lines.stream().anyMatch(s -> s.startsWith("Current "))) {
            stable = 0;
            return;
        }
        if (++stable < 18) return;
        int showing = phase++;
        stable = 0;
        if (Loopback.ABSENT && showing == 13 && lines.stream().noneMatch(s -> s.contains("0:00 / 0:10")))
            throw new AssertionError("Mixed progress units " + lines);
        String label = Loopback.ABSENT && showing == 11 ? "absent" : Loopback.STATES[showing];
        System.out.println("DIAG_HOVER " + label + " " + lines);
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, label + ".png", mc.getMainRenderTarget(), 1, text -> {
            try {
                System.out.println("DIAG_CAPTURE " + text.getString());
                Files.createFile(Loopback.ROOT.resolve("seen-" + showing));
            } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        });
    }
}

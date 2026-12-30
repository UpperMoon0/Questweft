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
    private static long started;
    private static dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen book;
    private static dev.ftb.mods.ftbquests.client.gui.quests.TaskButton findButton(
            dev.ftb.mods.ftblibrary.ui.Panel panel) throws ReflectiveOperationException {
        for (var widget : panel.getWidgets()) {
            if (widget instanceof dev.ftb.mods.ftbquests.client.gui.quests.TaskButton button) {
                var field = dev.ftb.mods.ftbquests.client.gui.quests.TaskButton.class.getDeclaredField("task");
                field.setAccessible(true);
                if (((dev.ftb.mods.ftbquests.quest.task.Task) field.get(button)).id == Loopback.FIRST) return button;
            } else if (widget instanceof dev.ftb.mods.ftblibrary.ui.Panel child) {
                var found = findButton(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || phase >= Loopback.STATES.length) return;
        var file = ClientQuestFile.INSTANCE;
        if (file == null || file.selfTeamData == null || file.selfTeamData.isLocked()) return;
        var task = file.getTask(Loopback.FIRST);
        if (task == null) return;
        if (book == null) {
            book = ClientQuestFile.openGui(task.getQuest(), true);
            return;
        }
        if (started == 0) started = System.nanoTime();
        if (System.nanoTime() - started > 100_000_000_000L) throw new AssertionError("No hover in phase " + phase);
        if (!(mc.screen instanceof dev.ftb.mods.ftblibrary.ui.ScreenWrapper wrapper) || wrapper.getGui() != book) {
            if (phase != 0) throw new AssertionError("The book closed during repair");
            return;
        }
        if (book.viewQuestPanel.getViewedQuest() != task.getQuest()) {
            if (phase != 0) throw new AssertionError("Quest changed during repair");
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
        move.invoke(mc.mouseHandler, window.getWindow(), x, y);
        var tooltip = new dev.ftb.mods.ftblibrary.util.TooltipList();
        button.addMouseOverText(tooltip);
        var lines = tooltip.getLines().stream().map(net.minecraft.network.chat.Component::getString).toList();
        boolean broken = phase == 1;
        if (lines.stream().anyMatch(s -> s.contains("59 items"))) throw new AssertionError("Disclosed rival stock");
        String expected = broken ? "Access blocked. Ask the team owner to check permissions."
                : (phase == 0 ? "Current 8 items" : "Current 12 items") + " · Target 4 items";
        if (mc.player.tickCount % 40 == 0) System.out.println("PROXY_WAIT " + phase + " " + lines);
        if (System.nanoTime() - started > 90_000_000_000L)
            throw new AssertionError("Phase " + phase + " expected " + expected + " in " + lines);
        if (!button.isMouseOver() || !lines.contains(expected)
                || lines.stream().noneMatch(line -> line.contains(" / 5:00 ["))
                || lines.stream().noneMatch(line -> line.contains("of 6000 ticks left"))
                || broken && lines.stream().anyMatch(line -> line.startsWith("Current "))) {
            stable = 0;
            return;
        }
        if (++stable < 24) return;
        String label = Loopback.STATES[phase];
        int showing = phase++;
        stable = 0;
        started = 0;
        System.out.println("PROXY_HOVER " + label + " " + lines);
        net.minecraft.client.Screenshot.grab(mc.gameDirectory, label + ".png", mc.getMainRenderTarget(), text -> {
            try {
                System.out.println("PROXY_CAPTURE " + text.getString());
                Files.createFile(Loopback.ROOT.resolve("seen-" + showing));
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }
}

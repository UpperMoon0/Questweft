package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.net.CreateQuestAndTaskMessage;
import dev.architectury.networking.NetworkManager;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class LoopbackClient {
    private static boolean started;
    private static int count;
    static void submit(Chapter chapter, String metric, Task task) {
        try {
            Files.createDirectories(Loopback.ROOT.resolve("previews"));
            Files.writeString(Loopback.preview(metric), task.getAltTitle().getString(), StandardOpenOption.CREATE_NEW);
            NetworkManager.sendToServer(CreateQuestAndTaskMessage.requestCreation(chapter,
                    2 * (count % 4), 2 * (count / 4), task));
            count++;
            System.out.println("EDIT_SEND " + metric + " " + task.getAltTitle().getString());
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc = Minecraft.getInstance();
        var file = ClientQuestFile.INSTANCE;
        if (mc.player == null || mc.level == null || file == null || file.selfTeamData == null) return;
        var chapter = file.getChapter(Loopback.ID);
        if (chapter == null) return;
        if (!Loopback.RESTART && !started) {
            if (!Files.exists(Loopback.ROOT.resolve("operator"))) return;
            started = true;
            EditorInteraction.run(chapter);
            if (count != Loopback.METRICS.size()) throw new AssertionError("Missing save");
            return;
        }
        if (chapter.getQuests().size() != Loopback.METRICS.size()) return;
        if (!Files.exists(Loopback.ROOT.resolve("synced"))) {
            for (String metric : Loopback.METRICS) {
                var task = Loopback.find(chapter, metric);
                String preview = Files.readString(Loopback.preview(metric));
                if (!preview.equals(task.getAltTitle().getString()) || task.getMaxProgress() != 1200)
                    throw new AssertionError("Preview mismatch: " + preview + " vs " + task.getAltTitle().getString());
                System.out.println("EDIT_RECEIVED " + mc.getUser().getName() + " " + metric + " " + preview);
            }
            Files.createFile(Loopback.ROOT.resolve("synced"));
        }
        if (!Loopback.RESTART) return;
        for (int i = 0; i < Loopback.METRICS.size() * 2; i++) {
            var marker = Loopback.ROOT.resolve("active-" + i);
            var seen = Loopback.ROOT.resolve("seen-" + i);
            if (!Files.exists(marker) || Files.exists(seen)) continue;
            var metric = Loopback.METRICS.get(i / 2);
            var task = Loopback.find(chapter, metric);
            var n = file.selfTeamData.getProgress(task);
            if (i % 2 == 0 ? n != 0 : n <= 0) return;
            var tooltip = new dev.ftb.mods.ftblibrary.util.TooltipList();
            task.addMouseOverText(tooltip, file.selfTeamData);
            var lines = tooltip.getLines().stream().map(net.minecraft.network.chat.Component::getString).toList();
            String expected = switch (i) {
                case 0 -> "Current 32 ";
                case 1 -> "Current 34 ";
                case 2 -> "No reading.";
                case 4, 6 -> "Network unavailable.";
                case 8 -> "Current 16 ";
                case 9 -> "Current 64 ";
                case 10 -> "Current 0 ";
                case 12 -> "Current 0%";
                case 13 -> "Current 50%";
                default -> "Current 1 ";
            };
            if (lines.stream().noneMatch(l -> l.startsWith(expected))) {
                if (mc.player.tickCount % 40 == 0) System.out.println("EDIT_WAIT " + i + " " + lines);
                return;
            }
            System.out.println("EDIT_READING " + metric + " phase=" + i + " progress=" + n + " " + lines);
            Files.createFile(seen);
        }
    }
}

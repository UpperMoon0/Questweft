package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.net.CreateTaskAtMessage;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent;
import java.nio.file.*;
import java.util.*;

@EventBusSubscriber(modid = "questweft", value = Dist.CLIENT)
public final class AuthorClient {
    private static final List<String> titles = new ArrayList<>();
    private static boolean done;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) throws Exception {
        if (e.phase != TickEvent.Phase.END || done || !Minecraft.getInstance().getUser().getName().equals("WeftA")) return;
        var mc = Minecraft.getInstance();
        var file = ClientQuestFile.INSTANCE;
        if (mc.player == null || file == null || file.selfTeamData == null || !file.selfTeamData.getCanEdit(mc.player)) return;
        var chapter = file.getChapter(0x201300);
        if (chapter == null) return;
        if (titles.isEmpty()) {
            if (!chapter.getQuests().isEmpty()) throw new AssertionError("Chapter not blank");
            EditorInteraction.run(chapter, task -> {
                var title = task.getAltTitle().getString();
                titles.add(title);
                System.out.println("AUTHOR_SEND " + title);
                new CreateTaskAtMessage(chapter, titles.size() - 1, 0, task).sendToServer();
            });
            return;
        }
        if (chapter.getQuests().size() != 7 || chapter.getQuests().stream().anyMatch(q -> q.getTasks().isEmpty())) return;
        var rows = new ArrayList<String>();
        for (var quest : chapter.getQuests()) {
            var task = quest.getTasks().iterator().next();
            var title = task.getAltTitle().getString();
            if (!titles.remove(title)) throw new AssertionError("Changed objective " + title);
            rows.add(task.getCodeString() + " " + title);
        }
        if (!titles.isEmpty()) throw new AssertionError("Missing server replies");
        Files.write(Path.of(System.getProperty("questweft.loopbackDir"), "synced"), rows);
        done = true;
    }
}

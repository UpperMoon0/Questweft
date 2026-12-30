package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import net.minecraft.gametest.framework.*;
import net.minecraftforge.gametest.*;
import java.net.InetAddress;
import java.nio.file.*;
import java.util.*;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class AuthorGameTest {
    @GameTest(template = "empty", timeoutTicks = 24000)
    public static void create(GameTestHelper test) throws Exception {
        var server = test.getLevel().getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Disposable world required");
        var file = ServerQuestFile.INSTANCE;
        var chapter = new Chapter(0x201300, file, file.getDefaultChapterGroup());
        chapter.setRawTitle("Factory goals");
        chapter.onCreated();
        file.refreshIDMap();
        test.assertTrue(chapter.getQuests().isEmpty(), "Expected blank chapter");
        var root = Path.of(System.getProperty("questweft.loopbackDir"));
        var players = server.getPlayerList();
        players.setViewDistance(3);
        players.setSimulationDistance(3);
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25674);
        System.out.println("AUTHOR_READY blank chapter");
        test.onEachTick(new Runnable() {
            boolean enabled;
            @Override public void run() {
                java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
                var a = players.getPlayerByName("WeftA");
                if (a == null) return;
                if (!enabled) {
                    test.assertTrue(a.getUUID().equals(UUID.nameUUIDFromBytes("OfflinePlayer:WeftA".getBytes(java.nio.charset.StandardCharsets.UTF_8))), "Identity");
                    players.getOps().add(new net.minecraft.server.players.ServerOpListEntry(a.getGameProfile(), 2, false));
                    file.getOrCreateTeamData(a).setCanEdit(a, true);
                    enabled = true;
                    System.out.println("AUTHOR_ENABLED " + a.getUUID());
                }
                if (!Files.exists(root.resolve("synced"))) return;
                test.assertTrue(chapter.getQuests().size() == 7, "Unexpected quest count");
                for (var quest : chapter.getQuests()) {
                    test.assertTrue(quest.getTasks().size() == 1, "Unexpected task count");
                    var task = quest.getTasks().iterator().next();
                    test.assertTrue(task instanceof MeasurementTask && task.getMaxProgress() == 1200, "Duration");
                    var tag = new net.minecraft.nbt.CompoundTag();
                    task.writeData(tag);
                    System.out.println("AUTHOR_SAVED " + task.getCodeString() + " " + tag);
                }
                file.getOrCreateTeamData(a).setCanEdit(a, false);
                players.deop(a.getGameProfile());
                file.saveNow();
                System.out.println("AUTHOR_PASS seven native submissions");
                test.succeed();
            }
        });
    }
}

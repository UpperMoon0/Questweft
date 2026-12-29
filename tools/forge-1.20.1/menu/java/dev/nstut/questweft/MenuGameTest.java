package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import net.minecraft.gametest.framework.*;
import net.minecraftforge.gametest.*;
import java.net.InetAddress;
import java.nio.file.*;
import java.util.UUID;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class MenuGameTest {
    @GameTest(template = "empty", timeoutTicks = 10000)
    public static void menu(GameTestHelper test) throws Exception {
        var server = test.getLevel().getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Disposable world required");
        var file = ServerQuestFile.INSTANCE;
        var chapter = new Chapter(0x201378, file, file.getDefaultChapterGroup());
        chapter.setRawTitle("Factory goals");
        chapter.onCreated();
        file.refreshIDMap();
        var root = Path.of(System.getProperty("questweft.loopbackDir"));
        var players = server.getPlayerList();
        players.setViewDistance(3);
        players.setSimulationDistance(3);
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25678);
        System.out.println("MENU_READY blank chapter");
        test.onEachTick(new Runnable() {
            boolean enabled, cancelled;
            @Override public void run() {
                java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
                var player = players.getPlayerByName("WeftMenu");
                if (player == null) return;
                if (!enabled) {
                    test.assertTrue(player.getUUID().equals(UUID.nameUUIDFromBytes("OfflinePlayer:WeftMenu".getBytes(java.nio.charset.StandardCharsets.UTF_8))), "Identity");
                    players.getOps().add(new net.minecraft.server.players.ServerOpListEntry(player.getGameProfile(), 2, false));
                    file.getOrCreateTeamData(player).setCanEdit(player, true);
                    new dev.ftb.mods.ftbquests.net.SyncEditorPermissionMessage(true).sendTo(player);
                    enabled = true;
                    System.out.println("MENU_ENABLED " + player.getUUID());
                }
                if (!cancelled) {
                    test.assertTrue(chapter.getQuests().isEmpty(), "Cancelled draft created a quest");
                    if (!Files.exists(root.resolve("cancelled"))) return;
                    file.saveNow();
                    try { Files.createFile(root.resolve("blank")); }
                    catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
                    cancelled = true;
                    System.out.println("MENU_CANCELLED quests=0");
                }
                if (!Files.exists(root.resolve("synced"))) return;
                test.assertTrue(chapter.getQuests().size() == 1, "Unexpected quest count");
                var quest = chapter.getQuests().iterator().next();
                test.assertTrue(quest.getTasks().size() == 1, "Unexpected task count");
                var task = quest.getTasks().iterator().next();
                var tag = new net.minecraft.nbt.CompoundTag();
                task.writeData(tag);
                test.assertTrue(task instanceof MeasurementTask && task.getMaxProgress() == 1200
                        && tag.getLong("threshold") == 33 && tag.getString("filter").equals("minecraft:bread"), "Wrong saved objective");
                System.out.println("MENU_SAVED " + task.getCodeString() + " x=" + quest.getX() + " y=" + quest.getY() + " " + tag);
                file.getOrCreateTeamData(player).setCanEdit(player, false);
                players.deop(player.getGameProfile());
                file.saveNow();
                System.out.println("MENU_PASS");
                test.succeed();
            }
        });
    }
}

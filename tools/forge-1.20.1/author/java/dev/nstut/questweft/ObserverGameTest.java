package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.gametest.*;
import java.net.InetAddress;
import java.nio.file.*;
import java.util.*;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class ObserverGameTest {
    static final List<String> METRICS = List.of("questweft:items", "questweft:infrastructure",
            "questweft_ae2:online", "questweft_refined_storage:online", "questweft_refined_storage:disk_percent",
            "questweft_create:rpm", "questweft_mekanism:machine_active");
    static Path marker(String name) { return Path.of(System.getProperty("questweft.loopbackDir"), name); }

    @GameTest(template = "empty", timeoutTicks = 24000)
    public static void observe(GameTestHelper test) throws Exception {
        var server = test.getLevel().getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Disposable world required");
        var file = ServerQuestFile.INSTANCE;
        var chapter = file.getChapter(0x201300);
        test.assertTrue(chapter != null && chapter.getQuests().size() == 7, "Chapter missing after restart");
        var tasks = new ArrayList<MeasurementTask>();
        for (String metric : METRICS) {
            var type = TaskTypes.TYPES.get(ResourceLocation.parse(metric));
            var task = chapter.getQuests().stream().flatMap(q -> q.getTasks().stream())
                    .filter(t -> t.getType() == type).findFirst().orElseThrow();
            test.assertTrue(task.getMaxProgress() == 1200, "Lost duration " + metric);
            tasks.add((MeasurementTask)task);
        }
        var players = server.getPlayerList();
        players.setViewDistance(3);
        players.setSimulationDistance(3);
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25674);
        System.out.println("OBSERVER_READY seven saved tasks");
        test.onEachTick(new Runnable() {
            AuthorMachines machines;
            int phase, age;
            boolean sent;
            @Override public void run() {
                java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
                var b = players.getPlayerByName("WeftB");
                if (b == null) return;
                var team = file.getOrCreateTeamData(b);
                if (machines == null) {
                    test.assertTrue(!b.hasPermissions(2) && !team.getCanEdit(b), "Expected non-operator");
                    test.assertTrue(b.getUUID().equals(UUID.nameUUIDFromBytes("OfflinePlayer:WeftB".getBytes(java.nio.charset.StandardCharsets.UTF_8))), "Identity");
                    System.out.println("OBSERVER_LOGIN " + b.getUUID());
                    machines = new AuthorMachines(test, team);
                }
                if (phase == 14) {
                    System.out.println("OBSERVER_PASS 7 titles and 14 readings");
                    test.succeed();
                    return;
                }
                var metric = METRICS.get(phase / 2);
                var task = tasks.get(phase / 2);
                boolean high = phase % 2 == 1;
                if (age++ == 0) {
                    System.out.println("OBSERVER_PREPARE " + phase + " " + metric);
                    machines.prepare(metric, high);
                }
                machines.tick();
                long progress = team.getProgress(task);
                test.assertTrue(age < 500, "No reading for " + phase + " " + metric + " progress=" + progress);
                if (!machines.ready() || high != (progress > 0)) return;
                if (!sent) {
                    try {
                        var temp = marker("pending");
                        Files.writeString(temp, task.getCodeString() + " " + machines.expectedStatus() + " " + machines.expectedValue());
                        Files.move(temp, marker("ready-" + phase), StandardCopyOption.ATOMIC_MOVE);
                        sent = true;
                    } catch (java.io.IOException ex) { throw new IllegalStateException(ex); }
                }
                if (!Files.exists(marker("seen-" + phase))) return;
                System.out.println("OBSERVER_SERVER " + phase + " " + metric + " physical=" + machines.expectedValue()
                        + " status=" + machines.expectedStatus() + " progress=" + progress);
                phase++;
                age = 0;
                sent = false;
            }
        });
    }
}

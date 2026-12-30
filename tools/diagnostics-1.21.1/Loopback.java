package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class Loopback {
    static final long FIRST = 0x71B010;
    static final String[] METRICS = {
            "questweft_refined_storage:online", "questweft_ae2:online", "questweft_mekanism:matrix_formed"
    };
    static final String[] STATES = {"ready", "broken", "repaired"};
    static final Path ROOT = Path.of(System.getProperty("questweft.loopbackDir"));

    private static void place(ServerLevel level, BlockPos pos, String id) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        if (!level.setBlockAndUpdate(pos, block.defaultBlockState())) throw new AssertionError("Cannot set " + id);
    }

    private static void matrix(ServerLevel level, BlockPos base) {
        for (int x = 0; x < 4; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) {
            String type = y != 1 || z != 1 ? "induction_casing" : x == 1 ? "basic_induction_cell"
                    : x == 2 ? "basic_induction_provider" : "induction_port";
            place(level, base.offset(x, y, z), "mekanism:" + type);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 18000)
    public static void repair(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var server = level.getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Only use a disposable GameTest world");
        var file = ServerQuestFile.INSTANCE;
        var chapter = new Chapter(0x71B001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        for (int i = 0; i < METRICS.length; i++) {
            var quest = new Quest(FIRST + 100 + i, chapter);
            var config = new CompoundTag();
            config.putDouble("x", i * 2);
            quest.readData(config, level.registryAccess());
            quest.onCreated();
            var task = TaskTypes.TYPES.get(ResourceLocation.parse(METRICS[i])).createTask(FIRST + i, quest);
            config = new CompoundTag();
            config.putLong("threshold", 1);
            config.putInt("duration", 6000);
            config.putInt("grace", 80);
            task.readData(config, level.registryAccess());
            task.onCreated();
        }
        var rs = test.absolutePos(new BlockPos(1, 2, 1));
        var ae = rs.above(3);
        var base = rs.south(3);
        BlockPos[] targets = {rs, ae, base.offset(0, 1, 1)};
        BlockPos[] frames = {rs.west(), ae.west(), base.offset(1, 2, 1)};
        String[] repairs = {"refinedstorage:creative_controller", "ae2:creative_energy_cell", "mekanism:induction_casing"};
        place(level, frames[0], repairs[0]);
        place(level, rs, "refinedstorage:disk_drive");
        place(level, frames[1], repairs[1]);
        place(level, ae, "ae2:drive");
        matrix(level, base);
        var players = server.getPlayerList();
        players.setViewDistance(3);
        players.setSimulationDistance(3);
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25696);
        System.out.println("DIAG_READY");
        test.onEachTick(new Runnable() {
            int phase = -1;
            @Override public void run() {
                java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
                var player = players.getPlayerByName("WeftDiag");
                if (player == null || phase >= METRICS.length * 3) return;
                if (phase >= 0 && !Files.isRegularFile(ROOT.resolve("seen-" + phase))) return;
                var team = file.getTeamData(player).orElseThrow();
                if (++phase == 0) {
                    UUID expected = UUID.nameUUIDFromBytes("OfflinePlayer:WeftDiag".getBytes(StandardCharsets.UTF_8));
                    test.assertTrue(player.getUUID().equals(expected) && !player.hasPermissions(2), "Unexpected account");
                    player.setGameMode(GameType.SURVIVAL);
                    System.out.println("DIAG_LOGIN non-op uuid=" + expected + " team=" + team.getTeamId());
                }
                int index = phase / 3;
                if (index == METRICS.length) {
                    System.out.println("DIAG_PASS");
                    test.succeed();
                    return;
                }
                switch (phase % 3) {
                    case 0 -> test.assertTrue(Bindings.of(server).bind(team.getTeamId(), level.getBlockEntity(targets[index])),
                            "Failed binding " + METRICS[index]);
                    case 1 -> place(level, frames[index], "minecraft:air");
                    case 2 -> place(level, frames[index], repairs[index]);
                }
                System.out.println("DIAG_CHANGE " + METRICS[index] + " " + STATES[phase % 3] + " " + repairs[index]);
            }
        });
    }
}

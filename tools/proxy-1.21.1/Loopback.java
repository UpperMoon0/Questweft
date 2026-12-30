package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.api.StockIdentity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.*;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class Loopback {
    static final long FIRST = 0x71B010;
    static final String[] STATES = {"permitted", "denied", "restored"};
    static final Path ROOT = Path.of(System.getProperty("questweft.loopbackDir"));

    @GameTest(template = "empty", timeoutTicks = 14500)
    public static void proxy(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var server = level.getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Disposable GameTest required");
        var file = ServerQuestFile.INSTANCE;
        var chapter = new Chapter(0x71B001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quest = new Quest(FIRST + 100, chapter);
        quest.onCreated();
        var task = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items")).createTask(FIRST, quest);
        var config = new CompoundTag();
        config.putLong("threshold", 4);
        config.putString("filter", "minecraft:bread");
        config.putInt("duration", 6000);
        config.putInt("grace", 80);
        task.readData(config, level.registryAccess());
        task.onCreated();
        file.markDirty();

        // A stock view exposes the same quantity as its physical backing barrel.
        // Change only the backing owner to revoke access to the linked endpoint.
        var pos = test.absolutePos(new BlockPos(2, 3, 2));
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos.east(2), Blocks.BARREL.defaultBlockState());
        var endpoint = (BarrelBlockEntity) level.getBlockEntity(pos);
        var backing = (BarrelBlockEntity) level.getBlockEntity(pos.east(2));
        StockIdentity.register(BarrelBlockEntity.class, (barrel, view) -> barrel == endpoint ? backing : view);
        var players = server.getPlayerList();
        players.setViewDistance(3);
        players.setSimulationDistance(3);
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25694);
        System.out.println("PROXY_READY");
        test.onEachTick(new Runnable() {
            int phase = -1;
            @Override public void run() {
                java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
                var player = players.getPlayerByName("WeftDiag");
                if (player == null || phase >= STATES.length) return;
                var team = file.getTeamData(player).orElseThrow();
                var state = Bindings.of(server);
                var id = team.getTeamId();
                if (phase >= 0 && !Files.isRegularFile(ROOT.resolve("seen-" + phase))) return;
                if (phase >= 0) {
                    long progress = team.getProgress(task);
                    test.assertTrue(phase == 1 ? progress == 0 : progress > 0, "Incorrect server credit " + progress);
                    System.out.println("PROXY_PROGRESS " + STATES[phase] + " " + progress);
                }
                if (++phase == 0) {
                    UUID expected = UUID.nameUUIDFromBytes("OfflinePlayer:WeftDiag".getBytes(StandardCharsets.UTF_8));
                    test.assertTrue(player.getUUID().equals(expected) && !player.hasPermissions(2), "Unexpected account");
                    player.setGameMode(GameType.SURVIVAL);
                    test.assertTrue(state.bind(id, endpoint), "Failed to link");
                    System.out.println("PROXY_LOGIN non-op uuid=" + expected + " team=" + id);
                }
                if (phase == STATES.length) {
                    System.out.println("PROXY_PASS");
                    test.succeed();
                    return;
                }
                var owner = phase == 1 ? UUID.nameUUIDFromBytes("OfflinePlayer:WeftB".getBytes(StandardCharsets.UTF_8)) : id;
                state.placements.transfer(backing, owner);
                int count = phase == 0 ? 8 : phase == 1 ? 59 : 12;
                endpoint.setItem(0, new ItemStack(Items.BREAD, count));
                backing.setItem(0, new ItemStack(Items.BREAD, count));
                test.assertTrue(state.targetStatus(id, ((MeasurementTask)task).selection) == Observation.Status.VALUE,
                        "The linked endpoint must remain authorized");
                System.out.println("PROXY_CHANGE " + STATES[phase] + " owner=" + owner + " stock=" + count);
            }
        });
    }
}

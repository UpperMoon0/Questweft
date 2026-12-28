package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.*;

import java.net.InetAddress;
import java.util.*;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class Loopback {
    static final long MOVED = 0x71A012L;
    static final long STOCK = 0x71A010L;
    static final long OUTPUT = 0x71A011L;

    @GameTest(template = "empty", timeoutTicks = 18000)
    public static void twoTeams(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var server = level.getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Only use a disposable GameTest world");
        var file = ServerQuestFile.INSTANCE;
        var chapter = new Chapter(0x71A001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quest = new Quest(0x71A002, chapter);
        quest.onCreated();
        var stock = (MeasurementTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:items")).createTask(STOCK, quest);
        var config = new CompoundTag();
        config.putLong("threshold", 64);
        config.putString("filter", "minecraft:bread");
        stock.readData(config, level.registryAccess());
        stock.onCreated();
        var output = (ProcessingTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:item_production")).createTask(OUTPUT, quest);
        config = new CompoundTag();
        config.putLong("count", 64);
        config.putString("output", "minecraft:bread");
        output.readData(config, level.registryAccess());
        output.onCreated();
        var moved = (ProcessingTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:item_throughput")).createTask(MOVED, quest);
        moved.readData(config, level.registryAccess());
        moved.onCreated();
        var bindings = Bindings.of(server);
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Blocks.BARREL);
        var barrel = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(pos));
        var bPos = new BlockPos(2, 1, 1);
        test.setBlock(bPos, Blocks.BARREL);
        var otherBarrel = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(bPos));
        var outlet = bPos.above();
        test.setBlock(outlet, Blocks.HOPPER);
        var hopper = (net.minecraft.world.level.block.entity.HopperBlockEntity) level.getBlockEntity(test.absolutePos(outlet));
        var players = server.getPlayerList();
        players.setViewDistance(3);
        players.setSimulationDistance(3);
        test.assertTrue(players.getMaxPlayers() == 2, "Test world needs two player slots");
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25674);
        System.out.println("QUESTWEFT_LOCAL_READY");
        test.onEachTick(new Runnable() {
            int phase;
            TeamData owner, other, shared, departed;
            dev.ftb.mods.ftbteams.data.PartyTeam party;
            long baseline;
            final java.nio.file.Path root = java.nio.file.Path.of(System.getProperty("questweft.loopbackDir"));
            boolean seen(String name) { return java.nio.file.Files.exists(root.resolve(name)); }
            @Override public void run() {
                java.util.concurrent.locks.LockSupport.parkNanos(45000000L); // GameTest normally sprints without tick pacing.
                var a = players.getPlayerByName("WeftA");
                var b = players.getPlayerByName("WeftB");
                if (phase == 1 && a == null && b != null) {
                    test.assertTrue(seen("WeftA-first"), "First client disconnected before synchronization");
                    phase = 2;
                    System.out.println("QUESTWEFT_LOCAL_REJOIN");
                    return;
                }
                if (a == null || b == null) return;
                if (phase == 5) {
                    stock.measure(departed, server);
                    test.assertTrue(departed.getProgress(moved) == baseline, "Former party member received transfer credit");
                    test.assertTrue(shared.getProgress(moved) <= 5, "Duplicate post-split transfer");
                    if (seen("WeftA-split") && seen("WeftB-split")) {
                        test.assertTrue(shared.getProgress(moved) == 5 && hopper.isEmpty()
                                && otherBarrel.getItem(0).getCount() == 8, "Post-split transfer");
                        bindings.bind(shared.getTeamId(), null);
                        bindings.bind(departed.getTeamId(), null);
                        System.out.println("QUESTWEFT_LOCAL_SYNC_OK");
                        test.succeed();
                    }
                    return;
                }
                if (phase == 4) {
                    test.assertTrue(owner.getProgress(moved) == 0 && other.getProgress(moved) == 0, "Old team received party transfer");
                    test.assertTrue(shared.getProgress(moved) <= 3, "Party received double credit");
                    if (seen("WeftA-party") && seen("WeftB-party")) {
                        test.assertTrue(shared.getProgress(moved) == 3 && hopper.isEmpty()
                                && otherBarrel.getItem(0).getCount() == 6, "Incorrect party transfer");
                        try {
                            java.nio.file.Files.createFile(root.resolve("leaving"));
                            party.leave(b.getUUID());
                            departed = file.getTeamData(b).orElseThrow();
                            test.assertTrue(departed != shared && file.getTeamData(a).orElseThrow() == shared, "Party leave");
                            baseline = departed.getProgress(moved);
                            test.assertTrue(bindings.bind(departed.getTeamId(), barrel), "Former member link");
                            barrel.setItem(0, new ItemStack(Items.BREAD, 11));
                            java.nio.file.Files.writeString(root.resolve("split"), departed.getTeamId() + " " + baseline);
                            hopper.setItem(0, new ItemStack(Items.BREAD, 2));
                            phase = 5;
                        } catch (Exception ex) {
                            throw new IllegalStateException("Party leave failed", ex);
                        }
                    }
                    return;
                }
                if (phase == 0) {
                    owner = file.getTeamData(a).orElseThrow();
                    other = file.getTeamData(b).orElseThrow();
                    test.assertTrue(!owner.getTeamId().equals(other.getTeamId()), "Distinct player teams required");
                    test.assertTrue(bindings.bind(owner.getTeamId(), barrel), "First binding");
                    test.assertTrue(!bindings.bind(other.getTeamId(), barrel), "Duplicate binding accepted");
                    test.assertTrue(bindings.bind(other.getTeamId(), otherBarrel), "Second binding");
                    otherBarrel.setItem(0, new ItemStack(Items.BREAD, 5));
                    barrel.setItem(0, new ItemStack(Items.BREAD, 37));
                    var token = new Object();
                    for (int i = 0; i < 2; i++) dev.nstut.questweft.api.ResourceEvents.produced(barrel,
                            token, null, ItemStack.EMPTY, new ItemStack(Items.BREAD, 13));
                    phase = 1;
                }
                stock.measure(owner, server);
                stock.measure(other, server);
                test.assertTrue(owner.getProgress(stock) == (phase == 3 ? 19 : 37) && owner.getProgress(output) == 13,
                        "Owner lost progress");
                test.assertTrue(other.getProgress(stock) == (phase == 3 ? 3 : 5) && other.getProgress(output) == 0, "Team leak");
                if (phase == 2) {
                    test.assertTrue(file.getTeamData(a).orElseThrow().getTeamId().equals(owner.getTeamId()), "Rejoin changed team");
                    barrel.setItem(0, new ItemStack(Items.BREAD, 19));
                    otherBarrel.setItem(0, new ItemStack(Items.BREAD, 3));
                    phase = 3;
                } else if (phase == 3 && seen("WeftA-back") && seen("WeftB-after")) {
                    bindings.bind(owner.getTeamId(), null);
                    bindings.bind(other.getTeamId(), null);
                    try {
                        java.nio.file.Files.createFile(root.resolve("joining"));
                        party = dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE.createParty(a, "Weft team");
                        party.join(b);
                        shared = file.getTeamData(a).orElseThrow();
                        test.assertTrue(shared.getTeamId().equals(party.getTeamId())
                                && file.getTeamData(b).orElseThrow() == shared, "Team change failed");
                        java.nio.file.Files.writeString(root.resolve("party"), shared.getTeamId().toString());
                        test.assertTrue(bindings.bind(shared.getTeamId(), hopper), "Party could not bind hopper");
                        hopper.setItem(0, new ItemStack(Items.BREAD, 3));
                        phase = 4;
                        System.out.println("QUESTWEFT_PARTY_READY");
                    } catch (Exception ex) {
                        throw new IllegalStateException("Party setup failed", ex);
                    }
                }
            }
        });
    }
}

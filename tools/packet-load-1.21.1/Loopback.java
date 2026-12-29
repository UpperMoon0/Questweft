package dev.nstut.questweft;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.*;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.inventory.slot.FactoryInputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.*;

import java.net.InetAddress;
import java.nio.file.*;
import java.util.*;

@GameTestHolder("questweft")
@PrefixGameTestTemplate(false)
public final class Loopback {
    static final Path ROOT = Path.of(System.getProperty("questweft.loopbackDir"));
    static final String[] NAMES = {"WeftA", "WeftB"};
    static final String[] MODES = {"one", "overlap", "off", "overlap", "off", "one", "hover", "hover"};
    static final int WARM = 40, LENGTH = 440, CLEAR = 40;
    final ServerPlayer[] players = new ServerPlayer[2];
    final TeamData[] data = new TeamData[2];
    final PacketMeter[] meters = new PacketMeter[2];
    final PacketMeter.Snapshot[] starts = new PacketMeter.Snapshot[2];
    final List<Task> scans = new ArrayList<>();
    Task gravel, iron;
    ServerLevel level;
    BlockPos mill, factory, barrel;
    Quest quest;
    Bindings state;
    int trial, time = -1;

    @GameTest(template = "empty", timeoutTicks = 20000)
    public static void volume(GameTestHelper test) throws Exception {
        var run = new Loopback();
        run.level = test.getLevel();
        var server = run.level.getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Disposable GameTest required");
        run.mill = test.absolutePos(new BlockPos(2, 4, 2));
        run.factory = run.mill.east(3);
        run.barrel = run.mill.south(2);
        run.state = Bindings.of(server);
        var file = ServerQuestFile.INSTANCE;
        var chapter = new Chapter(0x752001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        run.quest = new Quest(0x752002, chapter);
        run.quest.onCreated();
        run.gravel = run.task(0x752003, "questweft_create:milling", "");
        run.iron = run.task(0x752004, "questweft_mekanism:factory_processing", "");
        for (int i = 0; i < 16; i++) run.scans.add(run.task(0x752100 + i, "questweft:infrastructure",
                i % 2 == 0 ? "create:millstone" : "mekanism:basic_smelting_factory"));
        file.markDirty();
        server.getPlayerList().setViewDistance(3);
        server.getPlayerList().setSimulationDistance(3);
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25698);
        System.out.println("METER_READY");
        test.onEachTick(() -> {
            java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
            try { run.tick(test); }
            catch (Exception e) { throw new IllegalStateException(e); }
        });
    }

    Task task(long id, String key, String filter) {
        var task = TaskTypes.TYPES.get(ResourceLocation.parse(key)).createTask(id, quest);
        var tag = new CompoundTag();
        tag.putString("scope", "AREA");
        tag.putString("dimension", "minecraft:overworld");
        tag.putString("corners", mill.offset(-2,-1,-2).toShortString().replace(",", "") + " "
                + mill.offset(6,2,6).toShortString().replace(",", ""));
        tag.putString("filter", filter);
        tag.putLong("count", 100000);
        tag.putLong("threshold", 100000);
        tag.putInt("duration", 600);
        task.readData(tag, level.registryAccess());
        task.onCreated();
        return task;
    }

    void tick(GameTestHelper test) throws Exception {
        var server = level.getServer();
        if (time < 0) {
            for (String name : NAMES) if (!Files.exists(ROOT.resolve(name + ".ready"))) return;
            for (int i = 0; i < 2; i++) {
                players[i] = server.getPlayerList().getPlayerByName(NAMES[i]);
                test.assertTrue(players[i].getUUID().equals(UUID.nameUUIDFromBytes(("OfflinePlayer:" + NAMES[i])
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8))), "Wrong UUID");
                data[i] = ServerQuestFile.INSTANCE.getTeamData(players[i]).orElseThrow();
                meters[i] = PacketMeter.install(players[i]);
            }
            test.assertTrue(!data[0].getTeamId().equals(data[1].getTeamId()), "Expected independent teams");
            time = 0;
        }
        for (var player : players) test.assertTrue(!player.hasDisconnected(), "Disconnected player");
        String mode = MODES[trial];
        int teams = mode.equals("off") ? 0 : mode.equals("one") ? 1 : 2;
        if (time == 0) {
            System.out.println("METER_START " + trial + " " + mode);
            level.setBlockAndUpdate(mill.below(), AllBlocks.CREATIVE_MOTOR.getDefaultState()
                    .setValue(BlockStateProperties.FACING, Direction.UP));
            level.setBlockAndUpdate(mill, AllBlocks.MILLSTONE.getDefaultState());
            level.setBlockAndUpdate(factory, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SMELTING).defaultState());
            level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
            for (int i = 0; i < 2; i++) data[i].setLocked(i >= teams);
            if (teams > 0) {
                test.assertTrue(state.add(data[0].getTeamId(), level.getBlockEntity(mill)), "Mill");
                test.assertTrue(state.add(data[0].getTeamId(), level.getBlockEntity(factory)), "Factory");
            }
            if (teams == 2) test.assertTrue(state.add(data[1].getTeamId(), level.getBlockEntity(barrel)), "Barrel");
            if (mode.equals("hover")) Files.createFile(ROOT.resolve("hover"));
        }
        if (time <= WARM + LENGTH) {
            var m = (MillstoneBlockEntity) level.getBlockEntity(mill);
            var f = (TileEntityFactory<?>) level.getBlockEntity(factory);
            if (time == WARM) {
                for (int i = 0; i < 2; i++) starts[i] = meters[i].snapshot();
                test.assertTrue(m.getSpeed() != 0, "Unpowered");
                m.inputInv.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
                if (f.isSorting()) f.toggleSorting();
                f.getInventorySlots(null).stream().filter(FactoryInputInventorySlot.class::isInstance)
                        .limit(2).forEach(slot -> slot.setStack(new ItemStack(Items.RAW_IRON, 4)));
            }
            if (time < WARM + LENGTH) {
                var energy = f.getEnergyContainer();
                energy.setEnergy(energy.getMaxEnergy());
                for (int i = 0; i < 2; i++) {
                    if (time % 20 == 0) players[i].setItemInHand(InteractionHand.MAIN_HAND,
                            new ItemStack(time % 40 == 0 ? Items.COBBLESTONE : Items.RAW_IRON));
                    if (i < teams) for (Task task : scans) task.submitTask(data[i], players[i], ItemStack.EMPTY);
                }
            } else {
                int stone = 0;
                for (int i = 0; i < m.outputInv.getSlots(); i++) {
                    var stack = m.outputInv.getStackInSlot(i);
                    if (stack.is(Items.GRAVEL)) stone += stack.getCount();
                }
                int ingots = f.getInventorySlots(null).stream().filter(s -> s.getStack().is(Items.IRON_INGOT))
                        .mapToInt(s -> s.getCount()).sum();
                for (int i = 0; i < 2; i++) {
                    var delta = meters[i].snapshot().minus(starts[i]);
                    long x = data[i].getProgress(gravel), y = data[i].getProgress(iron);
                    System.out.printf("METER_ROW %d %s %s %d %d %d %d %s%n", trial, mode, NAMES[i], stone, ingots, x, y, delta);
                    test.assertTrue(stone > 0 && ingots > 0 && x == (i == 0 && teams > 0 ? stone : 0)
                            && y == (i == 0 && teams > 0 ? ingots : 0), "Physical output mismatch");
                    test.assertTrue(state.hasSamples(data[i].getTeamId()) == (i < teams), "Unexpected subscription");
                }
                Files.deleteIfExists(ROOT.resolve("hover"));
                for (var team : data) {
                    team.setLocked(false);
                    for (var task : quest.getTasks()) team.setProgress(task, 0);
                    team.setLocked(true);
                    state.bind(team.getTeamId(), null);
                }
                for (var pos : List.of(mill, mill.below(), factory, barrel)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 35);
            }
        }
        if (++time == WARM + LENGTH + CLEAR) {
            for (var team : data) test.assertTrue(!state.hasSamples(team.getTeamId()), "Retained samples");
            time = 0;
            if (++trial == MODES.length) {
                System.out.println("METER_PASS");
                test.succeed();
            }
        }
    }
}

package dev.nstut.questweft;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.components.millstone.MillstoneTileEntity;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.inventory.slot.FactoryInputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraft.state.properties.BlockStateProperties;
import net.minecraft.util.Direction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.server.ServerLifecycleHooks;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

/** Test-only subscriber for fresh, isolated, loopback server copies. */
@Mod.EventBusSubscriber(modid = "questweft")
public final class LiveFactory {
    private static final String MODE = System.getProperty("weft.restart", "");
    private static final BlockPos MILL = new BlockPos(1605, 100, 1605), FACTORY = MILL.east(3);
    private static final UUID OWNER = offline("WeftA"), RIVAL = offline("WeftB");
    private static final long GRAVEL = 0x752003, IRON = 0x752004;
    private static int ticks, uptime, settled;
    private static boolean placed, ready, checkpoint, done;

    private static UUID offline(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }

    private static void prepare(ServerWorld world, ServerQuestFile file) {
        check(file.getTask(GRAVEL) == null && file.getTask(IRON) == null, "Use a fresh world");
        Chapter chapter = new Chapter(file, file.defaultChapterGroup);
        chapter.id = 0x752001;
        chapter.onCreated();
        Quest quest = new Quest(chapter);
        quest.id = 0x752002;
        quest.onCreated();
        for (long id : new long[]{GRAVEL, IRON}) {
            Task task = TaskType.createTask(quest, id == GRAVEL ? "questweft_create:milling"
                    : "questweft_mekanism:factory_processing");
            task.id = id;
            CompoundNBT tag = new CompoundNBT();
            tag.putLong("count", 10);
            tag.putString("scope", "LINKED");
            task.readData(tag);
            task.onCreated();
        }
        file.refreshIDMap();
        file.save();
        world.setBlock(MILL.below(2), AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.UP), 3);
        world.setBlock(MILL.below(), AllBlocks.SHAFT.getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.Y), 3);
        world.setBlock(MILL, AllBlocks.MILLSTONE.getDefaultState(), 3);
        world.setBlock(FACTORY, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SMELTING)
                .getBlock().defaultBlockState(), 3);
        MillstoneTileEntity mill = (MillstoneTileEntity) world.getBlockEntity(MILL);
        TileEntityFactory<?> factory = (TileEntityFactory<?>) world.getBlockEntity(FACTORY);
        Bindings links = Bindings.of(world.getServer());
        check(links.add(OWNER, mill) && links.add(OWNER, factory), "Cannot link machines");
    }

    private static void feed(MillstoneTileEntity mill, TileEntityFactory<?> factory) {
        mill.inputInv.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        if (factory.isSorting()) factory.toggleSorting();
        factory.getInventorySlots(null).stream().filter(FactoryInputInventorySlot.class::isInstance)
                .limit(2).forEach(slot -> slot.setStack(new ItemStack(Items.IRON_ORE, 2)));
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || !MODE.matches("control|clean|crash|resume")) return;
        if (ticks == 0 && !Files.isRegularFile(Paths.get("disposable-restart"))) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerWorld world = server.overworld();
        check(server.isDedicatedServer() && !server.usesAuthentication() && server.getPlayerCount() == 0,
                "Requires isolated offline dedicated server");
        check(++ticks < 3000, "Timed out waiting for physical output");
        if (ticks < 20) return;
        if (ticks == 20) {
            check(world.getChunkSource().getChunkNow(100, 100) == null, "Expected unloaded factory");
            System.out.println("WEFT_UNLOADED " + MODE);
            world.setChunkForced(100, 100, true);
            return;
        }
        if (!world.getChunkSource().isEntityTickingChunk(new net.minecraft.util.math.ChunkPos(MILL))) return;
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        TeamData owner = file.getData(OWNER), rival = file.getData(RIVAL);
        if (!placed && !MODE.equals("resume")) {
            prepare(world, file);
            placed = true;
        }
        Task a = file.getTask(GRAVEL), b = file.getTask(IRON);
        check(a != null && b != null, "Missing quest definitions");
        MillstoneTileEntity mill = (MillstoneTileEntity) world.getBlockEntity(MILL);
        TileEntityFactory<?> factory = (TileEntityFactory<?>) world.getBlockEntity(FACTORY);
        check(mill != null && factory != null, "Missing machines");
        if (!ready && !MODE.equals("resume")) {
            check(ticks < 600, "Motor never reached mill");
            if (mill.getSpeed() == 0) return;
            feed(mill, factory);
        }
        factory.getEnergyContainer().setEnergy(factory.getEnergyContainer().getMaxEnergy());
        uptime = mill.getSpeed() == 0 ? 0 : uptime + 1;
        int gravel = 0;
        for (int i = 0; i < mill.outputInv.getSlots(); i++) {
            ItemStack stack = mill.outputInv.getStackInSlot(i);
            if (stack.getItem() == Items.GRAVEL) gravel += stack.getCount();
        }
        int ingots = factory.getInventorySlots(null).stream().filter(s -> s.getStack().getItem() == Items.IRON_INGOT)
                .mapToInt(s -> s.getCount()).sum();
        int stone = mill.inputInv.getStackInSlot(0).getCount();
        int ore = factory.getInventorySlots(null).stream().filter(s -> s.getStack().getItem() == Items.IRON_ORE)
                .mapToInt(s -> s.getCount()).sum();
        long x = owner.getProgress(a), y = owner.getProgress(b);
        long other = rival.getProgress(a) + rival.getProgress(b);
        String ledger = String.format(java.util.Locale.ROOT,
                "{\"gravel\":%d,\"iron\":%d,\"stone\":%d,\"ore\":%d,\"millCredit\":%d,\"factoryCredit\":%d,"
                        + "\"committed\":%d,\"pending\":%d,\"team\":%d,\"rival\":%d,\"uptime\":%d,\"tick\":%d}",
                gravel, ingots, stone, ore, x, y, gravel + ingots, stone + ore, x + y, other, uptime, ticks);
        check(gravel + stone == 4 && ingots + ore == 4 && x == gravel && y == ingots && other == 0,
                "Ledger mismatch " + ledger);
        if (!ready && MODE.equals("resume")) {
            checkpoint = true;
            System.out.println("WEFT_RESTART resume " + ledger);
        }
        ready = true;
        if (!checkpoint && gravel > 0 && ingots > 0) {
            check(stone > 0 && ore > 0, "No active work at checkpoint " + ledger);
            checkpoint = true;
            if (!MODE.equals("control")) world.setChunkForced(100, 100, false);
            file.saveNow();
            server.saveAllChunks(true, true, true);
            System.out.println("WEFT_RESTART before " + ledger);
            System.out.flush();
            if (MODE.equals("crash")) Runtime.getRuntime().halt(72);
            if (MODE.equals("clean")) {
                done = true;
                server.halt(false);
            }
        } else if (checkpoint && stone + ore == 0 && ++settled == 40) {
            world.setChunkForced(100, 100, false);
            file.saveNow();
            server.saveAllChunks(true, true, true);
            System.out.println("WEFT_RESTART finish " + ledger);
            done = true;
            server.halt(false);
        }
    }
}

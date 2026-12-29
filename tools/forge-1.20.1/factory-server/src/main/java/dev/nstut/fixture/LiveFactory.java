package dev.nstut.fixture;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.inventory.slot.FactoryInputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.RegisterCommandsEvent;
import java.util.UUID;

import static net.minecraft.commands.Commands.literal;

/** Disposable dedicated-server mod. Never installed by the five runtime artifacts. */
@Mod("weftfixture")
public final class LiveFactory {
    private static final BlockPos MILL = new BlockPos(5, 100, 5), FURNACE = MILL.east(3);
    private static final UUID OWNER = new UUID(751, 1), RIVAL = new UUID(751, 2);
    private static final long GRAVEL = 0x752003, IRON = 0x752004;
    private String phase = "";
    private int running;

    public LiveFactory() {
        if (java.nio.file.Files.isRegularFile(java.nio.file.Path.of("disposable-load"))) {
            MinecraftForge.EVENT_BUS.addListener(this::commands);
            new FactoryLoad();
            return;
        }
        if (!java.nio.file.Files.isRegularFile(java.nio.file.Path.of("disposable-restart"))) return;
        MinecraftForge.EVENT_BUS.addListener(this::commands);
        MinecraftForge.EVENT_BUS.addListener(this::tick);
    }

    private void commands(RegisterCommandsEvent event) {
        for (String name : new String[]{"before", "resume", "finish"}) {
            event.getDispatcher().register(literal("weftfixture_" + name).requires(s -> s.hasPermission(2))
                    .executes(context -> {
                        phase = name;
                        if (name.equals("before")) prepare(context.getSource().getServer());
                        return 1;
                    }));
        }
    }

    private static void link(MinecraftServer server, BlockEntity target) {
        try {
            Class<?> type = Class.forName("dev.nstut.questweft.Bindings");
            var of = type.getDeclaredMethod("of", MinecraftServer.class);
            var add = type.getDeclaredMethod("add", UUID.class, BlockEntity.class);
            of.setAccessible(true);
            add.setAccessible(true);
            if (!(boolean) add.invoke(of.invoke(null, server), OWNER, target)) throw new AssertionError("Link");
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static void prepare(MinecraftServer server) {
        var level = server.overworld();
        var file = ServerQuestFile.INSTANCE;
        if (file.getTask(GRAVEL) != null || file.getTask(IRON) != null) throw new AssertionError("Use a fresh copy");
        var chapter = new Chapter(0x752001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quest = new Quest(0x752002, chapter);
        quest.onCreated();
        for (long id : new long[]{GRAVEL, IRON}) {
            var key = ResourceLocation.parse(id == GRAVEL ? "questweft_create:milling" : "questweft_mekanism:factory_processing");
            var task = TaskTypes.TYPES.get(key).createTask(id, quest);
            var tag = new CompoundTag();
            tag.putLong("count", 10);
            tag.putString("scope", "LINKED");
            task.readData(tag);
            task.onCreated();
        }
        file.refreshIDMap();
        file.markDirty();
        level.setChunkForced(0, 0, true);
        level.getChunkAt(MILL);
        level.setBlock(MILL.below(), AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.UP), 3);
        level.setBlock(MILL, AllBlocks.MILLSTONE.getDefaultState(), 3);
        level.setBlock(FURNACE, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SMELTING).getBlock().defaultBlockState(), 3);
        var mill = (MillstoneBlockEntity) level.getBlockEntity(MILL);
        var factory = (TileEntityFactory<?>) level.getBlockEntity(FURNACE);
        link(server, mill);
        link(server, factory);
        file.getOrCreateTeamData(OWNER);
        file.getOrCreateTeamData(RIVAL);
        if (storageEnabled()) {
            try {
                StorageOrders.prepare(server, quest);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        mill.inputInv.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 4));
        if (factory.isSorting()) factory.toggleSorting();
        factory.getInventorySlots(null).stream().filter(FactoryInputInventorySlot.class::isInstance)
                .limit(2).forEach(slot -> slot.setStack(new ItemStack(Items.RAW_IRON, 2)));
    }

    private static boolean storageEnabled() {
        return !System.getProperty("weft.storage", "off").equals("off");
    }

    private void tick(ServerTickEvent event) {
        if (event.phase != Phase.END) return;
        var server = event.getServer();
        if (storageEnabled()) StorageOrders.sample(server.overworld());
        var level = server.overworld();
        if (!level.hasChunkAt(MILL) || !(level.getBlockEntity(MILL) instanceof MillstoneBlockEntity mill)
                || !(level.getBlockEntity(FURNACE) instanceof TileEntityFactory<?> factory)) return;
        var energy = factory.getEnergyContainer();
        energy.setEnergy(energy.getMaxEnergy());
        running = mill.getSpeed() == 0 ? 0 : running + 1;
        if (phase.isEmpty()) return;
        var file = ServerQuestFile.INSTANCE;
        var team = file.getOrCreateTeamData(OWNER);
        var rival = file.getOrCreateTeamData(RIVAL);
        int gravel = 0;
        for (int i = 0; i < mill.outputInv.getSlots(); ++i) {
            var stack = mill.outputInv.getStackInSlot(i);
            if (stack.is(Items.GRAVEL)) gravel += stack.getCount();
        }
        int ingots = factory.getInventorySlots(null).stream().filter(s -> s.getStack().is(Items.IRON_INGOT))
                .mapToInt(s -> s.getCount()).sum();
        int pending = mill.inputInv.getStackInSlot(0).getCount() + factory.getInventorySlots(null).stream()
                .filter(s -> s.getStack().is(Items.RAW_IRON)).mapToInt(s -> s.getCount()).sum();
        if (phase.equals("before") && (gravel < 1 || ingots < 2)) return;
        if (phase.equals("finish") && pending != 0) return;
        if (storageEnabled()) {
            try {
                if (!StorageOrders.ready(server, phase)) return;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        var a = file.getTask(GRAVEL);
        var b = file.getTask(IRON);
        long x = team.getProgress(a), y = team.getProgress(b);
        if (phase.equals("before")) {
            file.saveNow();
            server.saveEverything(true, true, true);
        }
        System.out.printf("QUESTWEFT_RESTART %s {\"committed\":%d,\"pending\":%d,\"task\":%d,\"team\":%d,\"rival\":%d,\"uptime\":%d,\"cancelled\":0,\"gravel\":%d,\"iron\":%d,\"millCredit\":%d,\"factoryCredit\":%d}%n",
                phase, gravel + ingots, pending, x + y, x + y, rival.getProgress(a) + rival.getProgress(b),
                running, gravel, ingots, x, y);
        if (rival.getProgress(a) != 0 || rival.getProgress(b) != 0 || gravel != x || ingots != y || gravel + ingots + pending != 8) throw new AssertionError("Physical ledger mismatch");
        if (phase.equals("finish")) level.setChunkForced(0, 0, false);
        phase = "";
    }
}

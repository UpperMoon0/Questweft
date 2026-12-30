package dev.nstut.fixture;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.TickEvent.Phase;

import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Dedicated, offline disposable worlds only. Activated explicitly by launch.sh. */
public final class FactoryLoad {
    private static final BlockPos MILL = new BlockPos(1605, 100, 1605), FACTORY = MILL.east(3), BARREL = MILL.south(2);
    private static final boolean SOAK = Boolean.getBoolean("weft.soak");
    private boolean requested, delivered;
    private static final int BASE = 10, BEGIN = BASE + 40, END = BEGIN + (SOAK ? 6000 : 440), COOL = END + 160;
    private final int teams = Integer.getInteger("weft.teams", -1);
    private final List<PlayerLink> players = new ArrayList<>();
    private final List<TeamData> data = new ArrayList<>();
    private final List<Task> scans = new ArrayList<>();
    private Task gravel, iron;
    private Object state;
    private final Map<String, Field> fields = new HashMap<>();
    private final StringBuilder packets = new StringBuilder("tick,phase,player,packet,bytes,task,progress\n");
    private final StringBuilder csv = new StringBuilder("tick,phase,elapsed_ns,packets,heap_after_gc_bytes,players,machines,teams,subscriptions,loaded_chunks,forced_chunks,retained,polls,output\n");
    private final StringBuilder trace = new StringBuilder("sample,server_tick,epoch_ms,vanilla_ns,io_ns,gravel,iron,owner_mill,owner_factory,rival\n");
    private int t, last, sample, subscriptions, polls, retained;
    private long start, epoch, io;
    private String phase;
    private boolean done, waiting;
    private int loading;

    public FactoryLoad() {
        if (teams < 0 || teams > 2 || !Files.isRegularFile(Path.of("disposable-load"))) return;
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, this::pre);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::post);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private void init(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Expected dedicated offline JVM");
        Class<?> type = Class.forName("dev.nstut.questweft.Bindings");
        var of = type.getDeclaredMethod("of", MinecraftServer.class);
        of.setAccessible(true);
        state = of.invoke(null, server);
        for (String key : List.of("current", "previous", "bindings", "owners", "readings", "totals", "searches", "lockedAtCommit")) {
            var f = type.getDeclaredField(key);
            f.setAccessible(true);
            fields.put(key, f);
        }
        for (String name : List.of("WeftA", "WeftB")) {
            UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
            var link = new PlayerLink(server, new GameProfile(id, name));
            players.add(link);
            var team = ServerQuestFile.INSTANCE.getOrCreateTeamData(id);
            check(team.getOnlineMembers().contains(link.player), "FTB did not find " + name);
            data.add(team);
        }
    }

    private void link(String method, int team, BlockEntity block) throws Exception {
        var m = state.getClass().getDeclaredMethod(method, UUID.class, BlockEntity.class);
        m.setAccessible(true);
        check((Boolean)m.invoke(state, data.get(team).getTeamId(), block), "Link failed");
    }

    private int entries(String field) throws IllegalAccessException {
        return ((Map<?, ?>) fields.get(field).get(state)).size();
    }

    private Task task(MinecraftServer server, Quest quest, long id, String type, String filter) {
        var task = TaskTypes.TYPES.get(ResourceLocation.parse(type)).createTask(id, quest);
        var tag = new CompoundTag();
        tag.putString("scope", "AREA");
        tag.putString("dimension", "minecraft:overworld");
        tag.putString("corners", "1600 99 1600 1615 102 1615");
        tag.putString("filter", filter);
        tag.putLong("count", 100000);
        tag.putLong("threshold", 100000);
        tag.putInt("duration", 600);
        task.readData(tag);
        task.onCreated();
        return task;
    }

    private void build(MinecraftServer server) throws Exception {
        var level = server.overworld();
        var file = ServerQuestFile.INSTANCE;
        var chapter = new Chapter(0x752001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quest = new Quest(0x752002, chapter);
        quest.onCreated();
        gravel = task(server, quest, 0x752003, "questweft_create:milling", "");
        iron = task(server, quest, 0x752004, "questweft_mekanism:factory_processing", "");
        for (int i = 0; i < 16; i++)
            scans.add(task(server, quest, 0x752100 + i, "questweft:infrastructure",
                    i % 2 == 0 ? "create:millstone" : "mekanism:basic_smelting_factory"));
        file.refreshIDMap();
        file.markDirty();
        level.setBlock(MILL.below(), AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.UP), 3);
        level.setBlock(MILL, AllBlocks.MILLSTONE.getDefaultState(), 3);
        level.setBlock(FACTORY, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SMELTING).getBlock().defaultBlockState(), 3);
        level.setBlock(BARREL, Blocks.BARREL.defaultBlockState(), 3);
        if (teams > 0) {
            link("add", 0, level.getBlockEntity(MILL));
            link("add", 0, level.getBlockEntity(FACTORY));
        }
        if (teams == 2) link("add", 1, level.getBlockEntity(BARREL));
        if (SOAK) {
            check(teams == 2 && "both".equals(System.getProperty("weft.storage")), "Missing storage controls");
            StorageOrders.prepare(server, quest);
        }
    }

    private void pre(ServerTickEvent event) {
        if (event.phase != Phase.START) return;
        if (done) return;
        try {
            var server = event.getServer();
            var level = server.overworld();
            if (t == 0) init(server);
            if (t == BASE) {
                if (++loading == 1) level.setChunkForced(100, 100, true);
                var chunk = level.getChunkSource().getChunkNow(100, 100);
                waiting = chunk == null || !chunk.getFullStatus().isOrAfter(net.minecraft.server.level.FullChunkStatus.ENTITY_TICKING)
                        || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(100, 100));
                check(loading < 1200, "Chunk never began ticking");
                if (waiting) return;
                System.out.println("WEFT_CHUNK_READY " + loading);
            }
            if (SOAK && t >= BASE && t < END) {
                StorageOrders.sample(level);
                if (!requested) requested = StorageOrders.ready(server, "before");
                else if (!delivered) delivered = StorageOrders.ready(server, "finish");
            }
            if (t == END) {
                if (SOAK) {
                    check(delivered, "Storage orders still active");
                    StorageOrders.endSoak(server);
                }
                if (teams > 0) link("bind", 0, null);
                if (teams > 1) link("bind", 1, null);
                level.setChunkForced(100, 100, false);
            }
            if (t >= END && t < COOL) return;
            epoch = System.currentTimeMillis();
            start = System.nanoTime();
            io = 0;
            phase = t < BASE ? "baseline" : t < BEGIN ? "warmup" : t >= COOL ? "cooldown" : "steady";
            if (t == BASE) build(server);
            if (t >= BASE && t < END) {
                var mill = (MillstoneBlockEntity) level.getBlockEntity(MILL);
                var factory = (TileEntityFactory<?>) level.getBlockEntity(FACTORY);
                if (t == BEGIN) {
                    check(mill.getSpeed() != 0, "Mill stopped");
                    mill.inputInv.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, SOAK ? 32 : 4));
                    if (factory.isSorting()) factory.toggleSorting();
                    factory.getInventorySlots(null).stream().filter(FactoryInputInventorySlot.class::isInstance)
                            .limit(2).forEach(slot -> slot.setStack(new ItemStack(Items.RAW_IRON, SOAK ? 32 : 4)));
                }
                var energy = factory.getEnergyContainer();
                energy.setEnergy(energy.getMaxEnergy());
                for (int i = 0; i < players.size(); i++) {
                    var player = players.get(i).player;
                    if (t % 20 == 0) player.setItemInHand(InteractionHand.MAIN_HAND,
                            new ItemStack(t % 40 == 0 ? Items.COBBLESTONE : Items.RAW_IRON));
                    player.inventoryMenu.broadcastChanges();
                    if (i < teams) for (Task task : scans) task.submitTask(data.get(i), player, ItemStack.EMPTY);
                }
                if (SOAK && delivered && Boolean.getBoolean("weft.traffic"))
                    StorageOrders.recirculate(level, t - BEGIN, END - t);
                int cycle = SOAK ? (t - BEGIN) % 1200 : t - BEGIN;
                if (cycle == 220 || cycle == 330) {
                    long begin = System.nanoTime();
                    if (cycle == 220) {
                        phase = "save";
                        ServerQuestFile.INSTANCE.saveNow();
                        server.saveEverything(true, true, true);
                    } else {
                        phase = "reload";
                        server.reloadResources(server.getPackRepository().getSelectedIds()).join();
                    }
                    io = System.nanoTime() - begin;
                }
            }
            subscriptions = entries("current");
            polls = entries("readings");
            retained = 0;
            for (var key : fields.keySet()) retained += entries(key);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private void post(ServerTickEvent event) {
        if (event.phase != Phase.END) return;
        if (done || waiting) return;
        if (t >= END && t < COOL) { t++; return; }
        var server = event.getServer();
        var level = server.overworld();
        long elapsed = System.nanoTime() - start;
        boolean active = t >= BASE && t < END;
        boolean loaded = level.getChunkSource().getChunkNow(100, 100) != null;
        int tickets = level.getForcedChunks().size();
        check(server.getPlayerCount() == 0 && server.getConnection().getConnections().isEmpty(), "Unexpected client");
        check(loaded == active && tickets == (active ? 1 : 0), "Chunk state " + t + " loaded=" + loaded + " forced=" + tickets);
        check(subscriptions == (active ? scans.size() * teams : 0), "Subscriptions " + subscriptions + " at " + t);
        int stone = 0, ingots = 0;
        long x = 0, y = 0, rival = 0;
        if (active) {
            var mill = (MillstoneBlockEntity) level.getBlockEntity(MILL);
            var factory = (TileEntityFactory<?>) level.getBlockEntity(FACTORY);
            for (int i = 0; i < mill.outputInv.getSlots(); i++) {
                var stack = mill.outputInv.getStackInSlot(i);
                if (stack.is(Items.GRAVEL)) stone += stack.getCount();
            }
            ingots = factory.getInventorySlots(null).stream().filter(s -> s.getStack().is(Items.IRON_INGOT))
                    .mapToInt(s -> s.getCount()).sum();
            x = data.get(0).getProgress(gravel);
            y = data.get(0).getProgress(iron);
            rival = data.get(1).getProgress(gravel) + data.get(1).getProgress(iron);
            check(rival == 0 && x == (teams > 0 ? stone : 0) && y == (teams > 0 ? ingots : 0),
                    "Incorrect credit tick=" + t + " physical=" + stone + "/" + ingots + " credit=" + x + "/" + y + " rival=" + rival);
            if (t == END - 1) {
                check(stone > 0 && ingots > 0, "Insufficient real output");
                System.out.printf("WEFT_TOTAL %d %d %d %d %d%n", stone, ingots, x, y, rival);
            }
        } else check(retained == 0 && polls == 0, "Retained samples after unload");
        String heap = "";
        if (t == END - 1 || t == COOL + 9) {
            System.gc();
            heap = Long.toString(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory());
        }
        int sent = 0;
        for (var link : players) sent += link.drain(sample + 1, phase, packets);
        csv.append(++sample + "," + phase + "," + elapsed + "," + sent + "," + heap + "," + players.size() + ","
                + (active ? 2 : 0) + "," + (active ? teams : 0) + "," + subscriptions + "," + (loaded ? 1 : 0)
                + "," + tickets + "," + retained + "," + polls + "," + (active ? stone + ingots - last : 0) + "\n");
        last = stone + ingots;
        trace.append(sample + "," + server.getTickCount() + "," + epoch + ","
                + server.tickTimes[(server.getTickCount() + 99) % 100] + "," + io + "," + stone + "," + ingots
                + "," + x + "," + y + "," + rival + "\n");
        if (++t == COOL + 10) {
            done = true;
            try {
                Files.writeString(Path.of("samples.csv"), csv);
                Files.writeString(Path.of("trace.csv"), trace);
                Files.writeString(Path.of("packets.csv"), packets);
                players.forEach(PlayerLink::close);
            } catch (Exception e) { throw new IllegalStateException(e); }
            System.out.println("WEFT_LOAD_COMPLETE " + teams);
            server.halt(false);
        }
    }
}

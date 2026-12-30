package dev.nstut.questweft;

import com.refinedmods.refinedstorage.api.autocrafting.*;
import com.refinedmods.refinedstorage.api.autocrafting.task.*;
import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.Network;
import com.refinedmods.refinedstorage.api.network.impl.node.patternprovider.PatternProviderNetworkNode;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.storage.Actor;
import com.refinedmods.refinedstorage.api.storage.StorageImpl;
import com.refinedmods.refinedstorage.common.autocrafting.autocrafter.AutocrafterBlockEntity;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.api.Metrics;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.nio.file.*;
import java.util.*;

@EventBusSubscriber(modid = "questweft")
public final class Factory {
    static final int ACTIVE = Integer.getInteger("weft.teams", -1);
    static final int TRIAL = Integer.getInteger("weft.trial", -1);
    static final Path ROOT = Path.of(System.getProperty("weft.control"));
    static final String[] names = {"WeftA", "WeftB"};
    static final String[] maps = {"current","previous","readings","searches","bindings","owners"};
    static final ServerPlayer[] players = new ServerPlayer[2];
    static final TeamData[] teams = new TeamData[2];
    static final PacketMeter[] meters = new PacketMeter[2];
    static final PacketMeter.Snapshot[] base = new PacketMeter.Snapshot[2];
    static final Identifier ONLINE = Identifier.parse("questweft_refined_storage:online");
    static final Task[] scans = new Task[16];
    static final FurnaceBlockEntity[] ovens = new FurnaceBlockEntity[2];
    static final StorageNetworkComponent[] stores = new StorageNetworkComponent[2];
    static final TaskImpl[] jobs = new TaskImpl[2];
    static final List<String> rows = new ArrayList<>();
    static Task iron, root, craft;
    static ServerLevel level;
    static Bindings state;
    static int step = -2, wait;
    static int drain;
    static long start, epoch, io;
    static boolean counting;
    static int sample;
    static String ledger;
    static void check(boolean ok, String what) {
        if (!ok) throw new IllegalStateException(what + " at " + step);
    }

    static Task task(Quest quest, long id, String key, String filter) {
        var t = TaskTypes.TYPES.get(Identifier.parse(key)).create(id, quest);
        var tag = new Json5Object();
        if (t instanceof MeasurementTask) {
            tag.addProperty("scope", "AREA");
            tag.addProperty("dimension", "minecraft:overworld");
            tag.addProperty("corners", "1600 99 1600 1615 102 1615");
            tag.addProperty("comparison", "EXACT");
            tag.addProperty("aggregation", "SUM");
            tag.addProperty("duration", 2000);
            tag.addProperty("threshold", 1);
            tag.addProperty("filter", filter);
        } else {
            tag.addProperty("output", filter);
            tag.addProperty("scope", "LINKED");
            tag.addProperty("count", 1000);
        }
        t.readData(tag, level.registryAccess());
        t.onCreated();
        return t;
    }

    static void create() throws Exception {
        var file = ServerQuestFile.getInstance();
        var ch = new Chapter(51002, file, file.getDefaultChapterGroup());
        ch.onCreated();
        var q = new Quest(51001, ch);
        q.onCreated();
        iron = task(q, 51004, "questweft:item_production", "minecraft:iron_ingot");
        root = task(q, 51005, "questweft_refined_storage:completed_job", "minecraft:iron_nugget");
        craft = task(q, 51006, "questweft_refined_storage:internal_craft", "minecraft:iron_nugget");
        for (int i = 0; i < scans.length; i++) scans[i] = task(q, 51100+i,
                i%2==0 ? ONLINE.toString() : "questweft:infrastructure", i%2==0 ? "" : "minecraft:furnace");
        file.markDirty();
        rows.add("sample,tick,epoch_ms,ns,io_ns,heap,loaded,forced,current,previous,readings,searches,bindings,owners,iron0,nuggets0,credit0,craft0,job0,iron1,nuggets1,credit1,craft1,job1");
        Files.createFile(ROOT.resolve("go-" + TRIAL));
        System.out.println("FACTORY_READY " + TRIAL);
    }

    static void install(int i) {
        var pos = new BlockPos(1604 + 5*i,100,1604);
        ovens[i] = (FurnaceBlockEntity)level.getBlockEntity(pos);
        var controller = level.getBlockEntity(pos.south());
        var device = (AutocrafterBlockEntity)level.getBlockEntity(pos.south().above());
        var network = (Network)Metrics.identity(ONLINE, controller);
        check(network != null && network == Metrics.identity(ONLINE, device), "network");
        stores[i] = network.getComponent(StorageNetworkComponent.class);
        check(stores[i] != stores[1-i], "independent networks");
        stores[i].addSource(new StorageImpl());
        if (i < ACTIVE) {
            var id = teams[i].getTeamId();
            check(state.bind(id, ovens[i]) && state.add(id, controller) && state.add(id, device), "link");
            teams[i].setLocked(false);
        }
    }

    static void submit(int i) {
        var machine = (AutocrafterBlockEntity)level.getBlockEntity(ovens[i].getBlockPos().south().above());
        var provider = machine.getContainerProvider().getContainers().stream().map(c -> c.getNode())
                .filter(PatternProviderNetworkNode.class::isInstance).map(PatternProviderNetworkNode.class::cast).findFirst().orElseThrow();
        var block = new ItemResource(Items.IRON_BLOCK);
        var key = new ItemResource(Items.IRON_INGOT);
        var nugget = new ItemResource(Items.IRON_NUGGET);
        check(stores[i].insert(block, 1, Action.EXECUTE, Actor.EMPTY) == 1, "insert");
        var unpack = new Pattern(new UUID(81, i), PatternLayout.internal(List.of(new Ingredient(1,List.of(block))),
                List.of(new ResourceAmount(key,9)), List.of()));
        var pack = new Pattern(new UUID(82, i), PatternLayout.internal(List.of(new Ingredient(1,List.of(key))),
                List.of(new ResourceAmount(nugget,9)), List.of()));
        provider.tryUpdatePattern(1,unpack);
        provider.tryUpdatePattern(0,pack);
        var plan = new TaskPlan(nugget, 81, pack, Map.of(pack, new TaskPlan.PatternPlan(true,9,Map.of(0,Map.of(key,9L))),
                unpack, new TaskPlan.PatternPlan(false,1,Map.of(0,Map.of(block,1L)))), List.of(new ResourceAmount(block,1)));
        jobs[i] = new TaskImpl(plan, Actor.EMPTY, false);
        provider.addTask(jobs[i]);
        ovens[i].setItem(0,new ItemStack(Items.RAW_IRON));
        ovens[i].setItem(1,new ItemStack(Items.COAL));
    }

    static boolean loaded() { return level.getChunkSource().getChunkNow(100,100) != null; }
    static int forced() { return level.getChunkSource().getForceLoadedChunks().size(); }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void pre(ServerTickEvent.Pre event) throws Exception {
        var server = event.getServer();
        if (step == -2) {
            check(ACTIVE >= 0 && ACTIVE <= 2 && server.isDedicatedServer() && !server.usesAuthentication(), "disposable server");
            level = server.overworld();
            state = Bindings.of(server);
            create();
            step++;
        }
        if (step == -1) {
            for (String name : names) if (!Files.exists(ROOT.resolve(name+"-"+TRIAL))) return;
            check(!loaded() && forced()==0, "unexpected chunk");
            for (int i=0; i<2; i++) {
                players[i] = server.getPlayerList().getPlayerByName(names[i]);
                check(players[i].getUUID().equals(UUID.nameUUIDFromBytes(("OfflinePlayer:"+names[i]).getBytes(java.nio.charset.StandardCharsets.UTF_8))), "UUID");
                teams[i] = ServerQuestFile.getInstance().getTeamData(players[i]).orElseThrow();
                teams[i].setLocked(true);
                meters[i] = PacketMeter.install(players[i]);
            }
            check(!teams[0].getTeamId().equals(teams[1].getTeamId()), "independent teams");
            step++;
            System.gc();
        }
        if (step == 0 && drain++ < 10) return;
        if (step == 20) {
            if (++wait==1) level.setChunkForced(100,100,true);
            check(wait<1000, "chunk timeout");
            if (!level.isPositionEntityTicking(new BlockPos(1604,100,1604))) return;
        }
        if (step == 380) {
            for (int i=0; i<2; i++) {
                System.out.println("FACTORY_PACKETS " + names[i] + " " + meters[i].snapshot().minus(base[i]));
                teams[i].setLocked(true);
                state.bind(teams[i].getTeamId(), null);
            }
            level.setChunkForced(100,100,false);
        }
        if (step >= 380 && step < 540) {
            if (step == 535) System.gc();
            step++;
            return;
        }
        if (step == 560) {
            Files.write(Path.of("trace.csv"), rows);
            System.out.println("FACTORY_PASS " + TRIAL + " " + ACTIVE);
            server.halt(false);
            step++;
            return;
        }
        if (step > 560) return;
        check(server.getPlayerCount()==2, "lost client");
        for (var p : players) check(p.isAlive() && !p.hasDisconnected(), "Player died or disconnected");
        counting = true;
        sample = step;
        epoch = System.currentTimeMillis();
        start = System.nanoTime();
        io = 0;
        if (step == 60) for (int i=0; i<2; i++) install(i);
        if (step == 100) for (int i=0; i<2; i++) {
            base[i] = meters[i].snapshot();
            submit(i);
        }
        if (step >= 60 && step < 380) {
            for (int i=0; i<2; i++) {
                if (step%20==0) players[i].setItemInHand(InteractionHand.MAIN_HAND,
                        new ItemStack(step%40==0 ? Items.COBBLESTONE : Items.RAW_IRON));
                if (i<ACTIVE) for (var t : scans) t.submitTask(teams[i],players[i],ItemStack.EMPTY);
            }
            if (step == 330 || step == 350) {
                long before = System.nanoTime();
                if (step == 330) {
                    ServerQuestFile.getInstance().saveNow();
                    server.saveEverything(true,true,true);
                } else server.reloadResources(server.getPackRepository().getSelectedIds()).join();
                io = System.nanoTime()-before;
            }
        }
        ledger = "";
        for (String name : maps) {
            var field = Bindings.class.getDeclaredField(name);
            field.setAccessible(true);
            int count = ((Map<?,?>)field.get(state)).size();
            ledger += "," + count;
            if (step < 20 || step >= 540) check(count == 0, name);
            if (name.equals("current") && step >= 60 && step < 380) check(count==16*ACTIVE, name + "=" + count);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void post(ServerTickEvent.Post event) {
        if (!counting) return;
        counting = false;
        long elapsed = System.nanoTime()-start;
        boolean live = sample >= 20 && sample < 380;
        check(loaded()==live && forced()==(live ? 1 : 0), "tickets");
        for (int i=0; i<2; i++) {
            int ironOut = sample>=100 && live ? ovens[i].getItem(2).getCount() : 0;
            long nuggets = sample>=100 && live ? stores[i].get(new ItemResource(Items.IRON_NUGGET)) : 0;
            var data = teams[i];
            long x=data.getProgress(iron), y=data.getProgress(craft), z=data.getProgress(root);
            if (sample>=100 && live) {
                check(x==(i<ACTIVE?ironOut:0) && y==(i<ACTIVE?nuggets/9:0) && z==(i<ACTIVE && jobs[i].getState()==TaskState.COMPLETED?1:0),
                        "ledger " + i + " " + ironOut + "/" + nuggets + " vs " + x + "/" + y + "/" + z);
                if (sample>=329) check(ironOut==1 && nuggets==81 && jobs[i].getState()==TaskState.COMPLETED, "throughput");
            }
            ledger += "," + ironOut + "," + nuggets + "," + x + "," + y + "," + z;
        }
        var rt = Runtime.getRuntime();
        rows.add(sample+","+event.getServer().getTickCount()+","+epoch+","+elapsed+","+io+","+(rt.totalMemory()-rt.freeMemory())+","+ (loaded()?1:0)+","+forced()+ledger);
        step++;
    }
}

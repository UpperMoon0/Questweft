package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.server.ServerLifecycleHooks;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

@Mod.EventBusSubscriber(modid = "questweft")
public final class Author {
    static final long CHAPTER = 0x71A001L;
    static final Path ROOT = Paths.get(System.getProperty("weft.root", "."));
    private static final boolean RESTART = Boolean.getBoolean("weft.restart");
    private static boolean ready, connected, ack, active, done;
    private static int ticks, start, power;
    private static boolean powered;
    private static final Set<String> early = new HashSet<>(Arrays.asList(
            "questweft:infrastructure", "questweft_ae2:online",
            "questweft_refined_storage:online", "questweft_refined_storage:controller"));
    private static final Set<Long> credited = new HashSet<>();
    private static final Map<String, String> expected = new TreeMap<>();
    static {
        for (String metric : early) expected.put(metric, " 1");
        expected.put("questweft:infrastructure", "minecraft:barrel 1");
        expected.put("questweft:items", "minecraft:bread 10");
        expected.put("questweft_create:rpm", "create:millstone 32");
        expected.put("questweft_mekanism:machine_active", "mekanism:basic_smelting_factory 1");
        expected.put("questweft_ae2:controller", " 1");
        expected.put("questweft_refined_storage:disk_percent", "refinedstorage:1k_storage_disk 50");
    }
    static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }
    static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
    static boolean seen(String name) { return Files.isRegularFile(ROOT.resolve(name)); }
    static void mark(String name) throws Exception {
        if (!seen(name)) {
            System.out.println("WEFT_AUTHOR " + name);
            Files.createFile(ROOT.resolve(name));
        }
    }
    static void paymentTerms(Task task, String phase) {
        CompoundNBT data = new CompoundNBT();
        task.writeData(data);
        check(task.getType().id.toString().equals("questweft:hand_in") && task.getMaxProgress() == 3
                && data.getString("output").equals("minecraft:bread"), "Unexpected hand-in " + data);
        System.out.println("WEFT_HAND_IN " + phase + " task=" + task.getCodeString() + " " + data);
    }

    static final String[] TYPES = {"questweft:item_production", "questweft_mekanism:chemical_stock",
            "questweft_mekanism:matrix_formed", "policy_example:furnaces"};
    static final String[] IDS = {"minecraft:bread", "mekanism:hydrogen", "mekanism:induction_casing", "pairs"};

    static void selected(Task task, String phase) {
        CompoundNBT terms = new CompoundNBT();
        task.writeData(terms);
        int i = java.util.Arrays.asList(TYPES).indexOf(task.getType().id.toString());
        check(i >= 0 && terms.getString(i == 0 ? "recipe" : "filter").equals(IDS[i]), "Selector terms " + terms);
        System.out.println("WEFT_SELECTOR " + phase + " " + task.getCodeString() + " " + TYPES[i] + " " + IDS[i]);
    }

    private static void checkTasks(ServerQuestFile file, String phase) {
        if (seen("selectors")) {
            check(file.getAllTasks().size() == TYPES.length, "Wrong selector count");
            for (Task task : file.getAllTasks()) selected(task, phase);
            return;
        }
        if (seen("payment")) {
            check(file.getAllTasks().size() == 1 && file.getChapter(CHAPTER).quests.size() == 1, "Wrong count");
            paymentTerms(file.getAllTasks().iterator().next(), phase);
            return;
        }
        check(file.getChapter(CHAPTER).quests.size() == 9 && file.getAllTasks().size() == 9, "Unexpected tasks " + phase);
        Map<String, String> actual = new TreeMap<>();
        for (Task task : file.getAllTasks()) {
            CompoundNBT data = new CompoundNBT();
            task.writeData(data);
            check(task instanceof MeasurementTask && task.getMaxProgress() == 1200 &&
                    "LINKED".equals(data.getString("scope")) && "SUM".equals(data.getString("aggregation"))
                    && "MINIMUM".equals(data.getString("comparison")), "Unexpected terms " + data);
            actual.put(task.getType().id.toString(), data.getString("filter") + " " + data.getLong("threshold"));
            System.out.println("WEFT_TERMS " + phase + " " + task.getCodeString() + " " + task.getType().id + " " + data);
        }
        check(expected.equals(actual), "Unexpected targets " + actual);
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        if (!seen("disposable-author")) return;
        event.getDispatcher().register(net.minecraft.command.Commands.literal("weft_cancel").executes(ctx -> {
            ServerQuestFile file = ServerQuestFile.INSTANCE;
            check(!RESTART && ctx.getSource().getPlayerOrException().getUUID().equals(id("WeftA")), "Wrong author");
            check(file.getAllTasks().isEmpty() && file.getChapter(CHAPTER).quests.isEmpty(), "Cancel created a task");
            file.saveNow();
            try {
                Files.copy(Paths.get("config/ftbquests/quests/chapters/000000000071A001.snbt"), ROOT.resolve("cancelled.snbt"));
                mark("cancelled");
            } catch (Exception e) { throw new IllegalStateException(e); }
            return 1;
        }));
        event.getDispatcher().register(net.minecraft.command.Commands.literal("weft_ack").executes(ctx -> {
            ServerPlayerEntity b = ctx.getSource().getPlayerOrException();
            check(RESTART && id("WeftB").equals(b.getUUID()) && !ServerQuestFile.INSTANCE.getData(b).getCanEdit(), "Not non-editor");
            checkTasks(ServerQuestFile.INSTANCE, "after-denial");
            ack = true;
            return 1;
        }));
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (done || event.phase != TickEvent.Phase.END || !seen("disposable-author")) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Expected offline dedicated");
        if (++ticks < 20) return;
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (!ready) {
            if (!RESTART) {
                check(file.getAllChapters().isEmpty(), "Use a blank world");
                Chapter chapter = new Chapter(file, file.defaultChapterGroup);
                chapter.id = CHAPTER;
                chapter.onCreated();
                file.refreshIDMap();
                file.save();
            } else checkTasks(file, "reloaded");
            ready = true;
            mark(RESTART ? "boot2" : "boot1");
        }
        String name = RESTART ? "WeftB" : "WeftA";
        ServerPlayerEntity player = server.getPlayerList().getPlayerByName(name);
        if (player == null) return;
        TeamData team = file.getData(player);
        if (team == null || team.isLocked()) return;
        if (!connected) {
            check(id(name).equals(player.getUUID()) && !player.hasPermissions(2), "Wrong identity or operator");
            if (RESTART) {
                check(!team.getCanEdit(), "Editor rights leaked");
                if (seen("payment") || seen("selectors")) {
                    net.minecraft.util.math.BlockPos terminal = player.blockPosition().above(3);
                    server.overworld().setBlockAndUpdate(terminal, net.minecraft.block.Blocks.BARREL.defaultBlockState());
                    net.minecraft.tileentity.TileEntity barrel = server.overworld().getBlockEntity(terminal);
                    check(barrel != null && Bindings.of(server).bind(team.uuid, barrel), "Payment terminal");
                    player.setItemInHand(net.minecraft.util.Hand.MAIN_HAND,
                            new net.minecraft.item.ItemStack(net.minecraft.item.Items.BREAD, 5));
                } else AuthorTargets.setup(server.overworld(), team.uuid);
            } else team.setCanEdit(true);
            System.out.println("WEFT_ID " + player.getUUID() + " team=" + team.uuid + " edit=" + team.getCanEdit());
            connected = true;
            mark(RESTART ? "reader" : "editor");
        }
        if (!RESTART) {
            if (!seen("authored")) return;
            check(seen("selectors") || seen("payment") || seen("cancelled"), "Missing cancellation");
            checkTasks(file, "authored");
        } else {
            if (seen("selectors")) {
                if (!ack) return;
                check(Bindings.of(server).highlight(team.uuid, player) == 1, "Highlight");
                System.out.println("WEFT_SELECTOR highlight=1");
            } else if (seen("payment")) {
                if (!ack) return;
                Task task = file.getAllTasks().iterator().next();
                check(team.getProgress(task) == 3 && team.isCompleted(task)
                        && file.getData(id("WeftA")).getProgress(task) == 0, "Ledger mismatch");
                check(player.getMainHandItem().getItem() == net.minecraft.item.Items.BREAD
                        && player.getMainHandItem().getCount() == 2, "Incorrect debit");
                System.out.println("WEFT_HAND_IN debit=3 remaining=2 replay=0 author=0");
            } else {
            AuthorTargets.tick(server.overworld());
            for (Task task : file.getAllTasks()) {
                long progress = team.getProgress(task);
                check(file.getData(id("WeftA")).getProgress(task) == 0, "Other team gained credit");
                boolean initial = early.contains(task.getType().id.toString());
                boolean tracking = initial ? powered : active;
                int elapsed = ticks - (initial ? power : start);
                if (!tracking) check(progress == 0, "Premature progress " + task.getType().id);
                if (tracking && !credited.contains(task.id) && (elapsed % 20 == 0 || team.isCompleted(task))) {
                    System.out.println("WEFT_PROGRESS " + task.getCodeString() + " elapsed=" + elapsed + " progress=" + progress);
                }
                if (team.isCompleted(task) && credited.add(task.id)) {
                    check(progress == 1200 && elapsed >= 1200, "Early completion");
                    System.out.println("WEFT_COMPLETE " + task.getType().id + " elapsed=" + elapsed + " progress=" + progress);
                }
            }
            if (!powered && ack && seen("offline")) {
                System.out.println("WEFT_OFFLINE all=0 editor=0");
                AuthorTargets.power(server.overworld(), team.uuid);
                powered = true;
                power = ticks;
                mark("powered");
            }
            if (powered && !active && seen("below")) {
                UUID rival = file.getData(id("WeftA")).uuid;
                check(!team.uuid.equals(rival), "Expected distinct reader and author teams");
                if (!seen("proxy-denied")) {
                    AuthorTargets.proxyPhase(server.overworld(), team.uuid, team.uuid, rival, "authorized");
                    mark("proxy-denied");
                    return;
                }
                if (!seen("denied-view")) return;
                if (!seen("proxy-restored")) {
                    AuthorTargets.proxyPhase(server.overworld(), team.uuid, rival, team.uuid, "foreign");
                    mark("proxy-restored");
                    return;
                }
                if (!seen("restored-view")) return;
                AuthorTargets.proxyPhase(server.overworld(), team.uuid, team.uuid, team.uuid, "restored");
                System.out.println("WEFT_BELOW remainingFive=0 editor=0");
                AuthorTargets.activate(server.overworld());
                active = true;
                start = ticks;
                mark("activated");
            }
            if (!seen("above")) return;
            check(credited.size() == 9 && active, "Incomplete server ledger");
            checkTasks(file, "completed");
            }
        }
        file.saveNow();
        server.saveAllChunks(true, true, true);
        done = true;
        mark(RESTART ? "verified" : "saved");
    }
}

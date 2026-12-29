package dev.nstut.questweft;

import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Hand;
import net.minecraft.tileentity.TileEntity;
import dev.nstut.questweft.api.Processing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.server.ServerLifecycleHooks;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "questweft")
public final class Loopback {
    static final long STOCK = 0x71A010L, PAY = 0x71A017L, HELD = 0x71A019L;
    private static final long ROLLING = 0x71A018L;
    private static final String PRODUCTION = "questweft:item_production";
    static final String PAYMENT = "/questweft personal 71A017 1 8caf79ba-7802-45ca-b069-02d7d2281301";
    static final Path ROOT = Paths.get(System.getProperty("weft.root", "."));
    private static final boolean RESTART = Boolean.getBoolean("weft.restart");
    private static boolean ready, connected, rejoined, ack;
    private static int ticks, crossing;
    private static final BlockPos POS = new BlockPos(5, 80, 5);

    static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    static boolean seen(String name) { return Files.exists(ROOT.resolve(name)); }

    static void mark(String name) throws Exception {
        if (!seen(name)) {
            System.out.println("WEFT_LOOP " + name);
            Files.createFile(ROOT.resolve(name));
        }
    }

    private static void setup(ServerQuestFile file) {
        check(file.getTask(STOCK) == null && file.getTask(PAY) == null, "Fresh world required");
        Chapter chapter = new Chapter(file, file.defaultChapterGroup);
        chapter.id = 0x71A001;
        chapter.onCreated();
        Quest quest = new Quest(chapter);
        quest.id = 0x71A002;
        quest.onCreated();
        for (long key : new long[]{STOCK, PAY}) {
            Task task = TaskType.createTask(quest, key == STOCK ? "questweft:items" : "questweft:personal_hand_in");
            task.id = key;
            CompoundNBT tag = new CompoundNBT();
            tag.putLong("threshold", 64);
            tag.putString("filter", "minecraft:bread");
            tag.putString("output", "minecraft:bread");
            tag.putLong("count", 3);
            tag.putInt("personal_xp", 7);
            task.readData(tag);
            task.onCreated();
        }
        Task rolling = TaskType.createTask(quest, PRODUCTION);
        rolling.id = ROLLING;
        CompoundNBT order = new CompoundNBT();
        order.putLong("count", 3);
        order.putInt("window", 20);
        order.putString("output", "minecraft:bread");
        rolling.readData(order);
        rolling.onCreated();
        Task sustained = TaskType.createTask(quest, "questweft:items");
        sustained.id = HELD;
        CompoundNBT goal = new CompoundNBT();
        goal.putLong("threshold", 96);
        goal.putString("filter", "minecraft:bread");
        goal.putInt("duration", 40);
        sustained.readData(goal);
        sustained.onCreated();
        file.refreshIDMap();
        file.save();
    }

    // Run before handing the second barrel to the rival. Both links are restored
    // in this tick, before normal stock sampling or the first client interaction.
    private static void checkRepairs(MinecraftServer server, ServerQuestFile file, TeamData owner, TeamData rival) {
        Bindings state = Bindings.of(server);
        TileEntity primary = server.overworld().getBlockEntity(POS);
        TileEntity secondary = server.overworld().getBlockEntity(POS.east());
        check(state.bind(owner.uuid, primary) && state.add(owner.uuid, secondary), "Initial links");
        Selection mismatch = new Selection();
        mismatch.dimension = "minecraft:the_nether";
        for (Selection.Scope scope : new Selection.Scope[]{Selection.Scope.SINGLE, Selection.Scope.RADIUS}) {
            mismatch.scope = scope;
            check(state.targetStatus(owner.uuid, mismatch) == Observation.Status.DIMENSION,
                    "Wrong primary dimension ignored for " + scope);
        }
        check(state.bind(owner.uuid, primary) && state.bind(rival.uuid, secondary), "Restore independent links");
        ProcessingTask rolling = (ProcessingTask) file.getTask(ROLLING);
        for (int i = 0; i < 2; i++) {
            Processing.record(primary, PRODUCTION, new Object(), null, ItemStack.EMPTY, new ItemStack(Items.BREAD));
        }
        check(owner.getProgress(rolling) == 2 && rival.getProgress(rolling) == 0, "Wrong production credit");
        check(state.bind(owner.uuid, null), "Detach primary");
        Observation.Reply detached = rolling.observation(owner, server, 1);
        check(detached.status == Observation.Status.LINK && detached.value == 2, "Lost output on unlink");
        check(state.bind(owner.uuid, primary), "Reattach primary");
        Observation.Reply restored = rolling.observation(owner, server, 2);
        check(restored.status == Observation.Status.VALUE && restored.value == 2, "Stale diagnosis after repair");
        System.out.println("WEFT_REPAIR SINGLE=DIMENSION RADIUS=DIMENSION detached=LINK:2 restored=VALUE:2 rival=0");
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        if (!seen("disposable-loop")) return;
        event.getDispatcher().register(net.minecraft.command.Commands.literal("weft_seen").executes(ctx -> {
            if (ctx.getSource().getPlayerOrException().getUUID().equals(id("WeftA"))) ack = true;
            return 1;
        }));
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || !seen("disposable-loop")) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Dedicated offline only");
        ServerWorld world = server.overworld();
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (++ticks < 20) return;
        if (!ready) {
            world.getChunkAt(POS);
            if (!RESTART) {
                setup(file);
                for (int i = 0; i < 2; i++) {
                    BlockPos pos = POS.east(i);
                    world.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
                    ((IInventory)world.getBlockEntity(pos)).setItem(0, new ItemStack(Items.BREAD, i == 0 ? 37 : 5));
                }
            }
            check(file.getTask(STOCK).getMaxProgress() == (RESTART ? 96 : 64), "Wrong saved goal");
            mark(RESTART ? "boot2" : "boot1");
            ready = true;
        }
        ServerPlayerEntity a = server.getPlayerList().getPlayerByName("WeftA");
        ServerPlayerEntity b = server.getPlayerList().getPlayerByName("WeftB");
        if (connected && !RESTART && a == null && b != null && seen("accepted")) {
            ack = false;
            rejoined = true;
            mark("gone");
        }
        if (a == null || b == null) return;
        check(a.getUUID().equals(id("WeftA")) && b.getUUID().equals(id("WeftB")), "Wrong UUID");
        TeamData owner = file.getData(a), rival = file.getData(b);
        if (owner == null || rival == null || owner.isLocked() || rival.isLocked()) return;
        check(!owner.uuid.equals(rival.uuid) && !rival.getCanEdit(), "Expected independent non-editor rival");
        if (!connected) {
            if (!RESTART) {
                owner.setCanEdit(true);
                check(owner.getCanEdit(), "Editor permission");
                checkRepairs(server, file, owner, rival);
                a.setItemInHand(Hand.MAIN_HAND, new ItemStack(Items.BREAD, 5));
                HandIns.savePlayer(server, a);
            }
            connected = true;
            System.out.println("WEFT_UUID " + a.getUUID() + " " + b.getUUID());
        }
        MeasurementTask stock = (MeasurementTask) file.getTask(STOCK);
        ProcessingTask task = (ProcessingTask) file.getTask(PAY);
        MeasurementTask held = (MeasurementTask) file.getTask(HELD);
        check(held.getMaxProgress() == 40, "Lost sustained duration");
        held.measure(owner, server);
        held.measure(rival, server);
        stock.measure(owner, server);
        stock.measure(rival, server);
        if (!ack || stock.getMaxProgress() != 96) return;
        check(a.getMainHandItem().getItem() == Items.BREAD && a.getMainHandItem().getCount() == 4
                && task.personalProgress(a) == 1 && owner.getProgress(task) == 1 && a.totalExperience == 0
                && task.personalProgress(b) == 0 && rival.getProgress(task) == 0, "Hand-in replay or loss");
        String stage = RESTART ? "restored" : rejoined ? "returned" : "accepted";
        if (!seen(stage) && seen("WeftB-" + (RESTART ? "restart" : "edited"))) {
            file.saveNow();
            server.saveAllChunks(true, true, true);
            System.out.println("WEFT_BALANCE " + stage + " held=4 paid=1 team=1 xp=0 rival=0 threshold=96");
            mark(stage);
        }
        if (RESTART && seen("crossing") && seen("restored")) {
            IInventory barrel = (IInventory) world.getBlockEntity(POS.east());
            check(owner.getProgress(stock) == 37 && !owner.isCompleted(stock), "Wrong team changed");
            if (crossing == 0) {
                check(rival.getProgress(stock) == 5, "Unexpected saved stock");
                barrel.setItem(0, new ItemStack(Items.BREAD, 64));
                barrel.setItem(1, new ItemStack(Items.BREAD, 31));
                crossing++;
            } else if (crossing == 1 && seen("below")) {
                check(rival.getProgress(stock) == 95 && !rival.isCompleted(stock), "Premature completion");
                check(rival.getProgress(held) == 0, "Sustained credit below goal");
                barrel.setItem(1, new ItemStack(Items.BREAD, 33));
                crossing++;
            } else if (crossing == 2 && seen("above") && seen("isolated")) {
                check(rival.isCompleted(held) && rival.getProgress(held) == 40 && owner.getProgress(held) == 0,
                        "Sustained completion or isolation failed");
                System.out.println("WEFT_SUSTAINED threshold=96 duration=40 progress=40 other=0");
                check(rival.getProgress(stock) == 96 && rival.isCompleted(stock), "Missing completion");
                check(barrel.getItem(0).getCount() + barrel.getItem(1).getCount() == 97, "Unexpected inventory");
                file.saveNow();
                server.saveAllChunks(true, true, true);
                System.out.println("WEFT_CROSS physical=97 progress=96 goal=96 otherStock=37 held=4 paid=1 rivalPaid=0");
                mark("verified");
                crossing++;
            }
        }
    }
}

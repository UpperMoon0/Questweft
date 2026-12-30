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
    static final long REWARD = 0x71A016L;
    static final long MOVED = 0x71A012L;
    static final long STOCK = 0x71A010L;
    static final long OUTPUT = 0x71A011L;

    @GameTest(template = "empty", timeoutTicks = 18000)
    public static void twoTeams(GameTestHelper test) throws Exception {
        var level = test.getLevel();
        var server = level.getServer();
        if (!(server instanceof GameTestServer)) throw new IllegalStateException("Only use a disposable GameTest world");
        var file = ServerQuestFile.INSTANCE;
        if (Boolean.getBoolean("questweft.restart")) {
            var restored = (MeasurementTask) file.getTask(STOCK);
            test.assertTrue(restored != null && restored.getMaxProgress() == 96, "Lost edited task after restart");
            test.setBlock(BlockPos.ZERO, Blocks.BARREL);
            var target = (BarrelBlockEntity) level.getBlockEntity(test.absolutePos(BlockPos.ZERO));
            var root = java.nio.file.Path.of(System.getProperty("questweft.loopbackDir"));
            server.getPlayerList().setViewDistance(3);
            server.getPlayerList().setSimulationDistance(3);
            server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25674);
            System.out.println("QUESTWEFT_RESTART_READY");
            test.onEachTick(new Runnable() {
                int step;
                public void run() {
                    java.util.concurrent.locks.LockSupport.parkNanos(45000000L);
                    var player = server.getPlayerList().getPlayerByName("WeftB");
                    if (player == null) return;
                    var data = file.getTeamData(player).orElseThrow();
                    if (step == 0) {
                        var links = Bindings.of(server);
                        links.release(level.dimension(), target.getBlockPos());
                        test.assertTrue(links.bind(data.getTeamId(), target), "Restart link failed");
                        target.setItem(0, new ItemStack(Items.BREAD, 64));
                        target.setItem(1, new ItemStack(Items.BREAD, 31));
                        step++;
                    } else if (step == 1 && java.nio.file.Files.exists(root.resolve("below"))) {
                        test.assertTrue(data.getProgress(restored) == 95 && !data.isCompleted(restored), "Early completion");
                        target.setItem(1, new ItemStack(Items.BREAD, 33));
                        step++;
                    } else if (step == 2 && java.nio.file.Files.exists(root.resolve("above"))) {
                        test.assertTrue(data.isCompleted(restored), "Uncredited threshold");
                        System.out.println("QUESTWEFT_RESTART_PASS stock=95 then 97, saved target=96");
                        test.succeed();
                        return;
                    }
                    restored.measure(data, server);
                }
            });
            return;
        }
        var chapter = new Chapter(0x71A001, file, file.getDefaultChapterGroup());
        chapter.onCreated();
        var quest = new Quest(0x71A002, chapter);
        quest.onCreated();
        boolean hover = "1".equals(System.getenv("QUESTWEFT_CAPTURE_HOVER"));
        var gate = TaskTypes.CHECKMARK
                .createTask(0x71A021, new Quest(0x71A020, chapter));
        if (hover) {
            gate.getQuest().onCreated();
            gate.onCreated();
            quest.addDependency(gate.getQuest());
        }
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
        var repeat = new Quest(0x71A015L, chapter);
        var repeatConfig = new CompoundTag();
        repeatConfig.putBoolean("can_repeat", true);
        repeat.readData(repeatConfig, level.registryAccess());
        repeat.onCreated();
        var reward = new dev.ftb.mods.ftbquests.quest.reward.XPReward(REWARD, repeat, 3);
        var payout = new CompoundTag();
        payout.putBoolean("team_reward", true);
        payout.putInt("xp", 3);
        reward.readData(payout, level.registryAccess());
        test.assertTrue(reward.isTeamReward(), "Expected a shared payout");
        reward.onCreated();
        var handIn = (ProcessingTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:hand_in")).createTask(0x71A013L, repeat);
        config.putLong("count", 3);
        handIn.readData(config, level.registryAccess());
        handIn.onCreated();
        var personal = (ProcessingTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:personal_hand_in")).createTask(0x71A017L, quest);
        config.putInt("personal_xp", 7);
        personal.readData(config, level.registryAccess());
        personal.onCreated();
        var rate = (ProcessingTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:item_production")).createTask(0x71A014L, quest);
        config.putLong("count", 50);
        config.putInt("window", 20);
        config.putBoolean("best", true);
        rate.readData(config, level.registryAccess());
        rate.onCreated();
        UUID personalId = UUID.fromString("8caf79ba-7802-45ca-b069-02d7d2281301");
        UUID teamId = UUID.fromString("8caf79ba-7802-45ca-b069-02d7d2281302");
        String personalOffer = "questweft personal 71A017 1 " + personalId;
        String teamOffer = "questweft deliver 3 " + teamId;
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
        // Client acknowledgments are ordered after their submissions on each connection.
        // Keep this barrier inside the disposable loopback profile.
        Set<UUID> paid = new HashSet<>(), claimed = new HashSet<>();
        for (String step : List.of("pay", "claim")) {
            server.getCommands().getDispatcher().register(net.minecraft.commands.Commands.literal("weft_ack_" + step)
                    .executes(context -> {
                        (step.equals("pay") ? paid : claimed).add(context.getSource().getPlayerOrException().getUUID());
                        return 1;
                    }));
        }
        server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"), 25674);
        System.out.println("QUESTWEFT_LOCAL_READY");
        test.onEachTick(new Runnable() {
            final UUID firstId = UUID.nameUUIDFromBytes("OfflinePlayer:WeftA".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            final UUID secondId = UUID.nameUUIDFromBytes("OfflinePlayer:WeftB".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            int phase, repair;

            boolean edited;
            TeamData owner, other, shared, departed;
            dev.ftb.mods.ftbteams.data.PartyTeam party;
            long baseline;
            boolean competing, claiming;
            int xpA, xpB, priorCycles;
            final java.nio.file.Path root = java.nio.file.Path.of(System.getProperty("questweft.loopbackDir"));
            boolean seen(String name) { return java.nio.file.Files.exists(root.resolve(name)); }
            @Override public void run() {
                java.util.concurrent.locks.LockSupport.parkNanos(45000000L); // GameTest normally sprints without tick pacing.
                var a = players.getPlayerByName("WeftA");
                var b = players.getPlayerByName("WeftB");
                if (phase == 1 && edited && a == null && b != null) {
                    test.assertTrue(seen("WeftA-first"), "First client disconnected before synchronization");
                    phase = 2;
                    System.out.println("QUESTWEFT_LOCAL_REJOIN");
                    return;
                }
                if (a == null || b == null) return;
                test.assertTrue(firstId.equals(a.getUUID()) && secondId.equals(b.getUUID())
                        && !firstId.equals(secondId), "Unexpected test UUIDs " + a.getUUID() + " " + b.getUUID());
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
                            if (!competing) {
                                b.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                                for (var member : List.of(a, b)) {
                                    member.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 6));
                                }
                                int baseA = a.totalExperience, baseB = b.totalExperience;
                                server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), personalOffer);
                                server.getCommands().performPrefixedCommand(b.createCommandSourceStack(), personalOffer);
                                test.assertTrue(a.getMainHandItem().getCount() == 6 && b.getMainHandItem().getCount() == 6
                                        && personal.personalProgress(a) == 1 && personal.personalProgress(b) == 0,
                                        "Old operation reused after party change");
                                server.getCommands().performPrefixedCommand(b.createCommandSourceStack(), "questweft personal 71A017 2");
                                test.assertTrue(personal.personalProgress(a) == 1 && personal.personalProgress(b) == 2
                                        && shared.getProgress(personal) == 2 && !shared.isCompleted(personal), "Pooled partial payments");
                                server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), "questweft personal 71A017 2");
                                server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), "questweft personal 71A017 1");
                                test.assertTrue(shared.isCompleted(personal) && a.totalExperience == baseA + 7
                                        && a.getMainHandItem().getCount() == 4 && b.totalExperience == baseB, "Personal payout crossed players");
                                server.getCommands().performPrefixedCommand(b.createCommandSourceStack(), "questweft personal 71A017 1");
                                test.assertTrue(b.getMainHandItem().getCount() == 3 && b.totalExperience == baseB + 7
                                        && personal.personalProgress(b) == 3, "Party completion blocked second receipt");
                                for (var member : List.of(a, b)) {
                                    member.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 6));
                                }
                                xpA = a.totalExperience;
                                xpB = b.totalExperience;
                                priorCycles = shared.getCompletionCount(repeat);
                                test.assertTrue(shared.getProgress(handIn) == 0, "Unexpected prior party payment");
                                competing = true;
                                java.nio.file.Files.createFile(root.resolve("pay"));
                                return;
                            }
                            if (paid.size() < 2) return;
                            int leftA = a.getMainHandItem().getCount(), leftB = b.getMainHandItem().getCount();
                            test.assertTrue((leftA == 3 && leftB == 6) || (leftA == 6 && leftB == 3),
                                    "Exactly one competing debit expected, left " + leftA + " and " + leftB);
                            test.assertTrue(owner.getProgress(handIn) == 0 && other.getProgress(handIn) == 0,
                                    "Party payment leaked to personal teams");
                            if (!claiming) {
                                test.assertTrue(shared.isCompleted(repeat) && shared.getProgress(handIn) == 3,
                                        "Competing order did not complete exactly once");
                                claiming = true;
                                java.nio.file.Files.createFile(root.resolve("claim"));
                                return;
                            }
                            if (claimed.size() < 2) return;
                            int gainA = a.totalExperience - xpA, gainB = b.totalExperience - xpB;
                            test.assertTrue((gainA == 3 && gainB == 0) || (gainA == 0 && gainB == 3),
                                    "Duplicate or missing XP payout " + gainA + " and " + gainB);
                            test.assertTrue(!shared.isCompleted(repeat) && shared.getProgress(handIn) == 0
                                    && shared.getCompletionCount(repeat) == priorCycles + 1, "Unexpected repeat reset count");
                            System.out.println("QUESTWEFT_LOCAL_RACE four offers, one debit, four claims, one payout");
                            java.nio.file.Files.createFile(root.resolve("leaving"));
                            party.leave(b.getUUID());
                            departed = file.getTeamData(b).orElseThrow();
                            test.assertTrue(departed != shared && file.getTeamData(a).orElseThrow() == shared, "Party leave");
                            baseline = departed.getProgress(moved);
                            var sender = b.createCommandSourceStack();
                            server.getCommands().performPrefixedCommand(sender, "questweft deliver 1");
                            test.assertTrue(b.getMainHandItem().getCount() == leftB && departed.getProgress(handIn) == 0
                                    && shared.getProgress(handIn) == 0, "Former party retained terminal access");
                            test.assertTrue(bindings.bind(departed.getTeamId(), barrel), "Former member link");
                            server.getCommands().performPrefixedCommand(sender, "questweft deliver 1");
                            server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), "questweft deliver 2");
                            test.assertTrue(b.getMainHandItem().getCount() == leftB - 1 && departed.getProgress(handIn) == 1
                                    && a.getMainHandItem().getCount() == leftA - 2 && shared.getProgress(handIn) == 2,
                                    "Post-split orders crossed team boundaries");
                            int afterXP = b.totalExperience;
                            server.getCommands().performPrefixedCommand(sender, "questweft personal 71A017 1");
                            test.assertTrue(b.totalExperience == afterXP && b.getMainHandItem().getCount() == leftB - 1
                                    && personal.personalProgress(b) == 3, "Party departure replayed payout");
                            System.out.println("QUESTWEFT_LOCAL_PERSONAL independent partial progress, seven XP each, no replay after split");
                            System.out.println("QUESTWEFT_LOCAL_SPLIT refused stale terminal, separate payments 2 and 1");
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
                    if (!hover) test.assertTrue(bindings.bind(other.getTeamId(), otherBarrel), "Second binding");
                    if (hover) owner.markTaskCompleted(gate);
                    a.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 5));
                    server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), personalOffer);
                    test.assertTrue(personal.personalProgress(a) == 1 && personal.personalProgress(b) == 0
                            && a.getMainHandItem().getCount() == 4, "Partial personal debit");
                    otherBarrel.setItem(0, new ItemStack(Items.BREAD, 5));
                    barrel.setItem(0, new ItemStack(Items.BREAD, 37));
                    var token = new Object();
                    for (int i = 0; i < 2; i++) dev.nstut.questweft.api.ResourceEvents.produced(barrel,
                            token, null, ItemStack.EMPTY, new ItemStack(Items.BREAD, 13));
                    // Only in the disposable GameTest server listening on loopback.
                    // GameTestServer defaults to permission level zero, even for operators.
                    players.getOps().add(new net.minecraft.server.players.ServerOpListEntry(a.getGameProfile(), 2, false));
                    owner.setPlayerEditMode(a, true);
                    test.assertTrue(dev.ftb.mods.ftbquests.integration.PermissionsHelper.canPlayerEdit(a), "No editor permission");
                    phase = 1;
                }
                if (phase == 1 && hover && repair < 5) {
                    test.assertTrue(!b.hasPermissions(2), "Expected non-operator");
                    if (repair == 0 && seen("blocked")) {
                        test.assertTrue(!other.canStartTasks(quest), "Missing quest dependency");
                        test.assertTrue(!personal.canDescribe(other, b) && !rate.canDescribe(other, b),
                                "Blocked objectives disclosed status");
                        other.markTaskCompleted(gate);
                        test.assertTrue(personal.canDescribe(other, b) && rate.canDescribe(other, b),
                                "Available status hidden");
                        b.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                        test.assertTrue(!personal.canDescribe(other, b) && !rate.canDescribe(other, b),
                                "Spectator could read status");
                        b.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                        System.out.println("QUESTWEFT_STATUS blocked and spectator hidden, allowed team restored");
                        repair++;
                    } else if (repair == 1 && seen("link")) {
                        var far = otherBarrel.getBlockPos().offset(65536, 0, 65536);
                        var unloaded = new BarrelBlockEntity(far, Blocks.BARREL.defaultBlockState());
                        unloaded.setLevel(level);
                        test.assertTrue(bindings.bind(other.getTeamId(), unloaded), "Distant binding");
                        repair++;
                    } else if (repair == 2 && seen("unloaded")) {
                        var far = otherBarrel.getBlockPos().offset(65536, 0, 65536);
                        test.assertTrue(level.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null,
                                "Hover loaded a distant chunk");
                        test.assertTrue(bindings.bind(other.getTeamId(), otherBarrel), "Second binding");
                        otherBarrel.getPersistentData().putUUID("questweft:team", owner.getTeamId());
                        repair++;
                    } else if (repair == 3 && seen("denied")) {
                        otherBarrel.getPersistentData().remove("questweft:team");
                        otherBarrel.clearContent();
                        repair++;
                    } else if (repair == 4 && seen("zero")) {
                        otherBarrel.setItem(0, new ItemStack(Items.BREAD, 5));
                        repair++;
                    }
                    stock.measure(owner, server);
                    stock.measure(other, server);
                    if (repair < 5) test.assertTrue(other.getProgress(stock) == 0, "Unavailable stock disclosed");
                    return;
                }
                if (phase == 1 && !edited && seen("WeftB-edit")) {
                    test.assertTrue(stock.getMaxProgress() == 96, "Server did not apply the editor packet");
                    owner.setPlayerEditMode(a, false);
                    players.deop(a.getGameProfile());
                    edited = true;
                    try {
                        java.nio.file.Files.createFile(root.resolve("accepted"));
                    } catch (java.io.IOException error) {
                        throw new IllegalStateException(error);
                    }
                }
                stock.measure(owner, server);
                stock.measure(other, server);
                test.assertTrue(owner.getProgress(stock) == (phase == 3 ? 19 : 37) && owner.getProgress(output) == (phase == 3 ? 21 : 13),
                        "Owner lost progress");
                test.assertTrue(other.getProgress(stock) == (phase == 3 ? 3 : 5) && other.getProgress(output) == 0, "Team leak");
                if (phase == 2) {
                    test.assertTrue(file.getTeamData(a).orElseThrow().getTeamId().equals(owner.getTeamId()), "Rejoin changed team");
                    a.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), personalOffer);
                    test.assertTrue(personal.personalProgress(a) == 1 && personal.personalProgress(b) == 0
                            && a.getMainHandItem().getCount() == 4, "Personal operation replayed on reconnect");
                    System.out.println("QUESTWEFT_LOCAL_UUID distinct synthetic UUIDs and persisted partial payment");
                    test.assertTrue(owner.getProgress(rate) == 13, "Peak lost on expiry");
                    dev.nstut.questweft.api.ResourceEvents.produced(barrel, new Object(), null, ItemStack.EMPTY, new ItemStack(Items.BREAD, 8));
                    test.assertTrue(owner.getProgress(rate) == 13, "Expired event counted twice");
                    var status = new java.util.ArrayList<Object>();
                    rate.status(owner, server, (key, values) -> { status.add(key); status.addAll(Arrays.asList(values)); });
                    test.assertTrue(status.equals(List.of("best", 20, 8L, 50L, 13L)), "Incorrect status " + status);
                    a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 5));
                    var sender = a.createCommandSourceStack();
                    server.getCommands().performPrefixedCommand(sender, "questweft deliver 4");
                    test.assertTrue(a.getMainHandItem().getCount() == 5 && owner.getProgress(handIn) == 0, "Overpayment consumed");
                    server.getCommands().performPrefixedCommand(sender, teamOffer);
                    server.getCommands().performPrefixedCommand(sender, "questweft deliver 1");
                    test.assertTrue(a.getMainHandItem().getCount() == 2 && owner.getProgress(handIn) == 3
                            && other.getProgress(handIn) == 0, "Wrong debit or attribution");
                    try {
                        var journal = HandIns.journal(server);
                        var personalRequest = new HandInJournal.Request(personalId, a.getUUID(), owner.getTeamId(),
                                0x71A002L, 0x71A017L, "minecraft:bread", 1, 0);
                        var teamRequest = new HandInJournal.Request(teamId, a.getUUID(), owner.getTeamId(),
                                0x71A015L, 0x71A013L, "minecraft:bread", 3, 0);
                        for (var request : List.of(personalRequest, teamRequest)) {
                            test.assertTrue(new HandInJournal.Entry(request, HandInJournal.Stage.SETTLED)
                                    .equals(journal.read(request.operation())), "Payment not checkpointed " + request);
                        }
                        // A separate request stopped before removal. Only the operator may void it.
                        UUID pending = UUID.fromString("8caf79ba-7802-45ca-b069-02d7d2281303");
                        test.assertTrue(journal.begin(new HandInJournal.Request(pending, a.getUUID(), owner.getTeamId(),
                                0x71A002L, 0x71A017L, "minecraft:bread", 1, 1)), "Cannot seed pending receipt");
                        String resolve = "questweft receipts " + pending;
                        server.getCommands().performPrefixedCommand(b.createCommandSourceStack(), resolve + " settled");
                        test.assertTrue(journal.read(pending).stage() == HandInJournal.Stage.PENDING,
                                "Rival resolved a receipt");
                        var operator = server.createCommandSourceStack().withPermission(2);
                        server.getCommands().performPrefixedCommand(operator, resolve + " void");
                        server.getCommands().performPrefixedCommand(operator, resolve + " settled");
                        test.assertTrue(journal.read(pending).stage() == HandInJournal.Stage.VOID
                                && a.getMainHandItem().getCount() == 2 && personal.personalProgress(a) == 1,
                                "Repeated resolution changed a void receipt or payer");
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    int beforeXP = a.totalExperience;
                    test.assertTrue(owner.isCompleted(repeat), "Order did not unlock the reward");
                    owner.claimReward(a, reward, false);
                    test.assertTrue(owner.getCompletionCount(repeat) == 1 && owner.getProgress(handIn) == 0
                            && a.totalExperience == beforeXP + 3, "First payout or renewal failed");
                    a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 3));
                    server.getCommands().performPrefixedCommand(sender, teamOffer);
                    test.assertTrue(a.getMainHandItem().getCount() == 3 && owner.getProgress(handIn) == 0
                            && a.totalExperience == beforeXP + 3, "Replayed payment on renewed order");
                    server.getCommands().performPrefixedCommand(sender, "questweft deliver 3");
                    test.assertTrue(owner.isCompleted(repeat) && a.getMainHandItem().isEmpty(), "Second debit failed");
                    owner.claimReward(a, reward, false);
                    test.assertTrue(owner.getCompletionCount(repeat) == 2 && owner.getProgress(handIn) == 0
                            && a.totalExperience == beforeXP + 6, "Repeat payout failed");
                    System.out.println("QUESTWEFT_LOCAL_REWARD two debits, two payouts, six XP");
                    System.out.println("QUESTWEFT_LOCAL_HAND_IN 3 paid, 2 left and 0 rival, rolling 8 best 13");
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

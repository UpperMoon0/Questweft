package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import dev.nstut.questweft.mixin.PlayerSave;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/** Disposable server only. Never include this subscriber in distributed artifacts. */
@EventBusSubscriber(modid = "questweft")
public final class HandInServer {
    private static final String STEP = System.getProperty("handIn.step", "");
    private static final String PHASE = System.getProperty("handIn.phase", "");
    private static final UUID OP = id("receipt-" + STEP);
    private static final boolean SHARED = STEP.equals("claim") || STEP.equals("split");
    private static final long REWARD = 0x751004L;
    private static final long TASK = 0x751003L;
    private static final int CONNECTION = Integer.getInteger("handIn.connection", -1);
    private static boolean ran, armed, verified;
    private static Path receipt;

    private static UUID id(String key) { return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)); }
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static void interrupt(String where) {
        if (armed && STEP.equals(where)) {
            System.out.println("HAND_IN_HALT " + where + " operation=" + (PHASE.equals("move") ? CREDIT : OP));
            System.out.flush();
            Runtime.getRuntime().halt(71);
        }
    }

    private static final class Payer extends FakePlayer {
        Payer(ServerLevel level, String name) { super(level, new GameProfile(id("OfflinePlayer:" + name), name)); setGameMode(net.minecraft.world.level.GameType.SURVIVAL); }

        @Override public CompoundTag getPersistentData() {
            if (armed && STEP.equals("before") && Files.exists(receipt)) interrupt("before");
            return super.getPersistentData();
        }

        @Override public void giveExperiencePoints(int points) {
            super.giveExperiencePoints(points);
            interrupt("xp");
            if (armed && SHARED) {
                check(points == 7 && totalExperience == 7, "Wrong grant");
                if (STEP.equals("split")) ((PlayerSave) level().getServer().getPlayerList()).questweft$save(this);
                System.out.println("HAND_IN_NATIVE XP granted in memory, player checkpoint=" + STEP.equals("split"));
                interrupt(STEP);
            }
        }
    }

    @SubscribeEvent public static void saved(PlayerEvent.SaveToFile event) {
        if (event.getEntity() instanceof Payer) {
            interrupt("removed");
            if (PHASE.equals("crash")) interrupt("party");
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (ran || STEP.isEmpty() || !Files.isRegularFile(Path.of("disposable-hand-in-world"))) return;
        try {
            if (CONNECTION >= 0) {
                Path go = Path.of("go-" + CONNECTION);
                if (!Files.exists(go)) Files.createFile(go);
                if (!Files.exists(Path.of("ready-" + CONNECTION))) return;
            }
            if (!verified) {
                run(event.getServer());
                verified = true;
                if (CONNECTION >= 0) Files.writeString(Path.of("expect-" + CONNECTION),
                        "questweft " + (SHARED ? "deliver " : "personal 751003 ") + "3 " + OP);
            }
            if (CONNECTION >= 0 && !Files.exists(Path.of("done-" + CONNECTION))) return;
            ran = true;
            System.out.println("HAND_IN_PASS " + STEP + " " + PHASE);
            event.getServer().halt(false);
        } catch (Throwable e) {
            e.printStackTrace();
            Runtime.getRuntime().halt(72);
        }
    }

    private static void load(MinecraftServer server, Payer player) throws Exception {
        var snapshot = HandIns.playerSnapshot(server, player);
        player.load(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, server.registryAccess(), snapshot));
        check(player.getUUID().equals(id("OfflinePlayer:" + player.getGameProfile().name())), "Identity mismatch");
        System.out.println("HAND_IN_RELOAD " + player.getGameProfile().name() + " " + player.getUUID());
    }

    private static void command(MinecraftServer server, ServerPlayer player, String cmd) {
        server.getCommands().performPrefixedCommand(player == null ? server.createCommandSourceStack()
                : player.createCommandSourceStack(), "questweft " + cmd);
        check(ServerQuestFile.getInstance().getCurrentPlayer() == null, "Leaked payment player context");
    }

    private static void denied(MinecraftServer server, Payer stranger, UUID operation) throws Exception {
        var journal = HandIns.journal(server);
        var prior = journal.read(operation);
        check(prior != null && prior.pending(), "Expected open receipt");
        check(!net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS)
                .test(stranger.createCommandSourceStack()), "Unexpected authority");
        for (String action : new String[]{"void", "settled"}) {
            command(server, stranger, "receipts " + operation + " " + action);
            check(prior.equals(journal.read(operation)), "Stranger changed receipt");
        }
        command(server, null, "receipts");
        System.out.println("HAND_IN_DENIED " + stranger.getUUID() + " void and settled blocked for " + operation);
    }

    private static void resolve(MinecraftServer server, UUID operation, boolean paid) throws Exception {
        command(server, null, "receipts " + operation + (paid ? " settled" : " void"));
        var after = HandIns.journal(server).read(operation);
        check(after.stage() == (paid ? HandInJournal.Stage.SETTLED : HandInJournal.Stage.VOID), "Operator resolution failed");
        command(server, null, "receipts " + operation + (paid ? " void" : " settled"));
        check(after.equals(HandIns.journal(server).read(operation)), "Changed terminal state");
        System.out.println("HAND_IN_OPERATOR " + after);
    }

    @SubscribeEvent public static void completed(dev.ftb.mods.ftbquests.api.neoforge.FTBQuestsEvent.QuestProgress event) {
        var detail = event.getEventData();
        if (!armed || !STEP.equals("party") || !PHASE.equals("move")
                || detail.type() != dev.ftb.mods.ftbquests.api.event.progress.ProgressType.COMPLETED
                || detail.progressData().object().id != MID - 1) return;
        var team = detail.progressData().teamData();
        check(team.getProgress(ServerQuestFile.getInstance().getTask(MID)) == 3, "Missing in-memory credit");
        team.markDirty();
        team.saveIfChanged();
        System.out.println("HAND_IN_CREDIT persisted FTB task before journal advance " + CREDIT);
        interrupt("party");
    }

    private static void run(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Dedicated offline worlds only");
        var level = server.overworld();
        var file = ServerQuestFile.getInstance();
        var fake = new Payer(level, "WeftA");
        var other = new Payer(level, "WeftB");
        if (STEP.equals("party")) {
            party(server, new Payer[]{fake, other, new Payer(level, "WeftC")});
            return;
        }
        var manager = dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE;
        ServerPlayer payer = CONNECTION < 0 ? fake : server.getPlayerList().getPlayer(fake.getUUID());
        if (CONNECTION < 0) manager.playerLoggedIn(null, payer.getUUID(), payer.getGameProfile().name());
        else {
            check(payer != null && !(payer instanceof FakePlayer), "Offline reconnect identity mismatch");
            System.out.println("HAND_IN_CONNECTED " + CONNECTION + " " + payer.getUUID());
        }
        manager.playerLoggedIn(null, other.getUUID(), other.getGameProfile().name());
        manager.saveNow();
        var team = file.getTeamData(payer).orElseThrow();
        var rival = file.getTeamData(other).orElseThrow();
        var task = (ProcessingTask) file.getTask(TASK);
        check(task != null || PHASE.equals("crash"), "Task missing after restart");
        if (task == null) {
            var chapter = new Chapter(0x751001, file, file.getDefaultChapterGroup());
            chapter.onCreated();
            var quest = new Quest(0x751002, chapter);
            quest.onCreated();
            task = (ProcessingTask) TaskTypes.TYPES.get(Identifier.parse(SHARED ? "questweft:hand_in" : "questweft:personal_hand_in")).create(TASK, quest);
            var config = new de.marhali.json5.Json5Object();
            config.addProperty("count", 3);
            config.addProperty("output", "minecraft:bread");
            if (!SHARED) config.addProperty("personal_xp", 7);
            task.readData(config, level.registryAccess());
            task.onCreated();
            if (SHARED) {
                var reward = new dev.ftb.mods.ftbquests.quest.reward.XPReward(REWARD, quest, 7);
                var tag = new de.marhali.json5.Json5Object();
                tag.addProperty("team_reward", true);
                tag.addProperty("auto", "disabled");
                tag.addProperty("xp", 7);
                reward.readData(tag, level.registryAccess());
                reward.onCreated();
            }
        }
        var pos = new BlockPos(0, 100, 0);
        level.getChunkAt(pos);
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        if (PHASE.equals("crash")) payer.setPos(0.5, 101, 0.5);
        check(Bindings.of(server).bind(team.getTeamId(), level.getBlockEntity(pos)), "Link failed");
        var journal = HandIns.journal(server);
        receipt = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("questweft/hand-ins/" + OP + ".receipt");
        if (SHARED) {
            shared(server, payer, other, task, team, rival);
            return;
        }
        if (PHASE.equals("crash")) {
            payer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
            ((PlayerSave) server.getPlayerList()).questweft$save(payer);
            team.markDirty();
            file.saveNow();
            server.saveEverything(true, true, true);
            snapshot(payer, task, team, 8, 0, 0, 0);
            armed = true;
            command(server, payer, "personal " + Long.toHexString(TASK) + " 3 " + OP);
            interrupt("credited");
            throw new AssertionError("Missed interruption");
        }

        if (payer instanceof Payer p) load(server, p);
        var entry = journal.read(OP);
        check(entry != null && payer.getUUID().equals(entry.request().player()) && entry.request().team().equals(team.getTeamId()),
                "Receipt identity");
        System.out.println("HAND_IN_RECEIPT " + entry);
        if (PHASE.equals("recover")) {
            boolean debit = STEP.equals("removed") || STEP.equals("credited");
            snapshot(payer, task, team, debit ? 5 : 8, debit ? 3 : 0, STEP.equals("credited") ? 3 : 0, debit ? 7 : 0);
            if (!STEP.equals("credited")) denied(server, other, OP);
            check(HandIns.resume(server, other, rival, OP), "Rival replay");
            command(server, payer, "personal " + Long.toHexString(TASK) + " 3 " + OP);
            if (!debit) {
                snapshot(payer, task, team, 8, 0, 0, 0);
                check(!task.payPersonal(team, server, payer, 3, id("unsafe-retry")), "Conflict allowed");
                // Test operator verifies baseline balances and voids the undebited request.
                resolve(server, OP, false);
                command(server, payer, "personal " + Long.toHexString(TASK) + " 3 " + id("fresh"));
            }
        }
        check(HandIns.resume(server, payer, team, OP), "Repeated recovery lost receipt");
        command(server, payer, "personal " + Long.toHexString(TASK) + " 3 " + id("extra"));
        check(journal.read(id("extra")) == null, "Fresh offer changed a completed order");
        check(!journal.resolve(OP, true, false), "Second resolution succeeded");
        check(!task.payPersonal(team, server, payer, 3, OP), "Paid twice");
        snapshot(payer, task, team, 5, 3, 3, 7);
        check(rival.getProgress(task) == 0 && other.totalExperience == 0, "Rival credit");
        check(journal.open().isEmpty(), "Unexpected unresolved operations");
    }

    private static void shared(MinecraftServer server, ServerPlayer payer, Payer other, ProcessingTask task,
                               TeamData team, TeamData rival) throws Exception {
        var file = ServerQuestFile.getInstance();
        var reward = file.getReward(REWARD);
        check(reward instanceof dev.ftb.mods.ftbquests.quest.reward.XPReward && reward.isTeamReward(), "Shared XP reward missing");
        var save = (PlayerSave) server.getPlayerList();
        if (PHASE.equals("crash")) {
            payer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
            save.questweft$save(payer);
            team.markDirty();
            file.saveNow();
            server.saveEverything(true, true, true);
            snapshot(payer, task, team, 8, 0, 0, 0);
            command(server, payer, "deliver 3 " + OP);
            check(team.isCompleted(task.getQuest()) && team.isRewardReadyToClaim(payer.getUUID(), reward), "Reward not ready");
            snapshot(payer, task, team, 5, 0, 3, 0);
            armed = true;
            team.claimReward(payer, reward, false);
            throw new AssertionError("Missed native claim interruption");
        }
        if (payer instanceof Payer p) load(server, p);
        var entry = HandIns.journal(server).read(OP);
        check(entry != null && entry.stage() == HandInJournal.Stage.SETTLED
                && entry.request().player().equals(payer.getUUID()) && entry.request().team().equals(team.getTeamId())
                && entry.request().amount() == 3 && entry.request().task() == TASK, "Missing payment receipt");
        System.out.println("HAND_IN_RECEIPT " + entry);
        boolean split = STEP.equals("split");
        boolean recover = PHASE.equals("recover");
        snapshot(payer, task, team, 5, 0, 3, recover && !split ? 0 : 7);
        check(team.isCompleted(task.getQuest()) && team.isRewardClaimed(payer.getUUID(), reward) == !recover,
                "Wrong native claim state");
        check(HandIns.resume(server, payer, team, OP) && !Questweft.deliver(server, payer, team.getTeamId(), 3, OP),
                "Replayed shared debit");
        if (recover) {
            check(team.isRewardReadyToClaim(payer.getUUID(), reward), "Unexpected payout guard");
            System.out.println("HAND_IN_NATIVE paid=" + payer.totalExperience + " ready=true settledPayment=true");
            var journal = HandIns.journal(server);
            var open = journal.open();
            check(open.size() == 1, "Expected one pending reward");
            var pending = open.getFirst();
            var request = pending.request();
            check(pending.stage() == HandInJournal.Stage.PENDING && request.task() == REWARD
                    && request.amount() == 7 && request.item().equals("shared_xp")
                    && request.team().equals(team.getTeamId()) && request.player().equals(payer.getUUID()), "Wrong claim receipt");
            System.out.println("HAND_IN_REWARD " + pending);
            denied(server, other, request.operation());
            command(server, null, "receipts " + request.operation() + " settled");
            check(pending.equals(journal.read(request.operation())), "Claim settled despite missing FTB record");
            team.claimReward(payer, reward, false);
            team.claimReward(other, reward, false);
            check(payer.totalExperience == (split ? 7 : 0) && other.totalExperience == 0
                    && !team.isRewardClaimed(payer.getUUID(), reward)
                    && !journal.resolve(request.operation(), false, true), "Uncertain claim replayed or resolved");
            if (split) {
                // This specific fixture has independent evidence that all seven XP persisted.
                // Simulate operator repair without replaying an already-paid reward.
                check(team.markRewardAsClaimed(payer.getUUID(), reward, System.currentTimeMillis()), "Repair failed");
                team.saveIfChanged();
                resolve(server, request.operation(), true);
                System.out.println("HAND_IN_OPERATOR marked existing payout claimed without another grant");
            } else {
                resolve(server, request.operation(), false);
                team.claimReward(payer, reward, false);
            }
            check(!journal.resolve(request.operation(), true, !split), "Settled claim resolved twice");
        }
        command(server, payer, "deliver 3 " + id("extra"));
        check(HandIns.journal(server).read(id("extra")) == null, "Extra payment on completed whole-team order");
        check(HandIns.journal(server).open().isEmpty(), "Reward remains unresolved");
        check(team.isRewardClaimed(payer.getUUID(), reward) && team.isRewardClaimed(other.getUUID(), reward),
                "Shared claim not visible to second identity");
        team.claimReward(payer, reward, false);
        team.claimReward(other, reward, false);
        check(other.totalExperience == 0 && rival.getProgress(task) == 0, "Rival paid");
        snapshot(payer, task, team, 5, 0, 3, 7);
    }

    private static final long AUTO = 0x753003L, AWARD = 0x753004L, MOVE = 0x753006L, MID = 0x753008L;
    private static final UUID CREDIT = id("mid-credit");

    private static ProcessingTask personal(Chapter chapter, ServerLevel level, long id) {
        var quest = new Quest(id - 1, chapter);
        quest.onCreated();
        var task = (ProcessingTask) TaskTypes.TYPES.get(Identifier.parse("questweft:personal_hand_in"))
                .create(id, quest);
        var config = new de.marhali.json5.Json5Object();
        config.addProperty("count", 3);
        config.addProperty("output", "minecraft:bread");
        task.readData(config, level.registryAccess());
        task.onCreated();
        return task;
    }

    private static void party(MinecraftServer server, Payer[] players) throws Exception {
        var manager = dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE;
        var level = server.overworld();
        var file = ServerQuestFile.getInstance();
        var journal = HandIns.journal(server);
        boolean start = PHASE.equals("crash");
        boolean moved = PHASE.equals("move");
        var owner = players[0];
        var payer = players[2];
        if (start) {
            for (var player : players) {
                manager.playerLoggedIn(null, player.getUUID(), player.getGameProfile().name());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 12));
            }
            var party = manager.createParty(owner, "Weft party");
            party.join(null, new net.minecraft.server.players.NameAndId(players[1].getGameProfile()));
            party.join(null, new net.minecraft.server.players.NameAndId(payer.getGameProfile()));
            var chapter = new Chapter(0x753001, file, file.getDefaultChapterGroup());
            chapter.onCreated();
            var first = personal(chapter, level, AUTO);
            var reward = new dev.ftb.mods.ftbquests.quest.reward.XPReward(AWARD, first.getQuest(), 7);
            var tag = new de.marhali.json5.Json5Object();
            tag.addProperty("team_reward", true);
            tag.addProperty("auto", "no_toast");
            tag.addProperty("xp", 7);
            reward.readData(tag, level.registryAccess());
            reward.onCreated();
            personal(chapter, level, MOVE);
            personal(chapter, level, MID);
            var pos = new BlockPos(0, 100, 0);
            level.getChunkAt(pos);
            level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
            check(Bindings.of(server).bind(party.getTeamId(), level.getBlockEntity(pos)), "Party link failed");
            manager.saveNow();
            file.markDirty();
            file.saveNow();
            server.saveEverything(true, true, true);
        }
        var party = (dev.ftb.mods.ftbteams.data.PartyTeam) manager.getTeamForPlayerID(owner.getUUID()).orElseThrow();
        var team = file.getTeamData(owner).orElseThrow();
        var first = (ProcessingTask) file.getTask(AUTO);
        var reward = file.getReward(AWARD);
        var transfer = (ProcessingTask) file.getTask(MOVE);
        var mid = (ProcessingTask) file.getTask(MID);
        check(party.getMembers().size() == 3 && team.getTeamId().equals(party.getTeamId()), "Party membership");
        if (start) {
            for (int amount : new int[]{1, 2}) {
                for (var player : players) {
                    var op = id(player.getUUID() + "-partial-" + amount);
                    server.getCommands().performPrefixedCommand(player.createCommandSourceStack(),
                            "questweft personal " + Long.toHexString(AUTO) + " " + amount + " " + op);
                    check(file.getCurrentPlayer() == null, "Leaked command player context");
                    var entry = journal.read(op);
                    System.out.println("HAND_IN_PARTIAL " + entry);
                    if (player == owner && amount == 2) {
                        check(owner.totalExperience == 7 && team.isRewardClaimed(owner.getUUID(), reward)
                                && journal.open().isEmpty(), "Exact auto payout failed to settle");
                        team.claimReward(players[1], reward, false);
                        check(players[1].totalExperience == 0, "Competing teammate also paid");
                        System.out.println("HAND_IN_AUTO verified seven XP and one flag, zero operator actions");
                    }
                    check(journal.read(op).stage() == HandInJournal.Stage.SETTLED, "Payment stuck");
                }
            }
        } else {
            if (moved) {
                level.getChunkAt(new BlockPos(0, 100, 0));
                check(server.getPlayerList().getPlayer(payer.getUUID()) == null, "Payer online");
                party.leave(payer.getUUID());
            }
            for (var player : players) load(server, player);
        }
        for (var player : players) {
            int held = player != payer || start ? 9 : moved ? 6 : 3;
            snapshot(player, first, team, held, 3, 3, player == owner ? 7 : 0);
            check(team.isRewardClaimed(player.getUUID(), reward), "Shared reward not claimed");
        }
        if (start) {
            for (var player : players) manager.playerLoggedOut(player);
            manager.saveNow();
            file.saveNow();
            server.saveEverything(true, true, true);
            armed = true;
            command(server, payer, "personal " + Long.toHexString(MOVE) + " 3 " + OP);
            throw new AssertionError("Missed payment interruption");
        }
        if (moved) {
            var current = file.getTeamData(payer).orElseThrow();
            check(!current.getTeamId().equals(team.getTeamId()), "Offline reassignment failed");
            check(HandIns.resume(server, payer, current, OP) && journal.read(OP).stage() == HandInJournal.Stage.PENDING
                    && current.getProgress(transfer) == 0 && team.getProgress(transfer) == 0, "Receipt crossed teams");
            System.out.println("HAND_IN_MOVE old=" + team.getTeamId() + " new=" + current.getTeamId() + " pending=true");
            party.join(null, new net.minecraft.server.players.NameAndId(payer.getGameProfile()));
            check(file.getTeamData(payer).orElseThrow().getTeamId().equals(team.getTeamId()), "Rejoin failed");
            server.getCommands().performPrefixedCommand(payer.createCommandSourceStack(),
                    "questweft personal " + Long.toHexString(MOVE) + " 3 " + OP);
            check(file.getCurrentPlayer() == null && journal.read(OP).stage() == HandInJournal.Stage.SETTLED,
                    "Original party recovery failed");
            snapshot(payer, transfer, team, 6, 3, 3, 0);
            manager.saveNow();
            file.saveNow();
            server.saveEverything(true, true, true);
            armed = true;
            command(server, payer, "personal " + Long.toHexString(MID) + " 3 " + CREDIT);
            throw new AssertionError("Missed FTB credit interruption");
        }
        check(team.isCompleted(mid.getQuest()), "Missing quest completion");
        var entry = journal.read(CREDIT);
        System.out.println("HAND_IN_CREDIT " + entry);
        snapshot(payer, mid, team, 3, 3, 3, 0);
        check(HandIns.resume(server, payer, team, CREDIT) && HandIns.resume(server, payer, team, OP), "Unknown operation");
        if (PHASE.equals("recover")) {
            check(entry.stage() == HandInJournal.Stage.DEBITED && entry.equals(journal.read(CREDIT)), "Ambiguous replay");
            denied(server, players[1], CREDIT);
            resolve(server, CREDIT, true);
        }
        check(!journal.resolve(CREDIT, true, false) && journal.open().isEmpty(), "Unexpected open receipt");
        snapshot(payer, mid, team, 3, 3, 3, 0);
        snapshot(payer, transfer, team, 3, 3, 3, 0);
    }

    private static void snapshot(ServerPlayer player, ProcessingTask task, TeamData team, int held, int personal, int shared, int xp) {
        String actual = player.getMainHandItem().getCount() + "/" + task.personalProgress(player)
                + "/" + team.getProgress(task) + "/" + player.totalExperience;
        String expected = held + "/" + personal + "/" + shared + "/" + xp;
        System.out.println("HAND_IN_LEDGER " + STEP + " " + PHASE + " held/personal/team/xp expected=" + expected + " actual=" + actual);
        check(actual.equals(expected), "Ledger discrepancy");
    }
}

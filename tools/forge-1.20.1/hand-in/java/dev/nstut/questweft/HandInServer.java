package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent.ServerTickEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/** Disposable server only. Never include this subscriber in distributed artifacts. */
@EventBusSubscriber(modid = "questweft")
public final class HandInServer {
    private static final String STEP = System.getProperty("handIn.step", "");
    private static final String PHASE = System.getProperty("handIn.phase", "");
    private static final UUID OP = id("receipt-" + STEP);
    private static final boolean BONUS = STEP.equals("bonus");
    private static final boolean ITEM = BONUS || STEP.equals("item") || STEP.equals("mixed");
    private static final int CYCLE_XP = BONUS || STEP.equals("item") ? 0 : 7;
    private static final boolean REDUCED = STEP.equals("reduced");
    private static final boolean LOAD = STEP.equals("load10000") || STEP.equals("load100000");
    private static final boolean SHARED = STEP.equals("claim") || STEP.equals("split");
    private static final long REPLACEMENT = 0x751005L;
    private static final long REWARD = 0x751004L;
    private static final long TASK = 0x751003L;
    private static boolean ran, armed;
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
        Payer(ServerLevel level, String name) { super(level, new GameProfile(id("OfflinePlayer:" + name), name)); }

        @Override public CompoundTag getPersistentData() {
            if (armed && STEP.equals("before") && Files.exists(receipt)) interrupt("before");
            return super.getPersistentData();
        }

        @Override public void giveExperiencePoints(int points) {
            super.giveExperiencePoints(points);
            interrupt("xp");
            if (armed && SHARED) {
                check(points == 7 && totalExperience == 7, "Wrong grant");
                if (STEP.equals("split")) serverLevel().getServer().getPlayerList().save(this);
                System.out.println("HAND_IN_NATIVE XP granted in memory, player checkpoint=" + STEP.equals("split"));
                interrupt(STEP);
            }
        }
    }

    @SubscribeEvent public static void saved(PlayerEvent.SaveToFile event) {
        if (event.getEntity() instanceof Payer) {
            interrupt("removed");
            interrupt("transfer");
            if (PHASE.equals("crash")) interrupt("party");
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        if (ran || STEP.isEmpty() || STEP.equals("events") || !Files.isRegularFile(Path.of("disposable-hand-in-world"))) return;
        ran = true;
        try {
            run(event.getServer());
            System.out.println("HAND_IN_PASS " + STEP + " " + PHASE);
            event.getServer().halt(false);
        } catch (Throwable e) {
            e.printStackTrace();
            Runtime.getRuntime().halt(72);
        }
    }

    private static void run(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Dedicated offline worlds only");
        var level = server.overworld();
        var file = ServerQuestFile.INSTANCE;
        var payer = new Payer(level, "WeftA");
        var other = new Payer(level, "WeftB");
        if (ITEM || STEP.equals("repeat") || LOAD || REDUCED) {
            repeat(server, payer, other);
            return;
        }
        if (STEP.equals("transfer")) {
            transfer(server, payer, other, new Payer(level, "WeftC"));
            return;
        }
        if (STEP.equals("party")) {
            party(server, new Payer[]{payer, other, new Payer(level, "WeftC")});
            return;
        }
        var team = file.getOrCreateTeamData(payer.getUUID());
        var rival = file.getOrCreateTeamData(other.getUUID());
        var task = (ProcessingTask) file.getTask(TASK);
        check(task != null || PHASE.equals("crash"), "Task missing after restart");
        if (task == null) {
            var chapter = new Chapter(0x751001, file, file.getDefaultChapterGroup());
            chapter.onCreated();
            var quest = new Quest(0x751002, chapter);
            quest.onCreated();
            task = (ProcessingTask) TaskTypes.TYPES.get(ResourceLocation.parse(SHARED ? "questweft:hand_in" : "questweft:personal_hand_in")).createTask(TASK, quest);
            var config = new CompoundTag();
            config.putLong("count", 3);
            config.putString("output", "minecraft:bread");
            if (!SHARED) config.putInt("personal_xp", 7);
            task.readData(config);
            task.onCreated();
            ServerQuestFile.INSTANCE.refreshIDMap();
            if (SHARED) {
                var reward = new dev.ftb.mods.ftbquests.quest.reward.XPReward(REWARD, quest, 7);
                var tag = new CompoundTag();
                tag.putBoolean("team_reward", true);
                tag.putString("auto", "disabled");
                tag.putInt("xp", 7);
                reward.readData(tag);
                reward.onCreated();
                ServerQuestFile.INSTANCE.refreshIDMap();
            }
        }
        var pos = new BlockPos(0, 100, 0);
        level.getChunkAt(pos);
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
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
            server.getPlayerList().save(payer);
            team.markDirty();
            file.markDirty();
            file.saveNow();
            server.saveEverything(true, true, true);
            snapshot(payer, task, team, 8, 0, 0, 0);
            armed = true;
            check(task.payPersonal(team, server, payer, 3, OP), "Initial payment rejected");
            interrupt("credited");
            throw new AssertionError("Missed interruption");
        }

        check(server.getPlayerList().load(payer) != null, "Missing payer snapshot");
        var entry = journal.read(OP);
        check(entry != null && payer.getUUID().equals(entry.request().player()) && entry.request().team().equals(team.getTeamId()),
                "Receipt identity");
        System.out.println("HAND_IN_RECEIPT " + entry);
        if (PHASE.equals("recover")) {
            boolean debit = STEP.equals("removed") || STEP.equals("credited");
            snapshot(payer, task, team, debit ? 5 : 8, debit ? 3 : 0, STEP.equals("credited") ? 3 : 0, debit ? 7 : 0);
            check(!journal.resolve(OP, false, true), "Unauthorized resolution");
            check(HandIns.resume(server, other, rival, OP), "Rival replay");
            check(HandIns.resume(server, payer, team, OP), "Recovery failed");
            if (!debit) {
                snapshot(payer, task, team, 8, 0, 0, 0);
                check(!task.payPersonal(team, server, payer, 3, id("unsafe-retry")), "Conflict allowed");
                // Test operator verifies baseline balances and voids the undebited request.
                check(journal.resolve(OP, true, false), "Void refused");
                check(task.payPersonal(team, server, payer, 3, id("fresh")), "New payment failed");
            }
        }
        check(HandIns.resume(server, payer, team, OP), "Repeated recovery lost receipt");
        check(!journal.resolve(OP, true, false), "Second resolution succeeded");
        check(!task.payPersonal(team, server, payer, 3, OP), "Paid twice");
        snapshot(payer, task, team, 5, 3, 3, 7);
        check(rival.getProgress(task) == 0 && other.totalExperience == 0, "Rival credit");
        check(journal.open().isEmpty(), "Unexpected unresolved operations");
    }

    private static void shared(MinecraftServer server, Payer payer, Payer other, ProcessingTask task,
                               TeamData team, TeamData rival) throws Exception {
        var file = ServerQuestFile.INSTANCE;
        var reward = file.getReward(REWARD);
        check(reward instanceof dev.ftb.mods.ftbquests.quest.reward.XPReward && reward.isTeamReward(), "Shared XP reward missing");
        var save = server.getPlayerList();
        if (PHASE.equals("crash")) {
            payer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
            save.save(payer);
            team.markDirty();
            file.markDirty();
            file.saveNow();
            server.saveEverything(true, true, true);
            snapshot(payer, task, team, 8, 0, 0, 0);
            check(Questweft.deliver(server, payer, team.getTeamId(), 3, OP), "Shared debit failed");
            check(team.isCompleted(task.getQuest()) && team.getClaimType(payer.getUUID(), reward).canClaim(), "Reward not ready");
            snapshot(payer, task, team, 5, 0, 3, 0);
            armed = true;
            team.claimReward(payer, reward, false);
            throw new AssertionError("Missed native claim interruption");
        }
        check(server.getPlayerList().load(payer) != null, "Payer missing");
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
            check(team.getClaimType(payer.getUUID(), reward).canClaim(), "Unexpected payout guard");
            System.out.println("HAND_IN_NATIVE paid=" + payer.totalExperience + " ready=true settledPayment=true");
            var journal = HandIns.journal(server);
            var open = journal.open();
            check(open.size() == 1, "Expected one pending reward");
            var pending = open.get(0);
            var request = pending.request();
            check(pending.stage() == HandInJournal.Stage.PENDING && request.task() == REWARD
                    && request.amount() == 7 && request.item().equals("shared_xp")
                    && request.team().equals(team.getTeamId()) && request.player().equals(payer.getUUID()), "Wrong claim receipt");
            System.out.println("HAND_IN_REWARD " + pending);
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
                check(journal.resolve(request.operation(), true, true), "Claim settlement refused");
                System.out.println("HAND_IN_OPERATOR marked existing payout claimed without another grant");
            } else {
                check(journal.resolve(request.operation(), true, false), "Claim void refused");
                team.claimReward(payer, reward, false);
            }
            check(!journal.resolve(request.operation(), true, !split), "Settled claim resolved twice");
        }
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
        var task = (ProcessingTask) TaskTypes.TYPES.get(ResourceLocation.parse("questweft:personal_hand_in"))
                .createTask(id, quest);
        var config = new CompoundTag();
        config.putLong("count", 3);
        config.putString("output", "minecraft:bread");
        task.readData(config);
        task.onCreated();
        ServerQuestFile.INSTANCE.refreshIDMap();
        return task;
    }

    private static void transfer(MinecraftServer server, Payer a, Payer b, Payer c) throws Exception {
        var manager = dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE;
        var file = ServerQuestFile.INSTANCE;
        var journal = HandIns.journal(server);
        var level = server.overworld();
        var pos = new BlockPos(0, 100, 0);
        level.getChunkAt(pos);
        var members = java.util.List.of(a,b,c);
        boolean initial = PHASE.equals("crash");
        if (initial) {
            for (var p : members) {
                manager.playerLoggedIn(null, p.getUUID(), p.getGameProfile().getName());
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 12));
                server.getPlayerList().save(p);
            }
            var party = manager.createParty(a, "Transfer");
            party.join(b);
            party.join(c);
            var chapter = new Chapter(0x753001, file, file.getDefaultChapterGroup());
            chapter.onCreated();
            personal(chapter, level, MOVE);
            var q = new Quest(TASK - 1, chapter);
            q.onCreated();
            var task = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:hand_in")).createTask(TASK, q);
            var terms = new CompoundTag();
            terms.putLong("count", 3);
            terms.putString("output", "minecraft:bread");
            task.readData(terms);
            task.onCreated();
            file.refreshIDMap();
            level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
            check(Bindings.of(server).bind(party.getTeamId(), level.getBlockEntity(pos)), "Transfer link");
        } else {
            for (var p : members) check(server.getPlayerList().load(p) != null, "Missing transfer player");
        }
        var party = (dev.ftb.mods.ftbteams.data.PartyTeam) manager.getTeamForPlayerID(a.getUUID()).orElseThrow();
        var team = file.getOrCreateTeamData(a);
        var personal = (ProcessingTask) file.getTask(MOVE);
        var shared = (ProcessingTask) file.getTask(TASK);
        check(party.getMembers().size() == 3 && party.getTeamId().equals(team.getTeamId()), "Missing party");
        if (initial) {
            for (var p : members) manager.playerLoggedOut(p);
            checkpoint(server);
            armed = true;
            personal.payPersonal(team, server, c, 3, OP);
            throw new AssertionError("Missed personal interruption");
        }
        check(personal.personalProgress(c) == 3 && personal.personalProgress(a) == 0
                && personal.personalProgress(b) == 0, "Personal units moved");
        if (PHASE.equals("move")) {
            party.transferOwnership(a.createCommandSourceStack(), b.getGameProfile());
            check(party.isOwner(b.getUUID()) && !party.isOwner(a.getUUID()), "Ownership did not transfer");
            party.leave(c.getUUID());
            var solo = file.getOrCreateTeamData(c);
            check(!solo.getTeamId().equals(team.getTeamId()) && HandIns.resume(server, c, solo, OP)
                    && HandIns.resume(server, b, team, OP) && journal.read(OP).stage() == HandInJournal.Stage.PENDING
                    && solo.getProgress(personal) == 0 && team.getProgress(personal) == 0, "Cross-party personal credit");
            party.join(c);
            check(HandIns.resume(server, c, file.getOrCreateTeamData(c), OP)
                    && journal.read(OP).stage() == HandInJournal.Stage.SETTLED && team.getProgress(personal) == 3,
                    "Personal recovery failed");
            System.out.println("HAND_IN_TRANSFER offline C, A to B, refused solo and B, C rejoined 3 units");
            checkpoint(server);
            armed = true;
            Questweft.deliver(server, c, team.getTeamId(), 3, CREDIT);
            throw new AssertionError("Missed shared interruption");
        }
        var old = journal.read(CREDIT).request().team();
        if (PHASE.equals("recover")) {
            check(party.isOwner(b.getUUID()) && old.equals(team.getTeamId()) && team.getProgress(shared) == 0,
                    "Lost owner or premature shared credit");
            party.leave(c.getUUID());
            party.leave(a.getUUID());
            party.leave(b.getUUID());
            check(party.getMembers().isEmpty(), "Team not empty");
            var next = manager.createParty(a, "Transfer");
            next.join(b);
            next.join(c);
            var current = file.getOrCreateTeamData(c);
            check(!current.getTeamId().equals(old) && HandIns.resume(server, c, current, CREDIT)
                    && journal.read(CREDIT).stage() == HandInJournal.Stage.PENDING
                    && current.getProgress(shared) == 0 && team.getProgress(shared) == 0
                    && c.getMainHandItem().getCount() == 6, "Replacement inherited debit or credit");
            check(!journal.resolve(CREDIT, false, false), "Unauthorised void");
            System.out.println("HAND_IN_TRANSFER disbanded=" + old + " recreated=" + current.getTeamId() + " pending=1 shared=0");
            // Operator checked removal and absence of credit. Refund once, persist, then void.
            c.getMainHandItem().grow(3);
            server.getPlayerList().save(c);
            check(journal.resolve(CREDIT, true, false), "Operator void");
            checkpoint(server);
            return;
        }
        check(!old.equals(team.getTeamId()) && HandIns.resume(server,c,team,CREDIT) && HandIns.resume(server,c,team,OP)
                && journal.read(CREDIT).stage() == HandInJournal.Stage.VOID && journal.open().isEmpty()
                && team.getProgress(shared) == 0 && c.getMainHandItem().getCount() == 9, "Replayed after void");
        System.out.println("HAND_IN_TRANSFER restarted shared=0 pending=0 refunded=3 bread=9 personal=3");
    }

    private static void checkpoint(MinecraftServer server) throws Exception {
        dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE.saveNow();
        ServerQuestFile.INSTANCE.markDirty();
        ServerQuestFile.INSTANCE.saveNow();
        server.saveEverything(true, true, true);
    }

    private static void party(MinecraftServer server, Payer[] players) throws Exception {
        var manager = dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE;
        var level = server.overworld();
        var file = ServerQuestFile.INSTANCE;
        var journal = HandIns.journal(server);
        boolean start = PHASE.equals("crash");
        boolean moved = PHASE.equals("move");
        var owner = players[0];
        var payer = players[2];
        if (start) {
            for (var player : players) {
                manager.playerLoggedIn(null, player.getUUID(), player.getGameProfile().getName());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 12));
            }
            var party = manager.createParty(owner, "Weft party");
            party.join(players[1]);
            party.join(payer);
            var chapter = new Chapter(0x753001, file, file.getDefaultChapterGroup());
            chapter.onCreated();
            var first = personal(chapter, level, AUTO);
            var reward = new dev.ftb.mods.ftbquests.quest.reward.XPReward(AWARD, first.getQuest(), 7);
            var tag = new CompoundTag();
            tag.putBoolean("team_reward", true);
            tag.putString("auto", "no_toast");
            tag.putInt("xp", 7);
            reward.readData(tag);
            reward.onCreated();
            ServerQuestFile.INSTANCE.refreshIDMap();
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
        var team = file.getOrCreateTeamData(owner);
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
                        System.out.println("HAND_IN_AUTO verified seven XP and one flag, zero operator actions");
                    }
                    check(journal.read(op).stage() == HandInJournal.Stage.SETTLED, "Payment stuck");
                }
            }
        } else {
            if (moved) {
                check(server.getPlayerList().getPlayer(payer.getUUID()) == null, "Payer online");
                party.leave(payer.getUUID());
            }
            for (var player : players) check(server.getPlayerList().load(player) != null, "Missing member save");
        }
        for (var player : players) {
            int held = player != payer || start ? 9 : moved ? 6 : 3;
            snapshot(player, first, team, held, 3, 3, player == owner ? 7 : 0);
            check(team.isRewardClaimed(player.getUUID(), reward), "Shared reward not claimed");
        }
        if (start) {
            for (var player : players) manager.playerLoggedOut(player);
            manager.saveNow();
            file.markDirty();
            file.saveNow();
            server.saveEverything(true, true, true);
            armed = true;
            transfer.payPersonal(team, server, payer, 3, OP);
            throw new AssertionError("Missed payment interruption");
        }
        if (moved) {
            var current = file.getOrCreateTeamData(payer);
            check(!current.getTeamId().equals(team.getTeamId()), "Offline reassignment failed");
            check(HandIns.resume(server, payer, current, OP) && journal.read(OP).stage() == HandInJournal.Stage.PENDING
                    && current.getProgress(transfer) == 0 && team.getProgress(transfer) == 0, "Receipt crossed teams");
            System.out.println("HAND_IN_MOVE old=" + team.getTeamId() + " new=" + current.getTeamId() + " pending=true");
            party.join(payer);
            check(file.getOrCreateTeamData(payer).getTeamId().equals(team.getTeamId()), "Rejoin failed");
            server.getCommands().performPrefixedCommand(payer.createCommandSourceStack(),
                    "questweft personal " + Long.toHexString(MOVE) + " 3 " + OP);
            check(file.getCurrentPlayer() == null && journal.read(OP).stage() == HandInJournal.Stage.SETTLED,
                    "Original party recovery failed");
            snapshot(payer, transfer, team, 6, 3, 3, 0);
            manager.saveNow();
            file.markDirty();
            file.saveNow();
            server.saveEverything(true, true, true);
            dev.ftb.mods.ftbquests.events.ObjectCompletedEvent.QUEST.register(event -> {
                if (event.getQuest() != mid.getQuest()) return dev.architectury.event.EventResult.pass();
                check(team.getProgress(mid) == 3, "Missing in-memory credit");
                team.markDirty();
                team.saveIfChanged();
                System.out.println("HAND_IN_CREDIT persisted FTB task before journal advance " + CREDIT);
                interrupt("party");
                return dev.architectury.event.EventResult.pass();
            });
            armed = true;
            mid.payPersonal(team, server, payer, 3, CREDIT);
            throw new AssertionError("Missed FTB credit interruption");
        }
        check(team.isCompleted(mid.getQuest()), "Missing quest completion");
        var entry = journal.read(CREDIT);
        System.out.println("HAND_IN_CREDIT " + entry);
        snapshot(payer, mid, team, 3, 3, 3, 0);
        check(HandIns.resume(server, payer, team, CREDIT) && HandIns.resume(server, payer, team, OP), "Unknown operation");
        if (PHASE.equals("recover")) {
            check(entry.stage() == HandInJournal.Stage.DEBITED && entry.equals(journal.read(CREDIT)), "Ambiguous replay");
            check(journal.resolve(CREDIT, true, true), "Operator settlement failed");
        }
        check(!journal.resolve(CREDIT, true, false) && journal.open().isEmpty(), "Unexpected open receipt");
        snapshot(payer, mid, team, 3, 3, 3, 0);
        snapshot(payer, transfer, team, 3, 3, 3, 0);
    }

    private static void repeat(MinecraftServer server, Payer payer, Payer other) throws Exception {
        var manager = dev.ftb.mods.ftbteams.data.TeamManagerImpl.INSTANCE;
        var file = ServerQuestFile.INSTANCE;
        var level = server.overworld();
        int cycles = switch (PHASE) {
            case "first" -> 0;
            case "second" -> 1;
            case "verify" -> 2;
            default -> throw new AssertionError("Bad phase");
        };
        if (cycles == 0) {
            for (Payer player : new Payer[]{payer, other}) {
                manager.playerLoggedIn(null, player.getUUID(), player.getGameProfile().getName());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
                server.getPlayerList().save(player);
            }
            var party = manager.createParty(payer, "Repeat");
            party.join(other);
            var chapter = new Chapter(0x751001, file, file.getDefaultChapterGroup());
            chapter.onCreated();
            var quest = new Quest(0x751002, chapter);
            var config = new CompoundTag();
            config.putBoolean("can_repeat", true);
            quest.readData(config);
            quest.onCreated();
            var task = TaskTypes.TYPES.get(ResourceLocation.parse("questweft:hand_in")).createTask(TASK, quest);
            var terms = new CompoundTag();
            terms.putLong("count", 3);
            terms.putString("output", "minecraft:bread");
            task.readData(terms);
            task.onCreated();
            var reward = new dev.ftb.mods.ftbquests.quest.reward.XPReward(REWARD, quest, 7);
            var tag = new CompoundTag();
            tag.putBoolean("team_reward", true);
            tag.putString("auto", LOAD || REDUCED ? "disabled" : "no_toast");
            tag.putInt("xp", 7);
            if (CYCLE_XP > 0) {
                reward.readData(tag);
                reward.onCreated();
            }
            if (ITEM) {
                var prize = new dev.ftb.mods.ftbquests.quest.reward.ItemReward(CYCLE_XP == 0 ? REWARD : REPLACEMENT,
                        quest, new ItemStack(Items.APPLE), 2);
                var configItem = new CompoundTag();
                prize.writeData(configItem);
                configItem.putBoolean("team_reward", true);
                configItem.putString("auto", BONUS ? "disabled" : "no_toast");
                if (BONUS) configItem.putInt("random_bonus", 1);
                prize.readData(configItem);
                prize.onCreated();
            }
            file.refreshIDMap();
            var pos = new BlockPos(0, 100, 0);
            level.getChunkAt(pos);
            level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
            check(Bindings.of(server).bind(party.getTeamId(), level.getBlockEntity(pos)), "Repeat link failed");
            manager.saveNow();
            file.markDirty();
            file.saveNow();
        } else {
            level.getChunkAt(new BlockPos(0, 100, 0));
            check(server.getPlayerList().load(payer) != null && server.getPlayerList().load(other) != null,
                    "Missing member save");
        }
        var team = file.getOrCreateTeamData(payer);
        check(team == file.getOrCreateTeamData(other), "Party not restored");
        var journal = HandIns.journal(server);
        var task = (ProcessingTask) file.getTask(TASK);
        var quest = task.getQuest();
        var reward = file.getReward(REDUCED && PHASE.equals("verify") ? REPLACEMENT : REWARD);
        check(quest.canBeRepeated() && quest.getRepeatCooldown() == 0 && reward.isTeamReward(), "Repeat config");
        if (REDUCED) {
            reduced(server, payer, other, task, team);
            return;
        }
        check(team.getCompletionCount(quest) == cycles && team.getProgress(task) == 0, "Reload state");
        snapshot(payer, task, team, 8 - 3 * cycles, 0, 0, CYCLE_XP * cycles);
        if (BONUS) {
            server.getCommands().performPrefixedCommand(payer.createCommandSourceStack(), "questweft deliver 3 " + OP);
            payer.getInventory().setItem(1, new ItemStack(Items.APPLE, 62));
            for (int slot = 2; slot < 36; slot++) payer.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
            // The next native nextInt(2) returns one. Exactly two of the three apples fit.
            level.random.setSeed(0L);
            team.claimReward(payer, reward, false);
            var grant = payer.getPersistentData().getUUID("questweft:last_shared_item");
            check(journal.read(grant).pending() && payer.getInventory().countItem(Items.APPLE) == 64,
                    "Partially retained roll must stay pending");
            check(grant.equals(journal.payoutConflict(quest.id, team.getTeamId(), other.getUUID())), "Missing fence");
            var replacement = new dev.ftb.mods.ftbquests.quest.reward.XPReward(REPLACEMENT, quest, 7);
            check(SharedClaims.intercept(team, other, replacement, false, 1L), "Direct replacement bypass");
            server.getCommands().performPrefixedCommand(other.createCommandSourceStack(), "questweft deliver 3 " + id("blocked"));
            check(other.getMainHandItem().getCount() == 8 && other.totalExperience == 0, "Teammate escaped fence");
            System.out.println("HAND_IN_BONUS base=2 roll=3 retained=2 pending=1 replacement and teammate blocked");
            return;
        }
        if (LOAD) {
            // Measure the first command and first native reward separately. A full listing
            // of historical receipts here would itself scan the directory on the tick.
            var command = "questweft deliver 3 " + OP;
            var source = payer.createCommandSourceStack();
            long start = System.nanoTime();
            server.getCommands().performPrefixedCommand(source, command);
            long payment = System.nanoTime() - start;
            snapshot(payer, task, team, 5, 0, 3, 0);
            check(journal.read(OP).stage() == HandInJournal.Stage.SETTLED, "Unsettled payment");
            start = System.nanoTime();
            team.claimReward(payer, reward, false);
            long claim = System.nanoTime() - start;
            UUID grant = payer.getPersistentData().getUUID("questweft:last_shared_xp");
            check(journal.read(grant).stage() == HandInJournal.Stage.SETTLED, "Unsettled XP grant");
            int count = Integer.parseInt(STEP.substring(4));
            UUID seedTeam = new UUID(1201, -2);
            check(new UUID(1201, count).equals(journal.conflict(count, seedTeam, null))
                    && journal.conflict(1, seedTeam, null) == null, "Missing seed or wrong fence");
            team.claimReward(other, reward, false);
            check(team.getCompletionCount(quest) == 1 && !team.isCompleted(quest), "Missing repeat");
            snapshot(payer, task, team, 5, 0, 0, 7);
            snapshot(other, task, team, 8, 0, 0, 0);
            System.out.println("HAND_IN_LOAD receipts=" + count + " deliver_ns=" + payment
                    + " claim_ns=" + claim + " payment=" + OP + " grant=" + grant);
            return;
        }
        for (int i = 0; i < Math.min(2, cycles + 1); i++) {
            UUID op = id("auto-repeat-" + i);
            for (Payer actor : new Payer[]{payer, other, payer, other}) {
                server.getCommands().performPrefixedCommand(actor.createCommandSourceStack(), "questweft deliver 3 " + op);
                check(file.getCurrentPlayer() == null, "Leaked current player");
                int completed = Math.max(cycles, i + 1);
                check(team.getCompletionCount(quest) == completed && team.getProgress(task) == 0
                        && payer.totalExperience == CYCLE_XP * completed && other.totalExperience == 0
                        && payer.getMainHandItem().getCount() == 8 - 3 * completed
                        && other.getMainHandItem().getCount() == 8 && journal.open().isEmpty(),
                        "Automatic reward must settle before any manual claim or retry");
                if (ITEM) {
                    check(payer.getInventory().countItem(Items.APPLE) == 2 * completed
                            && other.getInventory().countItem(Items.APPLE) == 0, "Unexpected team item count");
                    System.out.println("HAND_IN_ITEMS " + PHASE + " cycles=" + completed + " apples="
                            + payer.getInventory().countItem(Items.APPLE) + "/0 xp=" + payer.totalExperience + "/0");
                }
                for (var grant : quest.getRewards()) team.claimReward(actor, grant, false);
            }
            var entry = journal.read(op);
            System.out.println("HAND_IN_REPEAT " + PHASE + " cycles=" + team.getCompletionCount(quest)
                    + " progress=" + team.getProgress(task) + " xp=" + payer.totalExperience + "/" + other.totalExperience
                    + " bread=" + payer.getMainHandItem().getCount() + "/" + other.getMainHandItem().getCount()
                    + " payment=" + entry + " open=" + journal.open());
            check(entry != null && entry.stage() == HandInJournal.Stage.SETTLED, "Unsettled payment");
        }
        int expected = Math.min(2, cycles + 1);
        check(team.getCompletionCount(quest) == expected && !team.isCompleted(quest)
                && !team.isRewardClaimed(payer.getUUID(), reward) && journal.open().isEmpty(), "Unsettled cycle");
        snapshot(payer, task, team, 8 - 3 * expected, 0, 0, CYCLE_XP * expected);
        snapshot(other, task, team, 8, 0, 0, 0);
        manager.saveNow();
        team.markDirty();
        file.markDirty();
        file.saveNow();
    }

    private static boolean reduce;

    @SubscribeEvent public static void reducedGrant(net.minecraftforge.event.entity.player.PlayerXpEvent.XpChange event) {
        if (reduce && event.getEntity() instanceof Payer) {
            check(event.getAmount() == 7, "Wrong XP request");
            event.setAmount(3);
            reduce = false;
        }
    }

    private static void reduced(MinecraftServer server, Payer payer, Payer other,
                                ProcessingTask task, TeamData team) throws Exception {
        var journal = HandIns.journal(server);
        var file = ServerQuestFile.INSTANCE;
        var quest = task.getQuest();
        if (PHASE.equals("second")) replaceReward(quest, REWARD, REPLACEMENT);
        var reward = file.getReward(PHASE.equals("first") ? REWARD : REPLACEMENT);
        check(quest.getRewards().size() == 1 && quest.getRewards().contains(reward), "Missing active reward");
        if (PHASE.equals("first")) {
            server.getCommands().performPrefixedCommand(payer.createCommandSourceStack(), "questweft deliver 3 " + OP);
            snapshot(payer, task, team, 5, 0, 3, 0);
            reduce = true;
            team.claimReward(payer, reward, false);
            check(!reduce, "Expected Forge XP event");
        }
        snapshot(payer, task, team, 5, 0, 0, 3);
        snapshot(other, task, team, 8, 0, 0, 0);
        check(team.getCompletionCount(quest) == 1 && !team.isRewardClaimed(payer.getUUID(), reward)
                && journal.read(OP).stage() == HandInJournal.Stage.SETTLED, "Missing reset and settled debit");
        check(journal.open().size() == 1, "Expected a single pending grant");
        var pending = journal.open().get(0);
        var grant = pending.request();
        check(journal.page(1).entries().equals(java.util.List.of(pending)) && journal.page(2).entries().isEmpty(),
                "Wrong receipt page");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "questweft receipts page 1");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "questweft receipts page 2");
        System.out.println("HAND_IN_EDIT " + PHASE + " active=" + reward.getCodeString()
                + " pending=" + Long.toHexString(grant.task()) + " pageTotal=" + journal.page(1).total());
        check(pending.stage() == HandInJournal.Stage.PENDING && grant.task() == REWARD
                && grant.quest() == quest.id && grant.amount() == 7 && grant.item().equals("shared_xp")
                && grant.team().equals(team.getTeamId()) && grant.player().equals(payer.getUUID()), "Wrong claim receipt");
        for (Payer actor : new Payer[]{payer, other}) {
            team.claimReward(actor, reward, false);
            UUID fresh = id("new-payment-" + PHASE + actor.getUUID());
            server.getCommands().performPrefixedCommand(actor.createCommandSourceStack(), "questweft deliver 3 " + fresh);
            System.out.println("HAND_IN_REDUCED " + PHASE + " grant=" + grant.operation() + " actor=" + actor.getUUID()
                    + " bread=" + actor.getMainHandItem().getCount() + " progress=" + team.getProgress(task)
                    + " fresh=" + journal.read(fresh));
            check(journal.read(fresh) == null && journal.open().equals(java.util.List.of(pending)),
                    "Renewal was accepted while XP was unresolved");
        }
        snapshot(payer, task, team, 5, 0, 0, 3);
        snapshot(other, task, team, 8, 0, 0, 0);
        providerProbe(server, journal, false);
        if (PHASE.equals("verify")) {
            replaceReward(quest, REPLACEMENT, REWARD);
            reward = file.getReward(REWARD);
            // The fixture knows exactly four XP were withheld. Repair before operator settlement.
            payer.giveExperiencePoints(4);
            server.getPlayerList().save(payer);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                    "questweft receipts " + grant.operation() + " settled");
            check(journal.page(1).total() == 0 && journal.open().isEmpty() && journal.read(grant.operation()).stage() == HandInJournal.Stage.SETTLED,
                    "Operator could not clear verified grant");
            snapshot(payer, task, team, 5, 0, 0, 7);
            providerProbe(server, journal, true);
            server.getCommands().performPrefixedCommand(payer.createCommandSourceStack(),
                    "questweft deliver 3 " + id("renew-after-settlement"));
            snapshot(payer, task, team, 2, 0, 3, 7);
            team.claimReward(payer, reward, false);
            check(team.getCompletionCount(quest) == 2 && journal.open().isEmpty(), "Second claim failed");
            snapshot(payer, task, team, 2, 0, 0, 14);
        }
    }

    private static void replaceReward(Quest quest, long from, long to) {
        var file = ServerQuestFile.INSTANCE;
        file.getReward(from).deleteSelf();
        var reward = new dev.ftb.mods.ftbquests.quest.reward.XPReward(to, quest, 7);
        var tag = new CompoundTag();
        tag.putBoolean("team_reward", true);
        tag.putString("auto", "disabled");
        tag.putInt("xp", 7);
        reward.readData(tag);
        reward.onCreated();
        file.refreshIDMap();
        check(file.getReward(from) == null && file.getReward(to) == reward, "Reward replacement failed");
        file.markDirty();
        file.saveNow();
    }

    private static void providerProbe(MinecraftServer server, HandInJournal journal, boolean cleared) throws Exception {
        var barrel = server.overworld().getBlockEntity(new BlockPos(0, 100, 0));
        check(barrel != null, "Missing linked barrel");
        var operation = id("provider-" + PHASE + cleared);
        int[] callbacks = {0};
        boolean accepted = dev.nstut.questweft.api.Processing.surrender(barrel, "questweft:hand_in",
                operation, new ItemStack(Items.BREAD, 3), () -> {
                    callbacks[0]++;
                    return false; // Deliberately decline the debit in the positive control.
                });
        System.out.println("HAND_IN_PROVIDER " + PHASE + " cleared=" + cleared + " callbacks=" + callbacks[0]);
        check(!accepted && callbacks[0] == (cleared ? 1 : 0)
                && (cleared ? journal.read(operation).stage() == HandInJournal.Stage.VOID
                : journal.read(operation) == null), "Provider debit fence mismatch");
    }

    private static void snapshot(Payer player, ProcessingTask task, TeamData team, int held, int personal, int shared, int xp) {
        String actual = player.getMainHandItem().getCount() + "/" + task.personalProgress(player)
                + "/" + team.getProgress(task) + "/" + player.totalExperience;
        String expected = held + "/" + personal + "/" + shared + "/" + xp;
        System.out.println("HAND_IN_LEDGER " + STEP + " " + PHASE + " held/personal/team/xp expected=" + expected + " actual=" + actual);
        check(actual.equals(expected), "Ledger discrepancy");
    }
}

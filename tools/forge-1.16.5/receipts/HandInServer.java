package dev.nstut.questweft;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.TaskType;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.XPReward;
import net.minecraft.util.math.BlockPos;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.item.*;
import net.minecraft.block.Blocks;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.server.ServerLifecycleHooks;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/** Disposable server only. Never include this subscriber in distributed artifacts. */
@Mod.EventBusSubscriber(modid = "questweft")
public final class HandInServer {
    private static final String STEP = System.getProperty("handIn.step", "");
    private static final String PHASE = System.getProperty("handIn.phase", "");
    private static final UUID OP = id("receipt-" + STEP);
    private static final boolean MISMATCH = STEP.equals("mismatch");
    private static final boolean PROVIDER = STEP.equals("provider");
    private static final boolean AUTO = STEP.equals("auto");
    private static final boolean SHARED = STEP.equals("claim") || STEP.equals("split") || MISMATCH || AUTO;
    private static final long REWARD = 0x751004L;
    private static final long TASK = 0x751003L;
    private static boolean ran, armed;
    private static Path receipt;

    private static UUID id(String key) { return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)); }
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static void interrupt(String where) {
        if (armed && STEP.equals(where)) {
            System.out.println("HAND_IN_HALT " + where + " operation=" + OP);
            System.out.flush();
            Runtime.getRuntime().halt(71);
        }
    }

    private static final class Payer extends FakePlayer {
        Payer(ServerWorld level, String name) { super(level, new GameProfile(id("OfflinePlayer:" + name), name)); }

        @Override public CompoundNBT getPersistentData() {
            if (armed && STEP.equals("before") && Files.exists(receipt)) interrupt("before");
            return super.getPersistentData();
        }

        @Override public void giveExperiencePoints(int points) {
            super.giveExperiencePoints(points);
            interrupt("xp");
            if (armed && SHARED && !MISMATCH) {
                check(points == 7 && totalExperience == 7, "Wrong grant");
                if (STEP.equals("split")) {
                    try {
                        HandIns.savePlayer(getLevel().getServer(), this);
                    } catch (java.io.IOException failure) {
                        throw new java.io.UncheckedIOException(failure);
                    }
                }
                System.out.println("HAND_IN_NATIVE XP granted in memory, player checkpoint=" + STEP.equals("split"));
                interrupt(STEP);
            }
        }
    }

    @SubscribeEvent public static void saved(PlayerEvent.SaveToFile event) {
        if (event.getPlayer() instanceof Payer) {
            interrupt("removed");
            interrupt("move");
        }
    }

    @SubscribeEvent public static void reduced(net.minecraftforge.event.entity.player.PlayerXpEvent.XpChange event) {
        if (MISMATCH && armed && event.getPlayer() instanceof Payer && event.getAmount() == 7)
            event.setAmount(3);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ran || STEP.isEmpty() || !Files.isRegularFile(Paths.get("disposable-hand-in-world"))) return;
        ran = true;
        try {
            run(ServerLifecycleHooks.getCurrentServer());
            System.out.println("HAND_IN_PASS " + STEP + " " + PHASE);
            ServerLifecycleHooks.getCurrentServer().halt(false);
        } catch (Throwable e) {
            e.printStackTrace();
            Runtime.getRuntime().halt(72);
        }
    }

    private static void run(MinecraftServer server) throws Exception {
        check(server.isDedicatedServer() && !server.usesAuthentication(), "Dedicated offline worlds only");
        ServerWorld level = server.overworld();
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        Payer payer = new Payer(level, "WeftA");
        Payer other = new Payer(level, "WeftB");
        TeamData team = file.getData(payer.getUUID());
        TeamData rival = file.getData(other.getUUID());
        ProcessingTask task = (ProcessingTask) file.getTask(TASK);
        check(task != null || PHASE.equals("crash"), "Task missing after restart");
        if (task == null) {
            Chapter chapter = new Chapter(file, file.defaultChapterGroup);
            chapter.id = 0x751001;
            chapter.onCreated();
            Quest quest = new Quest(chapter);
            quest.id = 0x751002;
            quest.onCreated();
            task = (ProcessingTask) TaskType.createTask(quest, SHARED || PROVIDER ? "questweft:hand_in" : "questweft:personal_hand_in");
            task.id = TASK;
            CompoundNBT config = new CompoundNBT();
            config.putLong("count", 3);
            config.putString("output", "minecraft:bread");
            config.putBoolean("renew", MISMATCH || AUTO);
            if (!SHARED && !PROVIDER) config.putInt("personal_xp", 7);
            if (AUTO) {
                net.minecraft.nbt.ListNBT tags = new net.minecraft.nbt.ListNBT();
                tags.add(net.minecraft.nbt.StringNBT.valueOf("questweft_cooldown_10"));
                config.put("tags", tags);
            }
            task.readData(config);
            task.onCreated();
            if (SHARED) {
                XPReward reward = new XPReward(quest, 7);
                reward.id = REWARD;
                CompoundNBT tag = new CompoundNBT();
                tag.putBoolean("team_reward", true);
                tag.putString("auto", AUTO ? "no_toast" : "disabled");
                tag.putInt("xp", 7);
                reward.readData(tag);
                reward.onCreated();
                if (MISMATCH) {
                    XPReward retained = new XPReward(quest, 1);
                    retained.id = REWARD + 1;
                    tag.putInt("xp", 1);
                    retained.readData(tag);
                    retained.onCreated();
                }
            }
            file.refreshIDMap();
            file.save();
        }
        BlockPos pos = new BlockPos(0, 100, 0);
        level.getChunkAt(pos);
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        check(Bindings.of(server).bind(team.uuid, level.getBlockEntity(pos)), "Link failed");
        HandInJournal journal = HandIns.journal(server);
        receipt = server.getWorldPath(net.minecraft.world.storage.FolderName.ROOT)
                .resolve("questweft/hand-ins/" + OP + ".receipt");
        if (SHARED) {
            shared(server, payer, other, task, team, rival);
            return;
        }
        if (PHASE.equals("crash")) {
            payer.setItemInHand(Hand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
            HandIns.savePlayer(server, payer);
            team.save();
            file.saveNow();
            server.saveAllChunks(true, true, true);
            snapshot(payer, task, team, 8, 0, 0, 0);
            armed = true;
            if (PROVIDER) {
                dev.nstut.questweft.api.Processing.surrender(level.getBlockEntity(pos), "questweft:hand_in", OP,
                        new ItemStack(Items.BREAD, 3), () -> {
                            interrupt("provider");
                            throw new AssertionError("Missed provider interruption");
                        });
                throw new AssertionError("Provider refused before callback");
            }
            check(task.payPersonal(team, server, payer, 3, OP), "Initial payment rejected");
            interrupt("credited");
            throw new AssertionError("Missed interruption");
        }

        dev.ftb.mods.ftbteams.data.PartyTeam party = null;
        if (STEP.equals("move") && PHASE.equals("recover")) {
            check(server.getPlayerList().getPlayer(payer.getUUID()) == null, "Payer is online");
            dev.ftb.mods.ftbteams.data.TeamManager manager = dev.ftb.mods.ftbteams.FTBTeamsAPI.getManager();
            manager.playerLoggedIn(null, payer.getUUID(), "WeftA");
            manager.playerLoggedIn(null, other.getUUID(), "WeftB");
            party = manager.createParty(other, "Weft party").getRight();
            party.join(payer.createCommandSourceStack());
            manager.saveNow();
            check(file.getData(payer).uuid.equals(party.getId()), "Party assignment failed");
        }
        check(server.getPlayerList().load(payer) != null, "Missing payer snapshot");
        HandInJournal.Entry entry = journal.read(OP);
        if (PROVIDER) {
            check(entry != null && entry.request().player() == null && entry.request().team().equals(team.uuid)
                    && entry.request().task() == TASK && entry.request().amount() == 3, "Provider identity");
            describe("HAND_IN_RECEIPT", entry);
            String list = "questweft receipts";
            String close = list + " " + OP + " void";
            net.minecraft.command.CommandSource admin = server.createCommandSourceStack();
            net.minecraft.command.CommandSource outsider = other.createCommandSourceStack().withPermission(0);
            if (PHASE.equals("recover")) {
                snapshot(payer, task, team, 8, 0, 0, 0);
                check(entry.stage() == HandInJournal.Stage.PENDING && server.getCommands().performCommand(admin, list) == 1,
                        "Provider receipt not visible to operator");
                check(server.getCommands().performCommand(outsider, list) == 0
                        && server.getCommands().performCommand(outsider, close) == 0 && entry.equals(journal.read(OP)),
                        "Non-operator read or closed a receipt");
                for (UUID retry : new UUID[]{OP, id("new-provider")}) {
                    check(!dev.nstut.questweft.api.Processing.surrender(level.getBlockEntity(pos), "questweft:hand_in",
                            retry, new ItemStack(Items.BREAD, 3), () -> {
                                throw new AssertionError("Unverified provider callback repeated");
                            }), "Provider retry accepted");
                }
                check(!Questweft.deliver(server, payer, team.uuid, 3, id("unsafe-retry")), "Player bypass");
                check(server.getCommands().performCommand(admin, close) == 1, "Operator void refused");
                check(Questweft.deliver(server, payer, team.uuid, 3, id("fresh")), "Fresh delivery rejected");
            }
            check(server.getCommands().performCommand(admin, close) == 0 && journal.open().isEmpty()
                    && journal.read(OP).stage() == HandInJournal.Stage.VOID, "Provider resolved twice");
            snapshot(payer, task, team, 5, 0, 3, 0);
            check(rival.getProgress(task) == 0 && other.totalExperience == 0, "Rival gain");
            return;
        }
        check(entry != null && payer.getUUID().equals(entry.request().player()) && entry.request().team().equals(team.uuid),
                "Receipt identity");
        describe("HAND_IN_RECEIPT", entry);
        if (PHASE.equals("recover")) {
            boolean debit = STEP.equals("removed") || STEP.equals("credited") || STEP.equals("move");
            snapshot(payer, task, team, debit ? 5 : 8, debit ? 3 : 0, STEP.equals("credited") ? 3 : 0, debit ? 7 : 0);
            check(!journal.resolve(OP, false, true), "Unauthorized resolution");
            check(HandIns.resume(server, other, rival, OP), "Rival replay");
            if (party != null) {
                TeamData current = file.getData(payer);
                check(HandIns.resume(server, payer, current, OP) && entry.equals(journal.read(OP))
                        && current.getProgress(task) == 0 && team.getProgress(task) == 0, "Offline transfer leaked");
                System.out.println("HAND_IN_MOVE original=" + team.uuid + " current=" + current.uuid);
                party.leave(payer.getUUID());
                check(file.getData(payer).uuid.equals(team.uuid), "Original team missing");
                dev.ftb.mods.ftbteams.FTBTeamsAPI.getManager().saveNow();
            }
            // Present the same offline player under a different team before recovering on the original one.
            check(HandIns.resume(server, payer, rival, OP) && entry.equals(journal.read(OP))
                    && rival.getProgress(task) == 0, "Receipt crossed teams");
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

    private static void automatic(MinecraftServer server, TeamData team, Payer payer, UUID payment) throws Exception {
        dev.ftb.mods.ftbteams.data.TeamManager manager = dev.ftb.mods.ftbteams.FTBTeamsAPI.getManager();
        manager.playerLoggedIn(null, payer.getUUID(), "WeftA");
        manager.saveNow();
        // FTB 1605 looks up online team members by UUID during completion.
        java.util.Map<UUID, net.minecraft.entity.player.ServerPlayerEntity> byId =
                net.minecraftforge.fml.common.ObfuscationReflectionHelper.getPrivateValue(
                        net.minecraft.server.management.PlayerList.class, server.getPlayerList(), "field_177454_f");
        check(byId.putIfAbsent(payer.getUUID(), payer) == null, "Unexpected online payer");
        try {
            check(team.getOnlineMembers().contains(payer), "FTB cannot see recipient");
            ServerQuestFile file = ServerQuestFile.INSTANCE;
            check(file.currentPlayer == null, "Unexpected command context");
            check(server.getCommands().performCommand(payer.createCommandSourceStack(),
                    "questweft deliver 3 " + payment) == 1, "Automatic payment refused");
            check(file.currentPlayer == null, "Leaked payer context");
            System.out.println("HAND_IN_COMMAND paid and restored context " + payment);
            HandInJournal journal = HandIns.journal(server);
            HandInJournal.Entry entry = journal.read(payment);
            check(entry != null && entry.stage() == HandInJournal.Stage.SETTLED && journal.open().isEmpty(),
                    "Automatic payment or claim not settled");
            describe("HAND_IN_RECEIPT", entry);
        } finally {
            byId.remove(payer.getUUID(), payer);
        }
    }

    private static void shared(MinecraftServer server, Payer payer, Payer other, ProcessingTask task,
                               TeamData team, TeamData rival) throws Exception {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (AUTO) check(task.getTags().contains("questweft_cooldown_10"), "Missing saved cooldown");
        Reward reward = file.getReward(REWARD);
        boolean deleted = MISMATCH && PHASE.equals("verify");
        if (deleted) check(reward == null && task.quest.rewards.size() == 1, "Reward survived disk deletion");
        else check(reward instanceof dev.ftb.mods.ftbquests.quest.reward.XPReward && reward.isTeamReward(), "Shared XP reward missing");
        if (PHASE.equals("crash")) {
            payer.setItemInHand(Hand.MAIN_HAND, new ItemStack(Items.BREAD, 8));
            HandIns.savePlayer(server, payer);
            team.save();
            file.saveNow();
            server.saveAllChunks(true, true, true);
            snapshot(payer, task, team, 8, 0, 0, 0);
            if (AUTO) {
                automatic(server, team, payer, OP);
                check(!Questweft.deliver(server, payer, team.uuid, 3, id("renew"))
                        && HandIns.journal(server).read(id("renew")) == null, "Early repeat");
                System.out.println("HAND_IN_COOLDOWN immediate repeat refused without receipt");
                snapshot(payer, task, team, 5, 0, 3, 7);
                armed = true;
                interrupt("auto");
            }
            check(Questweft.deliver(server, payer, team.uuid, 3, OP), "Shared debit failed");
            check(team.isCompleted(task.quest) && team.getClaimType(payer.getUUID(), reward).canClaim(), "Reward not ready");
            snapshot(payer, task, team, 5, 0, 3, 0);
            if (MISMATCH) {
                Reward retained = file.getReward(REWARD + 1);
                team.claimReward(payer, retained, false);
                check(team.isRewardClaimed(payer.getUUID(), retained) && payer.totalExperience == 1,
                        "Retained reward was not actually paid");
            }
            armed = true;
            team.claimReward(payer, reward, false);
            if (MISMATCH) {
                team.save();
                file.saveNow();
                snapshot(payer, task, team, 5, 0, 3, 4);
                interrupt("mismatch");
            }
            throw new AssertionError("Missed native claim interruption");
        }
        check(server.getPlayerList().load(payer) != null, "Payer missing");
        HandInJournal.Entry entry = HandIns.journal(server).read(OP);
        check(entry != null && entry.stage() == HandInJournal.Stage.SETTLED
                && entry.request().player().equals(payer.getUUID()) && entry.request().team().equals(team.uuid)
                && entry.request().amount() == 3 && entry.request().task() == TASK, "Missing payment receipt");
        describe("HAND_IN_RECEIPT", entry);
        if (AUTO) {
            UUID renewal = id("renew");
            check(team.isRewardClaimed(payer.getUUID(), reward) && HandIns.journal(server).open().isEmpty(), "Payment still open");
            check(!Questweft.deliver(server, payer, team.uuid, 3, OP), "Replayed original order");
            if (PHASE.equals("recover")) {
                snapshot(payer, task, team, 5, 0, 3, 7);
                automatic(server, team, payer, renewal);
            }
            check(team.isRewardClaimed(payer.getUUID(), reward), "Missing automatic claim");
            team.claimReward(other, reward, false);
            check(other.totalExperience == 0 && rival.getProgress(task) == 0, "Rival gain");
            check(!Questweft.deliver(server, payer, team.uuid, 3, renewal), "Replayed automatic payment");
            snapshot(payer, task, team, 2, 0, 3, 14);
            return;
        }
        if (MISMATCH) {
            HandInJournal journal = HandIns.journal(server);
            if (!deleted) check(team.isRewardClaimed(payer.getUUID(), reward), "Missing FTB claim");
            check(journal.open().size() == 1, "Expected open payout");
            HandInJournal.Entry pending = journal.open().get(0);
            check(pending.request().task() == REWARD && pending.request().amount() == 7, "Unexpected receipt");
            if (!deleted) {
                team.claimReward(other, reward, false);
                check(!Questweft.deliver(server, payer, team.uuid, 3, id("renew")), "Renewed uncertain payout");
                check(task.quest.rewards.remove(reward), "Missing edited reward");
                file.refreshIDMap();
                file.save();
                file.saveNow();
            }
            check(team.isRewardClaimed(payer.getUUID(), file.getReward(REWARD + 1))
                    && task.renewing(team), "Edited order was not otherwise renewable");
            UUID renewal = id("after-delete");
            check(!Questweft.deliver(server, payer, team.uuid, 3, renewal) && journal.read(renewal) == null,
                    "Deleted reward bypassed pending XP");
            System.out.println("HAND_IN_DELETED " + PHASE + " rewards=1 claimed=1 debit=0 newReceipt=0");
            check(other.totalExperience == 0 && pending.equals(journal.read(pending.request().operation())),
                    "Uncertain payout changed");
            describe("HAND_IN_REWARD", pending);
            snapshot(payer, task, team, 5, 0, 3, 4);
            return;
        }
        boolean split = STEP.equals("split");
        boolean recover = PHASE.equals("recover");
        snapshot(payer, task, team, 5, 0, 3, recover && !split ? 0 : 7);
        check(team.isCompleted(task.quest) && team.isRewardClaimed(payer.getUUID(), reward) == !recover,
                "Wrong native claim state");
        check(HandIns.resume(server, payer, team, OP) && !Questweft.deliver(server, payer, team.uuid, 3, OP),
                "Replayed shared debit");
        if (recover) {
            check(team.getClaimType(payer.getUUID(), reward).canClaim(), "Unexpected payout guard");
            System.out.println("HAND_IN_NATIVE paid=" + payer.totalExperience + " ready=true settledPayment=true");
            HandInJournal journal = HandIns.journal(server);
            java.util.List<HandInJournal.Entry> open = journal.open();
            check(open.size() == 1, "Expected one pending reward");
            HandInJournal.Entry pending = open.get(0);
            HandInJournal.Request request = pending.request();
            check(pending.stage() == HandInJournal.Stage.PENDING && request.task() == REWARD
                    && request.amount() == 7 && request.item().equals("shared_xp")
                    && request.team().equals(team.uuid) && request.player().equals(payer.getUUID()), "Wrong claim receipt");
            describe("HAND_IN_REWARD", pending);
            team.claimReward(payer, reward, false);
            team.claimReward(other, reward, false);
            check(payer.totalExperience == (split ? 7 : 0) && other.totalExperience == 0
                    && !team.isRewardClaimed(payer.getUUID(), reward)
                    && !journal.resolve(request.operation(), false, true), "Uncertain claim replayed or resolved");
            if (split) {
                // This specific fixture has independent evidence that all seven XP persisted.
                // Simulate operator repair without replaying an already-paid reward.
                check(team.claimReward(payer.getUUID(), reward, System.currentTimeMillis()), "Repair failed");
                team.save();
                file.saveNow();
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

    private static void describe(String marker, HandInJournal.Entry entry) {
        HandInJournal.Request request = entry.request();
        System.out.println(marker + " stage=" + entry.stage() + " operation=" + request.operation()
                + " player=" + request.player() + " team=" + request.team() + " quest=" + request.quest()
                + " task=" + request.task() + " item=" + request.item() + " amount=" + request.amount());
    }

    private static void snapshot(Payer player, ProcessingTask task, TeamData team, int held, int personal, int shared, int xp) {
        String actual = player.getMainHandItem().getCount() + "/" + task.personalProgress(player)
                + "/" + team.getProgress(task) + "/" + player.totalExperience;
        String expected = held + "/" + personal + "/" + shared + "/" + xp;
        System.out.println("HAND_IN_LEDGER " + STEP + " " + PHASE + " held/personal/team/xp expected=" + expected + " actual=" + actual);
        check(actual.equals(expected), "Ledger discrepancy");
    }
}

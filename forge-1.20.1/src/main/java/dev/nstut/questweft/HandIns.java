package dev.nstut.questweft;

import com.mojang.brigadier.context.CommandContext;
import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static dev.nstut.questweft.HandInJournal.Stage.*;

final class HandIns {
    private static final String EXPECTED = "questweft:expected_xp";
    private static final String TERMS = "questweft:last_terms";
    private static final String LAST = "questweft:last_debit";
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    private static final java.util.Map<MinecraftServer, HandInJournal> JOURNALS = new java.util.WeakHashMap<>();

    private HandIns() {}

    static void prepare(net.minecraftforge.event.server.ServerAboutToStartEvent event) {
        long start = System.nanoTime();
        try {
            journal(event.getServer()).prepare();
            LOG.info("Questweft receipt index ready before gameplay in {} ms", (System.nanoTime() - start) / 1000000);
        } catch (IOException failure) {
            LOG.error("Questweft cannot identify damaged receipts. All native reward claims and hand-ins are paused. "
                    + "Restore a consistent backup and restart.", failure);
        }
    }

    static void paused(ServerPlayer player) {
        if (player != null) player.sendSystemMessage(Component.literal(
                "Reward claims and hand-ins paused. An operator must repair damaged Questweft receipts and restart."));
    }

    static HandInJournal journal(MinecraftServer server) {
        return JOURNALS.computeIfAbsent(server, s ->
                new HandInJournal(s.getWorldPath(LevelResource.ROOT).resolve("questweft/hand-ins")));
    }

    // PlayerList and SNBT writes can fail without throwing. Verify the actual snapshots.
    private static boolean checkpoint(MinecraftServer server, ServerPlayer player, ProcessingTask task, UUID operation, long expectedXp) throws IOException {
        player.getPersistentData().putLong(EXPECTED, expectedXp >= 0 && player.totalExperience != expectedXp ? Long.MAX_VALUE : expectedXp);
        player.getPersistentData().putUUID(LAST, operation);
        player.getPersistentData().putString(TERMS, task.paymentTerms());
        server.getPlayerList().save(player);
        if (server.isSingleplayerOwner(player.getGameProfile())) server.saveEverything(true, true, true);
        return confirmed(server, player, task, operation);
    }

    private static boolean confirmed(MinecraftServer server, ServerPlayer player, ProcessingTask task, UUID operation)
            throws IOException {
        var snapshot = playerSnapshot(server, player);
        var saved = snapshot.getCompound("ForgeData");
        if (saved.contains(EXPECTED) && saved.getLong(EXPECTED) >= 0
                && (!snapshot.contains("XpTotal") || snapshot.getInt("XpTotal") != saved.getLong(EXPECTED)
                || player.totalExperience != saved.getLong(EXPECTED))) return false;
        return saved.hasUUID(LAST) && operation.equals(saved.getUUID(LAST))
                && task.paymentTerms().equals(saved.getString(TERMS));
    }

    static net.minecraft.nbt.CompoundTag playerSnapshot(MinecraftServer server, ServerPlayer player) throws IOException {
        return readPlayer(server.getWorldPath(LevelResource.ROOT), player.getUUID(),
                server.isSingleplayerOwner(player.getGameProfile()));
    }

    static net.minecraft.nbt.CompoundTag readPlayer(java.nio.file.Path root, UUID id, boolean host) throws IOException {
        if (host) {
            var data = NbtIo.readCompressed(root.resolve("level.dat").toFile());
            return data.getCompound("Data").getCompound("Player");
        }
        return NbtIo.readCompressed(root.resolve("playerdata").resolve(id + ".dat").toFile());
    }

    // FTB can reset a repeatable quest before the manual shared reward is verified.
    // Fence every payment entry point, including providers with no individual payer.
    private static boolean payoutClear(HandInJournal journal, TeamData team, ProcessingTask task,
                                       ServerPlayer player) throws IOException {
        var payer = player == null ? null : player.getUUID();
        var prior = journal.payoutConflict(task.getQuest().id, team.getTeamId(), payer);
        if (prior != null) {
            review(player, prior);
            return false;
        }
        for (var reward : task.getQuest().getRewards()) {
            var conflict = journal.conflict(reward.id, team.getTeamId(), payer);
            if (conflict != null) {
                review(player, conflict);
                return false;
            }
        }
        return true;
    }

    // Called only on the server thread inside the existing reentrancy guard.
    static boolean submit(MinecraftServer server, ServerPlayer player, TeamData team, ProcessingTask task,
                          UUID operation, String item, int amount, BooleanSupplier debit, Runnable credit) {
        var journal = journal(server);
        if (journal.unavailable()) { paused(player); return false; }
        var request = new HandInJournal.Request(operation, player == null ? null : player.getUUID(),
                team.getTeamId(), task.getQuest().getId(), task.getId(), item, amount, team.getProgress(task));
        boolean removed = false, credited = false;
        try {
            var conflict = journal.conflict(request);
            if (conflict != null) {
                review(player, conflict);
                return false;
            }
            if (!payoutClear(journal, team, task, player) || !journal.begin(request)) return false;
            int approved = player == null ? 0 : task.payout(player, amount);
            long expectedXp = approved > 0 ? (long) player.totalExperience + approved : -1;
            if (!debit.getAsBoolean()) {
                journal.advance(operation, PENDING, VOID);
                return false;
            }
            removed = true;
            if (player != null && !checkpoint(server, player, task, operation, expectedXp))
                throw new IOException("Player save did not confirm debit");
            if (!journal.advance(operation, PENDING, DEBITED)) throw new IOException("Unexpected debit state");
            var automatic = automaticRewards(team, task);
            try (automatic) {
                credit.run();
            }
            credited = true;
            if (!journal.advance(operation, DEBITED, CREDITED)) throw new IOException("Unexpected credit state");
            // Providers cannot prove durable removal via BooleanSupplier. Preserve their receipts.
            if (player != null) settle(server, player, team, task, request, automatic);
            return true;
        } catch (IOException failure) {
            review(player, operation);
            LOG.error("Check hand-in {} before trying another offer", operation, failure);
            if (player == null && removed && !credited)
                throw new java.io.UncheckedIOException("Unconfirmed payment " + operation, failure);
            return credited;
        } catch (RuntimeException failure) {
            review(player, operation);
            LOG.error("Check hand-in {} before trying another offer", operation, failure);
            throw failure;
        }
    }

    // Only exact, durable grants observed inside this payment's completion callback count.
    private static final ThreadLocal<Automatic> ACTIVE = new ThreadLocal<>();
    private static final class Automatic implements AutoCloseable {
        final Automatic parent = ACTIVE.get();
        final TeamData team;
        final java.util.Set<Long> outstanding = new java.util.HashSet<>();
        final int priorCount;
        boolean confirmed;
        Automatic(TeamData team, ProcessingTask task) {
            this.team = team;
            priorCount = team.getCompletionCount(task.getQuest());
        }
        public void close() {
            if (parent == null) ACTIVE.remove();
            else ACTIVE.set(parent);
        }
    }

    static void verifiedReward(TeamData team, long reward) {
        var automatic = ACTIVE.get();
        if (automatic != null && automatic.team == team && automatic.outstanding.remove(reward))
            automatic.confirmed = true;
    }

    private static Automatic automaticRewards(TeamData team, ProcessingTask task) {
        var result = new Automatic(team, task);
        if (!team.isCompleted(task.getQuest()) && team.getProgress(task) < task.getMaxProgress()) {
            for (var reward : task.getQuest().getRewards()) {
                if (reward.getAutoClaimType() == dev.ftb.mods.ftbquests.quest.reward.RewardAutoClaim.DISABLED) continue;
                if (reward.isTeamReward()) {
                    var submitter = ServerQuestFile.INSTANCE.getCurrentPlayer();
                    if (submitter != null && !team.isRewardClaimed(submitter.getUUID(), reward))
                        result.outstanding.add(reward.id);
                } else {
                    for (var member : team.getOnlineMembers())
                        if (!team.isRewardClaimed(member.getUUID(), reward)) result.outstanding.add(reward.id);
                }
            }
        }
        ACTIVE.set(result);
        return result;
    }

    private static void settle(MinecraftServer server, ServerPlayer player, TeamData team, ProcessingTask task,
                               HandInJournal.Request request, Automatic automatic) throws IOException {
        UUID operation = request.operation();
        team.saveIfChanged();
        var file = server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA).resolve(team.getTeamId() + ".snbt");
        var saved = SNBT.read(file);
        long expected = task.personal() ? Math.max(request.before(), task.personalProgress(player))
                : request.before() + request.amount();
        boolean autoClaim = !automatic.outstanding.isEmpty() && request.before() < expected && expected == task.getMaxProgress()
                && team.isCompleted(task.getQuest());
        boolean progressSaved = !autoClaim && saved != null && team.getProgress(task) == expected
                && saved.getCompound("task_progress").getLong(task.getCodeString()) == expected;
        // FTB may reset the quest inside the last automatic claim, before setProgress returns.
        // A reset alone is never payment evidence. Require each grant's durable reward proof,
        // a single repeat increment on disk and in memory, and no remaining task progress.
        var quest = task.getQuest();
        boolean repeated = saved != null && !task.personal() && quest.canBeRepeated()
                && expected == task.getMaxProgress() && automatic.confirmed && automatic.outstanding.isEmpty()
                && automatic.priorCount >= 0 && automatic.priorCount < Integer.MAX_VALUE
                && team.getCompletionCount(quest) == automatic.priorCount + 1
                && saved.getCompound("completion_count").getInt(quest.getCodeString()) == automatic.priorCount + 1
                && team.getProgress(task) == 0 && saved.getCompound("task_progress").getLong(task.getCodeString()) == 0;
        if (!(progressSaved || repeated) || !journal(server).resolve(operation, true, true)) review(player, operation);
    }

    // A saved player marker with PENDING proves removal and that credit has never started.
    // DEBITED is already ambiguous: setProgress can invoke external hooks before returning.
    static boolean resume(MinecraftServer server, ServerPlayer player, TeamData team, UUID operation) {
        var journal = journal(server);
        if (journal.unavailable()) { paused(player); return true; }
        try {
            var entry = journal.read(operation);
            if (entry == null) return false;
            var r = entry.request();
            if (!player.getUUID().equals(r.player()) || !entry.pending()) return true;
            if (entry.stage() == PENDING && team.getTeamId().equals(r.team())
                    && ServerQuestFile.INSTANCE.getTask(r.task()) instanceof ProcessingTask task
                    && task.getQuest().getId() == r.quest() && team.getProgress(task) == r.before()
                    && confirmed(server, player, task, operation)) {
                if (!payoutClear(journal, team, task, player)) return true;
                var automatic = automaticRewards(team, task);
                try (automatic) {
                    if (!task.restoreMilestone(player, team, journal, r)) {
                        review(player, operation);
                        return true;
                    }
                }
                settle(server, player, team, task, r, automatic);
                player.sendSystemMessage(Component.literal("Restored the previous hand-in without another payment."));
            } else review(player, operation);
            return true;
        } catch (IOException failure) {
            review(player, operation);
            LOG.error("Could not recover hand-in {}", operation, failure);
            return true;
        }
    }

    static void review(ServerPlayer player, UUID operation) {
        LOG.warn("Hand-in {} needs operator review", operation);
        if (player != null) player.sendSystemMessage(Component.literal(
                "Do not retry payment. Ask an operator to review hand-in " + operation));
    }

    static int receipts(CommandContext<CommandSourceStack> context, int number) {
        var source = context.getSource();
        if (!source.hasPermission(2)) return 0;
        try {
            var page = journal(source.getServer()).page(number);
            for (var entry : page.entries()) {
                var r = entry.request();
                source.sendSuccess(() -> Component.literal(entry.stage() + " " + r.operation()
                        + " player=" + (r.player() == null ? "provider" : r.player()) + " team=" + r.team()
                        + " quest=" + Long.toHexString(r.quest()) + " task=" + Long.toHexString(r.task())
                        + " offer=" + r.amount() + " " + r.item() + " teamBefore=" + r.before()), false);
            }
            String next = (long) number * HandInJournal.PAGE_SIZE < page.total()
                    ? ". Next page: /questweft receipts page " + (number + 1) : "";
            source.sendSuccess(() -> Component.literal(page.total() + " open hand-in receipts" + next), false);
            return page.total();
        } catch (IOException failure) {
            LOG.error("Could not list hand-ins", failure);
            source.sendFailure(Component.literal("Could not read receipts. Check the server log."));
            return 0;
        }
    }

    static int resolve(CommandContext<CommandSourceStack> context, boolean paid) {
        var source = context.getSource();
        UUID operation = UuidArgument.getUuid(context, "operation");
        try {
            if (!source.hasPermission(2)) return 0;
            var journal = journal(source.getServer());
            var entry = journal.read(operation);
            if (paid && entry != null && entry.pending()
                    && (entry.request().item().equals("shared_xp") || entry.request().item().equals("shared_item"))
                    && !SharedClaims.recorded(source.getServer(), entry.request())) {
                source.sendFailure(Component.literal("Verify the reward ledger and restore the original FTB claim before settling."));
                return 0;
            }
            if (journal.resolve(operation, true, paid)) {
                source.sendSuccess(() -> Component.literal("Recorded " + operation + " as " + (paid ? SETTLED : VOID)
                        + ". Inventory, progress and payouts unchanged."), true);
                return 1;
            }
            source.sendFailure(Component.literal("No open receipt for this operation."));
        } catch (IOException failure) {
            LOG.error("Could not resolve hand-in {}", operation, failure);
            source.sendFailure(Component.literal("Could not save resolution. Check the server log."));
        }
        return 0;
    }
}

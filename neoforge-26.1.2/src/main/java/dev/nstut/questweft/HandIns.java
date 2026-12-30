package dev.nstut.questweft;

import com.mojang.brigadier.context.CommandContext;
import dev.ftb.mods.ftblibrary.json5.Json5Util;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.nstut.questweft.mixin.PlayerSave;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.UuidArgument;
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

    static HandInJournal journal(MinecraftServer server) {
        return JOURNALS.computeIfAbsent(server, s ->
                new HandInJournal(s.getWorldPath(LevelResource.ROOT).resolve("questweft/hand-ins")));
    }

    // PlayerList and SNBT writes can fail without throwing. Verify the actual snapshots.
    private static boolean checkpoint(MinecraftServer server, ServerPlayer player, ProcessingTask task, UUID operation, long expectedXp) throws IOException {
        player.getPersistentData().putLong(EXPECTED, expectedXp >= 0 && player.totalExperience != expectedXp ? Long.MAX_VALUE : expectedXp);
        player.getPersistentData().putString(LAST, operation.toString());
        player.getPersistentData().putString(TERMS, task.paymentTerms());
        ((PlayerSave) server.getPlayerList()).questweft$save(player);
        return confirmed(server, player, task, operation);
    }

    private static boolean confirmed(MinecraftServer server, ServerPlayer player, ProcessingTask task, UUID operation)
            throws IOException {
        var snapshot = playerSnapshot(server, player);
        var saved = snapshot.getCompoundOrEmpty("NeoForgeData");
        if (saved.contains(EXPECTED) && saved.getLongOr(EXPECTED, Long.MAX_VALUE) >= 0
                && (!snapshot.contains("XpTotal") || snapshot.getIntOr("XpTotal", -1) != saved.getLongOr(EXPECTED, Long.MAX_VALUE)
                || player.totalExperience != saved.getLongOr(EXPECTED, Long.MAX_VALUE))) return false;
        return operation.toString().equals(saved.getStringOr(LAST, ""))
                && task.paymentTerms().equals(saved.getStringOr(TERMS, ""));
    }

    static net.minecraft.nbt.CompoundTag playerSnapshot(MinecraftServer server, ServerPlayer player) throws IOException {
        // The native loader selects the saved single-player UUID for an integrated host.
        return server.getPlayerList().loadPlayerData(new net.minecraft.server.players.NameAndId(player.getGameProfile()))
                .orElseThrow(() -> new IOException("Missing authoritative player save"));
    }

    static TeamData savedTeam(MinecraftServer server, UUID id) throws IOException {
        var file = server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA).resolve(id + ".json5");
        var team = new TeamData(id, true);
        try {
            team.deserializeJson(Json5Util.load(file));
        } catch (RuntimeException malformed) {
            throw new IOException("Invalid saved team " + id, malformed);
        }
        return team;
    }

    // Called only on the server thread inside the existing reentrancy guard.
    static boolean submit(MinecraftServer server, ServerPlayer player, TeamData team, ProcessingTask task,
                          UUID operation, String item, int amount, BooleanSupplier debit, Runnable credit) {
        var journal = journal(server);
        var request = new HandInJournal.Request(operation, player == null ? null : player.getUUID(),
                team.getTeamId(), task.getQuest().getId(), task.getId(), item, amount, team.getProgress(task));
        boolean removed = false, credited = false;
        try {
            var conflict = journal.conflict(request);
            if (conflict != null) {
                review(player, conflict);
                return false;
            }
            if (!SharedClaims.canPay(server, journal, team, task, player) || !journal.begin(request)) return false;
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
        final int completions;
        boolean verifiedReset;

        Automatic(TeamData team, ProcessingTask task) {
            this.team = team;
            completions = team.getCompletionCount(task.getQuest());
        }
        public void close() {
            if (parent == null) ACTIVE.remove();
            else ACTIVE.set(parent);
        }
    }

    static void verifiedReward(TeamData team, long reward, int before, boolean reset) {
        var automatic = ACTIVE.get();
        if (automatic != null && automatic.team == team && automatic.outstanding.remove(reward)
                && reset && before == automatic.completions) automatic.verifiedReset = true;
    }

    private static Automatic automaticRewards(TeamData team, ProcessingTask task) {
        var result = new Automatic(team, task);
        if (!team.isCompleted(task.getQuest()) && team.getProgress(task) < task.getMaxProgress()) {
            for (var reward : task.getQuest().getRewards()) {
                if (reward.getAutoClaimType() == dev.ftb.mods.ftbquests.quest.reward.RewardAutoClaim.DISABLED) continue;
                if (reward.isTeamReward()) {
                    var submitter = ServerQuestFile.getInstance().getCurrentPlayer();
                    if (submitter != null && team.isRewardReadyToClaim(submitter.getUUID(), reward))
                        result.outstanding.add(reward.id);
                } else {
                    for (var member : team.getOnlineMembers())
                        if (team.isRewardReadyToClaim(member.getUUID(), reward)) result.outstanding.add(reward.id);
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
        var saved = savedTeam(server, team.getTeamId());
        long expected = task.personal() ? Math.max(request.before(), task.personalProgress(player))
                : request.before() + request.amount();
        boolean finalPayment = request.before() < expected && expected == task.getMaxProgress();
        // FTB clears progress inside the last automatic claim. Only the exact, durable
        // payout for this callback can substitute its single reset for the milestone.
        long next = (long) automatic.completions + 1;
        boolean reset = automatic.verifiedReset && automatic.outstanding.isEmpty()
                && finalPayment && task.getQuest().canBeRepeated() && !team.isCompleted(task.getQuest())
                && team.getCompletionCount(task.getQuest()) == next && team.getProgress(task) == 0
                && saved != null && saved.getCompletionCount(task.getQuest()) == next
                && saved.getProgress(task) == 0;
        boolean milestone = !automatic.verifiedReset && (!finalPayment || automatic.outstanding.isEmpty()
                || !team.isCompleted(task.getQuest())) && saved != null && team.getProgress(task) == expected
                && saved.getProgress(task) == expected;
        if (reset || milestone)
            journal(server).resolve(operation, true, true);
        else review(player, operation);
    }

    // A saved player marker with PENDING proves removal and that credit has never started.
    // DEBITED is already ambiguous: setProgress can invoke external hooks before returning.
    static boolean resume(MinecraftServer server, ServerPlayer player, TeamData team, UUID operation) {
        var journal = journal(server);
        try {
            var entry = journal.read(operation);
            if (entry == null) return false;
            var r = entry.request();
            if (!player.getUUID().equals(r.player()) || !entry.pending()) return true;
            if (entry.stage() == PENDING && team.getTeamId().equals(r.team())
                    && ServerQuestFile.getInstance().getTask(r.task()) instanceof ProcessingTask task
                    && task.getQuest().getId() == r.quest() && team.getProgress(task) == r.before()
                    && SharedClaims.canPay(server, journal, team, task, player)
                    && confirmed(server, player, task, operation)) {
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

    static int receipts(CommandContext<CommandSourceStack> context) {
        return receipts(context, null);
    }

    static int receipts(CommandContext<CommandSourceStack> context, UUID after) {
        var source = context.getSource();
        if (!net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS).test(source)) return 0;
        try {
            var page = journal(source.getServer()).page(after);
            var open = page.entries();
            for (var entry : open) {
                var r = entry.request();
                source.sendSuccess(() -> Component.literal(entry.stage() + " " + r.operation()
                        + " player=" + (r.player() == null ? "provider" : r.player()) + " team=" + r.team()
                        + " quest=" + Long.toHexString(r.quest()) + " task=" + Long.toHexString(r.task())
                        + " offer=" + r.amount() + " " + r.item().substring(0, Math.min(160, r.item().length())) + " teamBefore=" + r.before()), false);
            }
            source.sendSuccess(() -> Component.literal(page.total() + " open hand-in receipts"
                    + (page.next() == null ? "" : " · Next: /questweft receipts after " + page.next())), false);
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
            if (!net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS).test(source)) return 0;
            var journal = journal(source.getServer());
            var entry = journal.read(operation);
            if (paid && entry != null && entry.pending() && entry.request().item().equals("shared_xp")
                    && !SharedClaims.recorded(source.getServer(), entry.request())) {
                source.sendFailure(Component.literal("Verify the XP ledger and restore the original FTB claim before settling."));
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

package dev.nstut.questweft;

import com.mojang.brigadier.context.CommandContext;
import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.nstut.questweft.mixin.PlayerSave;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.nbt.NbtAccounter;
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
    private static boolean checkpoint(MinecraftServer server, ServerPlayer player, ProcessingTask task, UUID operation) throws IOException {
        player.getPersistentData().putUUID(LAST, operation);
        player.getPersistentData().putString(TERMS, task.paymentTerms());
        ((PlayerSave) server.getPlayerList()).questweft$save(player);
        return confirmed(server, player, task, operation);
    }

    private static boolean confirmed(MinecraftServer server, ServerPlayer player, ProcessingTask task, UUID operation)
            throws IOException {
        var file = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getUUID() + ".dat");
        var saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("NeoForgeData");
        return saved.hasUUID(LAST) && operation.equals(saved.getUUID(LAST))
                && task.paymentTerms().equals(saved.getString(TERMS));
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
            if (!journal.begin(request)) return false;
            if (!debit.getAsBoolean()) {
                journal.advance(operation, PENDING, VOID);
                return false;
            }
            removed = true;
            if (player != null && !checkpoint(server, player, task, operation))
                throw new IOException("Player save did not confirm debit");
            if (!journal.advance(operation, PENDING, DEBITED)) throw new IOException("Unexpected debit state");
            credit.run();
            credited = true;
            if (!journal.advance(operation, DEBITED, CREDITED)) throw new IOException("Unexpected credit state");
            // Providers cannot prove durable removal via BooleanSupplier. Preserve their receipts.
            if (player != null) settle(server, player, team, task, request);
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

    private static void settle(MinecraftServer server, ServerPlayer player, TeamData team, ProcessingTask task,
                               HandInJournal.Request request) throws IOException {
        UUID operation = request.operation();
        team.saveIfChanged();
        var file = server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA).resolve(team.getTeamId() + ".snbt");
        var saved = SNBT.read(file);
        long expected = task.personal() ? Math.max(request.before(), task.personalProgress(player))
                : request.before() + request.amount();
        boolean autoClaim = expected == task.getMaxProgress() && task.getQuest().getRewards().stream()
                .anyMatch(r -> r.getAutoClaimType() != dev.ftb.mods.ftbquests.quest.reward.RewardAutoClaim.DISABLED);
        if (!autoClaim && saved != null && team.getProgress(task) == expected
                && saved.getCompound("task_progress").getLong(task.getCodeString()) == expected)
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
                    && ServerQuestFile.INSTANCE.getTask(r.task()) instanceof ProcessingTask task
                    && task.getQuest().getId() == r.quest() && team.getProgress(task) == r.before()
                    && confirmed(server, player, task, operation)
                    && task.restoreMilestone(player, team, journal, r)) {
                settle(server, player, team, task, r);
                player.sendSystemMessage(Component.literal("Restored the previous hand-in without another payment."));
            } else review(player, operation);
            return true;
        } catch (IOException failure) {
            review(player, operation);
            LOG.error("Could not recover hand-in {}", operation, failure);
            return true;
        }
    }

    private static void review(ServerPlayer player, UUID operation) {
        LOG.warn("Hand-in {} needs operator review", operation);
        if (player != null) player.sendSystemMessage(Component.literal(
                "Do not retry payment. Ask an operator to review hand-in " + operation));
    }

    static int receipts(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        if (!source.hasPermission(2)) return 0;
        try {
            var open = journal(source.getServer()).open();
            for (var entry : open) {
                var r = entry.request();
                source.sendSuccess(() -> Component.literal(entry.stage() + " " + r.operation()
                        + " player=" + (r.player() == null ? "provider" : r.player()) + " team=" + r.team()
                        + " quest=" + Long.toHexString(r.quest()) + " task=" + Long.toHexString(r.task())
                        + " offer=" + r.amount() + " " + r.item() + " teamBefore=" + r.before()), false);
            }
            source.sendSuccess(() -> Component.literal(open.size() + " open hand-in receipts"), false);
            return open.size();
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
            if (journal(source.getServer()).resolve(operation, source.hasPermission(2), paid)) {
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

package dev.nstut.questweft;

import com.mojang.brigadier.context.CommandContext;
import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.RewardAutoClaim;
import net.minecraft.server.management.PlayerList;
import net.minecraft.command.CommandSource;
import net.minecraft.command.arguments.UUIDArgument;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.world.storage.FolderName;

import java.io.IOException;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static dev.nstut.questweft.HandInJournal.Stage.*;

final class HandIns {
    private static final String EXPECTED = "questweft:expected_xp";
    private static final String TERMS = "questweft:last_terms";
    private static final String LAST = "questweft:last_debit";
    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger();

    private static final java.util.Map<MinecraftServer, HandInJournal> JOURNALS = new java.util.WeakHashMap<>();

    private HandIns() {}

    static HandInJournal journal(MinecraftServer server) {
        return JOURNALS.computeIfAbsent(server, s ->
                new HandInJournal(s.getWorldPath(FolderName.ROOT).resolve("questweft/hand-ins")));
    }

    static void prepare(net.minecraftforge.fml.event.server.FMLServerAboutToStartEvent event) {
        long start = System.nanoTime();
        try {
            journal(event.getServer()).prepare();
            LOG.info("Questweft prepared hand-in history before gameplay in {} us", (System.nanoTime() - start) / 1000);
        } catch (IOException failure) {
            LOG.error(failure.getMessage(), failure);
        }
    }

    static void savePlayer(MinecraftServer server, ServerPlayerEntity player) throws IOException {
        try {
            net.minecraftforge.fml.common.ObfuscationReflectionHelper.findMethod(
                    PlayerList.class, "func_72391_b", ServerPlayerEntity.class).invoke(server.getPlayerList(), player);
        } catch (ReflectiveOperationException failure) {
            throw new IOException("Player checkpoint failed", failure);
        }
    }

    // PlayerList and SNBT writes can fail without throwing. Verify the actual snapshots.
    private static boolean checkpoint(MinecraftServer server, ServerPlayerEntity player, ProcessingTask task, UUID operation, long expectedXp) throws IOException {
        player.getPersistentData().putLong(EXPECTED, expectedXp >= 0 && player.totalExperience != expectedXp ? Long.MAX_VALUE : expectedXp);
        player.getPersistentData().putUUID(LAST, operation);
        player.getPersistentData().putString(TERMS, task.paymentTerms());
        savePlayer(server, player);
        if (server.isSingleplayerOwner(player.getGameProfile())) server.saveAllChunks(true, true, true);
        return confirmed(server, player, task, operation);
    }

    private static boolean confirmed(MinecraftServer server, ServerPlayerEntity player, ProcessingTask task, UUID operation)
            throws IOException {
        CompoundNBT snapshot = playerSnapshot(server, player);
        CompoundNBT saved = snapshot.getCompound("ForgeData");
        if (saved.contains(EXPECTED) && saved.getLong(EXPECTED) >= 0
                && (!snapshot.contains("XpTotal") || snapshot.getInt("XpTotal") != saved.getLong(EXPECTED)
                || player.totalExperience != saved.getLong(EXPECTED))) return false;
        return saved.hasUUID(LAST) && operation.equals(saved.getUUID(LAST))
                && task.paymentTerms().equals(saved.getString(TERMS));
    }

    static CompoundNBT playerSnapshot(MinecraftServer server, ServerPlayerEntity player) throws IOException {
        return readPlayer(server.getWorldPath(FolderName.ROOT), player.getUUID(),
                server.isSingleplayerOwner(player.getGameProfile()));
    }

    static CompoundNBT readPlayer(java.nio.file.Path root, UUID id, boolean host) throws IOException {
        if (host) {
            CompoundNBT data = CompressedStreamTools.readCompressed(root.resolve("level.dat").toFile());
            return data.getCompound("Data").getCompound("Player");
        }
        return CompressedStreamTools.readCompressed(root.resolve("playerdata").resolve(id + ".dat").toFile());
    }

    // Legacy FTB records a shared claim before granting XP. Never reset that claim while
    // its player save or XP delta is uncertain, even if the order otherwise looks paid.
    private static boolean payoutClear(HandInJournal journal, TeamData team, ProcessingTask task,
                                       ServerPlayerEntity player) throws IOException {
        for (Reward reward : task.quest.rewards) {
            UUID conflict = journal.conflict(reward.id, team.uuid, player == null ? null : player.getUUID());
            if (conflict != null) {
                review(player, conflict);
                return false;
            }
        }
        return true;
    }

    // Called only on the server thread inside the existing reentrancy guard.
    static boolean submit(MinecraftServer server, ServerPlayerEntity player, TeamData team, ProcessingTask task,
                          UUID operation, String item, int amount, BooleanSupplier debit, Runnable credit) {
        HandInJournal journal = journal(server);
        HandInJournal.Request request = new HandInJournal.Request(operation, player == null ? null : player.getUUID(),
                team.uuid, task.quest.id, task.id, item, amount, task.renewing(team) ? 0 : team.getProgress(task));
        boolean removed = false, credited = false;
        try {
            UUID conflict = journal.conflict(request);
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
            Automatic automatic;
            try (Automatic active = new Automatic(team, task)) {
                automatic = active;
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

    // Only durable native team XP claims in this payment's completion callback count.
    private static final ThreadLocal<Automatic> ACTIVE = new ThreadLocal<>();

    private static final class Automatic implements AutoCloseable {
        private final Automatic parent = ACTIVE.get();
        private final TeamData team;
        private final java.util.Set<Reward> outstanding = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<Reward, Boolean>());

        Automatic(TeamData team, ProcessingTask task) {
            this.team = team;
            // A renewal resets previous claims inside credit. Keep every enabled reward
            // under review unless that exact reward is verified during this callback.
            if (task.renewing(team) || !team.isCompleted(task.quest) && team.getProgress(task) < task.getMaxProgress()) {
                for (Reward reward : task.quest.rewards) {
                    if (reward.getAutoClaimType() != RewardAutoClaim.DISABLED) outstanding.add(reward);
                }
            }
            ACTIVE.set(this);
        }

        @Override public void close() {
            if (parent == null) ACTIVE.remove();
            else ACTIVE.set(parent);
        }
    }

    static void verifiedReward(TeamData team, Reward reward) {
        Automatic active = ACTIVE.get();
        if (active != null && active.team == team) active.outstanding.remove(reward);
    }

    private static void settle(MinecraftServer server, ServerPlayerEntity player, TeamData team, ProcessingTask task,
                               HandInJournal.Request request, Automatic automatic) throws IOException {
        UUID operation = request.operation();
        ServerQuestFile.INSTANCE.saveNow();
        java.nio.file.Path file = server.getWorldPath(ServerQuestFile.FTBQUESTS_DATA).resolve(team.uuid + ".snbt");
        CompoundNBT saved = SNBT.read(file);
        long expected = task.personal() ? Math.max(request.before(), task.personalProgress(player))
                : request.before() + request.amount();
        boolean autoClaim = !automatic.outstanding.isEmpty() && request.before() < expected && expected == task.getMaxProgress()
                && team.isCompleted(task.quest);
        if (!autoClaim && saved != null && team.getProgress(task) == expected
                && saved.getCompound("task_progress").getLong(task.getCodeString()) == expected)
            journal(server).resolve(operation, true, true);
        else review(player, operation);
    }

    // A saved player marker with PENDING proves removal and that credit has never started.
    // DEBITED is already ambiguous: setProgress can invoke external hooks before returning.
    static boolean resume(MinecraftServer server, ServerPlayerEntity player, TeamData team, UUID operation) {
        HandInJournal journal = journal(server);
        try {
            HandInJournal.Entry entry = journal.recovery(operation);
            if (entry == null) return false;
            HandInJournal.Request r = entry.request();
            if (!player.getUUID().equals(r.player()) || !entry.pending()) return true;
            Object target = ServerQuestFile.INSTANCE.getTask(r.task());
            ProcessingTask task = target instanceof ProcessingTask ? (ProcessingTask) target : null;
            if (entry.stage() == PENDING && team.uuid.equals(r.team())
                    && task != null
                    && task.quest.id == r.quest() && (team.getProgress(task) == r.before() || r.before() == 0 && task.renewing(team))
                    && payoutClear(journal, team, task, player) && confirmed(server, player, task, operation)) {
                Automatic automatic;
                try (Automatic active = new Automatic(team, task)) {
                    automatic = active;
                    if (!task.restoreMilestone(player, team, journal, r)) {
                        review(player, operation);
                        return true;
                    }
                }
                settle(server, player, team, task, r, automatic);
                player.displayClientMessage(new StringTextComponent("Restored the previous hand-in without another payment."), false);
            } else review(player, operation);
            return true;
        } catch (IOException failure) {
            review(player, operation);
            LOG.error("Could not recover hand-in {}", operation, failure);
            return true;
        }
    }

    static void review(ServerPlayerEntity player, UUID operation) {
        LOG.warn("Hand-in {} needs operator review", operation);
        if (player != null) player.displayClientMessage(new StringTextComponent(
                "Do not retry payment. Ask an operator to review hand-in " + operation), false);
    }

    static int receipts(CommandContext<CommandSource> context, UUID after) {
        CommandSource source = context.getSource();
        if (!source.hasPermission(2)) return 0;
        try {
            HandInJournal.Page page = journal(source.getServer()).page(after);
            for (HandInJournal.Entry entry : page.rows) {
                HandInJournal.Request r = entry.request();
                source.sendSuccess(new StringTextComponent(entry.stage() + " " + r.operation()
                        + " player=" + (r.player() == null ? "provider" : r.player()) + " team=" + r.team()
                        + " quest=" + Long.toHexString(r.quest()) + " task=" + Long.toHexString(r.task())
                        + " offer=" + r.amount() + " " + r.item() + " teamBefore=" + r.before()), false);
            }
            source.sendSuccess(new StringTextComponent(page.total + " open hand-in receipts"
                    + (page.next == null ? "" : ". Next page /questweft receipts after " + page.next)), false);
            return page.rows.size();
        } catch (IOException failure) {
            LOG.error("Could not list hand-ins", failure);
            source.sendFailure(new StringTextComponent("Could not read receipts. Check the server log."));
            return 0;
        }
    }

    static int resolve(CommandContext<CommandSource> context, boolean paid) {
        CommandSource source = context.getSource();
        UUID operation = UUIDArgument.getUuid(context, "operation");
        try {
            if (!source.hasPermission(2)) return 0;
            HandInJournal journal = journal(source.getServer());
            HandInJournal.Entry entry = journal.read(operation);
            if (paid && entry != null && entry.pending() && entry.request().item().equals("shared_xp")
                    && !SharedClaims.recorded(source.getServer(), entry.request())) {
                source.sendFailure(new StringTextComponent("Verify the XP ledger and restore the original FTB claim before settling."));
                return 0;
            }
            if (journal.resolve(operation, true, paid)) {
                source.sendSuccess(new StringTextComponent("Recorded " + operation + " as " + (paid ? SETTLED : VOID)
                        + ". Inventory, progress and payouts unchanged."), true);
                return 1;
            }
            source.sendFailure(new StringTextComponent("No open receipt for this operation."));
        } catch (IOException failure) {
            LOG.error("Could not resolve hand-in {}", operation, failure);
            source.sendFailure(new StringTextComponent("Could not save resolution. Check the server log."));
        }
        return 0;
    }
}

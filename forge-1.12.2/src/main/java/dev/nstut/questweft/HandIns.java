package dev.nstut.questweft;

import com.feed_the_beast.ftblib.events.team.ForgeTeamSavedEvent;
import com.feed_the_beast.ftblib.lib.util.NBTUtils;
import com.feed_the_beast.ftbquests.quest.QuestData;
import com.feed_the_beast.ftbquests.quest.ServerQuestFile;
import com.feed_the_beast.ftbquests.quest.reward.Reward;
import com.feed_the_beast.ftbquests.quest.reward.RewardAutoClaim;
import com.feed_the_beast.ftbquests.util.ServerQuestData;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.storage.ThreadedFileIOBase;
import org.apache.logging.log4j.LogManager;

import java.io.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static dev.nstut.questweft.HandInJournal.Stage.*;

final class HandIns {
    private static final String EXPECTED = "questweft:expected_xp";
    private static final String TERMS = "questweft:last_terms";
    private static final String LAST = "questweft:last_debit";
    static final org.apache.logging.log4j.Logger LOG = LogManager.getLogger("Questweft");
    private static final Map<MinecraftServer, HandInJournal> JOURNALS = new WeakHashMap<>();

    private HandIns() {}

    // Keep the command result separate from the debit callback's boolean contract.
    // A review message already describes an uncertain outcome and includes its UUID.
    enum Outcome { PAID, REFUSED, REVIEW }
    private static final ThreadLocal<Set<UUID>> REVIEWS = new ThreadLocal<>();

    static Outcome command(UUID payer, BooleanSupplier payment) {
        Set<UUID> previous = REVIEWS.get();
        Set<UUID> reviews = new HashSet<>();
        REVIEWS.set(reviews);
        try {
            boolean paid = payment.getAsBoolean();
            return reviews.contains(payer) ? Outcome.REVIEW : paid ? Outcome.PAID : Outcome.REFUSED;
        } finally {
            if (previous == null) REVIEWS.remove();
            else REVIEWS.set(previous);
        }
    }

    private static Path root(MinecraftServer server) {
        return server.getWorld(0).getSaveHandler().getWorldDirectory().toPath();
    }

    static HandInJournal journal(MinecraftServer server) {
        return JOURNALS.computeIfAbsent(server, s -> new HandInJournal(root(s).resolve("questweft/hand-ins")));
    }

    static void load(net.minecraft.world.WorldServer world) {
        JOURNALS.computeIfAbsent(world.getMinecraftServer(), server -> new HandInJournal(
                world.getSaveHandler().getWorldDirectory().toPath().resolve("questweft/hand-ins"))).start();
    }

    static void unload(MinecraftServer server) {
        HandInJournal journal = JOURNALS.remove(server);
        if (journal != null) journal.stop();
    }

    // Legacy FTB uses a short team UID. Bind the textual team ID separately in the player marker.
    static UUID teamId(QuestData team) {
        return new UUID(0, Short.toUnsignedInt(team.getTeamUID()));
    }

    static void savePlayer(MinecraftServer server, EntityPlayerMP player) {
        if (host(server, player)) {
            server.getPlayerList().saveAllPlayerData();
            server.saveAllWorlds(true);
        } else {
            server.getWorld(0).getSaveHandler().getPlayerNBTManager().writePlayerData(player);
        }
    }

    private static boolean host(MinecraftServer server, EntityPlayerMP player) {
        return server.isSinglePlayer() && player.getName().equals(server.getServerOwner());
    }

    static NBTTagCompound playerSnapshot(MinecraftServer server, EntityPlayerMP player) throws IOException {
        boolean owner = host(server, player);
        Path path = root(server).resolve(owner ? "level.dat" : "playerdata/" + player.getUniqueID() + ".dat");
        try (InputStream in = new FileInputStream(path.toFile())) {
            NBTTagCompound saved = CompressedStreamTools.readCompressed(in);
            return owner ? saved.getCompoundTag("Data").getCompoundTag("Player") : saved;
        }
    }

    static NBTTagCompound saveTeam(QuestData data) throws IOException {
        ServerQuestData team = (ServerQuestData) data;
        ServerQuestData.onTeamSaved(new ForgeTeamSavedEvent(team.team));
        // FTBLib 5.4.7.2 queues its entire write as one IO callback. Wait for a
        // marker behind that callback, without waiting for all chunk IO to drain.
        CountDownLatch checkpoint = new CountDownLatch(1);
        ThreadedFileIOBase.getThreadedIOInstance().queueIO(() -> {
            checkpoint.countDown();
            return false;
        });
        try {
            if (!checkpoint.await(5, TimeUnit.SECONDS)) throw new IOException("FTB team checkpoint timed out");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("FTB team checkpoint interrupted", interrupted);
        }
        NBTTagCompound saved = NBTUtils.readNBT(team.team.getDataFile("ftbquests"));
        if (saved == null) throw new IOException("FTB team checkpoint missing");
        return saved;
    }

    private static boolean confirmed(MinecraftServer server, EntityPlayerMP player, QuestData team,
                                     ProcessingTask task, UUID operation) throws IOException {
        NBTTagCompound snapshot = playerSnapshot(server, player);
        NBTTagCompound saved = snapshot.getCompoundTag("ForgeData");
        if (!saved.hasKey(EXPECTED) || saved.getLong(EXPECTED) >= 0
                && (!snapshot.hasKey("XpTotal") || snapshot.getInteger("XpTotal") != saved.getLong(EXPECTED)
                || player.experienceTotal != saved.getLong(EXPECTED))) return false;
        return operation.toString().equals(saved.getString(LAST))
                && task.paymentTerms(team).equals(saved.getString(TERMS));
    }

    static boolean submit(MinecraftServer server, EntityPlayerMP player, QuestData team, ProcessingTask task,
                          UUID operation, String item, int amount, BooleanSupplier debit, Runnable credit) {
        // Check every effective reward before reserving a receipt or invoking any
        // debit, even on partial offers and automation without a player.
        String problem = SharedClaims.payoutProblem(task.quest);
        if (!problem.isEmpty()) {
            if (player != null) player.sendMessage(new TextComponentString(problem));
            return false;
        }
        // A command may outlive the caller's membership or the original team.
        if (player != null && com.feed_the_beast.ftbquests.quest.ServerQuestFile.INSTANCE.getData(player) != team)
            return false;
        HandInJournal journal = journal(server);
        HandInJournal.Request request = new HandInJournal.Request(operation, player == null ? null : player.getUniqueID(),
                teamId(team), task.quest.id, task.id, item, amount, team.getTaskData(task).progress);
        boolean removed = false, credited = false;
        try {
            UUID conflict = journal.conflict(request);
            if (conflict != null) {
                review(player, conflict);
                return false;
            }
            if (!journal.begin(request)) return false;
            int approved = player == null ? 0 : task.payout(player, amount);
            long expectedXp = approved > 0 ? (long) player.experienceTotal + approved : -1;
            String terms = task.paymentTerms(team);
            if (!debit.getAsBoolean()) {
                journal.advance(operation, PENDING, VOID);
                return false;
            }
            removed = true;
            if (player != null) {
                NBTTagCompound tag = player.getEntityData();
                tag.setLong(EXPECTED, expectedXp >= 0 && player.experienceTotal != expectedXp ? Long.MAX_VALUE : expectedXp);
                tag.setString(LAST, operation.toString());
                tag.setString(TERMS, terms);
                savePlayer(server, player);
                if (!confirmed(server, player, team, task, operation)) throw new IOException("Unconfirmed player save");
            }
            if (!journal.advance(operation, PENDING, DEBITED)) throw new IOException("Unexpected debit state");
            Automatic automatic = new Automatic(team, task, player);
            try (Automatic ignored = automatic) { credit.run(); }
            credited = true;
            if (!journal.advance(operation, DEBITED, CREDITED)) throw new IOException("Unexpected credit state");
            if (player != null) settle(server, player, team, task, request, automatic);
            return true;
        } catch (HandInJournal.Preparing loading) {
            if (player != null) player.sendMessage(new TextComponentString(loading.getMessage()));
            return false;
        } catch (IOException failure) {
            review(player, journal.failureOperation() == null ? operation : journal.failureOperation());
            LOG.error("Check hand-in {} before trying another offer", operation, failure);
            if (player == null && removed && !credited) throw new UncheckedIOException("Unconfirmed payment " + operation, failure);
            return credited;
        } catch (RuntimeException failure) {
            review(player, operation);
            throw failure;
        }
    }

    // Only grants proven inside this exact synchronous completion callback count.
    private static final ThreadLocal<Automatic> ACTIVE = new ThreadLocal<>();
    private static final class Automatic implements AutoCloseable {
        final Automatic parent = ACTIVE.get();
        final QuestData team;
        boolean verified;
        final Set<Integer> outstanding = new HashSet<>();

        Automatic(QuestData team, ProcessingTask task, EntityPlayerMP player) {
            this.team = team;
            if (!task.quest.isComplete(team) && team.getTaskData(task).progress < task.getMaxProgress()) {
                for (Reward reward : task.quest.rewards) {
                    if (reward.getAutoClaimType() == RewardAutoClaim.DISABLED) continue;
                    if (player == null || !reward.isTeamReward() || !team.isRewardClaimed(player.getUniqueID(), reward))
                        outstanding.add(reward.id);
                }
            }
            ACTIVE.set(this);
        }

        @Override public void close() {
            if (parent == null) ACTIVE.remove();
            else ACTIVE.set(parent);
        }
    }

    static void verifiedReward(QuestData team, int reward) {
        Automatic automatic = ACTIVE.get();
        if (automatic != null && automatic.team == team && automatic.outstanding.remove(reward))
            automatic.verified = true;
    }

    private static void settle(MinecraftServer server, EntityPlayerMP player, QuestData team, ProcessingTask task,
                               HandInJournal.Request request, Automatic automatic) throws IOException {
        NBTTagCompound saved = saveTeam(team);
        long expected = task.personal() ? Math.max(request.before(), task.personalProgress(player))
                : request.before() + request.amount();
        boolean autoClaim = !automatic.outstanding.isEmpty() && request.before() < expected && expected == task.getMaxProgress()
                && task.quest.isComplete(team);
        // The final shared automatic XP claim resets repeatable quests synchronously.
        // Only SharedClaims can attest that the exact grant and reset are both durable.
        boolean reset = task.quest.canRepeat && !task.personal() && automatic.verified
                && automatic.outstanding.isEmpty() && expected == task.getMaxProgress()
                && team.getTaskData(task).progress == 0 && saved.hasKey("Tasks", 10)
                && !saved.getCompoundTag("Tasks").hasKey(task.getCodeString());
        if (reset || !autoClaim && team.getTaskData(task).progress == expected
                && saved.getCompoundTag("Tasks").getLong(task.getCodeString()) == expected)
            journal(server).resolve(request.operation(), true, true);
        else review(player, request.operation());
    }

    static UUID operation(String[] args, int index) throws CommandException {
        if (args.length == index) return UUID.randomUUID();
        try {
            UUID operation = UUID.fromString(args[index]);
            if (operation.toString().equalsIgnoreCase(args[index])) return operation;
        } catch (IllegalArgumentException malformed) {
            // A typo must never fall back to a new payment.
        }
        throw new CommandException("Expected a complete operation UUID");
    }

    static boolean resume(MinecraftServer server, EntityPlayerMP player, QuestData team, UUID operation) {
        player.sendMessage(new TextComponentString("Hand-in " + operation));
        HandInJournal journal = journal(server);
        try {
            journal.prepare();
            HandInJournal.Entry entry = journal.read(operation);
            if (entry == null) return false;
            player.sendMessage(new TextComponentString("Existing operation. No new payment attempted."));
            HandInJournal.Request request = entry.request();
            if (!player.getUniqueID().equals(request.player()) || !entry.pending()) return true;
            Object candidate = ServerQuestFile.INSTANCE.getTask((int) request.task());
            if (entry.stage() == PENDING && teamId(team).equals(request.team()) && candidate instanceof ProcessingTask) {
                ProcessingTask task = (ProcessingTask) candidate;
                if (task.quest.id == request.quest() && confirmed(server, player, team, task, operation)) {
                    Automatic automatic = new Automatic(team, task, player);
                    boolean restored;
                    try (Automatic ignored = automatic) {
                        restored = task.restoreMilestone(player, team, journal, request);
                    }
                    if (restored) {
                        settle(server, player, team, task, request, automatic);
                        player.sendMessage(new TextComponentString("Restored the previous hand-in without another payment."));
                        return true;
                    }
                }
            }
            review(player, operation);
        } catch (HandInJournal.Preparing loading) {
            player.sendMessage(new TextComponentString(loading.getMessage()));
        } catch (IOException failure) {
            review(player, journal.failureOperation() == null ? operation : journal.failureOperation());
            LOG.error("Could not recover hand-in {}", operation, failure);
        }
        return true;
    }

    static void review(EntityPlayerMP player, UUID operation) {
        if (player != null && REVIEWS.get() != null) REVIEWS.get().add(player.getUniqueID());
        LOG.warn("Hand-in {} needs operator review", operation);
        if (player != null) player.sendMessage(new TextComponentString(
                "Do not retry payment. Ask an operator to review hand-in " + operation));
    }

    static void receipts(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (!sender.canUseCommand(2, "questweft")) throw new CommandException("commands.generic.permission");
        try {
            HandInJournal journal = journal(server);
            if (args.length == 1 || args.length == 2) {
                UUID cursor = args.length == 1 ? null : operation(args, 1);
                List<HandInJournal.Entry> open = journal.after(cursor, 21);
                for (HandInJournal.Entry entry : open.subList(0, Math.min(20, open.size()))) {
                    HandInJournal.Request r = entry.request();
                    sender.sendMessage(new TextComponentString(entry.stage() + " " + r.operation()
                            + " player=" + (r.player() == null ? "provider" : r.player()) + " teamUID=" + (short) r.team().getLeastSignificantBits()
                            + " quest=" + Integer.toHexString((int) r.quest()) + " task=" + Integer.toHexString((int) r.task())
                            + " offer=" + r.amount() + " " + r.item() + " before=" + r.before()));
                }
                sender.sendMessage(new TextComponentString(journal.openCount() + " open hand-in receipts"));
                if (open.size() > 20) sender.sendMessage(new TextComponentString(
                        "Next page: /questweft receipts " + open.get(19).request().operation()));
                return;
            }
            if (args.length != 3 || !("settled".equals(args[2]) || "void".equals(args[2])))
                throw new CommandException("/questweft receipts <uuid> <settled|void>");
            UUID operation = operation(args, 1);
            boolean paid = "settled".equals(args[2]);
            HandInJournal.Entry entry = journal.read(operation);
            if (paid && entry != null && entry.pending() && entry.request().item().equals("shared_xp")
                    && !SharedClaims.recorded(entry.request()))
                throw new CommandException("Verify XP and restore the FTB claim or repeat reset first.");
            if (!journal.resolve(operation, true, paid)) throw new CommandException("No open receipt for this operation.");
            sender.sendMessage(new TextComponentString("Recorded " + operation + " as " + (paid ? SETTLED : VOID)
                    + ". Inventory, progress and payouts unchanged."));
        } catch (HandInJournal.Preparing loading) {
            throw new CommandException(loading.getMessage());
        } catch (IOException failure) {
            LOG.error("Could not access receipts", failure);
            throw new CommandException("Check the server log before trying again.");
        }
    }
}

package dev.nstut.questweft;

import dev.nstut.questweft.HandInJournal.Entry;
import dev.nstut.questweft.HandInJournal.Request;
import static dev.nstut.questweft.HandInJournal.Stage.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;

/** Three JVMs share only the production journal. No simulation of Minecraft saves or rewards. */
public final class HandInReplay {
    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private static final UUID PLAYER = id("OfflinePlayer:WeftA");
    private static final UUID TEAM = id("Party");
    private static final UUID OTHER = id("OfflinePlayer:WeftB");

    private static Request order(String name, UUID player, long task) {
        return new Request(id(name), player, TEAM, 0x71a010L, task, "minecraft:bread", 3, 2L);
    }

    private static final Request PROVIDER = order("provider", null, 0x71a011L);
    private static final Request DEBIT = order("debit", PLAYER, 0x71a012L);
    private static final Request CREDIT = order("credit", PLAYER, 0x71a013L);
    private static final Request REFUSED = order("refused", PLAYER, 0x71a014L);

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void conflicts(HandInJournal journal) throws IOException {
        for (var request : Set.of(PROVIDER, DEBIT, CREDIT)) {
            var retry = order("retry", OTHER, request.task());
            check(request.operation().equals(journal.conflict(retry)), "wrong conflict for " + request);
            check(!journal.begin(retry), "team retried an uncertain payment");
            if (request.player() != null) {
                var moved = new Request(id("moved"), request.player(), OTHER, request.quest(), request.task(),
                        request.item(), request.amount(), 0);
                check(!journal.begin(moved), "payer retried after changing team");
            }
        }
    }

    private static void interrupt(HandInJournal journal) throws IOException {
        for (var request : Set.of(PROVIDER, DEBIT, CREDIT, REFUSED)) {
            check(journal.begin(request), "first offer refused");
            check(!journal.begin(request), "same-process replay");
            check(!journal.advance(request.operation(), PENDING, CREDITED), "credit skipped debit");
        }
        check(journal.advance(REFUSED.operation(), PENDING, VOID), "refusal");
        check(journal.advance(DEBIT.operation(), PENDING, DEBITED), "debit");
        check(journal.advance(CREDIT.operation(), PENDING, DEBITED), "second debit");
        check(journal.advance(CREDIT.operation(), DEBITED, CREDITED), "credit");
        conflicts(journal);
        Runtime.getRuntime().halt(71);
    }

    private static void reconcile(HandInJournal journal) throws IOException {
        conflicts(journal);
        var expected = Set.of(new Entry(PROVIDER, PENDING), new Entry(DEBIT, DEBITED), new Entry(CREDIT, CREDITED));
        var open = journal.open();
        check(open.size() == expected.size() && Set.copyOf(open).equals(expected), "missing or changed receipt");
        for (var entry : open) {
            var request = entry.request();
            var op = request.operation();
            check(!journal.begin(request), "replayed after restart");
            check(!journal.begin(new Request(op, PLAYER, OTHER, 8, 9, "minecraft:stone", 1, 0)), "changed team reused ID");
            check(!journal.resolve(op, false, true) && !journal.resolve(op, false, false), "unauthorized resolution");
            check(entry.equals(journal.read(op)), "denied operation changed receipt");
            check(journal.resolve(op, true, entry.stage() != PENDING), "operator resolution refused");
        }
    }

    private static void verify(HandInJournal journal) throws IOException {
        check(journal.open().isEmpty(), "closed receipts resurfaced");
        for (var request : Set.of(PROVIDER, DEBIT, CREDIT, REFUSED)) {
            var op = request.operation();
            check(!journal.begin(request), "settled ID reused");
            check(!journal.resolve(op, true, true) && !journal.resolve(op, true, false), "resolved twice");
            var expected = request.equals(PROVIDER) || request.equals(REFUSED) ? VOID : SETTLED;
            check(new Entry(request, expected).equals(journal.read(op)), "terminal state changed");
        }
        check(journal.begin(order("new", PLAYER, CREDIT.task())), "fresh payment blocked");
        check(journal.resolve(id("new"), true, false), "fresh payment unresolved before damage test");
        var next = order("next", null, PROVIDER.task());
        check(journal.begin(next) && journal.advance(next.operation(), PENDING, DEBITED)
                && journal.advance(next.operation(), DEBITED, CREDITED), "fresh provider blocked");
        check(journal.begin(order("partial", null, PROVIDER.task())), "confirmed provider blocked next installment");
    }

    private static void damage(Path directory, HandInJournal journal) throws IOException {
        var file = directory.resolve(CREDIT.operation() + ".receipt");
        byte[] original = Files.readAllBytes(file);
        byte[] badChecksum = original.clone();
        badChecksum[badChecksum.length - 1] ^= 1;
        var swapped = Files.readAllBytes(directory.resolve(DEBIT.operation() + ".receipt"));
        for (byte[] bad : new byte[][] { new byte[0], badChecksum, swapped }) {
            Files.write(file, bad);
            var restarted = new HandInJournal(directory);
            check(restarted.conflict(CREDIT).equals(CREDIT.operation()), "missing damaged scope fence");
            check(restarted.conflict(CREDIT.task(), OTHER, PLAYER).equals(CREDIT.operation()), "payer not fenced");
            check(restarted.conflict(CREDIT.task(), TEAM, OTHER).equals(CREDIT.operation()), "team not fenced");
            for (int i = 0; i < 1000; ++i)
                check(restarted.conflict(0x999L, TEAM, PLAYER) == null, "unrelated reward blocked");
            try {
                journal.begin(CREDIT);
                throw new AssertionError("damaged receipt treated as valid or absent");
            } catch (IOException expected) {
                check(Arrays.equals(bad, Files.readAllBytes(file)), "damaged evidence overwritten");
            }
        }
        var guard = directory.resolve(CREDIT.operation() + ".guard");
        byte[] proof = Files.readAllBytes(guard);
        Files.delete(file);
        var orphan = new HandInJournal(directory);
        check(CREDIT.operation().equals(orphan.conflict(CREDIT)), "missing receipt lost team fence");
        check(CREDIT.operation().equals(orphan.conflict(CREDIT.task(), OTHER, PLAYER)), "orphan lost payer fence");
        check(orphan.conflict(0x999L, TEAM, PLAYER) == null, "orphan blocked unrelated task");
        check(orphan.open().contains(new Entry(CREDIT, DAMAGED)), "no damaged receipt warning");
        check(!orphan.begin(order("different", PLAYER, CREDIT.task())), "orphan accepted new operation");
        try {
            orphan.begin(new Request(CREDIT.operation(), OTHER, OTHER, 1L, 2L, "other", 1, 0));
            throw new AssertionError("orphan operation reused");
        } catch (IOException expected) {
            check(Files.notExists(file) && Arrays.equals(proof, Files.readAllBytes(guard)), "guard replaced");
        }
        System.out.println("Orphan guard blocked same operation, team and payer, unrelated reward allowed");
    }

    public static void main(String[] args) throws IOException {
        var directory = Path.of(args[0]);
        var journal = new HandInJournal(directory);
        switch (args[1]) {
            case "interrupt" -> interrupt(journal);
            case "reconcile" -> reconcile(journal);
            case "verify" -> {
                verify(journal);
                damage(directory, journal);
            }
            default -> throw new IllegalArgumentException(args[1]);
        }
        System.out.println("Hand-in journal " + args[1] + " passed");
    }
}

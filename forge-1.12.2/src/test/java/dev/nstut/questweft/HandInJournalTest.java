package dev.nstut.questweft;

import dev.nstut.questweft.HandInJournal.Entry;
import dev.nstut.questweft.HandInJournal.Request;
import dev.nstut.questweft.HandInJournal.Stage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static dev.nstut.questweft.HandInJournal.Stage.*;
import static org.junit.Assert.*;

/** A real process boundary for the journal only. Inventory and rewards require a server run. */
public class HandInJournalTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    private static final UUID TEAM = new UUID(0, 65535);
    private static final UUID RIVAL = new UUID(0, 2);
    private static final UUID PAYER = id("OfflinePlayer:WeftA");
    private static final UUID OTHER = id("OfflinePlayer:WeftB");

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private static Request order(String key, UUID player, UUID team, int task) {
        return new Request(id(key), player, team, 77, task, "minecraft:bread", 3, 2);
    }

    public static class InterruptedWriter {
        public static void main(String[] args) throws IOException {
            HandInJournal journal = new HandInJournal(Paths.get(args[0]));
            if (!journal.begin(order("provider", null, TEAM, 1))
                    || !journal.begin(order("removed", PAYER, TEAM, 2))
                    || !journal.advance(id("removed"), PENDING, DEBITED)
                    || !journal.begin(order("credited", PAYER, TEAM, 3))
                    || !journal.advance(id("credited"), PENDING, DEBITED)
                    || !journal.advance(id("credited"), DEBITED, CREDITED)) {
                throw new AssertionError("Could not create interrupted hand-ins");
            }
            Runtime.getRuntime().halt(71);
        }
    }

    private static String location(Class<?> type) throws Exception {
        return new File(type.getProtectionDomain().getCodeSource().getLocation().toURI()).getPath();
    }

    @Test public void replayAndTeamChangesCannotBypassAnUncertainDebit() throws Exception {
        Path dir = temp.newFolder().toPath();
        String classpath = location(InterruptedWriter.class) + File.pathSeparator + location(HandInJournal.class);
        Process writer = new ProcessBuilder(new File(System.getProperty("java.home"), "bin/java").getPath(),
                "-Xmx48m", "-cp", classpath, InterruptedWriter.class.getName(), dir.toString()).inheritIO().start();
        try {
            assertTrue(writer.waitFor(30, TimeUnit.SECONDS));
            assertEquals(71, writer.exitValue());
        } finally {
            if (writer.isAlive()) writer.destroyForcibly();
        }
        HandInJournal journal = new HandInJournal(dir);
        assertEquals(3, journal.open().size());
        verifyReceipt(journal, "provider", null, 1, PENDING);
        verifyReceipt(journal, "removed", PAYER, 2, DEBITED);
        verifyReceipt(journal, "credited", PAYER, 3, CREDITED);
        assertNull(journal.conflict(2, RIVAL, OTHER));
        for (Entry entry : journal.open()) {
            UUID op = entry.request().operation();
            assertTrue(journal.resolve(op, true, entry.stage() != PENDING));
            assertNull(journal.conflict(entry.request()));
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            HandInJournal reloaded = new HandInJournal(dir);
            assertTrue(reloaded.open().isEmpty());
            for (String key : new String[]{"provider", "removed", "credited"}) {
                UUID op = id(key);
                assertFalse(reloaded.resolve(op, true, false));
                assertFalse(reloaded.resolve(op, true, true));
                assertFalse(reloaded.begin(order(key, OTHER, RIVAL, 99)));
                assertEquals(key.equals("provider") ? VOID : SETTLED, reloaded.read(op).stage());
            }
        }
        assertTrue(new HandInJournal(dir).begin(order("fresh", PAYER, TEAM, 2)));
    }

    private static void verifyReceipt(HandInJournal journal, String key, UUID player, int task, Stage stage)
            throws IOException {
        UUID op = id(key);
        assertFalse(journal.begin(order(key, player, TEAM, task)));
        assertFalse(journal.begin(order("same-team", OTHER, TEAM, task)));
        if (player != null) assertFalse(journal.begin(order("moved", player, RIVAL, task)));
        assertFalse(journal.resolve(op, false, false));
        assertFalse(journal.resolve(op, false, true));
        Entry entry = journal.read(op);
        assertEquals(stage, entry.stage());
        Request saved = entry.request();
        assertEquals(op, saved.operation());
        assertEquals(player, saved.player());
        assertEquals(TEAM, saved.team());
        assertEquals(77, saved.quest());
        assertEquals(task, saved.task());
        assertEquals("minecraft:bread", saved.item());
        assertEquals(3, saved.amount());
        assertEquals(2, saved.before());
    }

    @Test public void providerMustConfirmDebitBeforeCreditAndCanPayInInstallments() throws IOException {
        Path dir = temp.newFolder().toPath();
        HandInJournal journal = new HandInJournal(dir);
        UUID op = id("provider");
        assertTrue(journal.begin(order("provider", null, TEAM, 1)));
        assertFalse(journal.advance(op, PENDING, CREDITED));
        assertTrue(journal.advance(op, PENDING, DEBITED));
        assertFalse(journal.advance(op, DEBITED, VOID));
        assertFalse(journal.begin(order("second", null, TEAM, 1)));
        assertTrue(journal.advance(op, DEBITED, CREDITED));
        assertFalse(journal.advance(op, DEBITED, CREDITED));
        assertTrue(new HandInJournal(dir).begin(order("second", null, TEAM, 1)));
    }

    @Test public void corruptOrSwappedReceiptsFenceOnlyAffectedPayments() throws IOException {
        Path dir = temp.newFolder().toPath();
        HandInJournal journal = new HandInJournal(dir);
        assertTrue(journal.begin(order("one", PAYER, TEAM, 1)));
        assertTrue(journal.begin(order("two", OTHER, RIVAL, 2)));
        Path file = dir.resolve(id("one") + ".receipt");
        byte[] damaged = Files.readAllBytes(file);
        damaged[damaged.length - 1] ^= 1;
        byte[] swapped = Files.readAllBytes(dir.resolve(id("two") + ".receipt"));
        byte[] guard = Files.readAllBytes(dir.resolve(id("one") + ".guard"));
        int attempt = 0;
        for (byte[] bytes : new byte[][]{new byte[0], damaged, swapped, guard}) {
            Files.write(file, bytes);
            HandInJournal restart = new HandInJournal(dir);
            assertFalse(restart.begin(order("fresh", PAYER, TEAM, 1)));
            assertEquals(id("one"), restart.conflict(1, RIVAL, PAYER));
            assertEquals(id("one"), restart.conflict(1, TEAM, OTHER));
            assertNull(restart.conflict(1, RIVAL, OTHER));
            assertTrue(restart.begin(order("other" + attempt, PAYER, TEAM, 100 + attempt)));
            ++attempt;
            assertEquals(1L, restart.open().stream().filter(e -> e.stage() == DAMAGED && e.request().operation().equals(id("one"))).count());
            assertThrows(IOException.class, () -> restart.begin(order("one", OTHER, RIVAL, 3)));
            assertThrows(IOException.class, () -> restart.advance(id("one"), PENDING, DEBITED));
            assertThrows(IOException.class, () -> restart.resolve(id("one"), true, true));
            assertArrayEquals(bytes, Files.readAllBytes(file));
            assertNull(restart.read(id("fresh")));
        }
    }

    @Test public void orphanGuardNeverAuthorizesReplayOrSettlement() throws IOException {
        Path dir = temp.newFolder().toPath();
        HandInJournal journal = new HandInJournal(dir);
        UUID op = id("one");
        assertTrue(journal.begin(order("one", PAYER, TEAM, 1)));
        assertTrue(journal.resolve(op, true, true));
        Files.delete(dir.resolve(op + ".receipt"));
        HandInJournal restart = new HandInJournal(dir);
        assertEquals(op, restart.conflict(1, TEAM, OTHER));
        assertEquals(op, restart.conflict(1, RIVAL, PAYER));
        assertTrue(restart.begin(order("other", OTHER, RIVAL, 1)));
        assertThrows(IOException.class, () -> restart.read(op));
        assertThrows(IOException.class, () -> restart.begin(order("one", OTHER, RIVAL, 2)));
        assertThrows(IOException.class, () -> restart.resolve(op, true, false));
        assertEquals(1L, restart.open().stream().filter(e -> e.stage() == DAMAGED && e.request().operation().equals(id("one"))).count());
        assertFalse(Files.exists(dir.resolve(op + ".receipt")));
    }

    @Test public void legacyReceiptGetsGuardWithoutChangingSettlement() throws IOException {
        Path dir = temp.newFolder().toPath();
        HandInJournal journal = new HandInJournal(dir);
        UUID op = id("old");
        assertTrue(journal.begin(order("old", PAYER, TEAM, 1)));
        assertTrue(journal.resolve(op, true, true));
        Path guard = dir.resolve(op + ".guard");
        Path receipt = dir.resolve(op + ".receipt");
        Files.delete(guard);
        byte[] original = Files.readAllBytes(receipt);
        HandInJournal restart = new HandInJournal(dir);
        assertNull(restart.conflict(1, TEAM, PAYER));
        assertTrue(Files.exists(guard));
        assertArrayEquals(original, Files.readAllBytes(receipt));
        assertEquals(SETTLED, restart.read(op).stage());
        Files.write(receipt, new byte[0]);
        assertEquals(op, new HandInJournal(dir).conflict(1, TEAM, PAYER));
    }

    @Test public void unidentifiableDamageBlocksEntireIndexUntilRestart() throws IOException {
        Path dir = temp.newFolder().toPath();
        HandInJournal journal = new HandInJournal(dir);
        assertTrue(journal.begin(order("one", PAYER, TEAM, 1)));
        Path receipt = dir.resolve(id("one") + ".receipt");
        Path guard = dir.resolve(id("one") + ".guard");
        byte[] validGuard = Files.readAllBytes(guard);
        Files.write(receipt, new byte[0]);
        Files.write(guard, new byte[0]);
        HandInJournal restart = new HandInJournal(dir);
        IOException failure = assertThrows(IOException.class, () -> restart.conflict(2, RIVAL, OTHER));
        Files.write(guard, validGuard);
        assertSame(failure, assertThrows(IOException.class, () -> restart.begin(order("other", OTHER, RIVAL, 2))));
        assertTrue(new HandInJournal(dir).begin(order("other", OTHER, RIVAL, 2)));
        Files.delete(guard);
        assertThrows(IOException.class, () -> new HandInJournal(dir).conflict(3, RIVAL, OTHER));
    }

    @Test public void startupIndexesOnlyBlockersAndNeverScansHistoryOnClaim() throws IOException {
        Path dir = temp.newFolder().toPath();
        HandInJournal initial = new HandInJournal(dir);
        assertTrue(initial.begin(order("closed", PAYER, TEAM, 1)));
        assertTrue(initial.resolve(id("closed"), true, true));
        assertTrue(initial.begin(order("blocked", PAYER, TEAM, 2)));
        HandInJournal active = new HandInJournal(dir);
        active.prepare();
        assertEquals(1, active.indexedPending());
        assertNull(active.failureOperation());
        // A new invalid filename makes a fresh directory walk fail deterministically.
        // Prepare and conflict must use the already constructed index until restart.
        Path bad = Files.createFile(dir.resolve("invalid.receipt"));
        active.prepare();
        assertEquals(1, active.openCount());
        assertEquals(id("blocked"), active.after(null, 1).get(0).request().operation());
        assertTrue(active.after(id("blocked"), 1).isEmpty());
        assertNull(active.conflict(1, TEAM, PAYER));
        assertNull(active.conflict(2, PAYER, TEAM)); // team/payer domains are distinct
        assertEquals(id("blocked"), active.conflict(2, TEAM, OTHER));
        assertEquals(id("blocked"), active.conflict(2, RIVAL, PAYER));
        assertThrows(IOException.class, () -> new HandInJournal(dir).prepare());
        Files.delete(bad);
        assertTrue(active.resolve(id("blocked"), true, false));
        assertEquals(0, active.indexedPending());
        assertNull(active.conflict(2, TEAM, PAYER));
        assertFalse(active.begin(order("closed", PAYER, TEAM, 1)));
    }

    @Test public void overlappingHistoricalBlockersRemainIndependent() throws IOException {
        Path dir = temp.newFolder().toPath();
        Path other = temp.newFolder().toPath();
        assertTrue(new HandInJournal(dir).begin(order("a", PAYER, TEAM, 2)));
        assertTrue(new HandInJournal(other).begin(order("b", OTHER, TEAM, 2)));
        for (String suffix : new String[]{".receipt", ".guard"})
            Files.copy(other.resolve(id("b") + suffix), dir.resolve(id("b") + suffix));
        HandInJournal active = new HandInJournal(dir);
        active.prepare();
        assertEquals(2, active.indexedPending());
        assertTrue(active.resolve(id("a"), true, true));
        assertEquals(id("b"), active.conflict(2, TEAM, PAYER));
        assertNull(active.conflict(2, RIVAL, PAYER));
        assertEquals(id("b"), active.conflict(2, RIVAL, OTHER));
        assertTrue(active.resolve(id("b"), true, false));
        assertNull(active.conflict(2, TEAM, OTHER));
    }

    @Test public void unguardedTruncationsIdentifyOperationAndRejectAnyClaimUntilRestart() throws IOException {
        Path dir = temp.newFolder().toPath();
        UUID damaged = id("unprotected");
        HandInJournal initial = new HandInJournal(dir);
        assertTrue(initial.begin(order("valid", PAYER, TEAM, 1)));
        assertTrue(initial.begin(order("unprotected", OTHER, RIVAL, 2)));
        Path file = dir.resolve(damaged + ".receipt");
        Path guard = dir.resolve(damaged + ".guard");
        Files.delete(guard);
        byte[] original = Files.readAllBytes(file);
        for (int length : new int[]{0, 7, 8, 30, original.length - 1}) {
            Files.write(file, java.util.Arrays.copyOf(original, length));
            HandInJournal restart = new HandInJournal(dir);
            IOException error = assertThrows(IOException.class, restart::prepare);
            assertTrue(error.getMessage(), error.getMessage().contains(damaged.toString()));
            assertTrue(error.getMessage(), error.getMessage().contains("Truncated"));
            assertEquals(damaged, restart.failureOperation());
            assertEquals(0, restart.indexedPending());
            assertSame(error, assertThrows(IOException.class, () -> restart.conflict(999, TEAM, PAYER)));
            assertSame(error, assertThrows(IOException.class, () -> restart.begin(order("new", PAYER, TEAM, 3))));
            assertFalse(Files.exists(guard));
            assertFalse(Files.exists(dir.resolve(id("new") + ".receipt")));
            Files.write(file, original);
            assertSame(error, assertThrows(IOException.class, restart::prepare));
        }
        HandInJournal repaired = new HandInJournal(dir);
        repaired.prepare();
        assertEquals(2, repaired.indexedPending());
        assertTrue(Files.exists(guard));
        assertNull(repaired.conflict(999, TEAM, PAYER));
    }
}

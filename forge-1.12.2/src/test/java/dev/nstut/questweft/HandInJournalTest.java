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

    @Test public void corruptOrSwappedFilesFailClosedEvenForAFreshOperation() throws IOException {
        Path dir = temp.newFolder().toPath();
        HandInJournal journal = new HandInJournal(dir);
        assertTrue(journal.begin(order("one", PAYER, TEAM, 1)));
        assertTrue(journal.begin(order("two", OTHER, RIVAL, 2)));
        Path file = dir.resolve(id("one") + ".receipt");
        byte[] damaged = Files.readAllBytes(file);
        damaged[damaged.length - 1] ^= 1;
        byte[] swapped = Files.readAllBytes(dir.resolve(id("two") + ".receipt"));
        for (byte[] bytes : new byte[][]{new byte[0], damaged, swapped}) {
            Files.write(file, bytes);
            HandInJournal restart = new HandInJournal(dir);
            assertThrows(IOException.class, () -> restart.begin(order("fresh", PAYER, TEAM, 1)));
            assertArrayEquals(bytes, Files.readAllBytes(file));
            assertNull(restart.read(id("fresh")));
        }
    }
}

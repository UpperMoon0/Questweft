package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HandInJournalTest {
    @Test void unguardedTruncationExplicitlyPausesAllClaims(@TempDir Path directory) throws IOException {
        var id = new UUID(0, 44);
        var old = new HandInJournal(directory);
        assertTrue(old.begin(new HandInJournal.Request(id, null, id, 7, 8, "bread", 1, 0)));
        Files.delete(directory.resolve(id + ".guard"));
        var file = directory.resolve(id + ".receipt");
        var bytes = Files.readAllBytes(file);
        // Both a tiny file and an EOF inside a UTF field must retain a usable diagnosis.
        for (int length : new int[]{0, 12}) {
            Files.write(file, java.util.Arrays.copyOf(bytes, length));
            var next = new HandInJournal(directory);
            var error = assertThrows(IOException.class, next::prepare);
            assertTrue(next.unavailable());
            assertTrue(error.getMessage().contains(id.toString()));
            assertTrue(error.getMessage().contains("native reward claims are paused"));
            assertSame(error, assertThrows(IOException.class, () -> next.conflict(1234, new UUID(0, 1), null)));
        }
    }

    @Test void renamedReceiptCannotDisappearDuringIndexing(@TempDir Path directory) throws IOException {
        var id = new UUID(0, 42);
        for (String name : java.util.List.of(id + ".extra.receipt", id.toString().toUpperCase() + ".guard")) {
            var file = Files.createFile(directory.resolve(name));
            var journal = new HandInJournal(directory);
            assertTrue(assertThrows(IOException.class, journal::prepare).getMessage().contains(name));
            assertTrue(journal.unavailable());
            Files.delete(file);
        }
    }

    @Test void readyIndexTracksChangesWithoutDirectoryRescan(@TempDir Path directory) throws IOException {
        var id = new UUID(0, 55);
        var team = new UUID(0, 56);
        var payer = new UUID(0, 57);
        var journal = new HandInJournal(directory);
        journal.prepare();
        assertTrue(journal.begin(new HandInJournal.Request(id, payer, team, 1, 2, "bread", 1, 0)));
        assertEquals(id, journal.conflict(2, team, null));
        assertEquals(id, journal.conflict(2, new UUID(0, 99), payer));
        assertTrue(journal.resolve(id, true, false));
        assertNull(journal.conflict(2, team, payer));
        assertFalse(journal.unavailable());
    }

    @Test void orphanedGuardFencesOnlyItsScopeAndCannotProveSettlement(@TempDir Path directory) throws IOException {
        var original = new HandInJournal(directory);
        var id = new UUID(0, 1);
        var payer = new UUID(0, 2);
        var team = new UUID(0, 3);
        var other = new UUID(0, 4);
        var order = new HandInJournal.Request(id, payer, team, 5, 6, "bread", 3, 0);
        assertTrue(original.begin(order));
        assertTrue(original.resolve(id, true, true));
        Files.delete(directory.resolve(id + ".receipt"));
        var restarted = new HandInJournal(directory);
        assertEquals(id, restarted.conflict(6, other, payer));
        assertEquals(id, restarted.conflict(6, team, other));
        assertNull(restarted.conflict(7, team, payer));
        assertNull(restarted.conflict(6, other, other));
        assertThrows(IOException.class, () -> restarted.begin(order));
        assertThrows(IOException.class, () -> restarted.resolve(id, true, true));
        assertEquals(java.util.List.of(new HandInJournal.Entry(order, HandInJournal.Stage.DAMAGED)), restarted.open());
        assertFalse(restarted.begin(new HandInJournal.Request(other, payer, team, 5, 6, "bread", 3, 0)));
    }
}

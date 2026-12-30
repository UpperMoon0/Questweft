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

    @Test void replacingRewardCannotReleaseQuestFence(@TempDir Path directory) throws IOException {
        var journal = new HandInJournal(directory);
        var payer = new UUID(0, 71);
        var team = new UUID(0, 72);
        var other = new UUID(0, 73);
        var grant = new UUID(0, 74);
        assertTrue(journal.begin(new HandInJournal.Request(grant, payer, team, 1, 2, "shared_xp", 7, 0)));
        for (var current : java.util.List.of(journal, new HandInJournal(directory))) {
            assertNull(current.conflict(3, team, payer)); // replacement reward
            assertEquals(grant, current.payoutConflict(1, team, null));
            assertEquals(grant, current.payoutConflict(1, other, payer));
            assertNull(current.payoutConflict(1, other, other));
            assertNull(current.payoutConflict(2, team, payer));
        }
        assertTrue(journal.resolve(grant, true, true));
        assertNull(journal.payoutConflict(1, team, payer));
        assertNull(new HandInJournal(directory).payoutConflict(1, team, payer));
    }

    @Test void interruptedItemRewardFencesRenewalAfterRestart(@TempDir Path directory) throws IOException {
        var payer = new UUID(0, 75);
        var team = new UUID(0, 76);
        var grant = new UUID(0, 77);
        var journal = new HandInJournal(directory);
        assertTrue(journal.begin(new HandInJournal.Request(grant, payer, team, 1, 2, "shared_item", 2, 0)));
        var restored = new HandInJournal(directory);
        assertEquals(grant, restored.payoutConflict(1, team, null));
        assertEquals(grant, restored.payoutConflict(1, new UUID(0, 78), payer));
        assertTrue(restored.resolve(grant, true, true));
        assertNull(new HandInJournal(directory).payoutConflict(1, team, payer));
    }

    @Test void pagedListingTracksUnresolvedEvenWithoutAConflict(@TempDir Path directory) throws IOException {
        var journal = new HandInJournal(directory);
        var team = new UUID(0, 99);
        for (int i = 1; i <= 21; i++) {
            var id = new UUID(0, i);
            assertTrue(journal.begin(new HandInJournal.Request(id, null, team, 1, i, "bread", 1, 0)));
            assertTrue(journal.advance(id, HandInJournal.Stage.PENDING, HandInJournal.Stage.DEBITED));
            assertTrue(journal.advance(id, HandInJournal.Stage.DEBITED, HandInJournal.Stage.CREDITED));
            assertNull(journal.conflict(i, team, null));
        }
        var restarted = new HandInJournal(directory);
        restarted.prepare();
        Files.createFile(directory.resolve("never-rescan.receipt"));
        assertEquals(21, restarted.page(1).total());
        assertEquals(20, restarted.page(1).entries().size());
        assertEquals(1, restarted.page(2).entries().size());
        assertTrue(restarted.page(Integer.MAX_VALUE).entries().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> restarted.page(0));
        assertTrue(restarted.resolve(new UUID(0, 3), true, true));
        assertEquals(20, restarted.page(1).total());
        assertTrue(restarted.page(2).entries().isEmpty());
        assertThrows(IOException.class, restarted::open);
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

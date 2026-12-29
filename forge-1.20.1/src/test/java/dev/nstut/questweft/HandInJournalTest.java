package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HandInJournalTest {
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

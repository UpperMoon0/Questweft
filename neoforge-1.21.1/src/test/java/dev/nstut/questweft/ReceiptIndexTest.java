package dev.nstut.questweft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ReceiptIndexTest {
    @Test void unscopedDamageFailsClosedOnceUntilRestart(@TempDir Path directory) throws IOException {
        UUID operation = UUID.randomUUID();
        Path file = directory.resolve(operation + ".receipt");
        Files.write(file, new byte[0]);
        var broken = new HandInJournal(directory);
        assertFalse(broken.ready());
        var error = assertThrows(IOException.class, () -> broken.conflict(1, UUID.randomUUID(), null));
        assertTrue(error.getMessage().contains("All reward claims and payments are paused"));
        assertTrue(error.getCause().getMessage().contains(operation.toString()));
        // A valid version and UTF length followed by an incomplete UUID used to yield a message-less EOF.
        Files.write(file, new byte[]{0, 0, 0, 1, 0, 36, 48, 48, 48});
        var truncated = new HandInJournal(directory);
        assertFalse(truncated.ready());
        var eof = assertThrows(IOException.class, () -> truncated.conflict(3, UUID.randomUUID(), null));
        assertTrue(eof.getCause().getMessage().contains("Truncated receipt " + operation));
        Files.delete(file);
        assertSame(error, assertThrows(IOException.class, () -> broken.conflict(2, UUID.randomUUID(), null)));
        assertTrue(new HandInJournal(directory).ready());
    }

    @Test void nonCanonicalFileCannotDisappearFromIndex(@TempDir Path directory) throws IOException {
        for (String name : java.util.List.of("1-1-1-1-1.receipt", "AAAAAAAA-AAAA-AAAA-AAAA-AAAAAAAAAAAA.guard")) {
            var path = Files.createFile(directory.resolve(name));
            var journal = new HandInJournal(directory);
            assertFalse(journal.ready());
            var error = assertThrows(IOException.class, () -> journal.conflict(1, UUID.randomUUID(), null));
            assertTrue(error.getCause().getMessage().contains(name));
            Files.delete(path);
        }
    }

    @Test void validGuardIsolatesCorruptionAndTerminalWritesReleaseBothKeys(@TempDir Path directory) throws IOException {
        var team = UUID.randomUUID();
        var payer = UUID.randomUUID();
        var id = UUID.randomUUID();
        var request = new HandInJournal.Request(id, payer, team, 1, 2, "shared_xp", 7, 0);
        var first = new HandInJournal(directory);
        assertTrue(first.begin(request));
        assertEquals(id, first.conflict(2, team, UUID.randomUUID()));
        assertEquals(id, first.conflict(2, UUID.randomUUID(), payer));
        assertTrue(first.resolve(id, true, true));
        assertNull(first.conflict(2, team, payer));
        Files.write(directory.resolve(id + ".receipt"), new byte[]{1});
        var second = new HandInJournal(directory);
        assertTrue(second.ready());
        assertEquals(id, second.conflict(2, team, null));
        assertEquals(id, second.conflict(2, UUID.randomUUID(), payer));
        assertNull(second.conflict(3, team, payer));
        assertNull(second.conflict(2, UUID.randomUUID(), UUID.randomUUID()));
        assertThrows(IOException.class, () -> second.begin(request));
    }
}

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

    @Test void boundedPagesUseLiveIndexAndFenceQuestAcrossRewardEdits(@TempDir Path dir) throws IOException {
        var team = UUID.randomUUID();
        var payer = UUID.randomUUID();
        var journal = new HandInJournal(dir);
        for (int i = 1; i <= 23; i++) {
            assertTrue(journal.begin(new HandInJournal.Request(new UUID(0, i), payer, team,
                    1000 + i, i, "shared_xp", 7, 0)));
        }
        var restarted = new HandInJournal(dir);
        assertTrue(restarted.ready());
        // A post-start directory change would fail any new full scan.
        Files.createFile(dir.resolve("invalid.receipt"));
        var first = restarted.page(null);
        assertEquals(23, first.total());
        assertEquals(10, first.entries().size());
        assertEquals(new UUID(0, 10), first.next());
        assertEquals(first.next(), restarted.conflict(1010, team, UUID.randomUUID()));
        assertEquals(first.next(), restarted.conflict(1010, UUID.randomUUID(), payer));
        assertTrue(restarted.resolve(first.next(), true, true));
        assertNull(restarted.conflict(1010, team, payer));
        var second = restarted.page(first.next());
        assertEquals(22, second.total());
        assertEquals(new UUID(0, 11), second.entries().getFirst().request().operation());
        assertEquals(10, second.entries().size());
        var last = restarted.page(second.next());
        assertEquals(3, last.entries().size());
        assertNull(last.next());
        assertEquals(0, restarted.page(new UUID(0, 23)).entries().size());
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

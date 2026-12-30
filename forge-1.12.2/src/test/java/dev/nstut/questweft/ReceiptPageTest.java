package dev.nstut.questweft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ReceiptPageTest {
    @Rule public final TemporaryFolder folder = new TemporaryFolder();
    private static UUID id(int n) { return new UUID(0, n); }

    @Test public void shutdownInterruptionIsNotARepairInstruction() {
        Throwable interrupted = new java.io.IOException("operation", new java.nio.channels.ClosedByInterruptException());
        assertTrue(HandInJournal.cancelledScan(true, interrupted));
        assertTrue(HandInJournal.cancelledScan(true, new java.io.InterruptedIOException()));
        assertFalse(HandInJournal.cancelledScan(false, interrupted));
        assertFalse(HandInJournal.cancelledScan(true, new java.io.EOFException()));
    }

    @Test public void operatorLookaheadKeepsEveryRowAfterCursorIsSettled() throws Exception {
        Path path = folder.newFolder().toPath();
        HandInJournal fresh = new HandInJournal(path);
        for (int i = 45; i > 0; i--) {
            assertTrue(fresh.begin(new HandInJournal.Request(id(i), null, id(99), 123, i, "minecraft:bread", 3, 0)));
        }
        HandInJournal index = new HandInJournal(path);
        index.prepare();
        // New invalid directory entry would fail a fresh scan on either page.
        Files.createFile(path.resolve("invalid.receipt"));
        for (int start : new int[]{1, 21, 41}) {
            List<HandInJournal.Entry> page = index.after(start == 1 ? null : id(start - 1), 21);
            assertEquals(Math.min(21, 46 - start), page.size());
            for (int row = 0; row < page.size(); row++)
                assertEquals(id(start + row), page.get(row).request().operation());
            if (page.size() > 20) assertTrue(index.resolve(page.get(19).request().operation(), true, false));
        }
        assertEquals(43, index.openCount());
        assertTrue(index.after(id(45), 21).isEmpty());
        assertTrue(index.after(null, 0).isEmpty());
    }
}

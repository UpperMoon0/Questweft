package dev.nstut.questweft;

import dev.nstut.questweft.HandInJournal.Request;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class RepeatGuardTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();
    private final UUID team = new UUID(0, 1);
    private final UUID payer = new UUID(0, 2);
    private final UUID other = new UUID(0, 3);

    private Request debit(UUID player, UUID owner, long quest) {
        return new Request(UUID.randomUUID(), player, owner, quest, 12, "minecraft:bread", 3, 0);
    }

    @Test public void unfinishedManualClaimBlocksQuestDebitsEvenAfterResetAndRestart() throws Exception {
        Path path = temp.newFolder().toPath();
        HandInJournal journal = new HandInJournal(path);
        Request xp = new Request(UUID.randomUUID(), payer, team, 5, 19, "shared_xp", 7, 0);
        assertTrue(journal.begin(xp));
        Request retry = debit(other, team, 5);
        for (HandInJournal check : new HandInJournal[]{journal, new HandInJournal(path)}) {
            assertEquals(xp.operation(), check.conflict(retry));
            assertFalse(check.begin(retry));
            assertNull(check.read(retry.operation()));
            assertFalse(check.begin(debit(null, team, 5)));
            assertFalse(check.begin(debit(payer, other, 5)));
            assertNull(check.conflict(debit(team, payer, 5)));
            assertNull(check.conflict(debit(payer, team, 6)));
        }
        assertTrue(journal.resolve(xp.operation(), true, true));
        assertTrue(journal.begin(retry));
    }

    @Test public void settlingOneClaimKeepsOtherOutstandingRewardProtected() throws Exception {
        HandInJournal journal = new HandInJournal(temp.newFolder().toPath());
        Request one = new Request(UUID.randomUUID(), payer, team, 5, 19, "shared_xp", 7, 0);
        Request two = new Request(UUID.randomUUID(), other, team, 5, 20, "shared_xp", 8, 0);
        assertTrue(journal.begin(one));
        assertTrue(journal.begin(two));
        assertTrue(journal.resolve(one.operation(), true, false));
        assertEquals(two.operation(), journal.conflict(debit(payer, team, 5)));
        assertTrue(journal.resolve(two.operation(), true, false));
        assertTrue(journal.begin(debit(payer, team, 5)));
    }
}

package dev.nstut.questweft;

import dev.nstut.questweft.HandInJournal.Entry;
import dev.nstut.questweft.HandInJournal.Request;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static dev.nstut.questweft.HandInJournal.Stage.*;
import static org.junit.jupiter.api.Assertions.*;

class HandInJournalTest {
    @TempDir Path world;
    private static UUID id(String key) {
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private static final UUID PAYER = id("OfflinePlayer:WeftA"), OTHER = id("OfflinePlayer:WeftB");
    private static final UUID TEAM = id("party"), RIVAL = id("rival");
    private static Request offer(String key, UUID payer, UUID team) {
        return new Request(id(key), payer, team, 0x751002L, 0x751003L, "minecraft:bread", 3, 0);
    }

    @Test void pendingPlayerReceiptFollowsPayerAndOriginalTeamAcrossRestarts() throws IOException {
        Request payment = offer("payment", PAYER, TEAM);
        HandInJournal journal = new HandInJournal(world);
        assertTrue(journal.begin(payment));
        UUID op = payment.operation();
        assertFalse(journal.advance(op, PENDING, CREDITED));
        assertTrue(journal.advance(op, PENDING, DEBITED));
        journal = new HandInJournal(world);
        assertEquals(new Entry(payment, DEBITED), journal.read(op));
        assertFalse(journal.begin(offer("moved", PAYER, RIVAL)));
        assertFalse(journal.begin(offer("teammate", OTHER, TEAM)));
        assertTrue(journal.begin(offer("independent", OTHER, RIVAL)));
        assertTrue(journal.advance(op, DEBITED, CREDITED));
        assertFalse(journal.resolve(op, false, true));
        assertFalse(journal.resolve(op, false, false));
        assertFalse(journal.begin(offer("teammate", OTHER, TEAM)));
        assertTrue(journal.resolve(op, true, true));
        journal = new HandInJournal(world);
        assertFalse(journal.resolve(op, true, false));
        assertFalse(journal.begin(offer("payment", OTHER, TEAM)));
        assertEquals(new Entry(payment, SETTLED), journal.read(op));
        assertTrue(journal.begin(offer("fresh", PAYER, TEAM)));
    }

    @Test void unprovenExternalDebitBlocksNewPlayerAndProviderOperations() throws IOException {
        HandInJournal journal = new HandInJournal(world);
        Request debit = offer("provider", null, TEAM);
        assertTrue(journal.begin(debit));
        journal = new HandInJournal(world);
        assertFalse(journal.begin(offer("other-provider", null, TEAM)));
        assertFalse(journal.begin(offer("replacement", PAYER, TEAM)));
        assertFalse(journal.resolve(debit.operation(), false, false));
        assertTrue(journal.resolve(debit.operation(), true, false));
        journal = new HandInJournal(world);
        assertTrue(journal.open().isEmpty());
        assertFalse(journal.begin(debit));
        assertEquals(new Entry(debit, VOID), journal.read(debit.operation()));
        assertTrue(journal.begin(offer("replacement", PAYER, TEAM)));
    }

    @Test void damagedReceiptsPreventFreshOffersAndPreserveEvidence() throws IOException {
        Request request = offer("corrupt", PAYER, TEAM);
        assertTrue(new HandInJournal(world).begin(request));
        Path file = world.resolve(request.operation() + ".receipt");
        byte[] damaged = Files.readAllBytes(file);
        damaged[damaged.length - 1] ^= 1;
        Files.write(file, damaged);
        HandInJournal journal = new HandInJournal(world);
        assertThrows(IOException.class, () -> journal.begin(offer("fresh", PAYER, TEAM)));
        assertThrows(IOException.class, () -> journal.resolve(request.operation(), true, true));
        assertArrayEquals(damaged, Files.readAllBytes(file));
    }

    @Test void creditedExternalInstallmentRemainsAuditableWithoutBlockingNextInstallment() throws IOException {
        HandInJournal journal = new HandInJournal(world);
        Request first = offer("partial", null, TEAM);
        Request second = offer("next", null, TEAM);
        assertTrue(journal.begin(first));
        assertTrue(journal.advance(first.operation(), PENDING, DEBITED));
        assertFalse(journal.begin(second));
        assertTrue(journal.advance(first.operation(), DEBITED, CREDITED));
        journal = new HandInJournal(world);
        assertEquals(java.util.Collections.singletonList(new Entry(first, CREDITED)), journal.open());
        assertFalse(journal.begin(first));
        assertTrue(journal.begin(second));
        assertTrue(journal.resolve(first.operation(), true, true));
        assertEquals(second.operation(), journal.conflict(offer("third", null, TEAM)));
    }

    @Test void sharedAwardConflictUsesOriginalTeamOrPayerEvenAfterRewardEdits() throws IOException {
        HandInJournal journal = new HandInJournal(world);
        Request reward = new Request(id("shared"), PAYER, TEAM, 0x751002L, 0x751004L, "shared_xp", 7, 0);
        assertTrue(journal.begin(reward));
        journal = new HandInJournal(world);
        assertEquals(reward.operation(), journal.conflict(reward.task(), TEAM, OTHER));
        assertEquals(reward.operation(), journal.conflict(reward.task(), RIVAL, PAYER));
        assertEquals(reward.operation(), journal.conflict(reward.task(), TEAM, null));
        assertNull(journal.conflict(reward.task(), RIVAL, OTHER));
        assertFalse(journal.begin(new Request(id("edited"), OTHER, TEAM, 0x758888L, reward.task(), "shared_xp", 5, 0)));
        assertTrue(journal.resolve(reward.operation(), true, true));
        assertNull(journal.conflict(reward.task(), TEAM, PAYER));
    }
}

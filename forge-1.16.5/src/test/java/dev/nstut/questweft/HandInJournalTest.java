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

    @Test void damagedReceiptsFenceOnlyOriginalTeamOrPayerWithoutAuthorizingRecovery() throws IOException {
        Request request = offer("corrupt", PAYER, TEAM);
        HandInJournal original = new HandInJournal(world);
        assertTrue(original.begin(request));
        UUID op = request.operation();
        assertTrue(original.advance(op, PENDING, DEBITED));
        assertTrue(original.advance(op, DEBITED, CREDITED));
        Path file = world.resolve(op + ".receipt");
        byte[] damaged = Files.readAllBytes(file);
        damaged[damaged.length - 1] ^= 1;
        Request other = offer("other", OTHER, RIVAL);
        assertTrue(original.begin(other));
        assertTrue(original.resolve(other.operation(), true, false));
        byte[] swapped = Files.readAllBytes(world.resolve(other.operation() + ".receipt"));
        for (byte[] bad : new byte[][] { new byte[0], damaged, swapped }) {
            Files.write(file, bad);
            HandInJournal journal = new HandInJournal(world);
            assertEquals(op, journal.conflict(request.task(), RIVAL, PAYER));
            assertEquals(op, journal.conflict(request.task(), TEAM, OTHER));
            assertEquals(op, journal.conflict(request.task(), TEAM, null));
            assertNull(journal.conflict(request.task(), RIVAL, OTHER));
            assertNull(journal.conflict(request.task() + 1, TEAM, PAYER));
            assertFalse(journal.begin(offer("fresh", PAYER, TEAM)));
            assertThrows(IOException.class, () -> journal.begin(request));
            assertThrows(IOException.class, () -> journal.advance(op, PENDING, DEBITED));
            assertThrows(IOException.class, () -> journal.resolve(op, true, true));
            assertEquals(java.util.Collections.singletonList(new Entry(request, DAMAGED)), journal.open());
            assertArrayEquals(bad, Files.readAllBytes(file));
        }
        assertTrue(new HandInJournal(world).begin(offer("independent", OTHER, RIVAL)));
    }

    @Test void damagedReceiptWithoutTrustworthyGuardRequiresRestoreAndRestart() throws IOException {
        Request request = offer("corrupt", PAYER, TEAM);
        assertTrue(new HandInJournal(world).begin(request));
        Path file = world.resolve(request.operation() + ".receipt");
        Path guard = world.resolve(request.operation() + ".guard");
        byte[] good = Files.readAllBytes(guard);
        Files.write(file, new byte[0]);
        Files.delete(guard);
        Request unrelated = offer("unrelated", OTHER, RIVAL);
        HandInJournal failed = new HandInJournal(world);
        assertThrows(IOException.class, () -> failed.begin(unrelated));
        Files.write(guard, new byte[0]);
        assertThrows(IOException.class, () -> new HandInJournal(world).begin(unrelated));
        Files.write(guard, good);
        assertThrows(IOException.class, () -> failed.begin(unrelated));
        assertTrue(new HandInJournal(world).begin(unrelated));
    }

    @Test void intactLegacyReceiptsAcquirePendingGuardsEvenAfterSettlement() throws IOException {
        HandInJournal original = new HandInJournal(world);
        Request request = offer("legacy", PAYER, TEAM);
        UUID op = request.operation();
        assertTrue(original.begin(request));
        Path guard = world.resolve(op + ".guard");
        byte[] pending = Files.readAllBytes(guard);
        assertTrue(original.resolve(op, true, true));
        Files.delete(guard);
        HandInJournal migrated = new HandInJournal(world);
        assertNull(migrated.conflict(request));
        assertArrayEquals(pending, Files.readAllBytes(guard));
        assertEquals(new Entry(request, SETTLED), migrated.read(op));
        Files.delete(world.resolve(op + ".receipt"));
        HandInJournal missing = new HandInJournal(world);
        assertEquals(op, missing.conflict(request));
        assertThrows(IOException.class, () -> missing.begin(offer("legacy", OTHER, RIVAL)));
        assertEquals(java.util.Collections.singletonList(new Entry(request, DAMAGED)), missing.open());
        assertArrayEquals(pending, Files.readAllBytes(guard));
        assertFalse(Files.exists(world.resolve(op + ".receipt")));
        assertThrows(IOException.class, () -> missing.resolve(op, true, false));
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

    @Test void midFieldEofIsExplicitBeforeAnyClaimAndCannotBeClearedByRetry() throws IOException {
        Request pending = offer("legitimate", OTHER, RIVAL);
        assertTrue(new HandInJournal(world).begin(pending));
        Request original = offer("torn", PAYER, TEAM);
        Path file = world.resolve(original.operation() + ".receipt");
        Files.write(file, new byte[]{0,0,0,1,0,36,65,66,67,68});
        HandInJournal journal = new HandInJournal(world);
        IOException failure = assertThrows(IOException.class, journal::prepare);
        assertTrue(failure.getMessage().contains("FTB reward claims suspended"));
        assertTrue(failure.getCause().getMessage().contains(original.operation().toString()));
        assertTrue(failure.getCause().getCause() instanceof java.io.EOFException);
        assertSame(failure, assertThrows(IOException.class, () -> journal.conflict(1L, RIVAL, OTHER)));
        assertSame(failure, assertThrows(IOException.class, () -> journal.recovery(pending.operation())));
        assertEquals(PENDING, journal.read(pending.operation()).stage());
        assertSame(failure, assertThrows(IOException.class, () -> journal.begin(offer("next", OTHER, RIVAL))));
    }

    @Test void preparedIndexHandlesTeamAndPlayerFencesAcrossResolutionAndRestart() throws IOException {
        Request a = offer("a", PAYER, TEAM), b = offer("b", OTHER, RIVAL);
        HandInJournal journal = new HandInJournal(world);
        journal.prepare();
        assertTrue(journal.begin(a));
        assertTrue(journal.begin(b));
        HandInJournal loaded = new HandInJournal(world);
        loaded.prepare();
        assertEquals(a.operation(), loaded.conflict(a.task(), TEAM, null));
        assertEquals(b.operation(), loaded.conflict(a.task(), id("new team"), OTHER));
        assertTrue(loaded.resolve(a.operation(), true, false));
        assertEquals(b.operation(), loaded.conflict(a.task(), TEAM, OTHER));
        assertNull(loaded.conflict(a.task(), TEAM, PAYER));
        assertTrue(loaded.resolve(b.operation(), true, true));
        assertNull(loaded.conflict(a.task(), RIVAL, OTHER));
    }

    @Test void listingIsBoundedIndexedAndUsesExclusiveStableCursors() throws IOException {
        Path dir = world.resolve("history");
        HandInJournal journal = new HandInJournal(dir);
        java.util.TreeSet<UUID> expected = new java.util.TreeSet<>();
        for (int i = 0; i < 23; i++) {
            Request request = offer("payment"+i, id("player"+i), id("team"+i));
            assertTrue(journal.begin(request));
            expected.add(request.operation());
        }
        journal = new HandInJournal(dir);
        HandInJournal.Page page = journal.page(null);
        assertEquals(23, page.total);
        assertEquals(10, page.rows.size());
        assertTrue(journal.resolve(page.next, true, false));
        Files.move(dir, world.resolve("offline"));
        for (Entry entry : page.rows) assertEquals(expected.pollFirst(), entry.request().operation());
        page = journal.page(page.next);
        assertEquals(22, page.total);
        assertEquals(10, page.rows.size());
        for (Entry entry : page.rows) assertEquals(expected.pollFirst(), entry.request().operation());
        page = journal.page(page.next);
        assertEquals(3, page.rows.size());
        for (Entry entry : page.rows) assertEquals(expected.pollFirst(), entry.request().operation());
        assertNull(page.next);
        assertTrue(expected.isEmpty());
    }

    @Test void selectorsExposeOnlyEmittedFields() {
        for (String path : "washing smoking blasting filling draining".split(" ")) {
            String key = "questweft_create:" + path;
            assertFalse(EvidenceTypes.recipe(key));
            assertTrue(EvidenceTypes.input(key) && EvidenceTypes.output(key));
        }
        for (String path : "mixing compacting".split(" ")) {
            String key = "questweft_create:" + path;
            assertTrue(EvidenceTypes.recipe(key));
            assertFalse(EvidenceTypes.input(key) || EvidenceTypes.output(key));
        }
        assertFalse(EvidenceTypes.input("questweft_create:mechanical_crafting"));
        assertTrue(EvidenceTypes.recipe("questweft_refined_storage:fluid_job"));
        assertFalse(EvidenceTypes.input("questweft_refined_storage:fluid_job"));
        assertTrue(EvidenceTypes.input("questweft_refined_storage:internal_craft"));
        assertTrue(EvidenceTypes.recipe("questweft_ae2:completed_job"));
    }

    @Test void quantitiesCannotBeReportedAsRecipeEvents() {
        for (String key : ("questweft:item_production questweft:item_throughput questweft:item_delivery " +
                "questweft:fluid_production questweft:energy_generation questweft:energy_consumption " +
                "questweft:efficiency questweft_create:fluid_throughput questweft_ae2:accepted_output " +
                "questweft_refined_storage:fluid_job questweft_mekanism:chemical_production " +
                "questweft_mekanism:chemical_consumption questweft_mekanism:sps_antimatter_produced " +
                "questweft_mekanism:sps_polonium_consumed").split(" ")) {
            assertTrue(EvidenceTypes.quantity(key), key);
            if (EvidenceTypes.chemical(key)) {
                assertTrue(EvidenceTypes.unsupported(key, "minecraft:test", ""));
                assertEquals(!key.endsWith(":chemical_production"), EvidenceTypes.unsupported(key, "", "minecraft:iron"));
                assertFalse(EvidenceTypes.unsupported(key, "", ""));
            }
        }
        assertFalse(EvidenceTypes.quantity("example:process"));
    }

    @Test void deletedRewardsStillFenceTheQuestForTeamAndPayerAcrossRestart() throws Exception {
        HandInJournal j = new HandInJournal(world);
        Request a = new Request(id("grant"), PAYER, TEAM, 88, 81, "shared_xp", 7, 0);
        Request b = new Request(id("other grant"), PAYER, TEAM, 88, 82, "shared_xp", 4, 0);
        assertTrue(j.begin(a));
        assertTrue(j.advance(a.operation(), PENDING, DEBITED));
        assertTrue(j.advance(a.operation(), DEBITED, CREDITED));
        assertTrue(j.begin(b));
        j = new HandInJournal(world);
        assertNull(j.conflict(83, TEAM, PAYER));
        assertNotNull(j.payoutConflict(88, TEAM, null));
        assertNotNull(j.payoutConflict(88, RIVAL, PAYER));
        assertNull(j.payoutConflict(88, RIVAL, OTHER));
        assertNull(j.payoutConflict(89, TEAM, PAYER));
        assertTrue(j.resolve(b.operation(), true, false));
        assertEquals(a.operation(), j.payoutConflict(88, TEAM, OTHER));
        assertTrue(j.resolve(a.operation(), true, true));
        assertNull(j.payoutConflict(88, TEAM, PAYER));
        assertNull(new HandInJournal(world).payoutConflict(88, TEAM, PAYER));
    }
}

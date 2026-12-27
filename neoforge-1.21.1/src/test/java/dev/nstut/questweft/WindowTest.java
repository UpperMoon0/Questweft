package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class WindowTest {
    @Test public void expiresOnBoundaryIncludingIdleTicks() {
        Window w = new Window();
        assertEquals(1, w.update(1, 20, 10, 0, true));
        assertEquals(2, w.update(20, 20, 10, 1, true));
        assertEquals(1, w.update(21, 20, 10, 2, false));
        assertEquals(0, w.update(40, 20, 10, 1, false));
    }

    @Test public void resetReloadAndTeamIsolation() {
        Window a = new Window(), b = new Window();
        assertEquals(1, a.update(10, 20, 2, 0, true));
        assertEquals(0, b.update(10, 20, 2, 0, false));
        assertEquals(1, a.update(11, 20, 2, 0, true));
        assertEquals(0, new Window().update(12, 20, 2, 1, false));
        assertEquals(2, new Window().update(12, 0, 2, 1, true));
    }

    @Test public void overflowAndTickWrap() {
        assertEquals(0, Window.target(Long.MAX_VALUE, 2));
        assertEquals(300, Window.target(100, 3));
        Window w = new Window();
        assertEquals(1, w.update(Integer.MAX_VALUE, 2, 3, 0, true));
        assertEquals(2, w.update(Integer.MIN_VALUE, 2, 3, 1, true));
        assertEquals(1, w.update(Integer.MIN_VALUE + 1, 2, 3, 2, false));
        assertEquals(0, w.update(0, 72001, 3, 1, true));
    }

    @Test public void factoryBurstAndIdleEviction() {
        Window[] teams = new Window[100];
        for (int i = 0; i < teams.length; i++) teams[i] = new Window();
        for (int i = 0; i < 10000; i++)
            for (Window w : teams) assertEquals(i + 1, w.update(42, 1200, 20000, i, true));
        for (Window w : teams) assertEquals(0, w.update(1242, 1200, 20000, 10000, false));
    }

    @Test public void compoundModesAndMissingReferences() {
        assertEquals(2, new Compound("A B C", 0, 16).progress(id -> id == 10 ? 0 : 1));
        assertEquals(1, new Compound("A B C", 1, 16).progress(id -> id == 10 ? 0 : 1));
        assertEquals(2, new Compound("A,B,C", 2, 16).progress(id -> id == 10 ? 0 : 1));
        assertEquals(0, new Compound("A B C", 1, 16).progress(id -> id == 10 ? -1 : 1));
        for (String bad : new String[]{"", "a A", "01 1", "0", "-1", "00000000000000001", "xyz"})
            assertEquals(0, new Compound(bad, 1, 16).target);
        assertEquals(0, new Compound("A B", 3, 16).target);
        assertEquals(1, new Compound("FFFFFFFFFFFFFFFF", 0, 16).progress(id -> id == -1 ? 1 : 0));
    }

    @Test public void restartKeepsBucketAgesAndIsolatesTeams() {
        int[] dirty = {0};
        WindowStore store = new WindowStore(() -> dirty[0]++);
        long now = Integer.MAX_VALUE;
        assertEquals(1, store.update("a", now, 20, 10, 0, true));
        assertEquals(2, store.update("a", now + 1, 20, 10, 1, true));
        assertEquals(1, store.update("b", now + 5, 20, 10, 0, true));
        assertEquals(3, dirty[0]);
        WindowStore resumed = new WindowStore(() -> {});
        resumed.load(store.save(now + 10));
        assertEquals(2, resumed.update("a", now + 19, 20, 10, 2, false));
        assertEquals(1, resumed.update("a", now + 20, 20, 10, 2, false));
        assertEquals(0, resumed.update("a", now + 21, 20, 10, 1, false));
        assertEquals(2, resumed.update("b", now + 21, 20, 10, 1, true));
    }

    @Test public void invalidSnapshotsAndProgressResetsFailClosed() {
        WindowStore store = new WindowStore(() -> {});
        store.update("a", 100, 20, 2, 0, true);
        byte[] snapshot = store.save(100);
        store.load(java.util.Arrays.copyOf(snapshot, snapshot.length - 1));
        assertEquals(0, store.update("a", 100, 20, 2, 1, false));
        store.load(snapshot);
        assertEquals(0, store.update("a", 99, 20, 2, 1, false));
        store.load(snapshot);
        assertEquals(1, store.update("a", 101, 20, 2, 0, true));
        assertEquals(2, store.update("a", 102, 20, 2, 1, true));
        assertEquals(16, store.save(102).length);
        store.load(snapshot);
        assertEquals(0, store.update("a", 100 + (1L << 32), 20, 2, 1, false));
    }

    @Test public void gracePausesWithoutCreditingFailuresOrUnload() {
        assertEquals(1, Grace.pause(60, 2, true, 9, 20, 0, 0));
        assertEquals(2, Grace.pause(60, 2, true, 9, 20, 0, 1));
        assertEquals(0, Grace.pause(60, 2, true, 9, 20, 0, 2));
        assertEquals(0, Grace.pause(60, 2, true, -1, 20, 0, 0));
        assertEquals(0, Grace.pause(60, 2, false, 9, 20, 0, 0));
        assertEquals(0, Grace.pause(60, 2, true, 10, 20, 21, 1));
        assertEquals(0, Grace.pause(0, 2, true, 9, 20, 0, 0));
    }

    @Test public void stockFaceRequiresOneExplicitDirection() {
        assertNull(Face.name("minecraft:bread"));
        assertEquals("minecraft:bread", Face.resource("minecraft:bread@down"));
        assertEquals("DOWN", Face.name("minecraft:bread@down"));
        assertEquals("", Face.resource("@north"));
        for (String bad : new String[]{"@", "@inside", "@up@down", "@north "}) {
            try {
                Face.name(bad);
                fail("Accepted " + bad);
            } catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void rollbackAfterSaveAndBoundedOfflineCleanup() {
        int[] dirty = {0};
        WindowStore orders = new WindowStore(() -> dirty[0]++);
        orders.update("test", 100, 20, 5, 0, true);
        orders.load(orders.save(115));
        assertEquals(0, orders.update("test", 105, 20, 5, 1, false));
        for (int i = 0; i < 10; i++) orders.update("team" + i, 200, 20, 5, 0, true);
        dirty[0] = 0;
        orders.prune(220);
        assertEquals(8, dirty[0]);
        orders.prune(240);
        assertEquals(10, dirty[0]);
    }

    @Test public void committedQuantitiesNeverWrapOrOverpay() {
        assertEquals(100, Quantity.add(55, Long.MAX_VALUE, 100));
        assertEquals(Long.MAX_VALUE, Quantity.add(Long.MAX_VALUE - 2, 100, Long.MAX_VALUE));
        assertEquals(7, Quantity.add(7, -2, 100));
        assertEquals(7, Quantity.add(7, 0, 100));
        assertEquals(8, Quantity.credit(3, 5, 20, false));
    }

    @Test public void peakEfficiencyNeverAccumulatesFractions() {
        assertEquals(3333, Quantity.efficiency(1, 3));
        assertEquals(10000, Quantity.efficiency(Long.MAX_VALUE, Long.MAX_VALUE));
        assertEquals(9999, Quantity.efficiency(Long.MAX_VALUE - 1, Long.MAX_VALUE));
        assertEquals(-1, Quantity.efficiency(11, 10));
        assertEquals(-1, Quantity.efficiency(0, 0));
        assertEquals(6000, Quantity.credit(6000, 5200, 9000, true));
        assertEquals(9000, Quantity.credit(6000, 9100, 9000, true));
    }

    @Test public void quantityWindowPersistsAndExpiresWholeCommits() {
        WindowStore store = new WindowStore(() -> {});
        assertEquals(700, store.update("a", 5, 20, 2000, 0, 700L));
        assertEquals(1000, store.update("a", 5, 20, 2000, 700, 300L));
        assertEquals(1250, store.update("a", 7, 20, 2000, 1000, 250L));
        store.load(store.save(19));
        assertEquals(250, store.update("a", 25, 20, 2000, 1250, 0L));
        assertEquals(2000, store.update("a", 25, 20, 2000, 250, Long.MAX_VALUE));
        assertEquals(1, store.update("a", 26, 20, 2000, 0, 1L));
    }
    @Test public void consecutivePeriodsRequireFreshProduction() {
        WindowStore store = new WindowStore(() -> {});
        assertEquals(10, store.contract("a", 7, 20, 30, 0, Long.MAX_VALUE, 10, true));
        assertEquals(10, store.contract("a", 26, 20, 30, 10, 30, 10, true));
        assertEquals(10, store.contract("a", 27, 20, 30, 10, 0, 10, true));
        assertEquals(13, store.contract("a", 33, 20, 30, 10, 3, 10, true));
        store.load(store.save(36));
        assertEquals(20, store.contract("a", 46, 20, 30, 13, 10, 10, true));
        assertEquals(30, store.contract("a", 47, 20, 30, 20, 11, 10, true));
        assertEquals(1, store.contract("a", 48, 20, 30, 0, 1, 10, true));
    }

    @Test public void missedPeriodsRollbackAndResetsDiscardStreak() {
        WindowStore store = new WindowStore(() -> {});
        assertEquals(9, store.contract("a", 5, 10, 30, 0, 9, 10, true));
        assertEquals(1, store.contract("a", 15, 10, 30, 9, 1, 10, true));
        assertEquals(10, store.contract("a", 16, 10, 30, 1, 10, 10, true));
        assertEquals(0, store.contract("a", 35, 10, 30, 10, 0, 10, true));
        assertEquals(10, store.contract("a", 40, 10, 30, 0, 20, 10, true));
        assertEquals(3, store.contract("a", 50, 10, 30, 0, 3, 10, true));
        assertEquals(1, store.contract("a", 45, 10, 30, 3, 1, 10, true));
        assertEquals(0, store.contract("a", 55, 10, 30, 1, 0, 10, true));
        assertEquals(22, store.contract("b", 60, 10, 30, 0, 22, 10, false));
    }
}

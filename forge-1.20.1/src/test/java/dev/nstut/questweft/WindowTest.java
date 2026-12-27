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
}

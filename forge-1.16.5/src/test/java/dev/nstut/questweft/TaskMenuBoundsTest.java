package dev.nstut.questweft;

import org.junit.jupiter.api.Test;

import static dev.nstut.questweft.TaskMenuBounds.*;
import static org.junit.jupiter.api.Assertions.*;

public class TaskMenuBoundsTest {
    @Test public void scaledReaderWindowKeepsFourPixelsAtEachEdge() {
        // The 800 x 480 reader uses GUI scale 2.
        assertEquals(96, height(96, 240));
        assertEquals(232, height(232, 240));
        assertEquals(232, height(720, 240));
        assertEquals(4, start(120, 232, 240));
        assertEquals(4, start(-10, 96, 240));
        assertEquals(120, start(120, 96, 240));
        assertEquals(140, start(239, 96, 240));
    }

    @Test public void tightFitShrinksMarginsBeforeMovingOffscreen() {
        assertEquals(3, start(-20, 93, 100));
        assertEquals(4, start(100, 93, 100));
        assertEquals(1, start(50, 98, 100));
        assertEquals(0, start(50, 100, 100));
        assertEquals(0, start(50, 101, 100));
        assertEquals(2, height(300, 10));
        assertEquals(1, height(300, 8));
        assertEquals(1, height(300, 1));
        assertEquals(0, start(1, 1, 1));
    }

    @Test public void thumbIsProportionalAndAlwaysFitsTheTrack() {
        assertEquals(33, thumb(100, 300));
        assertEquals(8, thumb(100, 2000));
        assertEquals(5, thumb(5, 2000));
        assertEquals(1, thumb(1, 2000));
        assertEquals(100, thumb(100, 100));
        assertEquals(100, thumb(100, 80));
    }

    @Test public void scrollingClampsAtBothEndsAndUsesAllAvailableTravel() {
        int bar = thumb(100, 400);
        assertEquals(25, bar);
        assertEquals(0, offset(100, 400, bar, -0.5));
        assertEquals(0, offset(100, 400, bar, 0));
        assertEquals(25, offset(100, 400, bar, 100));
        assertEquals(75, offset(100, 400, bar, 300));
        assertEquals(75, offset(100, 400, bar, 999));
        int previous = 0;
        for (double scroll = 0; scroll <= 300; scroll += 0.5) {
            int current = offset(100, 400, bar, scroll);
            assertTrue(current >= previous && current <= 75);
            previous = current;
        }
    }

    @Test public void staticOrFullTracksStayAtTheOrigin() {
        assertEquals(0, offset(100, 100, 100, 10));
        assertEquals(0, offset(100, 80, 100, 10));
        assertEquals(0, offset(5, 400, 5, 395));
    }
}

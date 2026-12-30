package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class HopperDeltaTest {
    @Test public void pushRequiresSuccessfulReturnAndOneDebit() {
        Object iron = new Object();
        HopperDelta delta = new HopperDelta();
        delta.reset();
        delta.capture(0, iron, 8);
        delta.check(0, iron, 7);
        assertNull(delta.result(false));
        assertSame(iron, delta.result(true));
        delta.reset();
        delta.capture(0, iron, 1);
        delta.check(0, null, 0);
        assertSame(iron, delta.result(true));
        delta.reset();
        delta.capture(0, iron, 1);
        delta.check(0, iron, 1);
        assertNull(delta.result(true));
    }

    @Test public void ambiguousOrReplacedStacksDoNotProveTransfer() {
        Object iron = new Object(), stone = new Object();
        HopperDelta delta = new HopperDelta();
        delta.reset();
        delta.capture(0, iron, 2);
        delta.capture(1, stone, 5);
        delta.check(0, iron, 1);
        delta.check(1, stone, 4);
        assertNull(delta.result(true));
        delta.reset();
        delta.check(0, stone, 1);
        assertNull(delta.result(true));
        delta.reset();
        delta.check(1, stone, 3);
        assertNull(delta.result(true));
    }

    @Test public void nestedPushPreservesTheOuterDebit() {
        HopperDelta.Frames frames = new HopperDelta.Frames();
        Object iron = new Object(), stone = new Object();
        frames.push(1, iron).capture(0, iron, 2);
        frames.push(1, stone).capture(0, stone, 1);
        HopperDelta inner = frames.pop(stone);
        inner.check(0, null, 0);
        assertSame(stone, inner.result(true));
        HopperDelta outer = frames.pop(iron);
        outer.check(0, iron, 1);
        assertSame(iron, outer.result(true));
        assertNull(frames.pop(iron));
    }

    @Test public void cancelledHandlerCannotPoisonLaterPushes() {
        HopperDelta.Frames frames = new HopperDelta.Frames();
        Object source = new Object();
        HopperDelta outer = frames.push(1, source);
        frames.push(1, new Object());
        assertSame(outer, frames.pop(source));
        for (int i = 0; i < 40; i++) frames.push(2, new Object());
        assertNull(frames.pop(source));
        HopperDelta next = frames.push(2, source);
        assertNotNull(next);
        assertSame(next, frames.pop(source));
        assertNotNull(frames.push(3, source));
        assertNotNull(frames.pop(source));
    }
}

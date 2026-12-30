package dev.nstut.questweft;

/** Only valid inside the vanilla one-item push. A generic inventory change proves nothing. */
final class HopperDelta {
    /** A modded destination may synchronously trigger another hopper before returning. */
    static final class Frames {
        private final HopperDelta[] stack = new HopperDelta[32];
        private int depth;
        private long tick;
        private int first;

        HopperDelta push(long gameTime, Object source) {
            // Other mods can cancel after HEAD and bypass RETURN. Never retain a block entity.
            if (tick != gameTime) {
                tick = gameTime;
                depth = 0;
            }
            if (depth == stack.length) {
                // Drop the oldest abandoned entry, preserving new pushes even on a busy tick.
                first = (first + 1) % stack.length;
                depth--;
            }
            int index = (first + depth++) % stack.length;
            if (stack[index] == null) stack[index] = new HopperDelta();
            if (stack[index].source == null || stack[index].source.get() != source)
                stack[index].source = new java.lang.ref.WeakReference<>(source);
            stack[index].reset();
            return stack[index];
        }

        HopperDelta pop(Object source) {
            for (int i = depth - 1; i >= 0; i--) {
                HopperDelta frame = stack[(first + i) % stack.length];
                if (frame.source.get() == source) {
                    depth = i;
                    return frame;
                }
            }
            return null;
        }
    }

    private final Object[] type = new Object[5];
    private final int[] count = new int[5];
    private java.lang.ref.WeakReference<Object> source;
    private Object removed;
    private boolean valid;

    void reset() { valid = true; removed = null; }
    void close() { valid = false; removed = null; }

    void capture(int slot, Object item, int size) {
        type[slot] = item;
        count[slot] = size;
    }

    void check(int slot, Object item, int size) {
        if (count[slot] == size && (size == 0 || type[slot] == item)) return;
        if (removed != null || size < 0 || count[slot] - size != 1 || (size != 0 && type[slot] != item)) {
            valid = false;
        } else removed = type[slot];
    }

    Object result(boolean committed) { return committed && valid ? removed : null; }
}

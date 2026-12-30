package dev.nstut.questweft;

import java.io.*;
import java.util.*;

/** Per-world partial orders. World game time pauses while the server is stopped. */
final class WindowStore {
    private static final int FORMAT = 1;
    private final Map<String, Window> orders = new LinkedHashMap<>();
    private long clock = -1;
    private final Runnable dirty;

    WindowStore(Runnable dirty) { this.dirty = dirty; }

    private void advance(long now) {
        if (now < clock && !orders.isEmpty()) {
            orders.clear();
            dirty.run();
        }
        clock = now;
    }

    // Rotate a bounded group so even a team that never reconnects is eventually removed.
    synchronized void prune(long now) {
        advance(now);
        for (int i = Math.min(8, orders.size()); i > 0; i--) {
            Iterator<Map.Entry<String, Window>> it = orders.entrySet().iterator();
            Map.Entry<String, Window> entry = it.next();
            String key = entry.getKey();
            Window value = entry.getValue();
            it.remove();
            if (value.obsolete(now)) dirty.run();
            else orders.put(key, value);
        }
    }

    synchronized long update(String key, long now, int width, long target, long progress, boolean add) {
        return update(key, now, width, target, progress, add ? 1L : 0L);
    }

    synchronized long update(String key, long now, int width, long target, long progress, long amount) {
        boolean add = amount > 0;
        // Modified UTF-8 takes at most three bytes per Java character.
        if (key.length() > 21845) return 0;
        advance(now);
        Window history = orders.get(key);
        if (history == null && !add && progress == 0) return 0;
        if (history == null || history.obsolete(now)) history = new Window();
        long next = history.update((int) now, width, target, progress, amount);
        if (next == 0 || next == target) {
            if (orders.remove(key) != null) dirty.run();
        } else {
            orders.put(key, history);
            if (add || next != progress) {
                history.changedAt = now;
                dirty.run();
            }
        }
        return next;
    }

    synchronized long contract(String key, long now, int width, long quota, long progress,
                               long amount, long count, boolean consecutive, int sustain) {
        if (sustain == 0) return contract(key, now, width, quota, progress, amount, count, consecutive);
        if (sustain < 0 || consecutive || now < 0 || width < 1 || width > Window.LIMIT
                || quota < 1 || key.length() > 21840) return 0;
        advance(now);
        String id = "hold/" + key;
        Window history = orders.get(id);
        if (history == null && amount <= 0 && progress == 0) return 0;
        if (history == null || history.obsolete(now)) history = new Window();
        long before = history.changedAt;
        long next = history.sustain(now, width, quota, sustain, progress, amount);
        if (next == 0 || next == sustain + 1L) {
            if (orders.remove(id) != null) dirty.run();
        } else {
            orders.put(id, history);
            if (amount > 0 || next != progress || before != now) dirty.run();
        }
        return next;
    }

    synchronized long current(String key, long now, int width, long target, long progress, int sustain, boolean best) {
        if (now < clock) return 0;
        Window window = orders.get((best ? "best/" : sustain > 0 ? "hold/" : "") + key);
        return window == null ? 0 : window.current(now, width, target, progress, sustain, best);
    }

    synchronized long measure(String key, long now, int width, long target, long progress, long amount,
                              long count, boolean consecutive, int sustain, boolean best) {
        if (!best) return contract(key, now, width, target, progress, amount, count, consecutive, sustain);
        if (consecutive || sustain != 0 || now < 0 || width < 1 || width > Window.LIMIT
                || target < 1 || key.length() > 21840 || progress < 0 || progress > target) return 0;
        advance(now);
        String id = "best/" + key;
        Window history = orders.get(id);
        if (progress == 0 || progress == target || history != null && history.obsolete(now)) {
            if (orders.remove(id) != null) dirty.run();
            history = null;
        }
        if (amount <= 0 || progress == target) return progress;
        if (history == null) history = new Window();
        long next = history.recordBest(now, width, target, progress, amount);
        if (next == target) orders.remove(id);
        else orders.put(id, history);
        // A below-peak event also changes which units can contribute after restart.
        dirty.run();
        return next;
    }

    /** Fixed intervals start on the first qualifying event. Excess never funds a future batch. */
    synchronized long contract(String key, long now, int width, long target, long progress,
                               long amount, long quota, boolean consecutive) {
        if (!consecutive) return update(key, now, width, target, progress, amount);
        if (width < 1 || width > Window.LIMIT / 2 || target < 1 || quota < 1 || target % quota != 0
                || now < 0 || key.length() > 21840) return 0;
        advance(now);
        String id = "pace/" + key;
        Window saved = orders.get(id);
        long start = now;
        long current = 0;
        if (saved != null && !saved.obsolete(now) && saved.matches(width * 2, target, progress)) {
            start = saved.changedAt;
            current = progress;
            if (now - start >= width) {
                if (current % quota != 0) {
                    start = now;
                    current = 0;
                } else if (amount > 0) {
                    start += width;
                    current = Quantity.add(current, amount, current + quota);
                    amount = 0;
                }
            }
        }
        if (amount > 0 && (current == 0 || current % quota != 0)) {
            long cap = current - current % quota + quota;
            current = Quantity.add(current, amount, cap);
        }
        if (current == 0 || current == target) {
            if (orders.remove(id) != null) dirty.run();
        } else if (saved == null || current != progress || saved.changedAt != start) {
            // One bucket stores the credited quantity and start of the most recent active period.
            // It expires after that period and one empty period. Existing saves remain readable.
            Window snapshot = new Window();
            snapshot.update((int) start, width * 2, target, 0, current);
            snapshot.changedAt = start;
            orders.put(id, snapshot);
            dirty.run();
        }
        return current;
    }

    synchronized byte[] save(long now) {
        if (now >= 0) advance(now);
        if (now >= 0) orders.values().removeIf(history -> history.obsolete(now));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(FORMAT);
            out.writeLong(clock);
            out.writeInt(orders.size());
            for (Map.Entry<String, Window> entry : orders.entrySet()) {
                out.writeUTF(entry.getKey());
                entry.getValue().write(out);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not save rolling orders", e);
        }
        return bytes.toByteArray();
    }

    synchronized void load(byte[] bytes) {
        orders.clear();
        clock = -1;
        if (bytes.length == 0) return;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != FORMAT) throw new IOException("Unknown window format");
            clock = in.readLong();
            int size = in.readInt();
            if (size < 0 || size > bytes.length / 38) throw new IOException("Invalid order count");
            for (int i = 0; i < size; i++) {
                String key = in.readUTF();
                Window value = Window.read(in);
                if (value.changedAt > clock) throw new IOException("Future event");
                if (orders.put(key, value) != null) throw new IOException("Duplicate order");
            }
            if (in.read() != -1) throw new IOException("Trailing bytes");
        } catch (IOException e) {
            orders.clear();
            java.util.logging.Logger.getLogger("Questweft").warning("Discarding invalid rolling history: " + e);
        }
    }
}

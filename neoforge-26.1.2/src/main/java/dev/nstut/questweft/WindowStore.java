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
        // Modified UTF-8 takes at most three bytes per Java character.
        if (key.length() > 21845) return 0;
        advance(now);
        Window history = orders.get(key);
        if (history == null && !add && progress == 0) return 0;
        if (history == null || history.obsolete(now)) history = new Window();
        long next = history.update((int) now, width, target, progress, add);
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

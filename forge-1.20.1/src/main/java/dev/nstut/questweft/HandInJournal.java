package dev.nstut.questweft;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

/** One world, one server thread. Never remove a terminal receipt: it is the replay guard. */
final class HandInJournal {
    enum Stage { PENDING, DEBITED, CREDITED, VOID, SETTLED, DAMAGED }
    record Request(UUID operation, UUID player, UUID team, long quest, long task, String item, int amount, long before) {
        Request {
            Objects.requireNonNull(operation);
            Objects.requireNonNull(team);
            if (item.isBlank() || amount < 1 || before < 0) throw new IllegalArgumentException("Invalid hand-in");
        }
    }
    record Entry(Request request, Stage stage) {
        boolean pending() { return stage != Stage.VOID && stage != Stage.SETTLED; }
    }

    private final Path directory;
    // Built once per server from disk. Keep unresolved entries only. Settlement re-reads the receipt.
    private record Fence(long id, UUID owner, boolean payer, boolean quest) {}
    private Map<Fence, Set<UUID>> blocked;
    private IOException indexFailure;
    private final Map<UUID, Integer> slots = new HashMap<>();
    private final List<Entry> unresolved = new ArrayList<>();
    static final int PAGE_SIZE = 20;
    record Page(int total, List<Entry> entries) {}

    Page page(int number) throws IOException {
        if (number < 1) throw new IllegalArgumentException("Page numbers start at one");
        prepare();
        int size = unresolved.size();
        long start = (long) (number - 1) * PAGE_SIZE;
        if (start >= size) return new Page(size, List.of());
        return new Page(size, List.copyOf(unresolved.subList((int) start, (int) Math.min(size, start + PAGE_SIZE))));
    }

    private static boolean blocks(Entry entry) {
        return entry.pending() && (entry.request().player() != null || entry.stage() != Stage.CREDITED);
    }

    UUID conflict(Request request) throws IOException {
        return conflict(request.task(), request.team(), request.player());
    }

    /** Prepare on ServerAboutToStartEvent, before any clients or gameplay ticks. */
    void prepare() throws IOException {
        if (indexFailure != null) throw indexFailure;
        if (blocked != null) return;
        try {
            blocked = new HashMap<>();
            for (var entry : scan(true)) index(entry);
        } catch (IOException failure) {
            indexFailure = new IOException("Cannot identify every receipt. Hand-ins and native reward claims are paused. "
                    + "Restore a consistent backup and restart. " + failure.getMessage(), failure);
            throw indexFailure;
        }
    }

    private void index(Entry entry) {
        var r = entry.request();
        // Direct page access, even with a large unresolved backlog. Fill a closed slot
        // from the tail so a settlement never has to shift all subsequent entries.
        if (entry.pending()) {
            var slot = slots.putIfAbsent(r.operation(), unresolved.size());
            if (slot == null) unresolved.add(entry);
            else unresolved.set(slot, entry);
        } else {
            var slot = slots.remove(r.operation());
            if (slot != null) {
                var last = unresolved.remove(unresolved.size() - 1);
                if (slot < unresolved.size()) {
                    unresolved.set(slot, last);
                    slots.put(last.request().operation(), slot);
                }
            }
        }
        indexScope(r, r.task(), false, blocks(entry));
        // Replacing a reward ID must not release a pending grant on its original quest.
        if (r.item().equals("shared_xp") || r.item().equals("shared_item")) indexScope(r, r.quest(), true, blocks(entry));
    }

    private void indexScope(Request r, long id, boolean quest, boolean active) {
        update(new Fence(id, r.team(), false, quest), r.operation(), active);
        if (r.player() != null) update(new Fence(id, r.player(), true, quest), r.operation(), active);
    }

    private void update(Fence key, UUID id, boolean active) {
        if (active) blocked.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(id);
        else {
            var ids = blocked.get(key);
            if (ids != null && ids.remove(id) && ids.isEmpty()) blocked.remove(key);
        }
    }

    UUID conflict(long id, UUID team, UUID payer) throws IOException {
        return lookup(id, team, payer, false);
    }

    UUID payoutConflict(long quest, UUID team, UUID payer) throws IOException {
        return lookup(quest, team, payer, true);
    }

    private UUID lookup(long id, UUID team, UUID payer, boolean quest) throws IOException {
        prepare();
        var matches = blocked.get(new Fence(id, team, false, quest));
        if (matches == null && payer != null) matches = blocked.get(new Fence(id, payer, true, quest));
        return matches == null ? null : matches.iterator().next();
    }

    boolean unavailable() { return indexFailure != null; }

    HandInJournal(Path directory) {
        this.directory = directory;
    }

    boolean begin(Request request) throws IOException {
        if (read(request.operation()) != null || conflict(request) != null) return false;
        write(new Entry(request, Stage.PENDING));
        return true;
    }

    boolean advance(UUID operation, Stage expected, Stage next) throws IOException {
        Entry entry = read(operation);
        if (entry == null || entry.stage() != expected) return false;
        if (!(expected == Stage.PENDING && (next == Stage.DEBITED || next == Stage.VOID)
                || expected == Stage.DEBITED && next == Stage.CREDITED)) return false;
        write(new Entry(entry.request(), next));
        return true;
    }

    // Acknowledge verified evidence only. This operation never calls a provider or grants a reward.
    boolean resolve(UUID operation, boolean authorized, boolean paid) throws IOException {
        if (!authorized) return false;
        Entry entry = read(operation);
        if (entry == null || !entry.pending()) return false;
        write(new Entry(entry.request(), paid ? Stage.SETTLED : Stage.VOID));
        return true;
    }

    List<Entry> open() throws IOException { return scan(false); }

    private List<Entry> scan(boolean indexing) throws IOException {
        List<Entry> open = new ArrayList<>();
        if (Files.notExists(directory)) return open;
        var scanned = new HashSet<UUID>();
        try (var files = Files.newDirectoryStream(directory, "*.{receipt,guard}")) {
            for (var file : files) {
                String name = file.getFileName().toString();
                UUID id = UUID.fromString(name.substring(0, name.indexOf('.')));
                if (!name.equals(id + ".receipt") && !name.equals(id + ".guard"))
                    throw new IOException("Noncanonical receipt filename " + name);
                if (!scanned.add(id)) continue;
                Entry entry;
                try {
                    entry = read(id);
                } catch (IOException damage) {
                    // A separate checksummed copy identifies the affected team, payer and task.
                    // It can only fence an operation, never authorize recovery or settlement.
                    entry = read(id, guard(id));
                    if (entry == null || entry.stage() != Stage.PENDING)
                        throw new IOException("Unreadable receipt without a valid guard " + id, damage);
                    entry = new Entry(entry.request(), Stage.DAMAGED);
                    System.getLogger(HandInJournal.class.getName()).log(System.Logger.Level.ERROR,
                            "Damaged hand-in " + id + ", preserving its payment fence", damage);
                }
                if (entry == null) throw new IOException("Receipt disappeared during scan " + id);
                if (indexing && Files.notExists(guard(id)))
                    write(new Entry(entry.request(), Stage.PENDING), guard(id));
                if (entry.pending()) open.add(entry);
            }
        } catch (DirectoryIteratorException failure) {
            throw failure.getCause();
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid receipt filename", e);
        }
        return open;
    }

    private Path file(UUID operation) { return directory.resolve(operation + ".receipt"); }

    private Path guard(UUID operation) { return directory.resolve(operation + ".guard"); }

    Entry read(UUID operation) throws IOException {
        var entry = read(operation, file(operation));
        // A crash can leave only the initial guard. Its presence is never authority to pay.
        if (entry == null && !Files.notExists(guard(operation)))
            throw new IOException("Missing receipt for guarded hand-in " + operation);
        return entry;
    }

    private Entry read(UUID operation, Path source) throws IOException {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(source);
        } catch (NoSuchFileException missing) {
            return null;
        }
        CRC32 crc = new CRC32();
        if (bytes.length < Long.BYTES) throw new EOFException("Truncated receipt " + operation);
        crc.update(bytes, 0, bytes.length - Long.BYTES);
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != 1 || !operation.equals(UUID.fromString(in.readUTF())))
                throw new IOException("Wrong receipt " + operation);
            UUID player = in.readBoolean() ? UUID.fromString(in.readUTF()) : null;
            Request request = new Request(operation, player, UUID.fromString(in.readUTF()),
                    in.readLong(), in.readLong(), in.readUTF(), in.readInt(), in.readLong());
            Stage stage = Stage.valueOf(in.readUTF());
            if (in.readLong() != crc.getValue() || in.read() != -1) throw new IOException("Damaged receipt " + operation);
            return new Entry(request, stage);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid receipt " + operation, e);
        }
    }

    private void write(Entry entry) throws IOException {
        UUID id = entry.request().operation();
        if (indexFailure != null) throw indexFailure;
        if (entry.stage() == Stage.PENDING) {
            write(entry, guard(id));
            // A failed receipt write still leaves a durable guard. Fence it immediately.
            if (blocked != null) index(entry);
        }
        write(entry, file(id));
        if (blocked != null) index(entry);
    }

    private void write(Entry entry, Path target) throws IOException {
        Request request = entry.request();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "hand-in-", ".tmp");
        try {
            try (var stream = new FileOutputStream(temporary.toFile())) {
                CRC32 crc = new CRC32();
                var out = new DataOutputStream(new java.util.zip.CheckedOutputStream(stream, crc));
                out.writeInt(1);
                out.writeUTF(request.operation().toString());
                out.writeBoolean(request.player() != null);
                if (request.player() != null) out.writeUTF(request.player().toString());
                out.writeUTF(request.team().toString());
                out.writeLong(request.quest());
                out.writeLong(request.task());
                out.writeUTF(request.item());
                out.writeInt(request.amount());
                out.writeLong(request.before());
                out.writeUTF(entry.stage().name());
                out.writeLong(crc.getValue());
                out.flush();
                stream.getChannel().force(true);
            }
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}

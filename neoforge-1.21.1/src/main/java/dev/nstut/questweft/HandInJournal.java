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
    // Built once per server from disk. Live writes maintain team, payer and operator indexes.
    private record Fence(long task, UUID owner, boolean payer) {}
    private final Map<Fence, Set<UUID>> fences = new HashMap<>();
    private final NavigableMap<UUID, Entry> pending = new TreeMap<>();
    private boolean prepared;
    private IOException indexFailure;

    private static boolean blocks(Entry entry) {
        return entry.pending() && (entry.request().player() != null || entry.stage() != Stage.CREDITED);
    }

    UUID conflict(Request request) throws IOException {
        return conflict(request.task(), request.team(), request.player());
    }

    private void index(Entry entry) {
        var r = entry.request();
        if (entry.pending()) pending.put(r.operation(), entry);
        else pending.remove(r.operation());
        if (r.item().equals("shared_xp")) {
            index(new Fence(r.quest(), r.team(), false), r.operation(), blocks(entry));
            if (r.player() != null) index(new Fence(r.quest(), r.player(), true), r.operation(), blocks(entry));
        }
        index(new Fence(r.task(), r.team(), false), r.operation(), blocks(entry));
        if (r.player() != null) index(new Fence(r.task(), r.player(), true), r.operation(), blocks(entry));
    }

    private void index(Fence key, UUID id, boolean add) {
        if (add) fences.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(id);
        else {
            var set = fences.get(key);
            if (set != null && set.remove(id) && set.isEmpty()) fences.remove(key);
        }
    }

    // Called from ServerAboutToStartEvent, before players can join. Never redo a failed scan in a tick.
    boolean ready() {
        if (!prepared) {
            prepared = true;
            try {
                for (var entry : scan(true)) index(entry);
            } catch (IOException | DirectoryIteratorException | SecurityException failure) {
                unavailable(failure);
            }
        }
        return indexFailure == null;
    }

    private void unavailable(Exception failure) {
        indexFailure = new IOException("Unidentified receipt damage in " + directory
                + ". All reward claims and payments are paused. Restore matching receipt and guard files, then restart.", failure);
        System.getLogger(HandInJournal.class.getName()).log(System.Logger.Level.ERROR,
                indexFailure.getMessage(), failure);
    }

    UUID conflict(long id, UUID team, UUID payer) throws IOException {
        if (!ready()) throw indexFailure;
        var ids = fences.get(new Fence(id, team, false));
        if (ids == null && payer != null) ids = fences.get(new Fence(id, payer, true));
        return ids == null ? null : ids.iterator().next();
    }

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

    // Sorted exclusive cursor. Listing one page never reads the historical directory.
    record Page(List<Entry> entries, int total, UUID next) {}
    Page page(UUID after) throws IOException {
        if (!ready()) throw indexFailure;
        var iterator = (after == null ? pending : pending.tailMap(after, false)).values().iterator();
        var rows = new ArrayList<Entry>(10);
        while (rows.size() < 10 && iterator.hasNext()) rows.add(iterator.next());
        return new Page(List.copyOf(rows), pending.size(),
                iterator.hasNext() ? rows.getLast().request().operation() : null);
    }

    List<Entry> open() throws IOException { return scan(false); }

    private List<Entry> scan(boolean indexing) throws IOException {
        List<Entry> open = new ArrayList<>();
        if (Files.notExists(directory)) return open;
        var visited = new HashSet<UUID>();
        try (var files = Files.newDirectoryStream(directory, "*.{receipt,guard}")) {
            for (var file : files) {
                String name = file.getFileName().toString();
                UUID id = UUID.fromString(name.substring(0, name.indexOf('.')));
                if (!file.equals(file(id)) && !file.equals(guard(id)))
                    throw new IOException("Noncanonical receipt filename " + name);
                if (!visited.add(id)) continue;
                Entry entry;
                try {
                    entry = read(id);
                    if (entry == null) throw new IOException("Disappeared receipt " + id);
                } catch (IOException damage) {
                    // A separate checksummed copy identifies the affected team, payer and task.
                    // It can only fence an operation, never authorize recovery or settlement.
                    entry = read(id, guard(id));
                    if (entry == null || entry.stage() != Stage.PENDING) throw damage;
                    entry = new Entry(entry.request(), Stage.DAMAGED);
                    System.getLogger(HandInJournal.class.getName()).log(System.Logger.Level.ERROR,
                            "Damaged hand-in " + id + ", preserving its payment fence", damage);
                }
                if (indexing && entry != null && Files.notExists(guard(id)))
                    write(new Entry(entry.request(), Stage.PENDING), guard(id));
                if (entry != null && entry.pending()) open.add(entry);
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid receipt filename", e);
        }
        return open;
    }

    private Path file(UUID operation) { return directory.resolve(operation + ".receipt"); }

    private Path guard(UUID operation) { return directory.resolve(operation + ".guard"); }

    Entry read(UUID operation) throws IOException {
        var entry = read(operation, file(operation));
        if (entry == null && !Files.notExists(guard(operation)))
            throw new IOException("Missing receipt for guarded payment " + operation);
        return entry;
    }

    private Entry read(UUID operation, Path source) throws IOException {
        byte[] bytes;
        try {
            if (Files.size(source) > 66000) throw new IOException("Oversized receipt " + operation);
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
        } catch (EOFException e) {
            throw new IOException("Truncated receipt " + operation, e);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid receipt " + operation, e);
        }
    }

    private void write(Entry entry) throws IOException {
        UUID id = entry.request().operation();
        if (!ready()) throw indexFailure;
        if (entry.stage() == Stage.PENDING) {
            write(entry, guard(id));
            index(entry); // Keep the fence even if the second atomic rename fails.
        }
        write(entry, file(id));
        index(entry);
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

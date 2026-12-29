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
    // Built once per server from disk. Operator listings always re-read the receipts.
    private Map<UUID, Entry> blocked;
    private IOException indexFailure;

    private static boolean blocks(Entry entry) {
        return entry.pending() && (entry.request().player() != null || entry.stage() != Stage.CREDITED);
    }

    UUID conflict(Request request) throws IOException {
        return conflict(request.task(), request.team(), request.player());
    }

    UUID conflict(long id, UUID team, UUID payer) throws IOException {
        if (indexFailure != null) throw indexFailure;
        if (blocked == null) {
            try {
                blocked = new HashMap<>();
                for (var entry : scan(true)) {
                    if (blocks(entry)) blocked.put(entry.request().operation(), entry);
                }
            } catch (IOException failure) {
                indexFailure = failure;
                throw failure;
            }
        }
        for (var entry : blocked.values()) {
            var other = entry.request();
            if (other.task() == id && (other.team().equals(team)
                    || payer != null && payer.equals(other.player())))
                return other.operation();
        }
        return null;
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

    List<Entry> open() throws IOException { return scan(false); }

    private List<Entry> scan(boolean indexing) throws IOException {
        List<Entry> open = new ArrayList<>();
        if (Files.notExists(directory)) return open;
        var scanned = new HashSet<UUID>();
        try (var files = Files.newDirectoryStream(directory, "*.{receipt,guard}")) {
            for (var file : files) {
                String name = file.getFileName().toString();
                UUID id = UUID.fromString(name.substring(0, name.indexOf('.')));
                if (!scanned.add(id)) continue;
                Entry entry;
                try {
                    entry = read(id);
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
        if (entry.stage() == Stage.PENDING) write(entry, guard(id));
        write(entry, file(id));
        if (blocked != null) {
            if (blocks(entry)) blocked.put(id, entry);
            else blocked.remove(id);
        }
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

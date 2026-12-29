package dev.nstut.questweft;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

/** One world, one server thread. Never remove a terminal receipt: it is the replay guard. */
final class HandInJournal {
    enum Stage { PENDING, DEBITED, CREDITED, VOID, SETTLED, DAMAGED }
    static final class Request {
        private final UUID operation;
        private final UUID player;
        private final UUID team;
        private final long quest;
        private final long task;
        private final String item;
        private final int amount;
        private final long before;

        Request(UUID operation, UUID player, UUID team, long quest, long task, String item, int amount, long before) {
            Objects.requireNonNull(operation);
            Objects.requireNonNull(team);
            if (item.trim().isEmpty() || amount < 1 || before < 0) throw new IllegalArgumentException("Invalid hand-in");
            this.operation = operation;
            this.player = player;
            this.team = team;
            this.quest = quest;
            this.task = task;
            this.item = item;
            this.amount = amount;
            this.before = before;
        }

        UUID operation() { return operation; }
        UUID player() { return player; }
        UUID team() { return team; }
        long quest() { return quest; }
        long task() { return task; }
        String item() { return item; }
        int amount() { return amount; }
        long before() { return before; }

        @Override public boolean equals(Object value) {
            if (!(value instanceof Request)) return false;
            Request other = (Request) value;
            return Objects.equals(operation, other.operation)
                    && Objects.equals(player, other.player)
                    && Objects.equals(team, other.team)
                    && Objects.equals(quest, other.quest)
                    && Objects.equals(task, other.task)
                    && Objects.equals(item, other.item)
                    && Objects.equals(amount, other.amount)
                    && Objects.equals(before, other.before);
        }

        @Override public int hashCode() { return Objects.hash(operation, player, team, quest, task, item, amount, before); }
    }

    static final class Entry {
        private final Request request;
        private final Stage stage;

        Entry(Request request, Stage stage) {
            this.request = request;
            this.stage = stage;
        }

        Request request() { return request; }
        Stage stage() { return stage; }
        boolean pending() { return stage != Stage.VOID && stage != Stage.SETTLED; }

        @Override public boolean equals(Object value) {
            if (!(value instanceof Entry)) return false;
            Entry other = (Entry) value;
            return Objects.equals(request, other.request)
                    && Objects.equals(stage, other.stage);
        }

        @Override public int hashCode() { return Objects.hash(request, stage); }
    }

    private final Path directory;
    // Built once per server from disk. Operator listings always re-read the receipts.
    private Map<UUID, Entry> blocked;
    private IOException indexFailure;
    private static final int RECEIPT = 1;
    private static final int GUARD = 0x47554152; // distinct header prevents treating a guard as a receipt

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
                Map<UUID, Entry> index = new HashMap<>();
                for (Entry entry : scan(true)) {
                    if (blocks(entry)) index.put(entry.request().operation(), entry);
                }
                blocked = index;
            } catch (IOException failure) {
                // Never rely on a partial index or rescan damaged files on every FTB claim.
                indexFailure = failure;
                throw failure;
            }
        }
        for (Entry entry : blocked.values()) {
            Request other = entry.request();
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
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.{receipt,guard}")) {
            for (Path path : files) {
                String name = path.getFileName().toString();
                int dot = name.lastIndexOf('.');
                UUID id = UUID.fromString(name.substring(0, dot));
                if (!name.substring(0, dot).equals(id.toString())) throw new IOException("Invalid hand-in filename " + name);
                // Inspect an orphan guard too. A stop between the two moves must reserve the UUID.
                if (name.endsWith(".guard") && Files.exists(file(id))) continue;
                Entry entry;
                try {
                    entry = read(id);
                    if (entry == null) throw new IOException("Missing hand-in " + id);
                } catch (IOException damage) {
                    // A checksummed guard can only block payment. Never reconstruct progress from it.
                    entry = read(id, guard(id), GUARD);
                    if (entry == null || entry.stage() != Stage.PENDING) throw damage;
                    entry = new Entry(entry.request(), Stage.DAMAGED);
                    java.util.logging.Logger.getLogger(HandInJournal.class.getName()).log(
                            java.util.logging.Level.SEVERE, "Damaged hand-in " + id + ", blocking retries", damage);
                }
                if (indexing && Files.notExists(guard(id))) {
                    // Upgrade receipts created before guards were introduced without changing them.
                    write(new Entry(entry.request(), Stage.PENDING), guard(id), GUARD);
                }
                if (entry.pending()) open.add(entry);
            }
        } catch (DirectoryIteratorException e) {
            throw e.getCause();
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid hand-in filename", e);
        }
        return open;
    }

    private Path file(UUID operation) { return directory.resolve(operation + ".receipt"); }
    private Path guard(UUID operation) { return directory.resolve(operation + ".guard"); }

    Entry read(UUID operation) throws IOException {
        Entry entry = read(operation, file(operation), RECEIPT);
        if (entry == null && !Files.notExists(guard(operation))) throw new IOException("Missing receipt " + operation);
        return entry;
    }

    private Entry read(UUID operation, Path source, int header) throws IOException {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(source);
        } catch (NoSuchFileException missing) {
            return null;
        }
        CRC32 crc = new CRC32();
        if (bytes.length < Long.BYTES) throw new EOFException("Truncated receipt " + operation);
        crc.update(bytes, 0, bytes.length - Long.BYTES);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != header || !operation.equals(UUID.fromString(in.readUTF())))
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
        try {
            if (entry.stage() == Stage.PENDING) write(entry, guard(id), GUARD);
            write(entry, file(id), RECEIPT);
        } catch (IOException failure) {
            blocked = null; // The guard might have reached disk before the receipt.
            throw failure;
        }
        if (blocked != null) {
            if (blocks(entry)) blocked.put(id, entry);
            else blocked.remove(id);
        }
    }

    private void write(Entry entry, Path target, int header) throws IOException {
        Request request = entry.request();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "hand-in-", ".tmp");
        try {
            try (FileOutputStream stream = new FileOutputStream(temporary.toFile())) {
                CRC32 crc = new CRC32();
                DataOutputStream out = new DataOutputStream(new java.util.zip.CheckedOutputStream(stream, crc));
                out.writeInt(header);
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

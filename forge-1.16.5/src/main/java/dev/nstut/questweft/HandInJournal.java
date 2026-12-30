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

        @Override public int hashCode() {
            return Objects.hash(operation, player, team, quest, task, item, amount, before);
        }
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

        @Override public boolean equals(Object value) {
            if (!(value instanceof Entry)) return false;
            Entry other = (Entry) value;
            return Objects.equals(request, other.request)
                    && Objects.equals(stage, other.stage);
        }

        @Override public int hashCode() {
            return Objects.hash(request, stage);
        }
        boolean pending() { return stage != Stage.VOID && stage != Stage.SETTLED; }
    }

    private final Path directory;
    // Built once per server from disk. Operator cursors visit pending entries only.
    static final int PAGE_SIZE = 10;
    private final java.util.NavigableMap<UUID, Entry> pending = new java.util.TreeMap<>();
    private boolean prepared;
    private final Index teams = new Index(), players = new Index();

    // Quest fences survive deletion of the original reward or replacement of its ID.
    private final Index xpTeams = new Index(), xpPlayers = new Index();

    // Several legacy receipts can fence the same task. Settling one must not clear the rest.
    private static final class Index {
        private final Map<UUID, Map<Long, Set<UUID>>> entries = new HashMap<>();

        void update(UUID owner, long key, Request request, boolean add) {
            if (owner == null) return;
            if (add) {
                entries.computeIfAbsent(owner, ignored -> new HashMap<>())
                        .computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(request.operation());
                return;
            }
            Map<Long, Set<UUID>> tasks = entries.get(owner);
            if (tasks == null) return;
            Set<UUID> ids = tasks.get(key);
            if (ids == null) return;
            ids.remove(request.operation());
            if (ids.isEmpty()) tasks.remove(key);
            if (tasks.isEmpty()) entries.remove(owner);
        }

        UUID find(UUID owner, long task) {
            Map<Long, Set<UUID>> tasks = entries.get(owner);
            Set<UUID> ids = tasks == null ? null : tasks.get(task);
            return ids == null ? null : ids.iterator().next();
        }
    }

    private void index(Entry entry) {
        Request request = entry.request();
        if (entry.pending()) pending.put(request.operation(), entry);
        else pending.remove(request.operation());
        teams.update(request.team(), request.task(), request, blocks(entry));
        players.update(request.player(), request.task(), request, blocks(entry));
        if ("shared_xp".equals(request.item())) {
            xpTeams.update(request.team(), request.quest(), request, entry.pending());
            xpPlayers.update(request.player(), request.quest(), request, entry.pending());
        }
    }
    private IOException indexFailure;

    private static boolean blocks(Entry entry) {
        return entry.pending() && (entry.request().player() != null || entry.stage() != Stage.CREDITED);
    }

    UUID conflict(Request request) throws IOException {
        return conflict(request.task(), request.team(), request.player());
    }

    UUID conflict(long id, UUID team, UUID payer) throws IOException {
        prepare();
        UUID conflict = teams.find(team, id);
        return conflict != null ? conflict : players.find(payer, id);
    }

    UUID payoutConflict(long quest, UUID team, UUID payer) throws IOException {
        prepare();
        UUID conflict = xpTeams.find(team, quest);
        return conflict != null ? conflict : xpPlayers.find(payer, quest);
    }

    void prepare() throws IOException {
        if (indexFailure != null) throw indexFailure;
        if (prepared) return;
        try {
            scan();
            prepared = true;
        } catch (IOException | DirectoryIteratorException failure) {
            indexFailure = new IOException("Untrusted hand-in history in " + directory
                    + ". Hand-ins and FTB reward claims suspended. Restore a consistent backup and restart.", failure);
            throw indexFailure;
        }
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

    List<Entry> open() throws IOException { return page(null).rows; }

    static final class Page {
        final List<Entry> rows = new ArrayList<>(PAGE_SIZE);
        final int total;
        final UUID next;

        Page(java.util.Iterator<Entry> cursor, int total) {
            this.total = total;
            while (rows.size() < PAGE_SIZE && cursor.hasNext()) rows.add(cursor.next());
            next = cursor.hasNext() ? rows.get(rows.size() - 1).request().operation() : null;
        }
    }

    Page page(UUID after) throws IOException {
        prepare();
        return new Page((after == null ? pending : pending.tailMap(after, false)).values().iterator(), pending.size());
    }

    private void scan() throws IOException {
        if (Files.notExists(directory)) return;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.{receipt,guard}")) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                UUID id = UUID.fromString(name.substring(0, name.indexOf('.')));
                if (!file.equals(file(id)) && !file.equals(guard(id))) throw new IOException("Invalid receipt " + name);
                if (file.equals(guard(id)) && Files.exists(file(id))) continue;
                Entry entry;
                try {
                    entry = read(id);
                    if (entry == null) throw new IOException("Missing receipt " + id);
                } catch (IOException damage) {
                    // A guard can only block its original task for the payer and team.
                    // Recovery and settlement always require the actual receipt.
                    entry = read(id, guard(id));
                    if (entry == null || entry.stage() != Stage.PENDING) throw damage;
                    entry = new Entry(entry.request(), Stage.DAMAGED);
                    java.util.logging.Logger.getLogger(HandInJournal.class.getName()).log(
                            java.util.logging.Level.SEVERE, "Damaged hand-in " + id + ", preserving payment fence", damage);
                }
                if (Files.notExists(guard(id)))
                    write(new Entry(entry.request(), Stage.PENDING), guard(id));
                index(entry);
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid receipt filename", e);
        }
    }

    private Path file(UUID operation) { return directory.resolve(operation + ".receipt"); }

    private Path guard(UUID operation) { return directory.resolve(operation + ".guard"); }

    Entry recovery(UUID operation) throws IOException {
        // A task without rewards may bypass payoutClear's conflict checks.
        prepare();
        return read(operation);
    }

    Entry read(UUID operation) throws IOException {
        Entry entry = read(operation, file(operation));
        if (entry == null && !Files.notExists(guard(operation))) throw new IOException("Missing receipt " + operation);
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
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != 1 || !operation.equals(UUID.fromString(in.readUTF())))
                throw new IOException("Wrong receipt " + operation);
            UUID player = in.readBoolean() ? UUID.fromString(in.readUTF()) : null;
            Request request = new Request(operation, player, UUID.fromString(in.readUTF()),
                    in.readLong(), in.readLong(), in.readUTF(), in.readInt(), in.readLong());
            Stage stage = Stage.valueOf(in.readUTF());
            if (stage == Stage.DAMAGED) throw new IOException("Invalid persisted damage marker");
            if (in.readLong() != crc.getValue() || in.read() != -1) throw new IOException("Damaged receipt " + operation);
            return new Entry(request, stage);
        } catch (EOFException e) {
            throw new IOException("Truncated receipt " + source, e);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid receipt " + operation, e);
        }
    }

    private void write(Entry entry) throws IOException {
        UUID id = entry.request().operation();
        if (entry.stage() == Stage.PENDING) write(entry, guard(id));
        write(entry, file(id));
        if (prepared) index(entry);
    }

    private void write(Entry entry, Path target) throws IOException {
        Request request = entry.request();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "hand-in-", ".tmp");
        try {
            try (FileOutputStream stream = new FileOutputStream(temporary.toFile())) {
                CRC32 crc = new CRC32();
                DataOutputStream out = new DataOutputStream(new java.util.zip.CheckedOutputStream(stream, crc));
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

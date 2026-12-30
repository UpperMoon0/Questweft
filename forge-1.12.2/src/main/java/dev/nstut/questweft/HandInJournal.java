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
    private Index index;
    private volatile Thread loader;
    private volatile boolean stopping;

    static boolean cancelledScan(boolean stopping, Throwable failure) {
        if (!stopping) return false;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.nio.channels.ClosedByInterruptException
                    || cause instanceof InterruptedIOException) return true;
        }
        return false;
    }

    static final class Preparing extends IOException {
        Preparing() { super("Payment and reward checks are starting. Try again after receipt verification."); }
    }

    boolean preparing() { return loader != null; }

    // One worker per world. No game objects cross the thread boundary. The volatile
    // release publishes both a complete index and any failure before gameplay reads.
    void start() {
        if (preparing() || index != null || indexFailure != null) return;
        Thread thread = new Thread(() -> {
            long started = System.nanoTime();
            try {
                buildIndex();
                HandIns.LOG.info("Prepared hand-in index in {} ns, {} blocking receipts",
                        System.nanoTime() - started, indexedPending());
            } catch (Exception failure) {
                if (indexFailure == null) indexFailure = new IOException("Receipt index unavailable", failure);
                if (cancelledScan(stopping, failure)) {
                    HandIns.LOG.info("World unloaded during receipt verification. Verification will restart on the next load.");
                    return;
                }
                HandIns.LOG.error("Receipt index unavailable. Payments and reward claims blocked. "
                        + "Restore verified receipts and restart the server.", failure);
            } finally {
                loader = null;
            }
        }, "Questweft receipt verification");
        thread.setDaemon(true);
        loader = thread;
        thread.start();
    }

    void stop() {
        Thread thread = loader;
        if (thread != null) {
            stopping = true;
            thread.interrupt();
        }
    }

    private void requireReady() throws Preparing {
        if (preparing()) throw new Preparing();
    }

    private IOException indexFailure;
    private volatile UUID failedOperation;
    private static final int RECEIPT = 1;
    private static final int GUARD = 0x47554152; // distinct header prevents treating a guard as a receipt

    // Team and payer UUIDs are different namespaces. Keep multiple IDs in case older
    // receipts overlap. Settling one must never silently release the other.
    private static final class Index {
        // Provider CREDITED entries remain visible for reconciliation but do not block new operations.
        private final NavigableMap<UUID, Entry> open = new TreeMap<>();
        private final Map<UUID, Request> blocked = new HashMap<>();
        private final Map<UUID, Map<Long, Set<UUID>>> teams = new HashMap<>();
        private final Map<UUID, Map<Long, Set<UUID>>> players = new HashMap<>();

        // FTB can reset a repeatable quest before we can verify the manual XP grant.
        // Keep the payment fence independent of the current task and reward definitions.
        private final Map<UUID, Map<Long, Set<UUID>>> teamClaims = new HashMap<>();
        private final Map<UUID, Map<Long, Set<UUID>>> playerClaims = new HashMap<>();

        private void update(Request r, boolean add) {
            update(teams, r.team(), r.task(), r, add);
            update(players, r.player(), r.task(), r, add);
            if ("shared_xp".equals(r.item())) {
                update(teamClaims, r.team(), r.quest(), r, add);
                update(playerClaims, r.player(), r.quest(), r, add);
            }
        }

        private static void update(Map<UUID, Map<Long, Set<UUID>>> subjects, UUID subject, long key,
                                   Request r, boolean add) {
            if (subject == null) return;
            if (add) {
                subjects.computeIfAbsent(subject, ignored -> new HashMap<>())
                        .computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(r.operation());
            } else {
                Map<Long, Set<UUID>> tasks = subjects.get(subject);
                Set<UUID> ids = tasks.get(key);
                ids.remove(r.operation());
                if (ids.isEmpty()) tasks.remove(key);
                if (tasks.isEmpty()) subjects.remove(subject);
            }
        }

        void put(Entry entry) {
            Request r = entry.request();
            if (entry.pending()) open.put(r.operation(), entry);
            else open.remove(r.operation());
            Request old = blocked.remove(r.operation());
            if (old != null) update(old, false);
            if (entry.pending() && (r.player() != null || entry.stage() != Stage.CREDITED)) {
                blocked.put(r.operation(), r);
                update(r, true);
            }
        }

        static UUID find(Map<UUID, Map<Long, Set<UUID>>> subjects, UUID subject, long task) {
            Map<Long, Set<UUID>> tasks = subjects.get(subject);
            Set<UUID> ids = tasks == null ? null : tasks.get(task);
            return ids == null ? null : ids.iterator().next();
        }
    }

    /** Called at server startup. Never expose a partial index or retry a failed scan on a claim. */
    void prepare() throws IOException {
        requireReady();
        buildIndex();
    }

    private void buildIndex() throws IOException {
        if (indexFailure != null) throw indexFailure;
        if (index != null) return;
        Index candidate = new Index();
        try {
            scan(candidate);
            index = candidate;
        } catch (IOException failure) {
            indexFailure = failure;
            throw failure;
        }
    }

    UUID failureOperation() { return failedOperation; }
    int indexedPending() { return index == null ? 0 : index.blocked.size(); }

    UUID conflict(Request request) throws IOException {
        UUID existing = conflict(request.task(), request.team(), request.player());
        if (existing != null || "shared_xp".equals(request.item())) return existing;
        UUID claim = Index.find(index.teamClaims, request.team(), request.quest());
        return claim == null && request.player() != null
                ? Index.find(index.playerClaims, request.player(), request.quest()) : claim;
    }

    UUID conflict(long id, UUID team, UUID payer) throws IOException {
        prepare();
        UUID conflict = Index.find(index.teams, team, id);
        return conflict == null && payer != null ? Index.find(index.players, payer, id) : conflict;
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
        requireReady();
        Entry entry = read(operation);
        if (entry == null || !entry.pending()) return false;
        write(new Entry(entry.request(), paid ? Stage.SETTLED : Stage.VOID));
        return true;
    }

    List<Entry> open() throws IOException {
        prepare();
        return new ArrayList<>(index.open.values());
    }

    int openCount() throws IOException {
        prepare();
        return index.open.size();
    }

    List<Entry> after(UUID cursor, int limit) throws IOException {
        prepare();
        NavigableMap<UUID, Entry> entries = cursor == null ? index.open : index.open.tailMap(cursor, false);
        List<Entry> page = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (page.size() >= limit) break;
            page.add(entry);
        }
        return page;
    }

    private void scan(Index candidate) throws IOException {
        if (Files.notExists(directory)) return;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.{receipt,guard}")) {
            for (Path path : files) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Receipt scan interrupted");
                String name = path.getFileName().toString();
                int dot = name.lastIndexOf('.');
                UUID id = UUID.fromString(name.substring(0, dot));
                if (!name.substring(0, dot).equals(id.toString())) throw new IOException("Invalid hand-in filename " + name);
                // Inspect an orphan guard too. A stop between the two moves must reserve the UUID.
                if (name.endsWith(".guard") && Files.exists(file(id))) continue;
                try {
                    Entry entry = inspect(id);
                    if (Files.notExists(guard(id)))
                        write(new Entry(entry.request(), Stage.PENDING), guard(id), GUARD);
                    if (entry.pending()) candidate.put(entry);
                } catch (IOException failure) {
                    failedOperation = id;
                    throw new IOException("Cannot verify hand-in " + id + ": " + failure.getMessage(), failure);
                }
            }
        } catch (DirectoryIteratorException e) {
            throw e.getCause();
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid hand-in filename", e);
        }
    }

    private Entry inspect(UUID id) throws IOException {
        try {
            Entry entry = read(id);
            if (entry == null) throw new IOException("Missing hand-in " + id);
            return entry;
        } catch (IOException damage) {
            // A checksummed guard may fence a payment, never reconstruct progress.
            Entry backup;
            try {
                backup = read(id, guard(id), GUARD);
            } catch (IOException guardFailure) {
                damage.addSuppressed(guardFailure);
                throw damage;
            }
            if (backup == null || backup.stage() != Stage.PENDING) throw damage;
            java.util.logging.Logger.getLogger(HandInJournal.class.getName()).log(
                    java.util.logging.Level.SEVERE, "Damaged hand-in " + id + ", blocking retries", damage);
            return new Entry(backup.request(), Stage.DAMAGED);
        }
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
            // The only variable-size text is one modified UTF field (at most 65535 bytes).
            if (Files.size(source) > 65535 + 512) throw new IOException("Oversized receipt " + operation);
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
        } catch (EOFException e) {
            throw new IOException("Truncated receipt " + operation, e);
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
            // An atomic move might already have installed the guard or receipt.
            if (indexFailure == null) {
                indexFailure = failure;
                failedOperation = id;
                index = null;
            }
            throw failure;
        }
        if (index != null) index.put(entry);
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

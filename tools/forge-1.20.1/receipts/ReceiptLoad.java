package dev.nstut.questweft;

import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import java.util.zip.*;

public final class ReceiptLoad {
    static UUID id(int i) { return new UUID(1201, i); }
    static void check(boolean value) { if (!value) throw new AssertionError(); }

    // Generate real v1 files without benchmarking setup fsyncs. All except the last 5% are settled.
    static void fixture(Path root, int count) throws IOException {
        Files.createDirectory(root);
        for (int i = 1; i <= count; i++) {
            for (String suffix : new String[]{".guard", ".receipt"}) {
                CRC32 crc = new CRC32();
                try (var stream = Files.newOutputStream(root.resolve(id(i) + suffix), StandardOpenOption.CREATE_NEW);
                     var out = new DataOutputStream(new CheckedOutputStream(new BufferedOutputStream(stream), crc))) {
                    out.writeInt(1);
                    out.writeUTF(id(i).toString());
                    out.writeBoolean(true);
                    out.writeUTF(id(-1).toString());
                    out.writeUTF(id(-2).toString());
                    out.writeLong(7);
                    out.writeLong(i);
                    out.writeUTF(i % 2 == 0 ? "shared_xp" : "minecraft:bread");
                    out.writeInt(1);
                    out.writeLong(0);
                    out.writeUTF(suffix.equals(".guard") || i > count * 95 / 100 ? "PENDING" : "SETTLED");
                    out.writeLong(crc.getValue());
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        var path = Path.of(args[1]);
        int count = Integer.parseInt(args[2]);
        if (args[0].equals("seed")) { fixture(path, count); return; }
        long start = System.nanoTime();
        var journal = new HandInJournal(path);
        journal.prepare();
        long indexed = System.nanoTime();
        System.out.printf("restart receipts=%d prepare_ns=%d%n", count, indexed - start);
        for (int k = 1; k <= 2; k++) {
            String item = k == 1 ? "shared_xp" : "minecraft:bread";
            var request = new HandInJournal.Request(UUID.randomUUID(), id(-1), id(-2), 7, count + k, item, 1, 0);
            long before = System.nanoTime();
            check(journal.conflict(request) == null);
            long lookup = System.nanoTime();
            check(journal.begin(request));
            if (k == 2) {
                check(journal.advance(request.operation(), HandInJournal.Stage.PENDING, HandInJournal.Stage.DEBITED));
                check(journal.advance(request.operation(), HandInJournal.Stage.DEBITED, HandInJournal.Stage.CREDITED));
            }
            check(journal.resolve(request.operation(), true, true));
            long elapsed = System.nanoTime() - before;
            check(!journal.begin(request));
            System.out.printf("first %s conflict_ns=%d total_journal_ns=%d%n", item, lookup - before, elapsed);
        }
        long pageStart = System.nanoTime();
        var page = journal.page(1);
        long pageElapsed = System.nanoTime() - pageStart;
        check(page.total() == count / 20 && page.entries().size() == 20);
        check(journal.page(2).entries().stream().noneMatch(page.entries()::contains));
        long lastStart = System.nanoTime();
        var lastPage = journal.page(page.total() / 20);
        long lastElapsed = System.nanoTime() - lastStart;
        check(lastPage.entries().size() == 20 && journal.page(page.total() / 20 + 1).entries().isEmpty());
        System.out.printf("last page=%d returned=20 last_page_ns=%d%n", page.total() / 20, lastElapsed);
        System.out.printf("listing open=%d returned=%d first_page_ns=%d%n",
                page.total(), page.entries().size(), pageElapsed);
        check(journal.conflict(1, id(-2), id(-1)) == null);
        check(id(count).equals(journal.conflict(count, id(-2), null)));
        check(id(count).equals(journal.conflict(count, id(-3), id(-1))));
        check(journal.conflict(count, id(-3), id(-4)) == null);
        System.out.println("terminal replay, active payer and team fences, unrelated scope passed");
    }
}

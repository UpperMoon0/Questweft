package dev.nstut.questweft;

import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import java.util.zip.CRC32;
import static dev.nstut.questweft.HandInJournal.*;

public final class Restart {
    static final UUID TEAM = new UUID(1,1), PAYER = new UUID(2,2);
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    static UUID operation(int i) { return new UUID(19,i); }
    // Independent format writer. Only the two timed live begins must force their writes.
    static void create(Path dir, int i, String suffix, String stage) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        out.writeInt(1);
        out.writeUTF(operation(i).toString());
        out.writeBoolean(true);
        out.writeUTF(PAYER.toString());
        out.writeUTF(TEAM.toString());
        out.writeLong(100);
        out.writeLong(101);
        out.writeUTF("minecraft:bread");
        out.writeInt(3);
        out.writeLong(0);
        var crc = new CRC32();
        out.writeUTF(stage);
        crc.update(bytes.toByteArray());
        out.writeLong(crc.getValue());
        Files.write(dir.resolve(operation(i) + suffix), bytes.toByteArray(), StandardOpenOption.CREATE_NEW);
    }
    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]);
        int count = Integer.parseInt(args[1]);
        if (args[2].equals("seed")) {
            Files.createDirectory(dir);
            for (int i=0; i<count; i++) {
                create(dir,i,".guard","PENDING");
                create(dir,i,".receipt",i==count-1 ? "DEBITED" : "SETTLED");
            }
            return;
        }
        var request = new Request(UUID.randomUUID(), PAYER, TEAM, 100, 103, "minecraft:bread", 3, 0);
        long start = System.nanoTime();
        var journal = new HandInJournal(dir);
        check(journal.ready());
        long indexed = System.nanoTime();
        check(journal.conflict(102, TEAM, PAYER) == null);
        long reward = System.nanoTime();
        check(journal.begin(request));
        long payment = System.nanoTime();
        var page = journal.page(null);
        long listed = System.nanoTime();
        check(page.entries().size() == 2 && page.total() == 2 && page.next() == null);
        check(journal.resolve(request.operation(),true,false));
        check(journal.page(null).total() == 1);
        System.out.println("first_page_ns=" + (listed - payment) + " open=2 resolved_remaining=1");
        check(operation(count-1).equals(journal.conflict(101,TEAM,null)));
        check(operation(count-1).equals(journal.conflict(101,new UUID(8,8),PAYER)));
        check(!journal.begin(new Request(operation(1),PAYER,TEAM,100,999,"minecraft:bread",3,0)));
        System.out.printf("receipts=%d prepare_ns=%d first_reward_conflict_ns=%d first_begin_ns=%d replay=denied payer=blocked team=blocked%n",
                count,indexed-start,reward-indexed,payment-reward);
    }
}

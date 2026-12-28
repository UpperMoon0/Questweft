package dev.nstut.questweft;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Replay the packaged payment rules and event ledger without Minecraft or an account.
 * Player snapshots and team assignments are test inputs, not Minecraft save files.
 */
public final class UuidReplay {
    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        UUID party = id("WeftParty");
        OperationLedger<UUID, String> events = new OperationLedger<>();
        for (int i = 1; i <= 10000; i++) {
            UUID first = id("A" + i), second = id("B" + i);
            check(!first.equals(second), "test identities collide");
            events.advance(i);
            Object transfer = new Object();
            check(events.accept(first, "movement", transfer, false), "first callback");
            check(!events.accept(second, "movement", transfer, false), "rival credited");
            check(!events.accept(party, "production", transfer, false), "party inherited operation");
            check(!events.accept(id("A" + i), "movement", transfer, false), "reconnect duplicate");
            Object offer = new Object();
            check(events.accept(party, "payment", offer, true), "payment rejected");
            check(!events.accept(party, "payment", offer, true), "duplicate payment");
            check(!events.accept(first, "delivery", offer, false), "payment reused as delivery");

            long a = PersonalOrder.next(0, 3, 1, 5, 7);
            long b = PersonalOrder.next(0, 3, 2, 5, 7);
            check(a == 1 && b == 2, "partial payment");
            check(PersonalOrder.next(b, 3, 2, 3, 7) == -1, "overpayment accepted");
            check(PersonalOrder.next(a, 3, 2, 1, 7) == -1, "insufficient stock accepted");
            a = PersonalOrder.next(a, 3, 2, 4, 7);
            b = PersonalOrder.next(b, 3, 1, 3, 7);
            check(a == 3 && b == 3, "completion");
            check(PersonalOrder.next(a, 3, 1, 2, 7) == -1
                    && PersonalOrder.next(b, 3, 1, 2, 7) == -1, "completed receipt replayed");
        }
        System.out.println("UUID replay passed for 10000 player pairs, exclusive events and payment bounds");
    }
}

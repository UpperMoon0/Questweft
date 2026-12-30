package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class OperationLedgerTest {
    private final OperationLedger<String, String> ledger = new OperationLedger<>();

    @Test public void oneTeamCanPublishMultipleKindsOfEvidenceOnlyOnceEach() {
        Object token = new Object();
        assertTrue(ledger.accept("a", "assembly", token, false));
        assertFalse(ledger.accept("b", "production", token, false));
        assertTrue(ledger.accept(new String("a"), "production", token, false));
        assertFalse(ledger.accept("a", new String("production"), token, false));
        assertFalse(ledger.accept("b", "assembly", token, false));
        assertFalse(ledger.accept("a", "assembly", token, false));
    }

    @Test public void paymentsExcludeEveryOtherNotificationInEitherOrder() {
        Object payment = new Object(), event = new Object();
        assertTrue(ledger.accept("a", "hand_in", payment, true));
        assertFalse(ledger.accept("a", "alternate_order", payment, true));
        assertFalse(ledger.accept("a", "delivery", payment, false));
        assertFalse(ledger.accept("b", "hand_in", payment, true));
        assertTrue(ledger.accept("a", "delivery", event, false));
        assertFalse(ledger.accept("a", "hand_in", event, true));
    }

    @Test public void tokenIdentityAndLateTickCallbacksSurviveCounterWrap() {
        Object token = new String("payment");
        ledger.advance(Integer.MAX_VALUE);
        assertTrue(ledger.accept("a", "hand_in", token, true));
        assertTrue(ledger.accept("a", "hand_in", new String("payment"), true));
        assertFalse(ledger.advance(Integer.MAX_VALUE));
        assertFalse(ledger.accept("a", "hand_in", token, true));
        assertTrue(ledger.advance(Integer.MIN_VALUE));
        assertTrue(ledger.accept("b", "hand_in", token, true));
    }

    @Test public void distinctOutputsShareOwnerAndEligibilityButNotQuantityClaims() {
        Object operation = new Object();
        Object first = OperationLedger.part(operation), second = OperationLedger.part(first);
        assertSame(operation, OperationLedger.root(first));
        assertSame(operation, OperationLedger.root(second));
        assertNull(OperationLedger.part(null));
        assertTrue(ledger.accept("a", "items", first, false));
        assertFalse(ledger.accept("a", "items", first, false));
        assertFalse(ledger.accept("b", "items", second, false));
        assertTrue(ledger.accept("a", "items", second, false));
        assertFalse(ledger.accept("b", "operation", operation, false));
        assertTrue(ledger.accept("a", "operation", operation, false));
        assertFalse(ledger.accept("a", "operation", operation, false));
        assertFalse(ledger.accept("a", "payment", operation, true));
        assertFalse(ledger.accept("a", "payment", OperationLedger.part(new Object()), true));
        Object payment = new Object();
        assertTrue(ledger.accept("a", "payment", payment, true));
        assertFalse(ledger.accept("a", "items", OperationLedger.part(payment), false));
    }
}

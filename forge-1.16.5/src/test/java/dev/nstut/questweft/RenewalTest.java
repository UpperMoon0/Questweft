package dev.nstut.questweft;

import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RenewalTest {
    @Test void recheckingAfterAnotherCallbackRejectsRevokedClaims() {
        java.util.List<Boolean> claims = Arrays.asList(true, true);
        assertTrue(Renewal.allowed(true, true, 1, claims, paid -> paid));
        claims.set(1, false);
        assertFalse(Renewal.allowed(true, true, 1, claims, paid -> paid));
    }

    @Test void onlyFullyClaimedTeamOrdersCanRenew() {
        assertTrue(Renewal.allowed(true, true, 1, Arrays.asList(true, true), paid -> paid));
        assertFalse(Renewal.allowed(true, true, 1, Arrays.asList(true, false), paid -> paid));
        assertFalse(Renewal.allowed(true, true, 1, Collections.emptyList(), ignored -> true));
        assertFalse(Renewal.allowed(true, true, 2, Collections.singletonList(true), paid -> paid));
        assertFalse(Renewal.allowed(false, true, 1, Collections.singletonList(true), paid -> paid));
        assertFalse(Renewal.allowed(true, false, 1, Collections.singletonList(true), paid -> paid));
    }
}

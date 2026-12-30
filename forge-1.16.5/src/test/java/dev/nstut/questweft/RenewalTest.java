package dev.nstut.questweft;

import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RenewalTest {
    @Test void cooldownUsesSavedCompletionAndRejectsRollbackOrAmbiguity() {
        java.util.Date then = new java.util.Date(1000);
        String tag = "questweft_cooldown_2";
        java.util.List<String> tags = Arrays.asList("other", tag);
        assertEquals(0, Renewal.remaining(Collections.emptyList(), null, 0));
        assertEquals(-1, Renewal.remaining(tags, null, 1000));
        assertEquals(-1, Renewal.remaining(tags, then, 999));
        for (long now = 1000; now < 4000; now++)
            assertEquals(Math.max(0, 3000 - now), Renewal.remaining(tags, then, now));
        assertEquals(-1, Renewal.remaining(Arrays.asList(tag, tag+"1"), then, 4000));
        for (String value : Arrays.asList("", "-1", "0", "1s", "9999999999"))
            assertEquals(-1, Renewal.remaining(Collections.singletonList("questweft_cooldown_"+value), then, 4000));
    }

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

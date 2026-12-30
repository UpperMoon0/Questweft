package dev.nstut.questweft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Independent event list and wall-clock reference for legacy rolling and renewable orders. */
class ContractReferenceTest {
    @Test void replayAcrossUnloadsRollbacksThresholdChangesResetsAndReloads() {
        for (boolean best : new boolean[]{false, true}) {
            WindowStore store = new WindowStore(() -> {});
            Random random = new Random(16165);
            List<long[]> events = new ArrayList<>();
            long tick = Integer.MAX_VALUE - 100L;
            long progress = 0;
            for (int i = 0; i < 25000; i++) {
                // A task reset is also required when repurposing a historical best.
                if (i % 251 == 0 || i % 389 == 0) {
                    progress = 0;
                    events.clear();
                }
                long before = tick;
                tick += i % 271 == 270 ? -17 : i % 71 == 0 ? 60 : random.nextInt(4);
                if (tick < before) events.clear();
                int width = i / 251 % 2 == 0 ? 20 : 40;
                int quota = i / 251 % 2 == 0 ? 1000 : 1500;
                String key = "team/task/" + quota + "/" + (i / 251);
                long add = random.nextInt(4) == 0 ? 0 : random.nextInt(9);
                if (add > 0) events.add(new long[]{tick, add});
                long current = 0;
                for (long[] event : events) if (tick - event[0] < width) current += event[1];
                long expected = best ? Math.max(progress, current) : current;
                assertEquals(expected, store.measure(key, tick, width, quota, progress, add, quota, false, 0, best));
                progress = expected;
                assertEquals(current, store.current(key, tick, width, quota, progress, 0, best));
                assertEquals(0, store.current("rival", tick, width, quota, progress, 0, best));
                if (i % 37 == 0) {
                    byte[] save = store.save(tick);
                    store = new WindowStore(() -> {});
                    store.load(save);
                }
                if (i % 20 == 0) store.prune(tick);
            }
        }
    }

    @Test void repeatNeedsEveryClaimAndTheWholeDelay() {
        List<String> tags = Collections.singletonList("questweft_cooldown_10");
        Date done = new Date(50000);
        for (int mask = 0; mask < 16; mask++) {
            List<Boolean> claims = Arrays.asList((mask & 1) != 0, (mask & 2) != 0);
            for (long now : new long[]{0,49999,50000,59999,60000,60001}) {
                boolean enabled = Renewal.allowed((mask & 4) != 0, (mask & 8) != 0, 1, claims, paid -> paid);
                assertEquals(mask == 15 && now >= 60000, enabled && Renewal.remaining(tags, done, now) == 0);
            }
        }
    }

    @Test void spsAcceptsOnlyThePublishedChemicalOrAnEmptyFilter() {
        String used = "questweft_mekanism:sps_polonium_consumed";
        String made = "questweft_mekanism:sps_antimatter_produced";
        for (String key : Arrays.asList(used, made)) {
            assertFalse(EvidenceTypes.incompatibleChemical(key, ""));
            assertTrue(EvidenceTypes.incompatibleChemical(key, "mekanism:hydrogen"));
            assertEquals(key.equals(made), EvidenceTypes.incompatibleChemical(key, "mekanism:polonium"));
            assertEquals(key.equals(used), EvidenceTypes.incompatibleChemical(key, "mekanism:antimatter"));
        }
        assertFalse(EvidenceTypes.incompatibleChemical("questweft_mekanism:chemical_production", "mekanism:hydrogen"));
    }
}

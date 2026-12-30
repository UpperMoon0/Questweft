package dev.nstut.questweft;

import org.junit.Test;
import static org.junit.Assert.*;

public class TickHintTest {
    @Test public void conversionKeepsFractionalTicksAndLargeDurationsExact() {
        assertEquals("0.05 seconds at 20 TPS", TickHint.message("grace", "1", true));
        assertEquals("1 second at 20 TPS", TickHint.message("interval", "20", true));
        assertEquals("5 seconds at 20 TPS", TickHint.message("duration", "100", true));
        assertEquals("107374182.35 seconds at 20 TPS", TickHint.message("sustain", "2147483647", true));
        assertEquals("3600 seconds at 20 TPS", TickHint.message("window", "72000", true));
    }

    @Test public void zeroModesAndRangeErrorsRespectTheirFields() {
        assertEquals("Once (0 ticks)", TickHint.message("duration", "0", true));
        assertEquals("No grace (0 ticks)", TickHint.message("grace", "0", true));
        assertEquals("", TickHint.message("threshold", "20", true));
        assertTrue(TickHint.message("interval", "0", false).contains("1 to 20"));
        assertTrue(TickHint.message("window", "72001", true).contains("0 to 72000"));
        assertTrue(TickHint.message("duration", "-1", false).contains("whole ticks"));
        assertTrue(TickHint.message("duration", "", false).contains("whole ticks"));
    }
}

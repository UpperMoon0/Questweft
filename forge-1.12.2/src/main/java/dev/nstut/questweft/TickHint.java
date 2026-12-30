package dev.nstut.questweft;

import java.math.BigDecimal;

/** Display game time without changing FTBLib's integer tick input or validation. */
final class TickHint {
    static String message(String id, String input, boolean valid) {
        String zero;
        int min = 0, max = Integer.MAX_VALUE;
        switch (id) {
            case "duration": zero = "Once"; break;
            case "grace": zero = "No grace"; max = Window.LIMIT; break;
            case "interval": zero = ""; min = 1; max = 20; break;
            case "window": zero = "No window"; max = Window.LIMIT; break;
            case "sustain": zero = "No sustain"; break;
            default: return "";
        }
        String range = "Use whole ticks (" + min + " to " + max + ")";
        if (!valid) return range;
        int ticks;
        try {
            ticks = Integer.parseInt(input.trim());
        } catch (NumberFormatException invalid) {
            return range;
        }
        if (ticks < min || ticks > max) return range;
        if (ticks == 0) return zero + " (0 ticks)";
        String seconds = BigDecimal.valueOf(ticks * 5L, 2).stripTrailingZeros().toPlainString();
        return seconds + (ticks == 20 ? " second" : " seconds") + " at 20 TPS";
    }
}

package dev.nstut.questweft;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.LongToIntFunction;

/** A missing reference invalidates the whole expression, including OR. */
final class Compound {
    private final Set<Long> ids = new LinkedHashSet<>();
    final int target;

    Compound(String text, int required, int digits) {
        if (text.length() <= 2048) {
            for (String field : text.trim().split("[,\\s]+")) {
                if (field.length() > digits || !field.matches("[a-fA-F0-9]+") || ids.size() == 64) {
                    ids.clear();
                    break;
                }
                long id = Long.parseUnsignedLong(field, 16);
                if (id == 0 || !ids.add(id)) {
                    ids.clear();
                    break;
                }
            }
        }
        int needed = required == 0 ? ids.size() : required;
        target = needed > 0 && needed <= ids.size() ? needed : 0;
    }

    static String toggle(String text, String code) {
        long candidate = Long.parseUnsignedLong(code, 16);
        Compound parsed = new Compound(text, 0, 8);
        if (candidate == 0 || (!text.trim().isEmpty() && parsed.target == 0)) return text;
        if (!parsed.ids.remove(candidate)) {
            if (parsed.ids.size() >= 64) return text;
            parsed.ids.add(candidate);
        }
        java.util.StringJoiner result = new java.util.StringJoiner(" ");
        for (long id : parsed.ids) result.add(Long.toHexString(id));
        return result.toString();
    }

    int progress(LongToIntFunction status) {
        if (target == 0) return 0;
        int count = 0;
        for (long id : ids) {
            int state = status.applyAsInt(id);
            if (state != 0 && state != 1) return 0;
            count += state;
        }
        return Math.min(target, count);
    }
}

package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class PersonalOrderTest {
    @Test public void finishOnceWithoutExcess() {
        assertEquals(2, PersonalOrder.next(0, 3, 2, 4, 5));
        assertEquals(-1, PersonalOrder.next(2, 3, 2, 2, 5));
        assertEquals(3, PersonalOrder.next(2, 3, 1, 2, 5));
        assertEquals(-1, PersonalOrder.next(3, 3, 1, 2, 5));
    }

    @Test public void invalidOrCorruptStateNeverDebits() {
        assertEquals(-1, PersonalOrder.next(-1, 3, 1, 2, 5));
        assertEquals(-1, PersonalOrder.next(0, 3, 1, 0, 5));
        assertEquals(-1, PersonalOrder.next(0, 3, 1, 1, 1000001));
        assertEquals(-1, PersonalOrder.next(Long.MAX_VALUE - 1, Long.MAX_VALUE, 2, 2, 5));
        assertEquals(Long.MAX_VALUE, PersonalOrder.next(Long.MAX_VALUE - 1, Long.MAX_VALUE, 1, 2, 5));
    }
}

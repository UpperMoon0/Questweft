package dev.nstut.questweft;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SearchFieldTest {
    @Test void memberSearchPreservesOnlyCompleteIds() {
        assertEquals("", SearchField.memberPrefix("Bake bread"));
        assertEquals("FE01, 0012 ", SearchField.memberPrefix("FE01, 0012 Bake bread"));
        assertEquals("ab ", SearchField.memberPrefix("ab FE02"));
        assertEquals("FFFFFFFFFFFFFFFF ".repeat(64),
                SearchField.memberPrefix("FFFFFFFFFFFFFFFF ".repeat(64)));
    }

    @Test void boundedSearchAcceptsTitleOrId() {
        var source = List.of(new SearchField.Choice("FE01", "FE01 Bake bread"),
                new SearchField.Choice("FE02", "FE02 Stock bread"));
        assertEquals(source.subList(1, 2), SearchField.match(source, " STOCK ", 7));
        assertEquals(source.subList(0, 1), SearchField.match(source, "fe01", 7));
        assertEquals(source.subList(0, 1), SearchField.match(source, "bread", 1));
        assertTrue(SearchField.match(source, "unknown", 7).isEmpty());
    }
}

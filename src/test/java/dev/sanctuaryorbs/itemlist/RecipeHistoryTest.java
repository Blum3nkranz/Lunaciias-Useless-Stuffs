package dev.sanctuaryorbs.itemlist;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RecipeHistoryTest {
    @Test
    void navigatesBackForwardTruncatesBranchesAndCapsAt50() {
        var h = new RecipeHistory<String>();
        assertFalse(h.canGoBack());
        assertFalse(h.canGoForward());

        h.push("A");
        h.push("B");
        h.push("C");
        assertEquals("C", h.current());
        assertEquals("B", h.back());
        assertTrue(h.canGoForward());
        assertEquals("C", h.forward());

        // Branching from B drops C
        assertEquals("B", h.back());
        h.push("D");
        assertFalse(h.canGoForward());
        assertEquals("D", h.current());
        assertEquals("B", h.back());
        assertEquals("A", h.back());
        assertNull(h.back());

        // Cap at MAX_SIZE (50)
        h.clear();
        for (int i = 0; i < 65; i++) h.push("ITEM_" + i);
        assertEquals(RecipeHistory.MAX_SIZE, h.size());
        assertEquals("ITEM_64", h.current());
    }
}

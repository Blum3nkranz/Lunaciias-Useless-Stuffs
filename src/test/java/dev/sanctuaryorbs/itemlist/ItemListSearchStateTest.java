package dev.sanctuaryorbs.itemlist;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ItemListSearchStateTest {
    @Test
    void defaultsOnAndHighlightsNonBlankQueries() {
        var state = new ItemListSearchState();
        assertTrue(state.isEnabled());
        assertTrue(state.isEffectivelyOn("", false, 1_000L));
        assertFalse(state.isHighlightActive("", false, 1_000L));
        assertFalse(state.isHighlightActive("   ", false, 1_000L));

        state.onQueryChanged("hyperion", 1_000L);
        assertTrue(state.isHighlightActive("hyperion", false, 1_000L));
        assertTrue(state.isHighlightActive("hyperion", false, 1_000_000L));

        state.onQueryChanged("", 1_000_000L);
        assertFalse(state.isHighlightActive("", false, 1_000_000L));
        assertTrue(state.isEffectivelyOn("", false, 1_000_000L));
    }

    @Test
    void autoTurnOffOnlyPausesStaleNonBlankQueriesAndResumesOnInputOrToggle() {
        var state = new ItemListSearchState();
        assertTrue(state.isEffectivelyOn("", true, 500_000L));
        assertFalse(state.isHighlightActive("", true, 500_000L));

        state.onQueryChanged("sword", 1_000L);
        assertTrue(state.isHighlightActive("sword", true, 121_000L));
        assertFalse(state.isHighlightActive("sword", true, 121_001L));
        assertFalse(state.isEffectivelyOn("sword", true, 121_001L));

        // Typing a new query after timeout immediately resumes highlighting
        state.onQueryChanged("bow", 122_000L);
        assertTrue(state.isHighlightActive("bow", true, 122_000L));

        // Let it time out again, then toggle [S] to re-enable on current query
        assertFalse(state.isHighlightActive("bow", true, 250_000L));
        assertTrue(state.toggle("bow", true, 250_000L));
        assertTrue(state.isHighlightActive("bow", true, 250_000L));

        // Interacting with the search bar refreshes the timeout timer
        state.onSearchBarInteracted("bow", 360_000L);
        assertTrue(state.isHighlightActive("bow", true, 470_000L));
    }

    @Test
    void manualToggleOffSuppressesUntilReenabledOrActivated() {
        var state = new ItemListSearchState();
        assertFalse(state.toggle("sword", false, 1_000L));
        assertFalse(state.isEnabled());
        assertFalse(state.isEffectivelyOn("sword", false, 1_000L));
        assertFalse(state.isHighlightActive("sword", false, 1_000L));

        // New query stays suppressed while manually turned off
        state.onQueryChanged("necron", 2_000L);
        assertFalse(state.isHighlightActive("necron", false, 2_000L));

        // Explicit activate (e.g. middle-click locate) turns it back on
        state.activate(3_000L);
        assertTrue(state.isEnabled());
        assertTrue(state.isHighlightActive("necron", false, 3_000L));

        // Reset returns to default enabled state
        state.toggle("necron", false, 4_000L);
        assertFalse(state.isEnabled());
        state.reset();
        assertTrue(state.isEnabled());
        assertFalse(state.isHighlightActive("", false, 5_000L));
    }
}

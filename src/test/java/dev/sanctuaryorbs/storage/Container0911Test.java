package dev.sanctuaryorbs.storage;

import org.junit.jupiter.api.Test;
import com.google.gson.Gson;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.ui.SettingsSearch;

class Container0911Test {
    @Test
    void storageSettingsUpgradeAndClamp() {
        var c = new Gson().fromJson("{\"enabled\":true}", StorageConfig.class);
        assertEquals(3, c.columns);
        assertEquals(1, c.scale);
        c.columns = 99;
        c.scale = Double.NaN;
        c.normalize();
        assertEquals(6, c.columns);
        assertEquals(1, c.scale);
    }

    @Test
    void gridScaleColumnsAndScrollShareGeometry() {
        for (int columns = 1; columns <= 6; columns++)
            for (double scale : new double[] {.5, 1, 2}) {
                var grid = StorageGrid.fit(640, 360, columns, scale, 24, 10000);
                assertEquals(columns, grid.columns());
                assertTrue(grid.panel().x() >= 0);
                assertTrue(grid.panel().right() <= 640);
                assertTrue(grid.scale() <= scale);
                assertTrue(grid.scroll() >= 0);
            }
        assertTrue(
                StorageGrid.fit(640, 360, 3, 1, 27, 9999).scroll()
                        > StorageGrid.fit(640, 360, 3, 1, 20, 9999).scroll());
    }

    @Test
    void lockedIsNotTheSameAsUnvisited() {
        assertEquals(-1, StoragePage.access("Locked Page", true));
        assertEquals(1, StoragePage.access("Ender Chest Page 3", false));
        assertEquals(0, StoragePage.access("", false));
        assertEquals(0, StoragePage.access("Not loaded", false));
    }

    @Test
    void booleanPrecedenceAndQuotedOperators() {
        var q = InventoryQuery.compile("sword && (sharpness || smite)", true);
        assertTrue(q.matches("SWORD\nSHARPNESS V"));
        assertTrue(q.matches("sword smite"));
        assertFalse(q.matches("bow smite"));
        assertTrue(InventoryQuery.compile("\"a || b\"", true).matches("a || b"));
        assertTrue(InventoryQuery.compile("enchanted book", true).matches("enchanted book"));
        assertFalse(
                InventoryQuery.compile("enchanted book", true).matches("enchanted diamond book"));
        assertTrue(InventoryQuery.compile("sword || bow && power", true).matches("sword"));
        assertFalse(InventoryQuery.compile("sword || bow && power", true).matches("bow"));
    }

    @Test
    void invalidQueriesNeverMatchEverything() {
        for (String s : new String[] {"a &&", "a ||", "(a", "a)", "\"abc", "()"}) {
            var q = InventoryQuery.compile(s, true);
            assertFalse(q.error.isEmpty(), s);
            assertFalse(q.matches("anything"));
        }
    }

    @Test
    void caseSensitiveAndBlank() {
        assertFalse(InventoryQuery.compile("Sword", false).matches("sword"));
        assertFalse(InventoryQuery.compile(" ", true).matches("anything"));
    }

    @Test
    void calculatorPrecedenceSuffixesAndFailures() {
        assertEquals("7000", InventoryQuery.calculate("(1k + 2k) x 3 - 2k"));
        assertEquals("-1.5", InventoryQuery.calculate("-3 / 2"));
        assertEquals("1002000000000", InventoryQuery.calculate("1t + 2b"));
        assertEquals("4", InventoryQuery.calculate("-(-2)*2"));
        for (String s : new String[] {"1/0", "2+", "1..2", "System.exit(0)", "Sword", "1k + (2m"})
            assertEquals("", InventoryQuery.calculate(s), s);
    }

    @Test
    void storageAddressesOnlyRecognizedPages() {
        assertEquals(new StoragePage(0, 5), StoragePage.parse("Ender Chest (1/9)", 6));
        assertEquals(new StoragePage(26, 3), StoragePage.parse("Jumbo Backpack (Slot #18) ✦", 4));
        assertNull(StoragePage.parse("Ender Chest (12/12)", 6));
        assertNull(StoragePage.parse("Personal Vault", 6));
        assertEquals("backpack 18", StoragePage.command(26));
        assertThrows(IllegalArgumentException.class, () -> StoragePage.command(27));
    }

    @Test
    void additiveDefaultsAndSearchPosition() {
        var c = new Gson().fromJson("{}", OrbConfig.class);
        assertFalse(c.storage.enabled);
        assertTrue(c.storage.hudInteraction);
        assertFalse(c.inventorySearch.enabled);
        c.enabled = false;
        c.inventorySearch.enabled = true;
        var l = HudLayout.resolve(c, 640, 360);
        assertTrue(l.enabled(HudComponent.SEARCH));
        c.hudPositions.place(
                HudComponent.SEARCH,
                new HudLayout.Rect(20, 30, l.bounds(HudComponent.SEARCH).width(), 22),
                640,
                360);
        assertEquals(20, HudLayout.resolve(c, 640, 360).bounds(HudComponent.SEARCH).x(), .01);
    }

    @Test
    void bothLanguageSearchFindsModules() {
        for (String query :
                new String[] {"仓库", "Storage Overlay", "物品 搜索", "Inventory Search", "计算"})
            assertFalse(SettingsSearch.find(new OrbConfig(), query).isEmpty(), query);
    }

    @Test
    void searchHighlightsOnlyWhenActiveScreenOrItemListOwnsIt() {
        assertFalse(InventorySearch.shouldHighlight(false, false, false, "sword"));
        assertFalse(InventorySearch.shouldHighlight(false, true, false, "sword"));
        assertFalse(InventorySearch.shouldHighlight(false, false, true, " "));
        assertTrue(InventorySearch.shouldHighlight(false, false, true, "sword"));
        assertFalse(InventorySearch.shouldHighlight(true, false, true, "sword"));
        assertTrue(InventorySearch.shouldHighlight(true, true, false, ""));
    }
}

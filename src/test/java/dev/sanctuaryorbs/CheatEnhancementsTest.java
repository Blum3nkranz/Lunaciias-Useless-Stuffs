package dev.sanctuaryorbs;

import dev.sanctuaryorbs.itemlist.MarketPrices;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.dungeon.AutoCloseChest;
import dev.sanctuaryorbs.dungeon.CloseChestConfig;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.mining.HollowsPatterns;
import dev.sanctuaryorbs.mining.HollowsSummaryHud;
import dev.sanctuaryorbs.mining.MineshaftRoute;

class CheatEnhancementsTest {
    @Test
    void autoCloseChestMatchesRareItemsByKeywordAndPrice() {
        var cfg = new CloseChestConfig();
        cfg.normalize();
        assertTrue(cfg.rareAlert);
        assertEquals(500_000L, cfg.rareValueThreshold);

        var prices =
                new MarketPrices(
                        Map.of("EXPENSIVE_ITEM", 750_000L, "CHEAP_ITEM", 5_000L),
                        Map.of(),
                        Map.of(),
                        1L,
                        1L);
        assertNotNull(
                AutoCloseChest.matchRareItem(
                        "Treasure Talisman", "TREASURE_TALISMAN", 1, cfg, prices));
        assertNotNull(AutoCloseChest.matchRareItem("Fancy Drop", "EXPENSIVE_ITEM", 1, cfg, prices));
        assertNull(AutoCloseChest.matchRareItem("Rotten Flesh", "CHEAP_ITEM", 1, cfg, prices));

        assertNotNull(AutoCloseChest.matchRareChat("§6§lRARE DROP! §fIce Spray Wand", cfg));
        assertNull(AutoCloseChest.matchRareChat("You opened a secret chest.", cfg));
    }

    @Test
    void mineshaftRouteFindsOptimalAndGreedyPaths() {
        var a = new MineshaftRoute.Stop(UUID.randomUUID(), 10, 0, 0);
        var b = new MineshaftRoute.Stop(UUID.randomUUID(), 3, 0, 0);
        var c = new MineshaftRoute.Stop(UUID.randomUUID(), 6, 0, 0);
        var ordered = MineshaftRoute.plan(0, 0, 0, List.of(a, c, b));
        assertEquals(List.of(b, c, a), ordered);
        assertEquals(10.0, MineshaftRoute.pathLength(0, 0, 0, ordered), 1e-6);

        // Greedy path for > 8 stops visits every stop exactly once
        var many = new ArrayList<MineshaftRoute.Stop>();
        for (int i = 10; i >= 1; i--)
            many.add(new MineshaftRoute.Stop(UUID.randomUUID(), i * 2.0, 0, 0));
        var greedy = MineshaftRoute.plan(0, 0, 0, many);
        assertEquals(10, greedy.size());
        assertEquals(2.0, greedy.getFirst().x(), 1e-6);
        assertEquals(20.0, greedy.getLast().x(), 1e-6);
    }

    @Test
    void hollowsSummaryHudDefaultsOffAndFormatsSummary() {
        var cfg = new OrbConfig();
        assertFalse(cfg.hollows.summaryHud);
        var layout = HudLayout.resolve(cfg, 854, 480);
        assertFalse(layout.enabled(HudComponent.HOLLOWS_SUMMARY));
        var bounds = layout.bounds(HudComponent.HOLLOWS_SUMMARY);
        assertTrue(
                bounds.x() >= 0
                        && bounds.right() <= 854
                        && bounds.y() >= 0
                        && bounds.bottom() <= 480);

        var found = new LinkedHashMap<HollowsPatterns.Type, HollowsPatterns.Pos>();
        found.put(HollowsPatterns.Type.FAIRY_GROTTO, new HollowsPatterns.Pos(100, 64, 200));
        String text = HollowsSummaryHud.formatShareSummary(found, "120 panes", Enum::name);
        assertEquals("FAIRY_GROTTO [100, 64, 200] (120 panes)", text);
    }
}

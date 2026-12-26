package dev.sanctuaryorbs.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.hud.ActionBarParser;
import dev.sanctuaryorbs.hud.HudOptions;
import dev.sanctuaryorbs.hud.HudPainter;
import dev.sanctuaryorbs.hud.OrbState;

class SkyblockContextTest {
    @Test
    void gameEvidenceDoesNotDependOnConnectionHostname() {
        // Both direct and forwarded connections are multiplayer. No hostname is required by the
        // API.
        assertTrue(SkyblockContext.hasSkyblockSidebar(true, "§e§lSKYBLOCK"));
        assertTrue(SkyblockContext.hasSkyblockSidebar(true, "SKYBLOCK CO-OP"));
        assertTrue(SkyblockContext.hasSkyblockSidebar(true, "§6SkyBlock"));
    }

    @Test
    void hubLimboAndMissingSidebarDoNotEnableRealHud() {
        for (String title : new String[] {"HYPIXEL", "BED WARS", "Limbo", ""}) {
            assertFalse(SkyblockContext.canShow(true, false, true, false, true, title, true));
        }
        assertFalse(SkyblockContext.canShow(true, false, true, false, true, null, true));
    }

    @Test
    void sidebarAloneDoesNotInventResourceValues() {
        assertFalse(SkyblockContext.canShow(true, false, true, false, true, "SKYBLOCK", false));
        assertTrue(SkyblockContext.canShow(true, false, true, false, true, "SKYBLOCK", true));
    }

    @Test
    void reconnectResumesWhenNewStatsArrive() {
        var state = new OrbState();
        var update =
                ActionBarParser.parse(
                        "5,647/5,647\uE010   863/1,342\uE003 600\uE017   74/124\uE028");
        state.update(update, 1000);
        assertTrue(visible("SKYBLOCK", state, 1001));
        state.clear();
        assertFalse(visible(null, state, 2000));
        assertFalse(visible("SKYBLOCK", state, 3000));
        state.update(update, 3001);
        assertTrue(visible("SKYBLOCK", state, 3002));
    }

    @Test
    void afkExpiredStatsRecoverOnNextActionbarWithoutToggling() {
        var state = new OrbState();
        var update = ActionBarParser.parse("100/200❤   80/100✎");
        state.update(update, 1000);
        assertFalse(visible("SKYBLOCK", state, 20000));
        state.update(update, 20001);
        assertTrue(visible("SKYBLOCK", state, 20002));
    }

    @Test
    void togglingDoesNotOverrideMissingGameEvidence() {
        assertFalse(SkyblockContext.canShow(false, false, true, false, true, "SKYBLOCK", true));
        assertFalse(SkyblockContext.canShow(true, false, true, true, true, "SKYBLOCK", true));
        assertFalse(SkyblockContext.canShow(true, false, false, false, true, "SKYBLOCK", true));
        assertFalse(SkyblockContext.canShow(true, false, true, false, false, "SKYBLOCK", true));
        assertTrue(SkyblockContext.canShow(true, true, true, false, false, null, false));
    }

    @Test
    void adventureLocationFallbackEnablesSkyblockWhenSidebarDrops() {
        assertTrue(SkyblockContext.isOnSkyblock(true, null, true));
        assertTrue(SkyblockContext.isOnSkyblock(true, "HYPIXEL", true));
        assertTrue(SkyblockContext.isOnSkyblock(true, "§6SkyBlock", false));
        assertFalse(SkyblockContext.isOnSkyblock(false, "SKYBLOCK", true));
        assertFalse(SkyblockContext.isOnSkyblock(true, null, false));
        assertTrue(SkyblockContext.canShowHud(true, false, true, false, true));
        assertFalse(SkyblockContext.canShowHud(true, false, true, true, true));
        assertFalse(SkyblockContext.canShowHud(false, false, true, false, true));
    }

    @Test
    void riftManaOnlyStateAndNullSafeFills() {
        var state = new OrbState();
        var rift = ActionBarParser.parse("12:34ф Left   150/200✎");
        state.update(rift, 1000);
        assertFalse(state.hasFreshHealth(1001));
        assertTrue(state.hasFreshMana(1001));
        assertFalse(state.fresh(1001));
        assertFalse(state.hasFreshMana(14000));

        var data = new HudPainter.Data(null, 0, state.mana, 0, null, 0, 10, 0.5);
        var fills = HudPainter.Fills.of(data, HudOptions.DEFAULT);
        assertEquals(0.0, fills.life());
        assertEquals(0.75, fills.mana(), 1e-6);
    }

    private static boolean visible(String title, OrbState state, long now) {
        return SkyblockContext.canShow(true, false, true, false, true, title, state.fresh(now));
    }
}

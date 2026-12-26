package dev.sanctuaryorbs.hud;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;

final class HudSettingsLayoutTest {
    @Test
    void everyHudSearchKeyRoutesToATabAndValidRevealKey() {
        var config = new OrbConfig();
        var hudEntries =
                SettingsSearch.entries(config).stream()
                        .filter(e -> e.section().equals("hud"))
                        .toList();

        assertFalse(hudEntries.isEmpty());
        assertTrue(hudEntries.stream().anyMatch(e -> e.key().equals("orbhud.hide_actionbar")));

        for (var entry : hudEntries) {
            var tab = HudSettingsLayout.tabForKey(entry.key());
            assertNotNull(tab, "Missing tab mapping for " + entry.key());
            String reveal = HudSettingsLayout.revealKey(entry.key());
            assertNotNull(reveal);
            assertFalse(reveal.isBlank(), "Blank revealKey for " + entry.key());
        }

        assertEquals(
                HudSettingsLayout.Tab.GENERAL,
                HudSettingsLayout.tabForKey("orbhud.hide_actionbar"));
        assertEquals(HudSettingsLayout.Tab.ORBS, HudSettingsLayout.tabForKey("hud.text.life"));
        assertEquals(
                HudSettingsLayout.Group.TEXT_SIZES, HudSettingsLayout.groupForKey("hud.text.life"));
        assertEquals(HudSettingsLayout.Tab.ORBS, HudSettingsLayout.tabForKey("hud.color.mana"));
        assertEquals(
                HudSettingsLayout.Group.COLORS, HudSettingsLayout.groupForKey("hud.color.mana"));
        assertEquals(
                HudSettingsLayout.Tab.INVENTORY,
                HudSettingsLayout.tabForKey("hud.inventory.pet_progress"));
        assertEquals(HudSettingsLayout.Tab.HOTBAR, HudSettingsLayout.tabForKey("hud.hotbar.size"));

        assertEquals("hud.color.border", HudSettingsLayout.revealKey("hud.border_theme"));
        assertEquals("hud.inventory.color", HudSettingsLayout.revealKey("hud.inventory.theme"));
        assertEquals("hud.hotbar.color", HudSettingsLayout.revealKey("hud.hotbar.theme"));
    }
}

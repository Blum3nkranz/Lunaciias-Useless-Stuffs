package dev.sanctuaryorbs.automation;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;

final class ExperimentSettingsLayoutTest {
    @Test
    void everyExperimentsSearchKeyRoutesToATabAndValidRevealKey() {
        var config = new OrbConfig();
        var entries =
                SettingsSearch.entries(config).stream()
                        .filter(e -> e.section().equals("experiments"))
                        .toList();

        assertFalse(entries.isEmpty());
        assertTrue(entries.stream().anyMatch(e -> e.key().equals("experiments.hunt_ultra")));
        assertTrue(entries.stream().anyMatch(e -> e.key().equals("experiments.pause_ultra")));
        assertTrue(entries.stream().anyMatch(e -> e.key().equals("experiments.instant_mode")));

        for (var entry : entries) {
            assertNotNull(ExperimentSettingsLayout.tabForKey(entry.key()), entry.key());
            String reveal = ExperimentSettingsLayout.revealKey(entry.key());
            assertNotNull(reveal);
            assertFalse(reveal.isBlank(), entry.key());
        }

        assertEquals(
                ExperimentSettingsLayout.Tab.GENERAL,
                ExperimentSettingsLayout.tabForKey("experiments.delay"));
        assertEquals(
                ExperimentSettingsLayout.Tab.SUPERPAIRS,
                ExperimentSettingsLayout.tabForKey("experiments.harvest_clicks"));
        assertEquals(
                ExperimentSettingsLayout.Group.STRATEGY,
                ExperimentSettingsLayout.groupForKey("experiments.harvest_clicks"));
        assertEquals(
                ExperimentSettingsLayout.Group.REWARDS,
                ExperimentSettingsLayout.groupForKey("experiments.min_xp"));
        assertEquals(
                ExperimentSettingsLayout.Group.ALERTS,
                ExperimentSettingsLayout.groupForKey("experiments.alert_ultra"));
        assertEquals(
                ExperimentSettingsLayout.Tab.FULL_AUTO,
                ExperimentSettingsLayout.tabForKey("experiments.grand_bottle_max"));
        assertEquals(
                ExperimentSettingsLayout.Group.XP_REFILL,
                ExperimentSettingsLayout.groupForKey("experiments.grand_bottle_max"));
        assertEquals(
                ExperimentSettingsLayout.Group.TIERS,
                ExperimentSettingsLayout.groupForKey("experiments.tier.superpairs"));
        assertEquals(
                "experiments.enabled",
                ExperimentSettingsLayout.revealKey("experiments.foreground"));
    }
}

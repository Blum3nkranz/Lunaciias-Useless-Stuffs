package dev.sanctuaryorbs.ui;

import java.util.EnumSet;
import dev.sanctuaryorbs.hud.HudSettingsLayout;
// #if CHEAT
import dev.sanctuaryorbs.automation.ExperimentSettingsLayout;

// #endif

/**
 * Per-view sub-tab and collapsible card state shared by Sidebar mode ({@link LusScreen}) and each
 * independent Dropdown floating window.
 */
final class SectionViewState {
    HudSettingsLayout.Tab hudTab = HudSettingsLayout.Tab.GENERAL;
    final EnumSet<HudSettingsLayout.Group> expandedHudGroups =
            EnumSet.of(HudSettingsLayout.Group.DISPLAY);

    // #if CHEAT
    ExperimentSettingsLayout.Tab experimentsTab = ExperimentSettingsLayout.Tab.GENERAL;
    final EnumSet<ExperimentSettingsLayout.Group> expandedExperimentGroups =
            EnumSet.of(
                    ExperimentSettingsLayout.Group.STRATEGY, ExperimentSettingsLayout.Group.TIERS);

    // #endif

    void applyFocus(String section, String focusKey) {
        if (focusKey == null || focusKey.isEmpty()) return;
        if ("hud".equals(section)) {
            hudTab = HudSettingsLayout.tabForKey(focusKey);
            var grp = HudSettingsLayout.groupForKey(focusKey);
            if (grp != null) expandedHudGroups.add(grp);
        }
        // #if CHEAT
        if ("experiments".equals(section)) {
            experimentsTab = ExperimentSettingsLayout.tabForKey(focusKey);
            var grp = ExperimentSettingsLayout.groupForKey(focusKey);
            if (grp != null) expandedExperimentGroups.add(grp);
        }
        // #endif
    }

    static String revealKey(String section, String focusKey) {
        if (focusKey == null) return "";
        if ("hud".equals(section)) return HudSettingsLayout.revealKey(focusKey);
        // #if CHEAT
        if ("experiments".equals(section)) return ExperimentSettingsLayout.revealKey(focusKey);
        // #endif
        return focusKey;
    }
}

package dev.sanctuaryorbs.automation;

/**
 * Navigation map for the AutoExperiments ("experiments") settings page so sub-tabs, collapsible
 * cards, and global search jumps stay consistent across Sidebar and Dropdown modes.
 */
public final class ExperimentSettingsLayout {
    public enum Tab {
        GENERAL("experiments.tab.general"),
        SUPERPAIRS("experiments.tab.superpairs"),
        FULL_AUTO("experiments.tab.full_auto");

        public final String labelKey;

        Tab(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    public enum Group {
        STRATEGY("experiments.group.strategy"),
        REWARDS("experiments.group.rewards"),
        ALERTS("experiments.group.alerts"),
        TIERS("experiments.group.tiers"),
        XP_REFILL("experiments.group.xp_refill");

        public final String labelKey;

        Group(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    private ExperimentSettingsLayout() {}

    public static Tab tabForKey(String key) {
        if (key == null || key.isEmpty()) return Tab.GENERAL;
        return switch (key) {
            case "experiments.superpairs",
                    "experiments.superpairs_delay",
                    "experiments.hunt_ultra",
                    "experiments.explore_first",
                    "experiments.harvest_clicks",
                    "experiments.instant_mode",
                    "experiments.pair_titanic",
                    "experiments.pair_grand",
                    "experiments.pair_normal_bottle",
                    "experiments.alert_ultra",
                    "experiments.pause_ultra",
                    "experiments.pair_xp",
                    "experiments.min_xp",
                    "experiments.rare_list" ->
                    Tab.SUPERPAIRS;
            case "experiments.full_auto",
                    "experiments.tier.chronomatron",
                    "experiments.tier.ultrasequencer",
                    "experiments.tier.superpairs",
                    "experiments.refill_xp",
                    "experiments.buy_bazaar",
                    "experiments.grand_bottle_max",
                    "experiments.menu_delay",
                    "experiments.max_renewals" ->
                    Tab.FULL_AUTO;
            default -> Tab.GENERAL;
        };
    }

    public static Group groupForKey(String key) {
        if (key == null || key.isEmpty()) return null;
        return switch (key) {
            case "experiments.hunt_ultra",
                    "experiments.explore_first",
                    "experiments.harvest_clicks",
                    "experiments.instant_mode" ->
                    Group.STRATEGY;
            case "experiments.pair_titanic",
                    "experiments.pair_grand",
                    "experiments.pair_normal_bottle",
                    "experiments.pair_xp",
                    "experiments.min_xp" ->
                    Group.REWARDS;
            case "experiments.alert_ultra", "experiments.pause_ultra" -> Group.ALERTS;
            case "experiments.tier.chronomatron",
                    "experiments.tier.ultrasequencer",
                    "experiments.tier.superpairs" ->
                    Group.TIERS;
            case "experiments.refill_xp",
                    "experiments.buy_bazaar",
                    "experiments.grand_bottle_max" ->
                    Group.XP_REFILL;
            default -> null;
        };
    }

    public static String revealKey(String key) {
        if (key == null) return "";
        return "experiments.foreground".equals(key) ? "experiments.enabled" : key;
    }
}

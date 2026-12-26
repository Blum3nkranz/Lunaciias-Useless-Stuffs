package dev.sanctuaryorbs.hud;

/**
 * Pure navigation map for the Better Hotbar ("hud") settings page so sub-tabs, collapsible cards,
 * and global search focus jumps stay consistent across Sidebar and Dropdown ClickGUI modes.
 */
public final class HudSettingsLayout {
    public enum Tab {
        GENERAL("hud.tab.general"),
        ORBS("hud.tab.orbs"),
        INVENTORY("hud.tab.inventory"),
        HOTBAR("hud.tab.hotbar");

        public final String labelKey;

        Tab(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    public enum Group {
        DISPLAY("ui.group.display"),
        COLORS("ui.group.colors"),
        TEXT_SIZES("ui.group.hud_text");

        public final String labelKey;

        Group(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    private HudSettingsLayout() {}

    public static Tab tabForKey(String key) {
        if (key == null || key.isEmpty()) return Tab.GENERAL;
        if (key.startsWith("hud.inventory.")) return Tab.INVENTORY;
        if (key.startsWith("hud.hotbar.")) return Tab.HOTBAR;
        return switch (key) {
            case "hud.life_enabled",
                    "hud.mana_enabled",
                    "hud.overflow",
                    "hud.vitality",
                    "hud.experience",
                    "hud.defense",
                    "hud.reduction",
                    "hud.color.experience",
                    "hud.color.life",
                    "hud.color.shield",
                    "hud.color.mana",
                    "hud.color.overflow",
                    "hud.color.vitality" ->
                    Tab.ORBS;
            default -> key.startsWith("hud.text.") ? Tab.ORBS : Tab.GENERAL;
        };
    }

    public static Group groupForKey(String key) {
        if (key == null || key.isEmpty()) return null;
        if (key.startsWith("hud.text.")) return Group.TEXT_SIZES;
        return switch (key) {
            case "hud.life_enabled",
                    "hud.mana_enabled",
                    "hud.overflow",
                    "hud.vitality",
                    "hud.experience",
                    "hud.defense",
                    "hud.reduction" ->
                    Group.DISPLAY;
            case "hud.color.experience",
                    "hud.color.life",
                    "hud.color.shield",
                    "hud.color.mana",
                    "hud.color.overflow",
                    "hud.color.vitality" ->
                    Group.COLORS;
            default -> null;
        };
    }

    /** Maps inline theme-reset button keys to the row key that hosts them. */
    public static String revealKey(String key) {
        if (key == null) return "";
        return switch (key) {
            case "hud.border_theme" -> "hud.color.border";
            case "hud.inventory.theme" -> "hud.inventory.color";
            case "hud.hotbar.theme" -> "hud.hotbar.color";
            default -> key;
        };
    }
}

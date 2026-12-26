package dev.sanctuaryorbs.hud;

/** Independently movable HUD components; identifiers are also stable config keys. */
public enum HudComponent {
    HEALTH,
    MANA,
    EXPERIENCE,
    INVENTORY,
    EQUIPMENT,
    NOTIFICATIONS,
    HOTBAR,
    SEARCH,
    WOLF_RADAR
    // #if CHEAT
    ,
    HOLLOWS_SUMMARY
    // #endif
    ;

    public String key() {
        return "hud.component." + name().toLowerCase(java.util.Locale.ROOT);
    }
}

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
    WOLF_RADAR,
    // #if CHEAT
    HOLLOWS_SUMMARY,
    PICKAXE_ABILITY,
    // #endif
    NUMERIC,
    NUMERIC_HP,
    NUMERIC_DEF,
    NUMERIC_DR,
    NUMERIC_MANA,
    NUMERIC_SHIELD,
    NUMERIC_OVERFLOW,
    NUMERIC_VITALITY,
    NUMERIC_XP;

    public boolean numeric() {
        return name().startsWith("NUMERIC");
    }

    public String key() {
        if (this == NUMERIC) return "num.title";
        if (numeric()) return "num." + name().substring(8).toLowerCase(java.util.Locale.ROOT);
        return "hud.component." + name().toLowerCase(java.util.Locale.ROOT);
    }
}

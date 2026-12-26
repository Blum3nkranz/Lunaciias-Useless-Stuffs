package dev.sanctuaryorbs.hud;

public enum HudStyle {
    GOTHIC,
    VANILLA,
    PINK,
    SILVER_LACE;

    public HudStyle next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public int experienceColor() {
        return switch (this) {
            case GOTHIC -> 0xffc19950;
            case VANILLA -> 0xff81c649;
            case PINK, SILVER_LACE -> 0xff81a64c;
        };
    }

    public String key() {
        return "lus.style." + name().toLowerCase(java.util.Locale.ROOT);
    }
}

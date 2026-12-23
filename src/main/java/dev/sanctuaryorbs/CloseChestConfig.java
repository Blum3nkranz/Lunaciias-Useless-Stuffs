package dev.sanctuaryorbs;

/** Configuration for Dungeon Secret Auto Close Chest (Cheat edition only). */
public final class CloseChestConfig {
    public boolean enabled = false;
    public boolean dungeonOnly = true;
    public boolean skipBoss = true;

    public void normalize() {
        // All fields are booleans; kept for config normalization consistency.
    }
}

package dev.sanctuaryorbs.mining;

/** Standalone configuration for the HOTM Pickaxe Ability progress bar HUD. */
public final class PickaxeAbilityConfig {
    public boolean enabled = false;
    public int barColor = 0; // Zero inherits the ClickGUI accent color.
    public double bgOpacity = 0.78;

    public void normalize() {
        bgOpacity = Double.isFinite(bgOpacity) ? Math.clamp(bgOpacity, 0.0, 1.0) : 0.78;
    }
}

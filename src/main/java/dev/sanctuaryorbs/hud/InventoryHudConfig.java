package dev.sanctuaryorbs.hud;

/** Presentation-only inventory settings; the zero color follows the ClickGUI theme. */
public final class InventoryHudConfig {
    public boolean enabled = false, replaceHotbar = false, equipment = false;
    public boolean petProgress = false, petLevel = true;
    public int inventoryColor = 0, hotbarColor = 0;
    public double inventoryOpacity = .6, hotbarOpacity = .6;
    public double inventoryOverallOpacity = 1;
    public double inventoryScale = 1, hotbarScale = 1;

    public void normalize() {
        inventoryOpacity = bounded(inventoryOpacity, 0, 1, .6);
        inventoryOverallOpacity = bounded(inventoryOverallOpacity, 0, 1, 1);
        hotbarOpacity = bounded(hotbarOpacity, 0, 1, .6);
        inventoryScale = bounded(inventoryScale, .5, 2, 1);
        hotbarScale = bounded(hotbarScale, .5, 2, 1);
        if (inventoryColor != 0) inventoryColor |= 0xff000000;
        if (hotbarColor != 0) hotbarColor |= 0xff000000;
    }

    private static double bounded(double value, double min, double max, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }
}

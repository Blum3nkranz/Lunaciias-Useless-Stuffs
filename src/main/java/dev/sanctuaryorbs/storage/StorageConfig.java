package dev.sanctuaryorbs.storage;

public final class StorageConfig {
    public boolean enabled, hudInteraction = true;
    public int columns = 3;
    public double scale = 1;
    public boolean showValueSummary = true;
    public boolean highlightValuable = false;
    public long valueHighlightThreshold = 1_000_000L;

    public void normalize() {
        columns = Math.clamp(columns, 1, 6);
        scale = Double.isFinite(scale) ? Math.clamp(scale, .5, 2) : 1;
        valueHighlightThreshold = Math.clamp(valueHighlightThreshold, 10_000L, 1_000_000_000L);
    }
}

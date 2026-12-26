package dev.sanctuaryorbs.storage;

import dev.sanctuaryorbs.hud.HudLayout;

/** Logical page geometry; scaling applies equally to preview items, headers and slot hitboxes. */
record StorageGrid(int columns, double scale, HudLayout.Rect panel, double scroll) {
    static StorageGrid fit(
            int width, int height, int requested, double scale, int count, double scroll) {
        scale = Double.isFinite(scale) ? Math.clamp(scale, .5, 2) : 1;
        int columns = Math.clamp(requested, 1, 6);
        scale = Math.min(scale, Math.max(1, width - 16d) / (columns * 188 - 4));
        double w = (columns * 188 - 4) * scale, h = Math.max(20, height - 132);
        double max = Math.max(0, Math.ceil(count / (double) columns) * 124 * scale - h);
        return new StorageGrid(
                columns,
                scale,
                new HudLayout.Rect((width - w) / 2, 22, w, h),
                Math.clamp(scroll, 0, max));
    }
}

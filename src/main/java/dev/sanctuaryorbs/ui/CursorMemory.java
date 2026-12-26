// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.ui;

/** A one-shot cursor handoff. Time is monotonic and supplied by the caller. */
public final class CursorMemory {
    public record Position(double x, double y) {}

    private Position position;
    private double centerX, centerY;
    private long savedAt;

    public void save(double x, double y, double cx, double cy, long now) {
        position = new Position(x, y);
        centerX = cx;
        centerY = cy;
        savedAt = now;
    }

    public Position take(double cx, double cy, long now, int timeoutMillis) {
        var saved = position;
        position = null;
        if (saved == null || Math.abs(cx - centerX) >= 1 || Math.abs(cy - centerY) >= 1)
            return null;
        if (timeoutMillis != 0 && now - savedAt >= timeoutMillis * 1_000_000L) return null;
        return saved;
    }

    public void clear() {
        position = null;
    }
}

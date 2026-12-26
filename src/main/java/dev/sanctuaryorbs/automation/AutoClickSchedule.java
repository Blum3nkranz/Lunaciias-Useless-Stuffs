// Accumulation approach adapted from Starred AutoClicker 0.0.2 (246a76d), BSD-3-Clause.
// Copyright (c) 2026, Starred. LUS: immediate first click, reset and per-tick cap.
package dev.sanctuaryorbs.automation;

/** Integer twentieths of a click, independent of wall time. One instance per mouse button. */
final class AutoClickSchedule {
    private int credit;
    private boolean active;
    private long lastTick = Long.MIN_VALUE;

    void reset() {
        credit = 0;
        active = false;
    }

    boolean advance(long tick, int cps) {
        if (tick == lastTick) return false;
        lastTick = tick;
        // Preserve LUS's immediate first click; later ticks measure time since that click.
        if (!active) {
            active = true;
            credit = 0;
            return true;
        }
        credit += Math.clamp(cps, 1, 20);
        if (credit < 20) return false;
        credit -= 20;
        return true;
    }
}

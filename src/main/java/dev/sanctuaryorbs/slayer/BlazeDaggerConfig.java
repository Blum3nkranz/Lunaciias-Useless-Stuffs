package dev.sanctuaryorbs.slayer;

/**
 * Configuration for Blaze Slayer Dagger Helper (auto & semi-manual swap + attunement switching,
 * plus 1-hit prediction, downtime/reform pre-attuning, post-kill reset, and lightweight HUD).
 * Defaults to disabled for safe backward compatibility with existing config files.
 */
public final class BlazeDaggerConfig {
    public enum Mode {
        AUTO,
        SEMI_MANUAL
    }

    public boolean enabled = false;
    public Mode mode = Mode.AUTO;
    public int swapDelayMs = 40;
    public int attuneRetryTimeoutMs = 420;
    public double targetRange = 6.5;
    public boolean fallbackNearestInCone = true;
    public boolean crimsonIsleOnly = true;

    // Predictive attunement modules
    public boolean predictLastHit = true;
    public int predictDelayMs = 50;
    public int predictRollbackMs = 380;
    public boolean preAttuneDowntime = true;
    public boolean postKillReset = true;

    // Lightweight centered HUD pill
    public boolean showHud = true;
    public int hudOffsetY = -54;

    public BlazeDaggerConfig() {
        normalize();
    }

    public void normalize() {
        if (mode == null) mode = Mode.AUTO;
        swapDelayMs = Math.clamp(swapDelayMs, 0, 300);
        attuneRetryTimeoutMs = Math.clamp(attuneRetryTimeoutMs, 200, 1000);
        targetRange = Double.isFinite(targetRange) ? Math.clamp(targetRange, 3.0, 12.0) : 6.5;
        predictDelayMs = Math.clamp(predictDelayMs, 0, 150);
        predictRollbackMs = Math.clamp(predictRollbackMs, 200, 800);
        hudOffsetY = Math.clamp(hudOffsetY, -160, 120);
    }
}

package dev.sanctuaryorbs.slayer;

/**
 * Additive configuration for Wolf Slayer Helper (T5 summons, highlights, tracer, off-screen
 * indicator, and optional radar).
 */
public final class WolfSlayerConfig {
    public boolean enabled = false;
    public boolean hideSummons = true;
    public boolean instantTeleportLock = true;
    public boolean glideLandingPrediction = true;
    public boolean revealInvisibleBoss = true;

    public boolean hitboxEnabled = true;
    public boolean groundRingEnabled = true;
    public double boxLineWidth = 2.5;
    public double ringRadius = 1.0;
    public int bossColor = 0xFF38BDF8;
    public int possessedColor = 0xFFFFAA22;

    public boolean tracerEnabled = true;
    public boolean tracerOffscreenOnly = true;
    public double tracerMinAngle = 22.0;
    public double tracerLineWidth = 2.0;

    public boolean offscreenIndicatorEnabled = true;
    public int offscreenMargin = 32;
    public int offscreenArrowSize = 14;

    public boolean markerEnabled = true;
    public boolean markerOwnOnly = false;
    public double markerScale = 1.0;
    public double markerHeightOffset = 0.25;
    public double markerBob = 0.10;
    public int markerColor = 0xFFFFFFFF;

    public boolean radarEnabled = false;
    public double radarRadius = 120.0;
    public double radarScale = 1.0;
    public double radarArcWidth = 2.0;
    public double radarTriangleSize = 10.0;
    public int radarHeadSize = 16;
    public double radarNearDistance = 2.0;
    public double radarMidDistance = 4.0;
    public double radarFarDistance = 8.0;
    public int radarNearColor = 0xFF4ADE80;
    public int radarMidColor = 0xFFFFD23F;
    public int radarFarColor = 0xFFFF5A5F;

    public WolfSlayerConfig() {
        normalize();
    }

    public void normalize() {
        boxLineWidth = clamp(boxLineWidth, 1.0, 6.0, 2.5);
        ringRadius = clamp(ringRadius, 0.4, 4.0, 1.0);

        tracerMinAngle = clamp(tracerMinAngle, 0.0, 90.0, 22.0);
        tracerLineWidth = clamp(tracerLineWidth, 1.0, 6.0, 2.0);

        offscreenMargin = Math.clamp(offscreenMargin, 16, 120);
        offscreenArrowSize = Math.clamp(offscreenArrowSize, 8, 28);

        markerScale = clamp(markerScale, 0.5, 3.0, 1.0);
        markerHeightOffset = clamp(markerHeightOffset, -0.5, 2.0, 0.25);
        markerBob = clamp(markerBob, 0.0, 0.5, 0.10);

        radarRadius = clamp(radarRadius, 24.0, 200.0, 120.0);
        radarScale = clamp(radarScale, 0.5, 2.5, 1.0);
        radarArcWidth = clamp(radarArcWidth, 1.0, 8.0, 2.0);
        radarTriangleSize = clamp(radarTriangleSize, 6.0, 24.0, 10.0);
        radarHeadSize = Math.clamp(radarHeadSize, 8, 32);

        radarNearDistance = clamp(radarNearDistance, 0.5, 64.0, 2.0);
        radarMidDistance =
                clamp(
                        radarMidDistance,
                        radarNearDistance + 0.5,
                        128.0,
                        Math.max(4.0, radarNearDistance + 2.0));
        radarFarDistance =
                clamp(
                        radarFarDistance,
                        radarMidDistance + 0.5,
                        256.0,
                        Math.max(8.0, radarMidDistance + 4.0));
    }

    public double radarOuterExtent() {
        double arcOuter = radarRadius + radarArcWidth / 2.0;
        double triangleApex =
                arcOuter
                        + 5.0
                        + radarTriangleSize * (2.0 * WolfSlayerLogic.TRIANGLE_HALF_HEIGHT_FACTOR);
        return Math.max(1.0, triangleApex + 8.0 + Math.max(1, radarHeadSize));
    }

    public double radarSide() {
        return Math.max(1.0, Math.ceil(radarOuterExtent() * 2.0 * radarScale));
    }

    private static double clamp(double value, double min, double max, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }
}

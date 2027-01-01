package dev.sanctuaryorbs.ui;

/** Configuration and pure math helpers for entity nametag customization. */
public final class NametagTweaksConfig {
    public static final double MIN_OPACITY = 0.0;
    public static final double MAX_OPACITY = 1.0;
    public static final double MIN_SCALE = 0.25;
    public static final double MAX_SCALE = 3.0;
    public static final int MIN_Y_OFFSET = -40;
    public static final int MAX_Y_OFFSET = 40;

    public boolean enabled = false;
    public double backgroundOpacity = 0.25;
    public int backgroundColor = 0xff000000;
    public double scale = 1.0;
    public int yOffset = 0;
    public boolean textShadow = false;

    public void normalize() {
        backgroundOpacity =
                Double.isFinite(backgroundOpacity)
                        ? Math.clamp(backgroundOpacity, MIN_OPACITY, MAX_OPACITY)
                        : 0.25;
        backgroundColor = 0xff000000 | (backgroundColor & 0x00ffffff);
        scale =
                Double.isFinite(scale)
                        ? Math.clamp(scale, MIN_SCALE, MAX_SCALE)
                        : 1.0;
        yOffset = Math.clamp(yOffset, MIN_Y_OFFSET, MAX_Y_OFFSET);
    }

    /** Returns ARGB background color with configured opacity, or 0 when fully transparent. */
    public int resolvedBackgroundArgb() {
        double op =
                Double.isFinite(backgroundOpacity)
                        ? Math.clamp(backgroundOpacity, MIN_OPACITY, MAX_OPACITY)
                        : 0.25;
        int alpha = Math.clamp((int) Math.round(op * 255.0), 0, 255);
        if (alpha == 0) return 0;
        return (alpha << 24) | (backgroundColor & 0x00ffffff);
    }

    public float resolvedScale() {
        double s = Double.isFinite(scale) ? Math.clamp(scale, MIN_SCALE, MAX_SCALE) : 1.0;
        return (float) s;
    }

    /** Positive offset moves nametag UP because MC applies a negative Y scale (-0.025). */
    public int applyYOffset(int originalY) {
        return originalY - Math.clamp(yOffset, MIN_Y_OFFSET, MAX_Y_OFFSET);
    }
}

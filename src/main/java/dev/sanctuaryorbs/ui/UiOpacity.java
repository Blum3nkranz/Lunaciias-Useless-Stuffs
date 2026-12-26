package dev.sanctuaryorbs.ui;

/** Render-thread scope, restored in finally; unrelated HUDs and tooltips stay untouched. */
public final class UiOpacity {
    private static double opacity = 1;

    public static double multiply(double value) {
        double old = opacity;
        opacity *= value;
        return old;
    }

    public static void restore(double value) {
        opacity = value;
    }

    public static boolean visible(double alpha) {
        return opacity * alpha >= .02;
    }

    /** Native item atlases use premultiplied blending, so tint RGB and alpha together. */
    public static int itemTint() {
        int a = (int) Math.round(Math.clamp(opacity, 0, 1) * 255);
        return a * 0x01010101;
    }

    public static int color(int argb) {
        return opacity == 1
                ? argb
                : ((int) Math.round((argb >>> 24) * opacity) << 24) | (argb & 0xffffff);
    }
}

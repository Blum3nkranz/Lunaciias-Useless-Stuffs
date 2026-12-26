package dev.sanctuaryorbs.ui;

/** Shared vanilla line metrics and UI layout invalidation counter. */
public final class FontSizing {
    private static volatile long revision;

    public static long revision() {
        return revision;
    }

    public static void invalidate() {
        revision++;
    }

    public static float scale(int cp) {
        return 1;
    }

    public static int extraHeight() {
        return 0;
    }

    public static int height(int original) {
        return original;
    }

    public static float baseline() {
        return 7;
    }

    public static int centeredY(int y, int height) {
        return y + (height - 8) / 2;
    }
}

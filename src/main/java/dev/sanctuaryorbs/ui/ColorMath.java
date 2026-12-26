package dev.sanctuaryorbs.ui;

/** HSV uses hue [0,1), saturation/value [0,1]. No AWT dependency in the game. */
public final class ColorMath {
    public static int rgb(double h, double s, double v) {
        h = h - Math.floor(h);
        s = Math.clamp(s, 0, 1);
        v = Math.clamp(v, 0, 1);
        double c = v * s, x = c * (1 - Math.abs(h * 6 % 2 - 1)), m = v - c;
        double r = 0, g = 0, b = 0;
        switch ((int) (h * 6)) {
            case 0 -> {
                r = c;
                g = x;
            }
            case 1 -> {
                r = x;
                g = c;
            }
            case 2 -> {
                g = c;
                b = x;
            }
            case 3 -> {
                g = x;
                b = c;
            }
            case 4 -> {
                r = x;
                b = c;
            }
            case 5 -> {
                r = c;
                b = x;
            }
        }
        return 0xff000000
                | (int) Math.round((r + m) * 255) << 16
                | (int) Math.round((g + m) * 255) << 8
                | (int) Math.round((b + m) * 255);
    }

    public static double[] hsv(int rgb) {
        double r = (rgb >> 16 & 255) / 255d, g = (rgb >> 8 & 255) / 255d, b = (rgb & 255) / 255d;
        double max = Math.max(r, Math.max(g, b)),
                min = Math.min(r, Math.min(g, b)),
                d = max - min,
                h = 0;
        if (d > 0) {
            if (max == r) h = ((g - b) / d) % 6;
            else if (max == g) h = (b - r) / d + 2;
            else h = (r - g) / d + 4;
            h /= 6;
            if (h < 0) h += 1;
        }
        return new double[] {h, max == 0 ? 0 : d / max, max};
    }
}

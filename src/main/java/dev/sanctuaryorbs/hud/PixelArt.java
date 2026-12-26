package dev.sanctuaryorbs.hud;

/** Original raster art: carved oxidised iron, rivets, feathered supports and veined glass. */
public final class PixelArt {
    @FunctionalInterface
    public interface Canvas {
        void rect(int x, int y, int w, int h, int argb);
    }

    private static final int INK = 0xff080d10,
            SHADOW = 0xff111b20,
            METAL = 0xff314348,
            EDGE = 0xff687878,
            GOLD = 0xff9e8860;
    private static final int[][] PALETTES = {
        {225, 30, 52}, {59, 103, 227}, {37, 237, 237}, {236, 247, 255}, {133, 13, 24}
    };
    private static final int[] SURFACE = {
        0xffe66f75, 0xff648dd9, 0xff83ffff, 0xfff7ffff, 0xff993b43
    };

    public static void orb(
            Canvas c, boolean split, double base, double total, double vitality, double phase) {
        support(c, split);
        for (int y = -33; y <= 33; y++) {
            int e = (int) Math.sqrt(33 * 33 - y * y), start = -e, old = 0;
            for (int x = -e; x <= e; x++) {
                double d = Math.sqrt(x * x + y * y);
                int color;
                if (d > 32) color = INK;
                else if (d > 31) color = (x + y < 0) ? EDGE : SHADOW;
                else if (d > 29.5) color = ((x - y) & 3) == 0 ? 0xff46595c : METAL;
                else if (d > 28.5) color = INK;
                else if (d > 27.5) color = split ? 0xff4c7380 : 0xff813d3b;
                else if (d > 26.8) color = 0xff080f16;
                else {
                    boolean right = split && x > 0;
                    double fill = right ? vitality : base, top = right ? vitality : total;
                    int wave = (int) Math.round(Math.sin(x * .26 + phase) * .65);
                    double bottomLine = 27 - fill * 55, topLine = 27 - top * 55;
                    boolean occupied = top > 0 && (top >= .9999 || y >= topLine + wave);
                    boolean extra = total > base + .00001 && !right && y < bottomLine + wave;
                    int palette = right ? 4 : (split ? (extra ? 2 : 1) : (extra ? 3 : 0));
                    color = occupied ? liquid(palette, x, y, phase) : 0xff10121b;
                    if (occupied && top < .9999 && y < topLine + wave + 1.5)
                        color = SURFACE[palette];
                }
                if (x == -e) old = color;
                else if (color != old) {
                    c.rect(start, y, x - start, 1, old);
                    start = x;
                    old = color;
                }
            }
            c.rect(start, y, e - start + 1, 1, old);
        }
        for (int sx : new int[] {-1, 1})
            for (int sy : new int[] {-1, 1}) {
                int x = sx * 22, y = sy * 22;
                c.rect(x - 2, y - 2, 5, 5, INK);
                c.rect(x - 1, y - 1, 3, 3, METAL);
                c.rect(x - 1, y - 1, 2, 1, EDGE);
            }
        for (int sy : new int[] {-1, 1}) {
            int y = sy * 30;
            c.rect(-4, y - 2, 9, 4, INK);
            c.rect(-3, y - 1, 7, 2, METAL);
            c.rect(-1, y - 2, 3, 4, EDGE);
        }
        c.rect(-2, -35, 5, 3, INK);
        c.rect(-1, -34, 3, 3, METAL);
        c.rect(-3, 32, 7, 2, INK);
        c.rect(-2, 32, 5, 1, METAL);
        if (split) {
            c.rect(-1, -28, 3, 56, INK);
            c.rect(0, -27, 1, 54, EDGE);
            for (int y = -22; y < 26; y += 8) {
                c.rect(-3, y, 7, 1, SHADOW);
                c.rect(-2, y - 1, 2, 1, EDGE);
                c.rect(1, y + 1, 2, 1, METAL);
            }
        }
        c.rect(-16, -18, 4, 2, 0x8aa1c9d1);
        c.rect(-18, -15, 3, 4, 0x7289b1c0);
        c.rect(-20, -10, 2, 5, 0x3869849d);
        c.rect(13, 18, 4, 1, 0x35576f93);
        if (split) {
            c.rect(13, -19, 3, 2, 0x557d9cac);
            c.rect(17, -15, 2, 4, 0x39586b93);
        }
    }

    private static int liquid(int type, int x, int y, double time) {
        double veins =
                Math.sin(x * .59 + Math.sin(y * .33) * 2 + time * .2) * Math.sin(y * .63 - x * .19);
        double broad = Math.sin(x * .17 + y * .24 + time * .13);
        double volume = Math.max(0, 1 - (x * x + y * y) / (27d * 27));
        double light =
                Math.clamp(
                        .20 + .55 * volume + .14 * veins + .08 * broad + .06 * (-x - y) / 27,
                        .12,
                        1);
        light = Math.round(light * 12) / 12d;
        int[] rgb = PALETTES[type];
        if (type == 3) light = .6 + .4 * light;
        return 0xff000000
                | (int) (rgb[0] * light) << 16
                | (int) (rgb[1] * light) << 8
                | (int) (rgb[2] * light);
    }

    private static void support(Canvas raw, boolean mirror) {
        Canvas c = (x, y, w, h, color) -> raw.rect(mirror ? -x - w + 1 : x, y, w, h, color);
        polygon(
                c,
                new int[] {24, 29, 35, 37, 42, 41, 37, 31, 25},
                new int[] {-5, -10, -7, 0, 13, 27, 32, 29, 18},
                INK);
        polygon(
                c,
                new int[] {27, 31, 34, 37, 39, 36, 31},
                new int[] {-4, -7, 0, 9, 25, 29, 20},
                METAL);
        for (int i = 0; i < 5; i++) {
            int x = 29 + i * 2, y = 1 + i * 4;
            polygon(
                    c,
                    new int[] {x, x + 4, 40, 38, x},
                    new int[] {y, y + 3, 28, 29, y + 6},
                    SHADOW);
            c.rect(x, y, 1, 5, EDGE);
            c.rect(x + 1, y + 5, 1, 4, METAL);
        }
        polygon(
                c,
                new int[] {25, 27, 32, 36, 36, 31, 28},
                new int[] {-8, -13, -16, -19, -15, -11, -6},
                INK);
        c.rect(28, -12, 2, 4, METAL);
        c.rect(31, -15, 3, 2, EDGE);
        c.rect(30, 28, 12, 5, INK);
        c.rect(32, 29, 9, 1, METAL);
    }

    private static void polygon(Canvas c, int[] xs, int[] ys, int color) {
        int min = ys[0], max = ys[0];
        for (int y : ys) {
            min = Math.min(min, y);
            max = Math.max(max, y);
        }
        for (int y = min; y <= max; y++) {
            double a = Double.POSITIVE_INFINITY, b = Double.NEGATIVE_INFINITY;
            for (int i = 0, j = xs.length - 1; i < xs.length; j = i++)
                if ((ys[i] <= y && ys[j] > y) || (ys[j] <= y && ys[i] > y)) {
                    double x = xs[i] + (double) (y - ys[i]) * (xs[j] - xs[i]) / (ys[j] - ys[i]);
                    a = Math.min(a, x);
                    b = Math.max(b, x);
                }
            if (a <= b)
                c.rect(
                        (int) Math.ceil(a),
                        y,
                        Math.max(1, (int) Math.floor(b) - (int) Math.ceil(a) + 1),
                        1,
                        color);
        }
    }

    public static void rail(Canvas c, int center, int bottom, double xp) {
        int left = center - 68, right = center + 91, y = bottom - 28;
        c.rect(center - 95, y - 4, 190, 10, INK);
        c.rect(left, y - 2, right - left, 1, METAL);
        c.rect(left, y + 4, right - left, 1, METAL);
        c.rect(left, y, right - left, 3, 0xff192128);
        int fill = (int) ((right - left) * Math.clamp(xp, 0, 1));
        c.rect(left, y, fill, 3, 0xff95602e);
        c.rect(left, y, fill, 1, 0xffc79c53);
        for (int i = 1; i < 9; i++) c.rect(left + i * (right - left) / 9, y, 1, 3, INK);
        for (int dy = -9; dy <= 9; dy++) {
            int e = 11 - Math.abs(dy);
            c.rect(center - 81 - e, y + 1 + dy, e * 2 + 1, 1, INK);
            if (e > 2) c.rect(center - 81 - e + 1, y + 1 + dy, e * 2 - 1, 1, GOLD);
            if (e > 3) c.rect(center - 81 - e + 2, y + 1 + dy, e * 2 - 3, 1, SHADOW);
        }
        c.rect(center - 95, bottom - 22, 3, 22, INK);
        c.rect(center + 92, bottom - 22, 3, 22, INK);
        c.rect(center - 94, bottom - 21, 1, 20, METAL);
        c.rect(center + 93, bottom - 21, 1, 20, METAL);
        c.rect(center - 92, bottom - 1, 184, 1, METAL);
    }
}

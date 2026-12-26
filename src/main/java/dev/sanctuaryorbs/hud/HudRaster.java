package dev.sanctuaryorbs.hud;

import java.util.Arrays;

/**
 * A reusable, straight-alpha ABGR framebuffer matching NativeImage's little-endian RGBA storage.
 */
public final class HudRaster implements PixelArt.Canvas {
    public final int width, height;
    private final int[] pixels;

    public HudRaster(int width, int height) {
        this.width = width;
        this.height = height;
        pixels = new int[width * height];
    }

    public int[] pixelsABGR() {
        return pixels;
    }

    public void clear() {
        Arrays.fill(pixels, 0);
    }

    public static int swapRedBlue(int argb) {
        return (argb & 0xff00ff00) | ((argb & 0xff) << 16) | ((argb >>> 16) & 0xff);
    }

    @Override
    public void rect(int x, int y, int w, int h, int argb) {
        int a = argb >>> 24;
        if (a == 0 || w <= 0 || h <= 0) return;
        int x1 = Math.max(0, x),
                y1 = Math.max(0, y),
                x2 = Math.min(width, x + w),
                y2 = Math.min(height, y + h);
        if (x2 <= x1 || y2 <= y1) return;
        int source = swapRedBlue(argb);
        for (int yy = y1; yy < y2; yy++) {
            int from = yy * width + x1, to = yy * width + x2;
            if (a == 255) Arrays.fill(pixels, from, to, source);
            else for (int at = from; at < to; at++) pixels[at] = over(source, pixels[at]);
        }
    }

    private static int over(int src, int dst) {
        int sa = src >>> 24, da = dst >>> 24;
        if (da == 0) return src;
        int back = (da * (255 - sa) + 127) / 255, outA = sa + back;
        int c0 = ((src & 255) * sa + (dst & 255) * back + outA / 2) / outA;
        int c1 = (((src >>> 8) & 255) * sa + ((dst >>> 8) & 255) * back + outA / 2) / outA;
        int c2 = (((src >>> 16) & 255) * sa + ((dst >>> 16) & 255) * back + outA / 2) / outA;
        return outA << 24 | c2 << 16 | c1 << 8 | c0;
    }
}

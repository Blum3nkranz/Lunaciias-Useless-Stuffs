package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;

class HudCacheTest {
    private static final HudPainter.Data DATA =
            new HudPainter.Data(
                    new ActionBarParser.Resource(5647, 5647),
                    1400,
                    new ActionBarParser.Resource(863, 1342),
                    600,
                    new ActionBarParser.Resource(74, 124),
                    1047,
                    398,
                    .67);
    private static final HudPainter.Fills FILLS = HudPainter.Fills.of(DATA);

    @Test
    void alphaAndAbgrPreserveColors() {
        var r = new HudRaster(2, 2);
        r.rect(0, 0, 1, 1, 0xffff0000);
        assertEquals(0xff0000ff, r.pixelsABGR()[0]);
        r.rect(0, 0, 1, 1, 0x800000ff);
        int color = HudRaster.swapRedBlue(r.pixelsABGR()[0]);
        assertEquals(0xff7f0080, color);
        r.rect(1, 1, 1, 1, 0x80808080);
        assertEquals(0x80808080, r.pixelsABGR()[3]);
        r.clear();
        assertArrayEquals(new int[4], r.pixelsABGR());
    }

    @Test
    void clippingDoesNotTouchPixelsOutsideRectangle() {
        var r = new HudRaster(3, 3);
        r.rect(-1, -1, 2, 2, 0xffffffff);
        assertEquals(0xffffffff, r.pixelsABGR()[0]);
        for (int i = 1; i < 9; i++) assertEquals(0, r.pixelsABGR()[i]);
    }

    @Test
    void staticFrameIsNotRebuilt() {
        var config = new OrbConfig();
        config.orbBorderWidth = 0;
        var options = HudOptions.of(config);
        var cache = new HudFrameCache();
        assertTrue(cache.update(0, 1, true, false, DATA.xp(), FILLS, HudStyle.GOTHIC, options));
        int[] pixels = cache.raster.pixelsABGR();
        int[] snapshot = pixels.clone();
        for (int i = 1; i < 300; i++)
            assertFalse(
                    cache.update(
                            i * 4_000_000L,
                            1,
                            true,
                            false,
                            DATA.xp(),
                            FILLS,
                            HudStyle.GOTHIC,
                            options));
        assertSame(pixels, cache.raster.pixelsABGR());
        assertArrayEquals(snapshot, pixels);
    }

    @Test
    void animationIsBoundedAtHighGameFrameRates() {
        for (int fps : new int[] {60, 144, 300, 1000}) {
            var cache = new HudFrameCache();
            int updates = 0;
            for (int frame = 0; frame < fps; frame++)
                if (cache.update(frame * 1_000_000_000L / fps, 1, true, true, DATA.xp(), FILLS))
                    updates++;
            assertTrue(updates <= 20, "uploads=" + updates + " at " + fps + " FPS");
            assertTrue(updates >= 15);
        }
    }

    @Test
    void changedResourceUpdatesNextCacheFrame() {
        var cache = new HudFrameCache();
        cache.update(0, 1, true, false, .67, FILLS);
        int[] before = cache.raster.pixelsABGR().clone();
        var empty = new HudPainter.Fills(0, 0, 0, 0, 0);
        assertFalse(cache.update(49_000_000L, 1, true, false, .67, empty));
        assertTrue(cache.update(50_000_000L, 1, true, false, .67, empty));
        assertFalse(java.util.Arrays.equals(before, cache.raster.pixelsABGR()));
    }

    @Test
    void layoutAndReconnectInvalidateImmediately() {
        var cache = new HudFrameCache();
        cache.update(0, 1, true, false, .67, FILLS);
        assertTrue(cache.update(1, 1.25, true, false, .67, FILLS));
        assertFalse(cache.update(2, 1.25, false, false, .67, FILLS));
        cache.invalidate();
        assertTrue(cache.update(3, 1.25, false, false, .67, FILLS));
    }

    @Test
    void cachedArtworkMatchesDirectRenderingAcrossSizes() {
        for (int width : new int[] {320, 401, 854})
            for (double requested : new double[] {.65, 1, 1.25}) {
                int d = HudFrameCache.DENSITY;
                var direct = new HudRaster(width * d, 240 * d);
                HudPainter.paintArtwork(
                        direct, width, 240, d, requested, true, 0, .67, FILLS, HudStyle.GOTHIC);
                var cache = new HudFrameCache();
                cache.update(0, HudPainter.scale(width, requested), true, false, .67, FILLS);
                for (int y = 0; y < 240 * d; y++)
                    for (int x = 0; x < width * d; x++) {
                        int tx = x - (width / 2 - HudFrameCache.WIDTH / 2) * d,
                                ty = y - (240 - HudFrameCache.HEIGHT) * d;
                        int expected =
                                tx >= 0
                                                && tx < HudFrameCache.TEXTURE_WIDTH
                                                && ty >= 0
                                                && ty < HudFrameCache.TEXTURE_HEIGHT
                                        ? cache.raster
                                                .pixelsABGR()[ty * HudFrameCache.TEXTURE_WIDTH + tx]
                                        : 0;
                        if (direct.pixelsABGR()[y * width * d + x] != expected)
                            fail(
                                    "width="
                                            + width
                                            + " scale="
                                            + requested
                                            + " x="
                                            + x
                                            + " y="
                                            + y
                                            + " direct="
                                            + Integer.toHexString(
                                                    direct.pixelsABGR()[y * width * d + x])
                                            + " cached="
                                            + Integer.toHexString(expected));
                    }
            }
    }

    @Test
    void textStillUpdatesIndependentlyOfTexture() {
        var labels = new java.util.ArrayList<String>();
        HudPainter.paintText((s, x, y, scale, w, c) -> labels.add(s), 400, 240, 1, true, DATA);
        assertTrue(labels.contains("863"));
        assertTrue(labels.contains("74"));
        assertTrue(labels.contains("398"));
    }
}

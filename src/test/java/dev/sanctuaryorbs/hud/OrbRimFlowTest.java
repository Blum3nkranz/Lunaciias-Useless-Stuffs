package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;

class OrbRimFlowTest {
    private int[] frame(OrbConfig c, double phase) {
        var r = new HudRaster(640, 128);
        HdHudArt.paint(
                r,
                640,
                128,
                1,
                1,
                phase,
                .5,
                new HudPainter.Fills(0, 0, 0, 0, 0),
                c.style,
                HudOptions.of(c));
        return r.pixelsABGR();
    }

    @Test
    void accentsDriftOnlyWithinRimsForEveryStyle() {
        var c = new OrbConfig();
        for (var style : HudStyle.values()) {
            c.style = style;
            var a = frame(c, 0);
            var b = frame(c, 6);
            int moved = 0;
            assertArrayEquals(a, frame(c, 0));
            for (int y = 0; y < 128; y++)
                for (int x = 0; x < 640; x++)
                    if (a[y * 640 + x] != b[y * 640 + x]) {
                        double dx = Math.min(Math.abs(x + .5 - 145), Math.abs(x + .5 - 495)),
                                dy = y + .5 - 87;
                        double r2 = dx * dx + dy * dy;
                        assertTrue(r2 >= 39 * 39 && r2 < 42 * 42, "flow remains on border");
                        moved++;
                    }
            assertTrue(moved > 10, "visible moving rim in " + style);
        }
    }

    @Test
    void noBorderMeansNoFlowAndCustomBorderColorWins() {
        var c = new OrbConfig();
        c.orbBorderWidth = 0;
        assertArrayEquals(frame(c, 0), frame(c, 6));
        c.orbBorderWidth = 3;
        c.orbBorderColor = 0xff00ff00;
        var pixels = frame(c, 4);
        for (int y = 45; y < 128; y++)
            for (int x = 103; x < 187; x++) {
                double r2 = Math.pow(x + .5 - 145, 2) + Math.pow(y + .5 - 87, 2);
                if (r2 < 39 * 39 || r2 >= 42 * 42) continue;
                int color = HudRaster.swapRedBlue(pixels[y * 640 + x]);
                assertEquals(
                        color & 255,
                        (color >> 16) & 255,
                        "custom green border is not recolored pink");
            }
    }

    @Test
    void rimKeepsFlowingWhenLiquidAnimationIsDisabled() {
        var cache = new HudFrameCache();
        var fills = new HudPainter.Fills(1, 1, 1, 1, 1);
        assertTrue(cache.update(0, 1, true, true, .5, fills));
        assertFalse(cache.update(49_999_999, 1, true, true, .5, fills));
        assertTrue(cache.update(50_000_000, 1, true, true, .5, fills));
        assertTrue(cache.update(100_000_000, 1, true, false, .5, fills));
        var first = cache.raster.pixelsABGR().clone();
        assertTrue(cache.update(1_000_000_000, 1, true, false, .5, fills));
        var second = cache.raster.pixelsABGR();
        int changed = 0;
        for (int y = 45; y < 128; y++)
            for (int x = 103; x < 187; x++) {
                double r2 = Math.pow(x + .5 - 145, 2) + Math.pow(y + .5 - 87, 2);
                if (r2 < 39 * 39)
                    assertEquals(first[y * 640 + x], second[y * 640 + x], "liquid remains still");
                else if (first[y * 640 + x] != second[y * 640 + x]) changed++;
            }
        assertTrue(changed > 40, "visible moving highlight on a stationary liquid");
    }

    @Test
    void thickAndThinRimsBothHaveClearlyVisibleMovingPixels() {
        for (double width : new double[] {1, 3, 5, 8}) {
            var c = new OrbConfig();
            c.orbBorderWidth = width;
            var a = frame(c, 0);
            var b = frame(c, 2);
            int strong = 0;
            for (int i = 0; i < a.length; i++) {
                int delta = 0;
                for (int shift = 0; shift < 24; shift += 8)
                    delta += Math.abs((a[i] >>> shift & 255) - (b[i] >>> shift & 255));
                if (delta > 100) strong++;
            }
            assertTrue(strong > 30, "high contrast moving pixels at width " + width);
        }
    }
}

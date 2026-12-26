package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

class OrbLayoutTest {
    @TempDir Path temp;
    private static final HudPainter.Fills FULL = new HudPainter.Fills(1, 1, 1, 1, 1);

    private static int pixel(HudFrameCache c, int x, int y) {
        return HudRaster.swapRedBlue(c.raster.pixelsABGR()[y * c.raster.width + x]);
    }

    @Test
    void oldConfigKeepsLayoutAndCustomValuesSurviveRestart() throws Exception {
        var file = temp.resolve("config.json");
        Files.writeString(file, "{}");
        var c = OrbConfig.load(file);
        assertEquals(HudOptions.Layout.DEFAULT, HudOptions.of(c).layout());
        c.orbGap = 0;
        c.orbBorderWidth = 8;
        c.orbBorderColor = 0xff22cc88;
        c.save(file);
        assertEquals(HudOptions.of(c), HudOptions.of(OrbConfig.load(file)));
        Files.writeString(file, "{\"orbGap\":999,\"orbBorderWidth\":-2}");
        c = OrbConfig.load(file);
        assertEquals(80, c.orbGap);
        assertEquals(0, c.orbBorderWidth);
    }

    @Test
    void widthChangesInsideFixedSilhouetteAndColorIsIndependent() {
        var cfg = new OrbConfig();
        cfg.orbBorderColor = 0xff22cc88;
        cfg.experienceBar = false;
        int cx = HudFrameCache.WIDTH / 2 - 175, cy = HudFrameCache.HEIGHT - 41;
        var thin = new HudFrameCache();
        cfg.orbBorderWidth = 1;
        thin.update(0, 1, true, false, 0, FULL, cfg.style, HudOptions.of(cfg));
        var thick = new HudFrameCache();
        cfg.orbBorderWidth = 8;
        thick.update(0, 1, true, false, 0, FULL, cfg.style, HudOptions.of(cfg));
        assertEquals(
                pixel(thin, cx - 42, cy),
                pixel(thick, cx - 42, cy),
                "same custom tint and rim phase at outer edge");
        assertNotEquals(pixel(thin, cx - 38, cy), pixel(thick, cx - 38, cy));
        int rim = pixel(thick, cx - 38, cy);
        assertTrue(
                (rim >> 8 & 255) > (rim & 255) && (rim & 255) > (rim >> 16 & 255),
                "custom green hue survives the moving highlight");
        cfg.clickGui.accent = 0xffff00ff;
        cfg.orbBorderWidth = 0;
        var hidden = new HudFrameCache();
        hidden.update(0, 1, true, false, 0, FULL, cfg.style, HudOptions.of(cfg));
        assertNotEquals(0xff22cc88, pixel(hidden, cx - 42, cy));
        for (int y = 0; y < HudFrameCache.HEIGHT; y++)
            for (int x = 0; x < HudFrameCache.WIDTH; x++)
                assertEquals(
                        pixel(thin, x, y) != 0,
                        pixel(thick, x, y) != 0,
                        "Border width must not move the outer silhouette");
    }

    @Test
    void legacyGapIsIgnoredWhileBorderChangesInvalidateCacheImmediately() {
        var cfg = new OrbConfig();
        var cache = new HudFrameCache();
        cache.update(0, 1, true, false, 0, FULL, cfg.style, HudOptions.of(cfg));
        cfg.orbGap = 80;
        assertFalse(cache.update(1, 1, true, false, 0, FULL, cfg.style, HudOptions.of(cfg)));
        cfg.orbBorderWidth = 8;
        assertTrue(cache.update(2, 1, true, false, 0, FULL, cfg.style, HudOptions.of(cfg)));
        cfg.orbBorderColor = 0xff22cc88;
        assertTrue(cache.update(3, 1, true, false, 0, FULL, cfg.style, HudOptions.of(cfg)));
        assertFalse(
                cache.update(49_000_000, 1, true, false, 0, FULL, cfg.style, HudOptions.of(cfg)));
    }

    @Test
    void extremeGapsFitCacheAndViewportWithTextAligned() {
        var cfg = new OrbConfig();
        var data =
                new HudPainter.Data(
                        new ActionBarParser.Resource(42, 100),
                        0,
                        new ActionBarParser.Resource(17, 100),
                        0,
                        null,
                        0,
                        1,
                        .5);
        cfg.showVitality = false;
        for (double gap : new double[] {0, 39, 80})
            for (int width : new int[] {320, 401, 854})
                for (double requested : new double[] {.65, 1, 1.25}) {
                    cfg.orbGap = gap;
                    var options = HudOptions.of(cfg);
                    double s = HudPainter.scale(width, requested, options),
                            offset = HudPainter.orbOffset(s, options);
                    assertEquals(HudOptions.Layout.DEFAULT.gap() * s, offset - 94 - 42 * s, 1e-9);
                    assertTrue(offset + 42 * s <= width / 2d);
                    assertTrue(offset + 42 * s <= HudFrameCache.WIDTH / 2d);
                    var raster = new HudRaster(width, 240);
                    HdHudArt.paint(
                            raster, width, 240, 1, requested, 0, .5, FULL, cfg.style, options);
                    var cache = new HudFrameCache();
                    cache.update(0, s, true, false, .5, FULL, cfg.style, options);
                    for (int y = 0; y < 240; y++)
                        for (int x = 0; x < width; x++) {
                            int tx = x - (width / 2 - HudFrameCache.WIDTH / 2),
                                    ty = y - (240 - HudFrameCache.HEIGHT);
                            int expected =
                                    tx >= 0
                                                    && tx < HudFrameCache.WIDTH
                                                    && ty >= 0
                                                    && ty < HudFrameCache.HEIGHT
                                            ? cache.raster
                                                    .pixelsABGR()[ty * HudFrameCache.WIDTH + tx]
                                            : 0;
                            assertEquals(expected, raster.pixelsABGR()[y * width + x]);
                        }
                    HudPainter.paintText(
                            (str, x, y, size, max, color) -> {
                                if (str.equals("42")) assertEquals(width / 2 - offset, x);
                                if (str.equals("17")) assertEquals(width / 2 + offset, x);
                            },
                            width,
                            240,
                            requested,
                            true,
                            data,
                            cfg.style,
                            options);
                }
    }

    @Test
    void newNameAndOptionsAreSearchableWithOldAliases() {
        var c = new OrbConfig();
        assertEquals("Better Hotbar", UiStrings.text(UiLanguage.EN_US, "zh_cn", "lus.feature"));
        assertEquals("更好的快捷栏", UiStrings.text(UiLanguage.ZH_CN, "en_us", "lus.feature"));
        for (String query :
                new String[] {
                    "资源球 间距", "Better Hotbar gap", "Better Health Bar gap", "Resource Orb HUD gap"
                })
            assertFalse(
                    SettingsSearch.find(c, query).stream()
                            .anyMatch(e -> e.key().equals("hud.gap")));
        assertTrue(
                SettingsSearch.find(c, "边框 宽度").stream()
                        .anyMatch(e -> e.key().equals("hud.border_width")));
        assertTrue(
                SettingsSearch.find(c, "border color").stream()
                        .anyMatch(e -> e.key().equals("hud.color.border")));
    }
}

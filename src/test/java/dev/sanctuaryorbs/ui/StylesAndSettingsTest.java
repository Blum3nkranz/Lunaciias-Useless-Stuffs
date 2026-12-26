package dev.sanctuaryorbs.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.HudFrameCache;
import dev.sanctuaryorbs.hud.HudPainter;
import dev.sanctuaryorbs.hud.HudRaster;
import dev.sanctuaryorbs.hud.HudStyle;

class StylesAndSettingsTest {
    @TempDir Path temp;
    private static final HudPainter.Fills FILLS = new HudPainter.Fills(.6, .8, .4, .7, .5);

    @Test
    void oldConfigRetainsSettingsAndDefaultsNewFields() throws Exception {
        Path path = temp.resolve("sanctuary-orbs.json");
        Files.writeString(
                path,
                "{\"enabled\":false,\"orbScale\":0.85,\"animate\":false,\"hideVanillaBars\":false,\"showNumbers\":false}");
        var c = OrbConfig.load(path);
        assertFalse(c.enabled);
        assertFalse(c.animate);
        assertFalse(c.hideVanillaBars);
        assertFalse(c.showNumbers);
        assertEquals(.85, c.orbScale);
        assertEquals(HudStyle.GOTHIC, c.style);
        assertEquals(UiLanguage.AUTO, c.language);
    }

    @Test
    void skinAndIndependentLanguageSurviveRestart() {
        Path path = temp.resolve("settings.json");
        var c = new OrbConfig();
        c.style = HudStyle.PINK;
        c.language = UiLanguage.EN_US;
        c.orbScale = 1.17;
        c.save(path);
        var loaded = OrbConfig.load(path);
        assertEquals(c.style, loaded.style);
        assertEquals(c.language, loaded.language);
        assertEquals(c.orbScale, loaded.orbScale);
    }

    @Test
    void unknownSavedChoicesFallbackToUsableDefaults() throws Exception {
        Path path = temp.resolve("settings.json");
        Files.writeString(path, "{\"style\":\"unknown\",\"language\":null,\"orbScale\":99}");
        var c = OrbConfig.load(path);
        assertEquals(HudStyle.GOTHIC, c.style);
        assertEquals(UiLanguage.AUTO, c.language);
        assertEquals(1.25, c.orbScale);
    }

    @Test
    void languageCanOverrideGameInBothDirections() {
        assertEquals("Orb opacity", UiStrings.text(UiLanguage.EN_US, "zh_cn", "hud.opacity"));
        assertEquals("资源球透明度", UiStrings.text(UiLanguage.ZH_CN, "en_us", "hud.opacity"));
        assertEquals("资源球透明度", UiStrings.text(UiLanguage.AUTO, "zh_tw", "hud.opacity"));
        assertEquals("Orb opacity", UiStrings.text(UiLanguage.AUTO, "fr_fr", "hud.opacity"));
        for (var lang : UiLanguage.values())
            for (var style : HudStyle.values())
                assertFalse(UiStrings.text(lang, "en_us", style.key()).startsWith("lus."));
    }

    @Test
    void languagesHaveIdenticalCompleteKeys() throws Exception {
        var gson = new com.google.gson.Gson();
        java.util.Set<String> keys = null;
        for (String lang : new String[] {"en_us", "zh_cn"})
            try (var stream =
                    getClass()
                            .getResourceAsStream("/assets/sanctuary_orbs/lang/" + lang + ".json")) {
                var json =
                        gson.fromJson(
                                new java.io.InputStreamReader(
                                        stream, java.nio.charset.StandardCharsets.UTF_8),
                                com.google.gson.JsonObject.class);
                if (keys == null) keys = json.keySet();
                else assertEquals(keys, json.keySet());
                for (var entry : json.entrySet())
                    assertFalse(entry.getValue().getAsString().isBlank());
            }
    }

    @Test
    void styleSwitchIsImmediateAndSubframeDrawsStayCached() {
        var cache = new HudFrameCache();
        int[] last = null;
        for (var style : HudStyle.values()) {
            assertTrue(cache.update(style.ordinal(), 1, true, false, .5, FILLS, style));
            if (last != null) assertFalse(Arrays.equals(last, cache.raster.pixelsABGR()));
            last = cache.raster.pixelsABGR().clone();
            assertFalse(cache.update(style.ordinal() + 1, 1, true, false, .5, FILLS, style));
        }
    }

    @Test
    void everyStyleKeepsUploadLimitAndMatchesViewportRendering() {
        for (var style : HudStyle.values()) {
            var animated = new HudFrameCache();
            int updates = 0;
            for (int frame = 0; frame < 1000; frame++)
                if (animated.update(frame * 1_000_000L, 1, true, true, .5, FILLS, style)) updates++;
            assertEquals(20, updates);
            for (int width : new int[] {320, 401, 854})
                for (double scale : new double[] {.65, 1, 1.25}) {
                    int d = HudFrameCache.DENSITY;
                    var direct = new HudRaster(width * d, 240 * d);
                    HudPainter.paintArtwork(
                            direct, width, 240, d, scale, true, 0, .5, FILLS, style);
                    var cached = new HudFrameCache();
                    cached.update(0, HudPainter.scale(width, scale), true, false, .5, FILLS, style);
                    for (int y = 0; y < 240 * d; y++)
                        for (int x = 0; x < width * d; x++) {
                            int tx = x - (width / 2 - HudFrameCache.WIDTH / 2) * d,
                                    ty = y - (240 - HudFrameCache.HEIGHT) * d;
                            int expected =
                                    tx >= 0
                                                    && tx < HudFrameCache.TEXTURE_WIDTH
                                                    && ty >= 0
                                                    && ty < HudFrameCache.TEXTURE_HEIGHT
                                            ? cached.raster
                                                    .pixelsABGR()[
                                                    ty * HudFrameCache.TEXTURE_WIDTH + tx]
                                            : 0;
                            if (expected != direct.pixelsABGR()[y * width * d + x])
                                fail(style + " width=" + width + " scale=" + scale);
                        }
                }
        }
    }

    @Test
    void newSkinsKeepResourceColorsAndTransparentExterior() {
        for (var style : HudStyle.values()) {
            var cache = new HudFrameCache();
            cache.update(0, 1, true, false, .5, new HudPainter.Fills(.4, .7, .4, .7, .6), style);
            int cy = HudFrameCache.HEIGHT - HudPainter.bottomInset(style),
                    left = HudFrameCache.WIDTH / 2 - 175,
                    right = HudFrameCache.WIDTH / 2 + 175;
            int mana = color(cache.raster, right - 10, cy + 18),
                    overflow = color(cache.raster, right - 10, cy - 5),
                    vitality = color(cache.raster, right + 10, cy + 18);
            assertTrue((mana & 255) > (mana >> 16 & 255));
            assertTrue((overflow >> 8 & 255) > (overflow >> 16 & 255) * 2);
            assertTrue((vitality >> 16 & 255) > (vitality >> 8 & 255) * 3);
            assertEquals(0, cache.raster.pixelsABGR()[0]);
            int shield = color(cache.raster, left - 10, cy - 5);
            assertTrue((shield >> 16 & 255) > 200);
            assertTrue((shield & 255) > 200);
        }
    }

    @Test
    void pixelBodiesHaveNoConnectorsAndUseSmallerCache() {
        for (var style : HudStyle.values()) {
            var cache = new HudFrameCache();
            cache.update(0, 1, true, false, .5, FILLS, style);
            assertTrue(
                    cache.raster.pixelsABGR().length * 4 < 1_048_576,
                    "Pixel cache stays below one MiB");
            int d = HudFrameCache.DENSITY, c = HudFrameCache.WIDTH / 2;
            for (int y = 0; y < HudFrameCache.HEIGHT; y++)
                for (int x = 0; x < HudFrameCache.WIDTH; x++) {
                    if (Math.abs(x - c) <= 95) continue; // Independent XP bar and level tab.
                    double cx = x < c ? c - 175 : c + 175, cy = HudFrameCache.HEIGHT - 41;
                    if (Math.pow(x + .5 - cx, 2) + Math.pow(y + .5 - cy, 2) >= 42 * 42)
                        assertEquals(
                                0, color(cache.raster, x, y), style + " outside circular body");
                }
            for (int center : new int[] {c - 175, c + 175}) {
                boolean touches = false;
                for (int x = center - 10; x <= center + 10; x++)
                    touches |= color(cache.raster, x, HudFrameCache.HEIGHT - 1) != 0;
                assertTrue(touches, style + " body touches bottom");
            }
        }
    }

    private int color(HudRaster raster, int x, int y) {
        int d = HudFrameCache.DENSITY;
        return HudRaster.swapRedBlue(
                raster.pixelsABGR()[(y * d + d / 2) * raster.width + x * d + d / 2]);
    }
}

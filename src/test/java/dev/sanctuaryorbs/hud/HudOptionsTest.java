package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

class HudOptionsTest {
    @TempDir Path temp;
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

    private HudFrameCache draw(HudStyle style, HudOptions o) {
        var c = new HudFrameCache();
        c.update(0, 1, true, false, .67, HudPainter.Fills.of(DATA, o), style, o);
        return c;
    }

    private static final int C = HudFrameCache.WIDTH / 2,
            D = HudFrameCache.DENSITY,
            L = C - 175,
            R = C + 175;

    private int pixel(HudFrameCache c, int x, int y) {
        return HudRaster.swapRedBlue(
                c.raster
                        .pixelsABGR()[
                        (y * D + D / 2) * HudFrameCache.TEXTURE_WIDTH + x * D + D / 2]);
    }

    @Test
    void upgradeDefaultsAndNewSettingsPersist() throws Exception {
        Path p = temp.resolve("orb.json");
        Files.writeString(p, "{\"style\":\"SILVER_LACE\"}");
        var c = OrbConfig.load(p);
        assertEquals(HudOptions.DEFAULT, HudOptions.of(c));
        c.lifeOrb = false;
        c.manaOrb = false;
        c.showOverflow = false;
        c.showVitality = false;
        c.experienceBar = false;
        c.experienceColor = 0xff123456;
        c.lifeColor = 0xff123456;
        c.shieldColor = 0xffabcdef;
        c.manaColor = 0xff245678;
        c.overflowColor = 0xff56789a;
        c.vitalityColor = 0xff789abc;
        c.save(p);
        var loaded = OrbConfig.load(p);
        assertEquals(HudOptions.of(c), HudOptions.of(loaded));
        assertEquals(HudStyle.SILVER_LACE, loaded.style);
    }

    @Test
    void eachOrbCanBeHiddenIndependentlyIncludingItsFrame() {
        for (var style : HudStyle.values())
            for (boolean life : new boolean[] {false, true})
                for (boolean mana : new boolean[] {false, true}) {
                    var c =
                            draw(
                                    style,
                                    new HudOptions(
                                            life, mana, true, true, HudOptions.DEFAULT_COLORS));
                    int[] pixels = c.raster.pixelsABGR();
                    boolean left = false, right = false;
                    for (int y = 0; y < HudFrameCache.TEXTURE_HEIGHT; y++)
                        for (int x = 0; x < HudFrameCache.TEXTURE_WIDTH; x++) {
                            if (x < (C - 98) * D
                                    && pixels[y * HudFrameCache.TEXTURE_WIDTH + x] != 0)
                                left = true;
                            if (x > (C + 98) * D
                                    && pixels[y * HudFrameCache.TEXTURE_WIDTH + x] != 0)
                                right = true;
                        }
                    assertEquals(life, left);
                    assertEquals(mana, right);
                    assertNotEquals(
                            0, pixel(c, C - 58, 100), "XP stays visible independently of the orbs");
                }
    }

    @Test
    void hiddenOverflowDoesNotConsumeManaCapacity() {
        var off = new HudOptions(true, true, false, true, HudOptions.DEFAULT_COLORS);
        var fill = HudPainter.Fills.of(DATA, off);
        assertEquals(863d / 1342, fill.mana());
        assertEquals(fill.mana(), fill.manaTotal());
        assertTrue(HudPainter.Fills.of(DATA).mana() < fill.mana());
    }

    @Test
    void withoutVitalityManaOccupiesBothHalves() {
        for (var style : HudStyle.values()) {
            int y = HudFrameCache.HEIGHT - HudPainter.bottomInset(style) + 18;
            var full =
                    draw(
                            style,
                            new HudOptions(true, true, false, false, HudOptions.DEFAULT_COLORS));
            for (int x : new int[] {R - 10, R, R + 10}) {
                int c = pixel(full, x, y);
                assertTrue(
                        (c & 255) > (c >> 16 & 255),
                        "Mana must fill the former vitality half and divider");
            }
            int c = pixel(draw(style, HudOptions.DEFAULT), R + 10, y);
            assertTrue((c >> 16 & 255) > (c & 255));
        }
    }

    @Test
    void allFiveLiquidsCanBeRecoloredWithoutChangingFrame() {
        var green =
                new HudOptions.Palette(0xff00ff00, 0xff00ff00, 0xff00ff00, 0xff00ff00, 0xff00ff00);
        for (var style : HudStyle.values()) {
            var custom = draw(style, new HudOptions(true, true, true, true, green));
            var original = draw(style, HudOptions.DEFAULT);
            int cy = HudFrameCache.HEIGHT - HudPainter.bottomInset(style);
            for (int[] at :
                    new int[][] {
                        {L, cy + 18},
                        {L - 10, cy - 23},
                        {R - 10, cy + 18},
                        {R - 10, cy - 7},
                        {R + 10, cy + 18}
                    }) {
                int c = pixel(custom, at[0], at[1]);
                assertTrue((c >> 8 & 255) > (c >> 16 & 255) * 2);
                assertTrue((c >> 8 & 255) > (c & 255) * 2);
            }
            assertEquals(pixel(original, L, cy - 40), pixel(custom, L, cy - 40));
        }
    }

    @Test
    void optionsInvalidateStaticCacheImmediatelyThenReuseIt() {
        var c = draw(HudStyle.GOTHIC, HudOptions.DEFAULT);
        var config = new OrbConfig();
        config.showVitality = false;
        var o = HudOptions.of(config);
        assertTrue(
                c.update(1, 1, true, false, .67, HudPainter.Fills.of(DATA, o), HudStyle.GOTHIC, o));
        assertFalse(
                c.update(
                        49_000_000,
                        1,
                        true,
                        false,
                        .67,
                        HudPainter.Fills.of(DATA, o),
                        HudStyle.GOTHIC,
                        o));
        config.lifeColor = 0xff00ff00;
        o = HudOptions.of(config);
        assertTrue(
                c.update(
                        100_000_001,
                        1,
                        true,
                        false,
                        .67,
                        HudPainter.Fills.of(DATA, o),
                        HudStyle.GOTHIC,
                        o));
    }

    @Test
    void clickGuiPaletteRefreshesOrbFrameButPreservesLiquids() {
        var cfg = new OrbConfig();
        var original = draw(HudStyle.GOTHIC, HudOptions.of(cfg));
        cfg.clickGui.accent = 0xff55ffaa;
        cfg.clickGui.background = 0xff171123;
        cfg.clickGui.panel = 0xff2a1835;
        cfg.clickGui.opacity = .6;
        var options = HudOptions.of(cfg);
        var cache = draw(HudStyle.GOTHIC, options);
        int cy = HudFrameCache.HEIGHT - 41;
        int rim = pixel(cache, L, cy - 41);
        assertTrue(
                (rim >> 8 & 255) > (rim >> 16 & 255),
                "themed green frame retains hue under highlight");
        assertEquals(
                pixel(original, L, cy + 18),
                pixel(cache, L, cy + 18),
                "Theme must not change Health's custom color");
        var empty = new HudFrameCache();
        empty.update(
                0,
                1,
                true,
                false,
                .67,
                new HudPainter.Fills(0, 0, 0, 0, 0),
                HudStyle.GOTHIC,
                options);
        assertEquals(0x99171123, pixel(empty, L - 10, cy));
        assertTrue(
                original.update(
                        1,
                        1,
                        true,
                        false,
                        .67,
                        HudPainter.Fills.of(DATA, options),
                        HudStyle.GOTHIC,
                        options));
        assertFalse(
                original.update(
                        49_000_000L,
                        1,
                        true,
                        false,
                        .67,
                        HudPainter.Fills.of(DATA, options),
                        HudStyle.GOTHIC,
                        options));
    }

    @Test
    void hidingXpLeavesTheEntireHotbarAndConnectorSpaceTransparent() {
        var cfg = new OrbConfig();
        cfg.experienceBar = false;
        for (var style : HudStyle.values()) {
            var c = draw(style, HudOptions.of(cfg));
            for (int y = 0; y < HudFrameCache.HEIGHT; y++)
                for (int x = L + 42; x < R - 42; x++) assertEquals(0, pixel(c, x, y));
        }
    }

    @Test
    void textFollowsVisibilityAndManaRecenters() {
        var o = new HudOptions(false, true, false, false, HudOptions.DEFAULT_COLORS);
        var labels = new ArrayList<String>();
        HudPainter.paintText(
                (s, x, y, scale, max, color) -> {
                    labels.add(s);
                    if (s.equals("863")) assertEquals(288 + HudPainter.orbOffset(1), x);
                },
                576,
                128,
                1,
                true,
                DATA,
                HudStyle.GOTHIC,
                o);
        assertEquals(List.of("863", "/1,342", "398"), labels);
        labels.clear();
        o = new HudOptions(false, false, false, false, HudOptions.DEFAULT_COLORS);
        HudPainter.paintText(
                (s, x, y, scale, max, color) -> labels.add(s),
                576,
                128,
                1,
                true,
                DATA,
                HudStyle.GOTHIC,
                o);
        assertEquals(List.of("398"), labels);
    }

    @Test
    void numberedLabelsAndNewSettingsAreSearchableInBothLanguages() {
        for (var s : HudStyle.values()) {
            assertEquals(
                    "风格" + (s.ordinal() + 1), UiStrings.text(UiLanguage.ZH_CN, "zh_cn", s.key()));
            assertEquals(
                    "Style " + (s.ordinal() + 1),
                    UiStrings.text(UiLanguage.EN_US, "en_us", s.key()));
        }
        assertTrue(
                SettingsSearch.find(new OrbConfig(), "魔力 颜色").stream()
                        .anyMatch(e -> e.key().equals("hud.color.mana")));
        assertTrue(
                SettingsSearch.find(new OrbConfig(), "overflow mana").stream()
                        .anyMatch(e -> e.key().equals("hud.overflow")));
    }

    @Test
    void experienceBarDiamondAndLevelCanBeHiddenTogether() {
        var cfg = new OrbConfig();
        cfg.experienceBar = false;
        var o = HudOptions.of(cfg);
        var c = draw(HudStyle.GOTHIC, o);
        for (int y = 89 * D; y < 106 * D; y++)
            for (int x = (C - 94) * D; x < (C + 92) * D; x++)
                assertEquals(0, c.raster.pixelsABGR()[y * HudFrameCache.TEXTURE_WIDTH + x]);
        var labels = new ArrayList<String>();
        HudPainter.paintText(
                (s, x, y, scale, max, color) -> labels.add(s),
                576,
                128,
                1,
                true,
                DATA,
                HudStyle.GOTHIC,
                o);
        assertFalse(labels.contains("398"));
        assertTrue(labels.contains("5,647"));
    }

    @Test
    void experienceColorOverridesEveryStyleAndRefreshesCache() {
        var cfg = new OrbConfig();
        cfg.experienceColor = 0xffff00ff;
        var o = HudOptions.of(cfg);
        for (var style : HudStyle.values()) {
            var c = draw(style, o);
            assertEquals(0xffff00ff, pixel(c, C - 58, 102));
            cfg.experienceColor = 0xff00ff00;
            var next = HudOptions.of(cfg);
            assertTrue(
                    c.update(1, 1, true, false, .67, HudPainter.Fills.of(DATA, next), style, next));
            assertEquals(0xff00ff00, pixel(c, C - 58, 102));
        }
        assertTrue(
                SettingsSearch.find(cfg, "经验条 颜色").stream()
                        .anyMatch(e -> e.key().equals("hud.color.experience")));
    }
}

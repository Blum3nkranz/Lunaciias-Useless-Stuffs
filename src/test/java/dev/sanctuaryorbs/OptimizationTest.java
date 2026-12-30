package dev.sanctuaryorbs;

import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.hud.HdHudArt;
import dev.sanctuaryorbs.hud.HudFrameCache;
import dev.sanctuaryorbs.hud.HudOptions;
import dev.sanctuaryorbs.hud.HudPainter;
import dev.sanctuaryorbs.hud.HudRaster;
import dev.sanctuaryorbs.hud.HudStyle;
import dev.sanctuaryorbs.hud.NotificationLayoutCache;
import dev.sanctuaryorbs.hud.NotificationStack;
import dev.sanctuaryorbs.ui.SettingsSearch;

class OptimizationTest {
    private static final HudPainter.Fills FILLS = new HudPainter.Fills(.7, .9, .6, .8, .4);

    @Test
    void flowingRimDoesNotRepaintStationaryLiquidOrExperience() {
        var cache = new HudFrameCache();
        cache.update(0, 1, true, false, .4, FILLS);
        for (int i = 1; i < 100; i++) cache.update(i * 50_000_000L, 1, true, false, .4, FILLS);
        assertEquals(1, cache.liquidPaints);
        assertEquals(1, cache.experiencePaints);
        assertEquals(100, cache.rimPaints);
        cache.update(5_000_000_000L, 1, true, false, .8, FILLS);
        assertEquals(1, cache.liquidPaints);
        assertEquals(2, cache.experiencePaints);
    }

    @Test
    void animatedFlagDoesNotAnimateAnExperienceOnlyHud() {
        var config = new OrbConfig();
        config.lifeOrb = config.manaOrb = false;
        var options = HudOptions.of(config);
        var cache = new HudFrameCache();
        assertTrue(cache.update(0, 1, true, true, .4, FILLS, config.style, options));
        for (int i = 1; i < 100; i++)
            assertFalse(
                    cache.update(i * 50_000_000L, 1, true, true, .4, FILLS, config.style, options));
        assertEquals(0, cache.liquidPaints);
        assertEquals(0, cache.rimPaints);
        assertEquals(1, cache.experiencePaints);
    }

    @Test
    void incrementalFramesArePixelIdenticalToFullPaint() {
        var config = new OrbConfig();
        for (var style : HudStyle.values())
            for (double size : new double[] {.65, 1, 1.25})
                for (boolean animate : new boolean[] {false, true}) {
                    config.style = style;
                    config.clickGui.opacity = .35;
                    var options = HudOptions.of(config);
                    var cache = new HudFrameCache();
                    for (int i = 0; i < 4; i++) {
                        long now = i * 100_000_000L;
                        double phase = now / 1e9 * 1.5, xp = i * .2;
                        cache.update(now, size, true, animate, xp, FILLS, style, options);
                        var direct = new HudRaster(640, 128);
                        HdHudArt.paint(
                                direct,
                                640,
                                128,
                                1,
                                size,
                                animate ? phase : 0,
                                phase,
                                xp,
                                FILLS,
                                style,
                                options);
                        assertArrayEquals(
                                direct.pixelsABGR(),
                                cache.raster.pixelsABGR(),
                                style + " " + size + " " + animate);
                    }
                }
    }

    @Test
    void notificationLayoutIgnoresMotionButTracksTextMetricsAndExpiry() {
        var stack = new NotificationStack();
        stack.esp("ESP", "Zombie × 2", true, 0);
        var cache = new NotificationLayoutCache<Object>();
        var builds = new AtomicInteger();
        java.util.function.Supplier<Object> build =
                () -> {
                    builds.incrementAndGet();
                    return new Object();
                };
        var first = cache.get(stack.frames(0).getFirst(), "font1/220/zh", build);
        for (int i = 1; i < 200; i++)
            assertSame(
                    first,
                    cache.get(stack.frames(i * 1_000_000L).getFirst(), "font1/220/zh", build));
        assertEquals(1, builds.get());
        assertNotSame(
                first, cache.get(stack.frames(200_000_000L).getFirst(), "font2/220/zh", build));
        stack.esp("ESP", "Zombie × 1", true, 210_000_000L);
        cache.get(stack.frames(210_000_000L).getFirst(), "font2/220/zh", build);
        assertEquals(3, builds.get());
        cache.retain(Set.of());
        cache.get(stack.frames(210_000_000L).getFirst(), "font2/220/zh", build);
        assertEquals(4, builds.get());
    }

    @Test
    void legitRemovesAutomationAndBothRemoveCreatureSettings() {
        for (String name :
                List.of(
                        "fishing/FishingCycle",
                        "fishing/FishingSignals",
                        "mixin/ClientPacketListenerExperimentMixin"))
            assertEquals(
                    BuildEdition.CHEAT,
                    getClass().getResource("/dev/sanctuaryorbs/" + name + ".class") != null);
        var config = new OrbConfig();
        var entries =
                SettingsSearch.entries(config).stream()
                        .filter(e -> e.section().equals("fishing"))
                        .toList();
        assertFalse(entries.isEmpty());
        if (!BuildEdition.CHEAT)
            for (var e : entries)
                assertTrue(
                        Set.of(
                                        "fishing.title",
                                        "fishing.enabled",
                                        "fishing.binding",
                                        "fishing.status",
                                        "fishing.hotspots",
                                        "fishing.hotspot_color")
                                .contains(e.key()),
                        e.key());
        for (String query : List.of("大型海怪", "Jumper"))
            assertTrue(SettingsSearch.find(config, query).isEmpty(), query);
    }

    @Test
    void stripFormattingFastPathPreservesAndStripsExactCodes() {
        String plain = "Plain Text 123";
        assertSame(plain, SkyblockContext.stripFormatting(plain));
        assertEquals("", SkyblockContext.stripFormatting(null));
        assertEquals("Hyperion §z!", SkyblockContext.stripFormatting("§6§lHyperion §z§r!"));
        assertEquals("End§", SkyblockContext.stripFormatting("§aEnd§"));
        assertEquals("x", SkyblockContext.stripFormatting("§X§K§kx"));
    }

    @Test
    void hudCacheTracksDirtyFlagsAndTightOrbBounds() {
        var cache = new HudFrameCache();
        assertTrue(cache.update(0, 1, true, false, .4, FILLS));
        assertEquals(
                HudFrameCache.DIRTY_LAYOUT
                        | HudFrameCache.DIRTY_ORBS
                        | HudFrameCache.DIRTY_EXPERIENCE,
                cache.lastDirty());
        int[] left = cache.orbBounds(0), right = cache.orbBounds(1);
        assertNotNull(left);
        assertNotNull(right);
        assertTrue(left[2] > 0 && left[2] <= 90 && left[3] > 0 && left[3] <= 90);
        assertTrue(right[2] > 0 && right[2] <= 90 && right[3] > 0 && right[3] <= 90);
        assertTrue(cache.update(50_000_000L, 1, true, false, .4, FILLS));
        assertEquals(HudFrameCache.DIRTY_ORBS, cache.lastDirty());
        assertTrue(cache.update(100_000_000L, 1, true, false, .8, FILLS));
        assertEquals(HudFrameCache.DIRTY_ORBS | HudFrameCache.DIRTY_EXPERIENCE, cache.lastDirty());
        cache.invalidate();
        assertEquals(0, cache.lastDirty());
    }

    @Test
    void invButtonCustomTextureLookupCachesAndSupportsLegacyIds() {
        var btn =
                new dev.sanctuaryorbs.invbuttons.InvButtonData(
                        0, 0, "/sbmenu", "inventorybuttons:textures/icons/custom/settings.png");
        var first = btn.getCustomTexture();
        assertNotNull(first);
        assertEquals("sanctuary_orbs:textures/invbuttons/custom/settings.png", first.toString());
        assertSame(first, btn.getCustomTexture());
        btn.itemId = "sanctuary_orbs:textures/invbuttons/custom/search.png";
        var second = btn.getCustomTexture();
        assertNotNull(second);
        assertEquals("sanctuary_orbs:textures/invbuttons/custom/search.png", second.toString());
        btn.invalidateCache();
        assertSame(second, btn.getCustomTexture());
        btn.itemId = "minecraft:diamond";
        assertNull(btn.getCustomTexture());
    }
}

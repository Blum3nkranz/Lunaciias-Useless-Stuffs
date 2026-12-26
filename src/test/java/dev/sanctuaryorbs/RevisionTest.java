package dev.sanctuaryorbs;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.hud.ActionBarParser;
import dev.sanctuaryorbs.hud.HudPainter;
import dev.sanctuaryorbs.hud.OrbState;
import dev.sanctuaryorbs.hud.ResourceMath;

class RevisionTest {
    @Test
    void screenshotResources() {
        var p =
                ActionBarParser.parse(
                        "5,647/5,647\uE010   1,047\uE008   781/781\uE003 600\uE017  "
                            + " 124/124\uE028");
        assertEquals(5647, p.health().current());
        assertEquals(600, p.overflow());
        assertEquals(124, p.vitality().current());
        assertEquals(124, p.vitality().max());
    }

    @Test
    void legacyVitalityAndZero() {
        var p = ActionBarParser.parse("0/124♨   781/781✎ 600ʬ");
        assertEquals(0, p.vitality().ratio());
        assertEquals(600, p.overflow());
        assertNull(ActionBarParser.parse("0/0\uE028").vitality());
    }

    @Test
    void vitalityStalesSeparatelyAndClearsOnDisconnect() {
        var s = new OrbState();
        s.update(ActionBarParser.parse("124/124\uE028"), 1000);
        s.update(ActionBarParser.parse("781/781✎"), 12000);
        assertNotNull(s.freshVitality(12000));
        assertNull(s.freshVitality(13000));
        s.clear();
        assertNull(s.freshVitality(13000));
    }

    @Test
    void injuredPlayerShieldBelowMaxIsDetected() {
        var h = ResourceMath.health(new ActionBarParser.Resource(700, 1000), 10, 20);
        assertEquals(500, h.life().current());
        assertEquals(200, h.shield());
    }

    @Test
    void fullPlayerShieldAndNoShield() {
        assertEquals(
                200,
                ResourceMath.health(new ActionBarParser.Resource(1200, 1000), 20, 20).shield());
        assertEquals(
                0, ResourceMath.health(new ActionBarParser.Resource(1000, 1000), 20, 20).shield());
        assertEquals(0, ResourceMath.health(new ActionBarParser.Resource(0, 1000), 0, 20).shield());
    }

    @Test
    void packetRoundingDoesNotProduceNegativeShield() {
        var h = ResourceMath.health(new ActionBarParser.Resource(699, 1000), 14, 20);
        assertEquals(699, h.life().current());
        assertEquals(0, h.shield());
    }

    @Test
    void layersRepresentFullAndPartialResources() {
        var h = ResourceMath.layers(500, 1000, 200);
        assertEquals(.5, h.base());
        assertEquals(.7, h.total());
        var m = ResourceMath.layers(781, 781, 600);
        assertEquals(781d / 1381, m.base());
        assertEquals(1, m.total());
        assertEquals(0, ResourceMath.layers(0, 100, 0).total());
    }

    @Test
    void reductionMatchesRequestedDefense() {
        assertEquals(0, ResourceMath.reduction(0));
        assertEquals(50, ResourceMath.reduction(100));
        assertEquals(91.2816, ResourceMath.reduction(1047), .0001);
    }

    @Test
    void artworkTouchesBottomAtEverySupportedScaleAndNoTitlesRemain() {
        var d =
                new HudPainter.Data(
                        new ActionBarParser.Resource(5647, 5647),
                        1200,
                        new ActionBarParser.Resource(781, 781),
                        600,
                        new ActionBarParser.Resource(124, 124),
                        1047,
                        398,
                        .67);
        for (int width : new int[] {320, 400, 854})
            for (double scale : new double[] {.65, .75, 1, 1.25}) {
                int[] bottoms = {0, 0};
                var labels = new ArrayList<String>();
                HudPainter.paint(
                        (x, y, w, h, c) -> {
                            assertTrue(x >= 0 && x + w <= width, "horizontal overflow");
                            assertTrue(y >= 0 && y + h <= 240, "vertical overflow");
                            if (x < width / 2 - 96) bottoms[0] = Math.max(bottoms[0], y + h);
                            if (x > width / 2 + 96) bottoms[1] = Math.max(bottoms[1], y + h);
                        },
                        (str, x, y, s, m, c) -> {
                            labels.add(str);
                            if (str.equals("398")) {
                                assertEquals(width / 2 - 81, x);
                                assertEquals(211, y);
                            }
                        },
                        width,
                        240,
                        scale,
                        true,
                        0,
                        d,
                        HudPainter.Fills.of(d));
                assertEquals(240, bottoms[0]);
                assertEquals(240, bottoms[1]);
                assertFalse(labels.contains("LIFE"));
                assertFalse(labels.contains("MANA"));
                assertTrue(labels.contains("+600"));
                assertTrue(labels.contains("+1,200"));
            }
    }
}

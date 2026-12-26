package dev.sanctuaryorbs.ui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.HdHudArt;
import dev.sanctuaryorbs.hud.HudOptions;
import dev.sanctuaryorbs.hud.HudPainter;
import dev.sanctuaryorbs.hud.HudRaster;

class ThemedExperienceTest {
    private HudRaster draw(OrbConfig c, double xp) {
        var r = new HudRaster(640, 128);
        c.lifeOrb = c.manaOrb = false;
        HdHudArt.paint(
                r,
                640,
                128,
                1,
                1,
                0,
                xp,
                new HudPainter.Fills(0, 0, 0, 0, 0),
                c.style,
                HudOptions.of(c));
        return r;
    }

    private int at(HudRaster r, int x, int y) {
        return HudRaster.swapRedBlue(r.pixelsABGR()[y * 640 + x]);
    }

    @Test
    void themeAndCustomFillRespectIndependentLevelCardAndNineSegments() {
        var c = new OrbConfig();
        c.clickGui.accent = 0xff22dd66;
        c.experienceColor = 0xff33aaff;
        var empty = draw(c, 0);
        var full = draw(c, 1);
        assertEquals(0xff22dd66, at(full, 230, 96), "level top edge follows theme");
        assertEquals(0xff33aaff, at(full, 260, 102), "progress follows user color");
        assertNotEquals(at(empty, 260, 102), at(full, 260, 102));
        for (int i = 1; i < 9; i++)
            assertEquals(
                    at(empty, 254 + i * 158 / 9, 102),
                    at(full, 254 + i * 158 / 9, 102),
                    "segment divider " + i);
        for (int y = 96; y < 107; y++)
            for (int x = 226; x < 251; x++)
                assertEquals(at(empty, x, y), at(full, x, y), "level card unaffected by progress");
        assertEquals(0, at(full, 226, 96), "rounded corner stays transparent");
        for (int y = 0; y < 128; y++)
            for (int x = 0; x < 640; x++)
                if (x < 226 || x >= 414 || y < 96 || y >= 107)
                    assertEquals(0, at(full, x, y), "within existing component crop");
    }
}

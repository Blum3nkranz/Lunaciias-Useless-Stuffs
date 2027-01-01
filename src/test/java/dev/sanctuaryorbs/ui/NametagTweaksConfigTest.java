package dev.sanctuaryorbs.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import dev.sanctuaryorbs.core.OrbConfig;
import org.junit.jupiter.api.Test;

class NametagTweaksConfigTest {
    @Test
    void defaultsMatchVanillaAndStayDisabled() {
        var cfg = new NametagTweaksConfig();
        assertFalse(cfg.enabled);
        assertEquals(0.25, cfg.backgroundOpacity, 1e-9);
        assertEquals(0xff000000, cfg.backgroundColor);
        assertEquals(1.0, cfg.scale, 1e-9);
        assertEquals(0, cfg.yOffset);
        assertFalse(cfg.textShadow);
        assertEquals(0x40000000, cfg.resolvedBackgroundArgb());
    }

    @Test
    void normalizeClampsInvalidValuesAndForcesOpaqueRgb() {
        var cfg = new NametagTweaksConfig();
        cfg.backgroundOpacity = Double.NaN;
        cfg.backgroundColor = 0x12345678;
        cfg.scale = 99.0;
        cfg.yOffset = -999;
        cfg.normalize();

        assertEquals(0.25, cfg.backgroundOpacity, 1e-9);
        assertEquals(0xff345678, cfg.backgroundColor);
        assertEquals(3.0, cfg.scale, 1e-9);
        assertEquals(-40, cfg.yOffset);

        cfg.backgroundOpacity = -2.0;
        cfg.scale = Double.POSITIVE_INFINITY;
        cfg.yOffset = 200;
        cfg.normalize();
        assertEquals(0.0, cfg.backgroundOpacity, 1e-9);
        assertEquals(1.0, cfg.scale, 1e-9);
        assertEquals(40, cfg.yOffset);
    }

    @Test
    void resolvesBackgroundArgbAndOffsetCorrectly() {
        var cfg = new NametagTweaksConfig();
        cfg.backgroundOpacity = 0.0;
        cfg.backgroundColor = 0xffff3366;
        assertEquals(0, cfg.resolvedBackgroundArgb());

        cfg.backgroundOpacity = 0.5;
        assertEquals(0x80ff3366, cfg.resolvedBackgroundArgb());

        cfg.backgroundOpacity = 1.0;
        cfg.backgroundColor = 0xff112233;
        assertEquals(0xff112233, cfg.resolvedBackgroundArgb());

        cfg.yOffset = 10;
        assertEquals(-10, cfg.applyYOffset(0));
        cfg.yOffset = -10;
        assertEquals(10, cfg.applyYOffset(0));
    }

    @Test
    void orbConfigDeserializeBackwardsCompatible() {
        var cfg = new Gson().fromJson("{}", OrbConfig.class);
        cfg.normalizeAll();
        assertNotNull(cfg.nametagTweaks);
        assertFalse(cfg.nametagTweaks.enabled);
        assertEquals(0.25, cfg.nametagTweaks.backgroundOpacity, 1e-9);
        assertEquals(0xff000000, cfg.nametagTweaks.backgroundColor);
        assertEquals(1.0, cfg.nametagTweaks.scale, 1e-9);
        assertEquals(0, cfg.nametagTweaks.yOffset);
    }
}

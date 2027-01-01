package dev.sanctuaryorbs.damage;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.damage.DamageNumberConfig.TextureStyle;
import org.junit.jupiter.api.Test;

class DamageNumberAtlasAndConfigTest {
    @Test
    void defaultsAndTextureDependencyOnMerge() {
        var cfg = new DamageNumberConfig();
        assertFalse(cfg.enabled);
        assertTrue(cfg.compactNumbers);
        assertEquals(1, cfg.decimalPlaces);
        assertFalse(cfg.mergeDamage);
        assertFalse(cfg.useTexture);
        assertEquals(TextureStyle.ARCADE, cfg.textureStyle);
        assertFalse(cfg.isCompactActive());
        assertFalse(cfg.isMergeActive());
        assertFalse(cfg.isTextureActive());

        // Enabling texture without mergeDamage MUST stay inactive
        cfg.enabled = true;
        cfg.useTexture = true;
        cfg.mergeDamage = false;
        assertFalse(cfg.isTextureActive());

        // Enabling mergeDamage activates both merge and texture
        cfg.mergeDamage = true;
        assertTrue(cfg.isMergeActive());
        assertTrue(cfg.isTextureActive());

        assertEquals(TextureStyle.DIABLO4, TextureStyle.ARCADE.next());
        assertEquals(TextureStyle.GENSHIN, TextureStyle.DIABLO4.next());
        assertEquals(TextureStyle.CONDENSED, TextureStyle.GENSHIN.next());
        assertEquals(TextureStyle.PIXEL, TextureStyle.CONDENSED.next());
        assertEquals(TextureStyle.MINIMAL, TextureStyle.PIXEL.next());
        assertEquals(TextureStyle.ARCADE, TextureStyle.MINIMAL.next());
        assertEquals(6, TextureStyle.values().length);

        cfg.hideNametagBackground = true;
        cfg.nametagBackgroundOpacity = 0.8;
        assertEquals(0, cfg.resolvedNametagBackgroundArgb());
        cfg.hideNametagBackground = false;
        assertNotEquals(0, cfg.resolvedNametagBackgroundArgb());
    }

    @Test
    void normalizeClampsInvalidValuesAndKeepsBackwardsCompat() {
        var cfg = new Gson().fromJson("{}", OrbConfig.class);
        cfg.normalizeAll();
        assertNotNull(cfg.damageNumber);
        assertFalse(cfg.damageNumber.enabled);

        var d = cfg.damageNumber;
        d.decimalPlaces = 9;
        d.mergeTimeoutSeconds = Double.NaN;
        d.textureStyle = null;
        d.letterSpacing = 9.0;
        d.bounceStrength = -5.0;
        d.scale = 50.0;
        d.opacity = -1.0;
        d.yOffset = 10.0;
        d.sideOffset = -99.0;
        d.nametagBackgroundOpacity = Double.POSITIVE_INFINITY;
        d.normalize();

        assertEquals(2, d.decimalPlaces);
        assertEquals(2.0, d.mergeTimeoutSeconds, 1e-9);
        assertEquals(TextureStyle.ARCADE, d.textureStyle);
        assertEquals(DamageNumberConfig.MAX_LETTER_SPACING, d.letterSpacing, 1e-9);
        assertEquals(DamageNumberConfig.MIN_BOUNCE_STRENGTH, d.bounceStrength, 1e-9);
        assertEquals(3.0, d.scale, 1e-9);
        assertEquals(0.10, d.opacity, 1e-9);
        assertEquals(2.5, d.yOffset, 1e-9);
        assertEquals(-2.0, d.sideOffset, 1e-9);
        assertEquals(0.25, d.nametagBackgroundOpacity, 1e-9);
    }

    @Test
    void atlasCoversFullCharsetWithValidUvsAndCentering() {
        String charset = "0123456789.,-kmbt!KMBT";
        assertTrue(DamageNumberAtlas.isSupported(charset));
        assertFalse(DamageNumberAtlas.isSupported("100万"));

        var normalQuads = DamageNumberAtlas.layout("1.5m", 0.5f, false, true, 0.76f);
        assertEquals(4, normalQuads.size());
        for (var q : normalQuads) {
            assertTrue(q.u0() >= 0f && q.u1() <= 1f && q.u0() < q.u1());
            assertTrue(q.v0() >= 0f && q.v1() <= 0.5f && q.v0() < q.v1());
        }

        // Crit adds exclamation mark and reads from rows 2..3 (v >= 0.5)
        var critQuads = DamageNumberAtlas.layout("300k", 0.5f, true, true, 0.82f);
        assertEquals(5, critQuads.size());
        for (var q : critQuads) {
            assertTrue(q.u0() >= 0f && q.u1() <= 1f && q.u0() < q.u1());
            assertTrue(q.v0() >= 0.5f && q.v1() <= 1.0f && q.v0() < q.v1());
        }

        // Disabling exclamation keeps 4 quads
        var critNoBang = DamageNumberAtlas.layout("300k", 0.5f, true, false, 0.84f);
        assertEquals(4, critNoBang.size());

        // Horizontal centering around x = 0
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        for (var q : normalQuads) {
            minX = Math.min(minX, q.x0());
            maxX = Math.max(maxX, q.x1());
        }
        assertEquals(0f, (minX + maxX) * 0.5f, 0.08f);

        // Letter spacing multiplier widens/tightens total span proportionally
        var tight = DamageNumberAtlas.layout("106.17m", 0.5f, false, false, 0.56f, 0.7f);
        var wide = DamageNumberAtlas.layout("106.17m", 0.5f, false, false, 0.56f, 1.3f);
        float tightSpan = tight.getLast().x0() - tight.getFirst().x0();
        float wideSpan = wide.getLast().x0() - wide.getFirst().x0();
        assertTrue(wideSpan > tightSpan * 1.5f);
    }
}

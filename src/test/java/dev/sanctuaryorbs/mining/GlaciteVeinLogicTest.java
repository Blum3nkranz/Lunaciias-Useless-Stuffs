package dev.sanctuaryorbs.mining;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.mining.GlaciteVeinConfig.LightTerracottaMode;
import dev.sanctuaryorbs.mining.GlaciteVeinConfig.RenderStyle;
import dev.sanctuaryorbs.mining.GlaciteVeinLogic.Tier;
import org.junit.jupiter.api.Test;

class GlaciteVeinLogicTest {
    @Test
    void classifiesUmberAndTungstenBlocksAndIgnoresOthers() {
        assertEquals(
                Tier.UMBER_RED_SANDSTONE,
                GlaciteVeinLogic.classifyBlockId("minecraft:red_sandstone"));
        assertEquals(
                Tier.UMBER_RED_SANDSTONE,
                GlaciteVeinLogic.classifyBlockId("minecraft:smooth_red_sandstone"));
        assertEquals(
                Tier.UMBER_RED_SANDSTONE,
                GlaciteVeinLogic.classifyBlockId("minecraft:cut_red_sandstone"));
        assertEquals(
                Tier.UMBER_RED_SANDSTONE,
                GlaciteVeinLogic.classifyBlockId("minecraft:chiseled_red_sandstone"));
        assertEquals(
                Tier.UMBER_BROWN_TERRACOTTA,
                GlaciteVeinLogic.classifyBlockId("minecraft:brown_terracotta"));
        assertEquals(
                Tier.UMBER_LIGHT_TERRACOTTA,
                GlaciteVeinLogic.classifyBlockId("minecraft:terracotta"));
        assertEquals(Tier.TUNGSTEN_CLAY, GlaciteVeinLogic.classifyBlockId("minecraft:clay"));
        assertEquals(
                Tier.TUNGSTEN_COBBLESTONE,
                GlaciteVeinLogic.classifyBlockId("minecraft:cobblestone"));

        assertNull(GlaciteVeinLogic.classifyBlockId("minecraft:stone"));
        assertNull(GlaciteVeinLogic.classifyBlockId("minecraft:mossy_cobblestone"));
        assertNull(GlaciteVeinLogic.classifyBlockId("minecraft:cobblestone_stairs"));
        assertNull(GlaciteVeinLogic.classifyBlockId("minecraft:red_terracotta"));
        assertNull(GlaciteVeinLogic.classifyBlockId(""));
        assertNull(GlaciteVeinLogic.classifyBlockId(null));
    }

    @Test
    void configDefaultsMatchUserChoicesAndNormalizeClamps() {
        var cfg = new GlaciteVeinConfig();
        assertFalse(cfg.enabled);
        assertTrue(cfg.glaciteOnly);
        assertTrue(cfg.exposedFacesOnly);
        assertTrue(cfg.depthCheck);
        assertEquals(RenderStyle.FILL_AND_OUTLINE, cfg.style);
        assertEquals(LightTerracottaMode.HIDDEN, cfg.lightOutsideMsb);
        assertEquals(LightTerracottaMode.HIDDEN, cfg.lightDuringMsb);

        cfg.radius = 99;
        cfg.fillAlpha = Double.NaN;
        cfg.style = null;
        cfg.lightOutsideMsb = null;
        cfg.lightDuringMsb = null;
        cfg.normalize();

        assertEquals(32, cfg.radius);
        assertEquals(0.35, cfg.fillAlpha, 1e-9);
        assertEquals(RenderStyle.FILL_AND_OUTLINE, cfg.style);
        assertEquals(LightTerracottaMode.HIDDEN, cfg.lightOutsideMsb);
        assertEquals(LightTerracottaMode.HIDDEN, cfg.lightDuringMsb);

        cfg.radius = 1;
        cfg.fillAlpha = 1.5;
        cfg.normalize();
        assertEquals(6, cfg.radius);
        assertEquals(0.85, cfg.fillAlpha, 1e-9);
    }

    @Test
    void umberStylesReactToMiningSpeedBoost() {
        var cfg = new GlaciteVeinConfig();

        var redNormal = GlaciteVeinLogic.resolveStyle(Tier.UMBER_RED_SANDSTONE, false, false, cfg);
        var redMsb = GlaciteVeinLogic.resolveStyle(Tier.UMBER_RED_SANDSTONE, false, true, cfg);
        assertNotNull(redNormal);
        assertEquals(redNormal, redMsb);
        assertEquals(2.2f, redNormal.lineWidth());

        var brownNormal =
                GlaciteVeinLogic.resolveStyle(Tier.UMBER_BROWN_TERRACOTTA, false, false, cfg);
        var brownMsb =
                GlaciteVeinLogic.resolveStyle(Tier.UMBER_BROWN_TERRACOTTA, false, true, cfg);
        assertNotNull(brownNormal);
        assertNotNull(brownMsb);
        assertTrue((brownMsb.fillArgb() >>> 24) > (brownNormal.fillArgb() >>> 24));
        assertTrue(brownMsb.lineWidth() > brownNormal.lineWidth());

        // Default: light terracotta hidden both outside and during MSB.
        assertNull(GlaciteVeinLogic.resolveStyle(Tier.UMBER_LIGHT_TERRACOTTA, false, false, cfg));
        assertNull(GlaciteVeinLogic.resolveStyle(Tier.UMBER_LIGHT_TERRACOTTA, false, true, cfg));

        // Optional modes: DIM / HIGHLIGHT
        cfg.lightOutsideMsb = LightTerracottaMode.HIGHLIGHT;
        cfg.lightDuringMsb = LightTerracottaMode.DIM;
        var lightOut =
                GlaciteVeinLogic.resolveStyle(Tier.UMBER_LIGHT_TERRACOTTA, true, false, cfg);
        var lightMsb =
                GlaciteVeinLogic.resolveStyle(Tier.UMBER_LIGHT_TERRACOTTA, true, true, cfg);
        assertNotNull(lightOut);
        assertNotNull(lightMsb);
        assertTrue((lightOut.fillArgb() >>> 24) > (lightMsb.fillArgb() >>> 24));

        // msbDynamic=false pins rules to outside-MSB state.
        cfg.msbDynamic = false;
        assertEquals(
                lightOut,
                GlaciteVeinLogic.resolveStyle(Tier.UMBER_LIGHT_TERRACOTTA, true, true, cfg));
        assertEquals(
                brownNormal,
                GlaciteVeinLogic.resolveStyle(Tier.UMBER_BROWN_TERRACOTTA, true, true, cfg));
    }

    @Test
    void tungstenCobblestoneOnlyHighlightsInsideMineshaftDuringMsb() {
        var cfg = new GlaciteVeinConfig();

        // Clay always highlighted when tungsten enabled.
        assertNotNull(GlaciteVeinLogic.resolveStyle(Tier.TUNGSTEN_CLAY, false, false, cfg));
        assertNotNull(GlaciteVeinLogic.resolveStyle(Tier.TUNGSTEN_CLAY, true, true, cfg));

        // Cobblestone: outside shafts -> hidden (even during MSB).
        assertNull(GlaciteVeinLogic.resolveStyle(Tier.TUNGSTEN_COBBLESTONE, false, false, cfg));
        assertNull(GlaciteVeinLogic.resolveStyle(Tier.TUNGSTEN_COBBLESTONE, false, true, cfg));

        // Inside shafts outside MSB -> hidden.
        assertNull(GlaciteVeinLogic.resolveStyle(Tier.TUNGSTEN_COBBLESTONE, true, false, cfg));

        // Inside shafts during MSB -> highlighted.
        assertNotNull(GlaciteVeinLogic.resolveStyle(Tier.TUNGSTEN_COBBLESTONE, true, true, cfg));

        // Toggle off cobblestone rule -> hidden even inside shafts during MSB.
        cfg.tungstenCobbleInShaftMsb = false;
        assertNull(GlaciteVeinLogic.resolveStyle(Tier.TUNGSTEN_COBBLESTONE, true, true, cfg));
    }

    @Test
    void glaciteContextChecksSkyblockAndAllowedModes() {
        assertTrue(GlaciteVeinLogic.isGlaciteContext(true, "mining_3"));
        assertTrue(GlaciteVeinLogic.isGlaciteContext(true, "mineshaft"));
        assertFalse(GlaciteVeinLogic.isGlaciteContext(true, "crystal_hollows"));
        assertFalse(GlaciteVeinLogic.isGlaciteContext(true, "hub"));
        assertFalse(GlaciteVeinLogic.isGlaciteContext(false, "mineshaft"));
    }
}

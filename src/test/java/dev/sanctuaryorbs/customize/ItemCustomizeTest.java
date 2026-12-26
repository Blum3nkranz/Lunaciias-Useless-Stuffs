package dev.sanctuaryorbs.customize;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ItemCustomizeTest {
    @TempDir Path temp;

    @Test
    void parsesLegacyHexGradientRainbowAndSymbols() {
        var expanded = ItemCustomizeFormat.expandSymbols("Test :star: :heart: :m5:");
        assertEquals("Test ✪ ❤ ➎", expanded);

        var legacy = ItemCustomizeFormat.parse("&c&lHyperion", false, 0L, 1.0f);
        assertEquals(1, legacy.size());
        assertEquals("Hyperion", legacy.getFirst().text());
        assertEquals(0xFF5555, legacy.getFirst().rgb());
        assertTrue(legacy.getFirst().bold());
        assertFalse(legacy.getFirst().italic());

        var hex = ItemCustomizeFormat.parse("&#12ab34Glow", false, 0L, 1.0f);
        assertEquals(1, hex.size());
        assertEquals(0x12AB34, hex.getFirst().rgb());
        assertEquals("Glow", hex.getFirst().text());

        var grad = ItemCustomizeFormat.parse("<#FF0000:#00FF00:#0000FF>abc</>", false, 0L, 1.0f);
        assertEquals(3, grad.size());
        assertEquals(0xFF0000, grad.get(0).rgb());
        assertEquals(0x00FF00, grad.get(1).rgb());
        assertEquals(0x0000FF, grad.get(2).rgb());

        assertTrue(ItemCustomizeFormat.hasAnimation("&zHello", false));
        assertTrue(ItemCustomizeFormat.hasAnimation("Hello", true));
        assertFalse(ItemCustomizeFormat.hasAnimation("&aHello", false));

        var r1 = ItemCustomizeFormat.parse("&zHi", false, 0L, 1.0f);
        var r2 = ItemCustomizeFormat.parse("&zHi", false, 1000L, 1.0f);
        assertEquals(2, r1.size());
        assertNotEquals(r1.getFirst().rgb(), r2.getFirst().rgb());

        var forced = ItemCustomizeFormat.parse("AB", true, 500L, 1.5f);
        assertEquals(2, forced.size());
        assertNotEquals(forced.get(0).rgb(), forced.get(1).rgb());
    }

    @Test
    void extractsTrailingStarsAndParsesHexAndDyePresets() {
        assertEquals(
                "§6✪✪✪✪✪§c➎",
                ItemCustomizeFormat.extractTrailingStars("§dWithered Hyperion §6✪✪✪✪✪§c➎"));
        assertEquals(
                "§#ffaa00✪✪✪§#ff5555➎",
                ItemCustomizeFormat.extractTrailingStars("§dHyperion §#ffaa00✪✪✪§#ff5555➎"));
        assertEquals("", ItemCustomizeFormat.extractTrailingStars("§6Hyperion"));

        assertEquals(0xFF88CC, ItemCustomizeFormat.parseHexRgb("#ff88cc"));
        assertEquals(0x112233, ItemCustomizeFormat.parseHexRgb("112233"));
        assertEquals(0x00FFAA, ItemCustomizeFormat.parseHexRgb("0x00ffaa"));
        assertEquals(-1, ItemCustomizeFormat.parseHexRgb("not-a-color"));

        assertFalse(ItemCustomizeFormat.DYE_PRESETS.isEmpty());
        assertEquals(0xE7413C, ItemCustomizeFormat.findDyePreset("necron").rgb());
    }

    @Test
    void normalizesSkullTexturesAndPlayerNames() {
        String hash = "a".repeat(64);
        String b64 = ItemCustomizeFormat.normalizeSkullBase64(hash);
        assertFalse(b64.isEmpty());
        String decoded = new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
        assertTrue(decoded.contains("http://textures.minecraft.net/texture/" + hash));

        assertEquals(b64, ItemCustomizeFormat.normalizeSkullBase64(b64));
        assertEquals("", ItemCustomizeFormat.normalizeSkullBase64("not_base64!!"));

        assertEquals("Technoblade", ItemCustomizeFormat.extractPlayerName("Technoblade"));
        assertEquals("Notch", ItemCustomizeFormat.extractPlayerName("player:Notch"));
        assertEquals("", ItemCustomizeFormat.extractPlayerName("invalid player name!"));
    }

    @Test
    void configRoundTripsPrunesEmptyAndExportsShareCodes() {
        var cfg = new ItemCustomizeConfig();
        var rule = new ItemCustomizeConfig.Rule();
        rule.customName = "<#FF66CC:#66CCFF>My Blade</>";
        rule.keepStars = true;
        rule.animatedRainbowName = true;
        rule.rainbowSpeed = 9.9f;
        rule.glint = ItemCustomizeConfig.GlintMode.FORCE_ON;
        rule.dyeMode = ItemCustomizeConfig.DyeMode.SOLID;
        rule.dyeColor = 0x17FE5678;
        rule.customItem = "DARK_CLAYMORE";
        rule.bbmodel = "\\sub\\excalibur.bbmodel";
        rule.bbmodelScale = 9.0f;
        rule.bbmodelGui3d = false;
        rule.bbmodelAnim = "idle_spin";
        rule.bbmodelAnimSpeed = 9.5f;
        rule.lastOriginalName = "Hyperion";
        rule.lastItemId = "HYPERION";
        cfg.items.put("uuid-1234", rule);
        cfg.byItemId.put("EMPTY_ITEM", new ItemCustomizeConfig.Rule());

        Path file = temp.resolve("lus-item-customize.json");
        cfg.save(file);
        var loaded = ItemCustomizeConfig.load(file);

        assertEquals(1, loaded.items.size());
        assertEquals(0, loaded.byItemId.size());
        var got = loaded.items.get("uuid-1234");
        assertNotNull(got);
        assertEquals(3.0f, got.rainbowSpeed, 0.001f);
        assertEquals(0xFE5678, got.dyeColor);
        assertEquals(ItemCustomizeConfig.GlintMode.FORCE_ON, got.glint);
        assertEquals("sub/excalibur.bbmodel", got.bbmodel);
        assertEquals(3.0f, got.bbmodelScale, 0.001f);
        assertFalse(got.bbmodelGui3d);
        assertEquals("idle_spin", got.bbmodelAnim);
        assertEquals(3.0f, got.bbmodelAnimSpeed, 0.001f);
        assertEquals("", ItemCustomizeConfig.sanitizeBbmodelPath("../secret.bbmodel"));
        assertEquals("", ItemCustomizeConfig.sanitizeBbmodelPath("C:/evil.bbmodel"));

        String code = ItemCustomizeConfig.exportRule(got);
        assertTrue(code.startsWith(ItemCustomizeConfig.SHARE_PREFIX));
        var imported = ItemCustomizeConfig.importRule(code);
        assertEquals(got.customName, imported.customName);
        assertEquals(got.customItem, imported.customItem);
        assertEquals(got.bbmodel, imported.bbmodel);
        assertEquals(got.bbmodelScale, imported.bbmodelScale, 0.001f);
        assertEquals(got.bbmodelGui3d, imported.bbmodelGui3d);
        assertEquals(got.bbmodelAnim, imported.bbmodelAnim);
        assertEquals(got.bbmodelAnimSpeed, imported.bbmodelAnimSpeed, 0.001f);
        assertEquals(got.dyeColor, imported.dyeColor);
        assertEquals("", imported.lastOriginalName);
        assertEquals("", imported.lastItemId);

        assertThrows(
                IllegalArgumentException.class,
                () -> ItemCustomizeConfig.importRule("LUS-ESP1:abc"));
    }

    @Test
    void visualProxyTagStripsSkyblockTagsToAvoidPackDisablerOverride() {
        var tag = ItemCustomize.makeVisualProxyTag("uuid-1");
        assertTrue(tag.getBooleanOr("lus_visual_proxy", false));
        assertEquals("uuid-1", tag.getStringOr("lus_customize_key", ""));
        assertFalse(tag.contains("id"));
        assertFalse(tag.contains("skin"));
        assertFalse(tag.contains("uuid"));
        assertFalse(tag.contains("quiver_arrow"));
        assertFalse(tag.contains("lus_neu_id"));

        var previewTag = ItemCustomize.makeVisualProxyTag("");
        assertTrue(previewTag.getBooleanOr("lus_visual_proxy", false));
        assertFalse(previewTag.contains("lus_customize_key"));
    }
}

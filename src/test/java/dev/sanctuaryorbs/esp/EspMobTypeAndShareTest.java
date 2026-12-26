package dev.sanctuaryorbs.esp;

import dev.sanctuaryorbs.invbuttons.InvButtonData;
import dev.sanctuaryorbs.invbuttons.InvButtonLayout;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.ConfigShareCodec;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;

class EspMobTypeAndShareTest {
    @Test
    void mobTypeNormalizesAndMatchesInBothModes() {
        assertEquals("minecraft:zombie", EspMobTypes.normalize("zombie"));
        assertEquals("minecraft:bat", EspMobTypes.normalize("MINECRAFT:BAT"));
        assertEquals("", EspMobTypes.normalize("   "));
        assertEquals("", EspMobTypes.normalize("bad id with spaces"));
        assertTrue(EspMobTypes.isValid("wolf"));
        assertFalse(EspMobTypes.isValid(""));
        assertTrue(EspMobTypes.matches("bat", "minecraft:bat"));
        assertFalse(EspMobTypes.matches("bat", "minecraft:zombie"));

        // Simple mode with only mobType
        var cfg = new EspConfig();
        var rule = new EspConfig.Rule();
        rule.simpleMode = true;
        rule.mobType = "minecraft:bat";
        rule.maxDistance = 32;
        cfg.rules.add(rule);

        var matcher = new EspMatcher(cfg);
        assertFalse(matcher.empty());
        assertNotNull(
                matcher.match(
                        new EspCondition.Subject(
                                List.of("bat"), 10, true, "dungeon", "", "minecraft:bat")));
        assertNull(
                matcher.match(
                        new EspCondition.Subject(
                                List.of("bat"), 10, true, "dungeon", "", "minecraft:zombie")));

        // Simple mode with both nameContains and mobType acts as AND
        rule.nameContains = "secret";
        matcher = new EspMatcher(cfg);
        assertNull(
                matcher.match(
                        new EspCondition.Subject(
                                List.of("bat"), 10, true, "dungeon", "", "minecraft:bat")));
        assertNotNull(
                matcher.match(
                        new EspCondition.Subject(
                                List.of("secret bat"), 10, true, "dungeon", "", "minecraft:bat")));

        // Simple mode with both empty never matches
        rule.nameContains = "";
        rule.mobType = "";
        assertTrue(new EspMatcher(cfg).empty());

        // Block mode MOB_TYPE
        var block = ConditionModules.create(EspCondition.Type.MOB_TYPE);
        block.mobType = "enderman";
        assertTrue(block.valid());
        var pred = block.compile();
        assertTrue(
                pred.test(
                        new EspCondition.Subject(
                                List.of("zealot"), 5, true, "combat_3", "", "minecraft:enderman")));
        assertFalse(
                pred.test(
                        new EspCondition.Subject(
                                List.of("zealot"), 5, true, "combat_3", "", "minecraft:zombie")));
    }

    @Test
    void skyblockMobTypeMatchesPuaAndFallbacksInBothModes() {
        assertEquals("undead", EspSkyblockMobTypes.normalize(" UNDEAD "));
        assertEquals("", EspSkyblockMobTypes.normalize("not_a_real_type"));
        assertTrue(EspSkyblockMobTypes.isValid("arthropod"));
        assertFalse(EspSkyblockMobTypes.isValid(""));

        // PUA glyphs from official Hypixel pack
        assertTrue(EspSkyblockMobTypes.matches("undead", List.of("[lv10] \uE084 crypt ghoul")));
        assertTrue(
                EspSkyblockMobTypes.matches("arthropod", List.of("[lv20] \uE074 dasher spider")));
        assertTrue(EspSkyblockMobTypes.matches("pest", List.of("[lv1] \uE07F mosquito")));
        assertFalse(EspSkyblockMobTypes.matches("undead", List.of("[lv20] \uE074 dasher spider")));

        // Legacy/fallback Unicode symbols (including lowercased Cyrillic ж and surrogate pair bone)
        assertTrue(EspSkyblockMobTypes.matches("undead", List.of("༕ zombie")));
        assertTrue(
                EspSkyblockMobTypes.matches(
                        "arthropod", List.of(EspCondition.normalizeName("Ж Spider"))));
        assertTrue(EspSkyblockMobTypes.matches("pest", List.of("ൠ beetle")));
        assertTrue(EspSkyblockMobTypes.matches("skeletal", List.of("🦴 skeleton")));
        // Dungeon star must NOT match SkyBlock mob types
        assertFalse(EspSkyblockMobTypes.matches("humanoid", List.of("✯ lost adventurer")));

        // Simple mode with SkyBlock Mob Type
        var cfg = new EspConfig();
        var rule = new EspConfig.Rule();
        rule.simpleMode = true;
        rule.skyblockMobType = "undead";
        rule.maxDistance = 40;
        cfg.rules.add(rule);
        var matcher = new EspMatcher(cfg);
        assertFalse(matcher.empty());
        assertNotNull(
                matcher.match(
                        new EspCondition.Subject(
                                List.of("༕ zombie"), 10, true, "hub", "", "minecraft:zombie")));
        assertNull(
                matcher.match(
                        new EspCondition.Subject(
                                List.of("ж spider"), 10, true, "hub", "", "minecraft:spider")));

        // Block mode SKYBLOCK_MOB_TYPE
        var block = ConditionModules.create(EspCondition.Type.SKYBLOCK_MOB_TYPE);
        block.skyblockMobType = "ender";
        assertTrue(block.valid());
        var pred = block.compile();
        assertTrue(
                pred.test(
                        new EspCondition.Subject(
                                List.of("\uE078 zealot"),
                                8,
                                true,
                                "combat_3",
                                "",
                                "minecraft:enderman")));
        assertFalse(
                pred.test(
                        new EspCondition.Subject(
                                List.of("༕ zombie"), 8, true, "hub", "", "minecraft:zombie")));
    }

    @Test
    void presetsAreAllValidAndEditionSafe() {
        assertFalse(EspPresets.ALL.isEmpty());
        assertTrue(EspPresets.ALL.stream().noneMatch(p -> "mineshaft_mobs".equals(p.id())));
        for (var preset : EspPresets.ALL) {
            var rule = preset.factory().get();
            assertNotNull(rule);
            assertFalse(rule.name.isBlank());
            var cfg = new EspConfig();
            cfg.rules.add(rule);
            cfg.normalize();
            assertFalse(new EspMatcher(cfg).empty(), preset.id());
        }
    }

    @Test
    void shareCodesRoundTripAndRejectBombs() {
        // InvButtons LUS-IB1:
        var btn = new InvButtonData(10, -18, "/sacks", "minecraft:chest");
        String ibCode = InvButtonLayout.exportShareCode(List.of(btn));
        assertTrue(ibCode.startsWith(InvButtonLayout.SHARE_PREFIX));
        var ibDecoded = InvButtonLayout.importButtons(ibCode);
        assertEquals(1, ibDecoded.size());
        assertEquals("/sacks", ibDecoded.getFirst().command);

        // ESP rules LUS-ESP1:
        var r = EspPresets.ALL.get(1).factory().get();
        String espCode = ConfigShareCodec.exportEspRules(List.of(r));
        assertTrue(espCode.startsWith(ConfigShareCodec.ESP_PREFIX));
        var espDecoded = ConfigShareCodec.importEspRules(espCode);
        assertEquals(1, espDecoded.size());
        assertEquals("minecraft:bat", espDecoded.getFirst().mobType);

        // Full config LUS-CFG1:
        var cfg = new OrbConfig();
        cfg.orbScale = 0.85;
        cfg.esp.depthCheck = false;
        cfg.esp.rules.add(r);
        String cfgCode = ConfigShareCodec.exportConfig(cfg);
        assertTrue(cfgCode.startsWith(ConfigShareCodec.CONFIG_PREFIX));
        var cfgDecoded = ConfigShareCodec.importConfig(cfgCode);
        assertEquals(0.85, cfgDecoded.orbScale, 1e-9);
        assertEquals(!BuildEdition.CHEAT, cfgDecoded.esp.depthCheck);
        assertEquals(1, cfgDecoded.esp.rules.size());

        // Decompression cap rejects oversized payloads
        String huge = "A".repeat(ConfigShareCodec.MAX_DECOMPRESSED_BYTES + 2048);
        String hugeCode = ConfigShareCodec.compress("TEST:", huge);
        assertThrows(
                IllegalArgumentException.class,
                () -> ConfigShareCodec.decompress("TEST:", hugeCode, 1024));
    }

    @Test
    void espMobTypeSearchWorksInBothEditions() {
        var cfg = new OrbConfig();
        var rule = new EspConfig.Rule();
        rule.simpleMode = true;
        rule.skyblockMobType = "undead";
        cfg.esp.rules.add(rule);
        assertTrue(
                SettingsSearch.find(cfg, "mobtype").stream()
                        .anyMatch(e -> e.key().equals("esp.skyblock_mob_type")));
        assertTrue(
                SettingsSearch.find(cfg, "分享码").stream()
                        .anyMatch(e -> e.key().equals("share.config.export")));
    }
}

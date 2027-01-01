package dev.sanctuaryorbs.safari;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.core.ConfigShareCodec;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SafariFeatureTest {
    @BeforeEach
    void resetTracker() {
        SafariTracker.reset();
    }

    @Test
    void catalogHasAll37UniqueCrittersAcrossFourBiomes() {
        assertEquals(37, SafariCritterCatalog.CRITTERS.size());
        var ids = new HashSet<String>();
        int cavern = 0, forest = 0, haunted = 0, icy = 0;
        for (var c : SafariCritterCatalog.CRITTERS) {
            assertTrue(ids.add(c.id()), "Duplicate critter id: " + c.id());
            switch (c.biome()) {
                case SafariCritterCatalog.BIOME_CAVERN -> cavern++;
                case SafariCritterCatalog.BIOME_FOREST -> forest++;
                case SafariCritterCatalog.BIOME_HAUNTED -> haunted++;
                case SafariCritterCatalog.BIOME_ICY -> icy++;
                default -> fail("Unexpected biome: " + c.biome());
            }
        }
        assertEquals(9, cavern);
        assertEquals(9, forest);
        assertEquals(10, haunted);
        assertEquals(9, icy);
    }

    @Test
    void nameLookupAndHashExtractionWork() {
        assertEquals("mantis_shrimp", SafariCritterCatalog.findByName("Mantis Shrimp").id());
        assertEquals("macaw", SafariCritterCatalog.findByName("§dSPARKLING Macaw!").id());
        assertEquals(
                "mantis_shrimp",
                SafariCritterCatalog.findInNames(List.of("[lv1] sparkling mantis shrimp")).id());
        assertNull(SafariCritterCatalog.findInNames(List.of("wild bat")));
        assertTrue(SafariCritterCatalog.isSparklingNames(List.of("sparkling macaw")));
        assertFalse(SafariCritterCatalog.isSparklingNames(List.of("normal macaw")));
        assertEquals("rockmite", SafariCritterCatalog.critterForHidden("rockmite_mound").id());
        assertEquals("duplico", SafariCritterCatalog.critterForHidden("duplico").id());

        String json =
                "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/"
                        + SafariCritterCatalog.ROCKMITE_MOUND_HASH
                        + "\"}}}";
        String b64 = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        assertTrue(
                SafariCritterCatalog.isRockmiteMoundHash(
                        SafariCritterCatalog.extractTextureHash(b64)));
        assertEquals("", SafariCritterCatalog.extractTextureHash("not-base64!!!"));
    }

    @Test
    void trackerParsesPersonalLootshareAndHideyhoWhileIgnoringBroadcasts() {
        assertEquals(0, SafariTracker.caughtCount());
        assertTrue(SafariTracker.isUncaught("macaw"));

        assertTrue(
                SafariTracker.onMessage(
                        "§aCAPTURE! §fYou caught a §6Macaw §fand received 2x Macaw Shard!"));
        assertTrue(SafariTracker.isCaught("macaw"));
        assertFalse(SafariTracker.isUncaught("macaw"));

        assertFalse(
                SafariTracker.onMessage(
                        "CAPTURE! You caught a SPARKLING Macaw and received a Rainbow Feather and"
                                + " 3x Macaw Shard!"));
        assertTrue(
                SafariTracker.onMessage(
                        "CAPTURE! You caught a SPARKLING Wumpa and received a Rainbow Feather and"
                                + " 2x Wumpa Shard!"));
        assertTrue(
                SafariTracker.onMessage(
                        "LOOT SHARE! You received a Mantis Shrimp Shard from Alice catching a"
                                + " Mantis Shrimp!"));
        assertTrue(
                SafariTracker.onMessage(
                        "LOOT SHARE! You received a Rainbow Feather and 2x Doomspiral Shard from"
                                + " Bob catching a SPARKLING Doomspiral!"));
        assertTrue(SafariTracker.onMessage("[MOB] Hideyho: Aah! You found me!"));

        // Other players' global sparkling broadcast does not count for local player.
        assertFalse(
                SafariTracker.onMessage("SPARKLING! SomePlayer caught a SPARKLING Gemzie!"));
        assertTrue(SafariTracker.isUncaught("gemzie"));
        assertEquals(5, SafariTracker.caughtCount());

        SafariTracker.reset();
        assertEquals(0, SafariTracker.caughtCount());
    }

    @Test
    void configResolvesPrioritiesAndPersists() {
        var cfg = new SafariConfig();
        cfg.enabled = true;
        cfg.throughWalls = true;
        cfg.tracers = true;
        cfg.maxDistance = 999;
        cfg.lineWidth = -1f;
        cfg.legendaryColor = 0x112233;
        cfg.normalize();

        assertEquals(256, cfg.maxDistance);
        assertEquals(1f, cfg.lineWidth);
        assertEquals(0xff112233, cfg.legendaryColor);

        var macaw = SafariCritterCatalog.critterById("macaw");
        var rockmite = SafariCritterCatalog.critterById("rockmite");
        var foxtrot = SafariCritterCatalog.critterById("foxtrot");

        // Sparkling always visible even with uncaughtOnly=true
        cfg.uncaughtOnly = true;
        var spStyle = cfg.resolveStyle(macaw, "", true, false);
        assertNotNull(spStyle);
        assertEquals(cfg.sparklingColor, spStyle.color());
        assertTrue(spStyle.throughWalls());
        assertTrue(spStyle.tracer());

        // Caught non-sparkling hidden when uncaughtOnly=true
        assertNull(cfg.resolveStyle(macaw, "", false, false));
        assertNull(cfg.resolveStyle(rockmite, "rockmite_mound", false, false));

        // Uncaught hidden & tiers resolve correctly
        assertEquals(
                cfg.hiddenColor,
                cfg.resolveStyle(rockmite, "rockmite_mound", false, true).color());
        assertEquals(cfg.legendaryColor, cfg.resolveStyle(macaw, "", false, true).color());
        assertNull(cfg.resolveStyle(foxtrot, "", false, true)); // showCommon defaults false

        cfg.showCommon = true;
        assertEquals(cfg.commonColor, cfg.resolveStyle(foxtrot, "", false, true).color());

        // ConfigShareCodec round-trip on full OrbConfig
        var orb = new OrbConfig();
        orb.safari = cfg;
        var restored = ConfigShareCodec.importConfig(ConfigShareCodec.exportConfig(orb));
        assertTrue(restored.safari.enabled);
        assertTrue(restored.safari.uncaughtOnly);
        assertTrue(restored.safari.showCommon);
        assertEquals(0xff112233, restored.safari.legendaryColor);

        assertTrue(
                SettingsSearch.find(orb, "safari").stream()
                        .anyMatch(e -> e.section().equals("safari")));
    }
}

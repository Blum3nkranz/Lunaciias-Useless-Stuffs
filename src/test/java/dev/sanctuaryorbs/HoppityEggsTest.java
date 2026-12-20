package dev.sanctuaryorbs;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HoppityEggsTest {
    @Test void bundledPresetsLoadAllFifteenIslands() throws Exception {
        try (var in = getClass().getResourceAsStream("/assets/sanctuary_orbs/hoppity_eggs.json")) {
            assertNotNull(in, "hoppity_eggs.json must exist in resources");
            var map = HoppityEggIdentity.loadPresets(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            assertEquals(15, map.size());
            int total = map.values().stream().mapToInt(List::size).sum();
            assertEquals(228, total);
            assertTrue(map.containsKey("HUB"));
            assertTrue(map.containsKey("BACKWATER_BAYOU"));
            assertTrue(map.containsKey("LOTUS_ATOLL"));
            assertTrue(map.containsKey("TORRHUS_CANYON"));
        }
    }

    @Test void textureHashDecodingAndCustomMatchingWork() {
        String payload = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/abc123def4567890fedcba\"}}}";
        String b64 = Base64.getEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        assertEquals("abc123def4567890fedcba", HoppityEggIdentity.extractTextureHash(b64));
        assertFalse(HoppityEggIdentity.isEggHash("abc123def4567890fedcba", List.of()));
        assertTrue(HoppityEggIdentity.isEggHash("abc123def4567890fedcba", List.of("ABC123DEF4567890FEDCBA")));
    }

    @Test void islandMappingChatParsingAndNearestPresetWork() {
        assertEquals("HUB", HoppityEggIdentity.islandKey("hub"));
        assertEquals("BACKWATER_BAYOU", HoppityEggIdentity.islandKey("fishing_1"));
        assertEquals("LOTUS_ATOLL", HoppityEggIdentity.islandKey("lotus_atoll"));
        assertEquals("GALATEA", HoppityEggIdentity.islandKey("foraging_2"));
        assertEquals("", HoppityEggIdentity.islandKey("dynamic"));

        assertEquals(HoppityEggIdentity.ChatEventKind.SPAWNED,
            HoppityEggIdentity.parseChat("§dHOPPITY'S HUNT §fA §6Chocolate Breakfast Egg §fhas appeared!"));
        assertEquals("Breakfast", HoppityEggIdentity.extractEggType("§dHOPPITY'S HUNT §fA §6Chocolate Breakfast Egg §fhas appeared!"));
        assertEquals(HoppityEggIdentity.ChatEventKind.FOUND,
            HoppityEggIdentity.parseChat("§dHOPPITY'S HUNT §fYou found a §aChocolate Lunch Egg§f!"));
        assertEquals(HoppityEggIdentity.ChatEventKind.NONE,
            HoppityEggIdentity.parseChat("You claimed the Chronomatron rewards!"));

        var list = List.of(new HoppityEggIdentity.Preset("hub_bank", 10, 70, 20));
        assertNotNull(HoppityEggIdentity.nearestPreset(list, 10.5, 70.5, 20.5, 1.1));
        assertNull(HoppityEggIdentity.nearestPreset(list, 12.2, 70.5, 20.5, 1.1));
        assertNull(HoppityEggIdentity.nearestPreset(list, 20.0, 70.0, 20.0, 1.1));
    }

    @Test void configDefaultsAndNormalize() {
        var c = new OrbConfig();
        assertNotNull(c.hoppity);
        assertFalse(c.hoppity.enabled);
        assertTrue(c.hoppity.distance);
        assertTrue(c.hoppity.alerts);
        c.hoppity.customHashes = null;
        c.hoppity.normalize();
        assertNotNull(c.hoppity.customHashes);
    }
}

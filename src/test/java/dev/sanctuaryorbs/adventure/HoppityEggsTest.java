package dev.sanctuaryorbs.adventure;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;

class HoppityEggsTest {
    @Test
    void bundledPresetsLoadAllFifteenIslands() throws Exception {
        try (var in = getClass().getResourceAsStream("/assets/sanctuary_orbs/hoppity_eggs.json")) {
            assertNotNull(in, "hoppity_eggs.json must exist in resources");
            var map =
                    HoppityEggIdentity.loadPresets(
                            new String(in.readAllBytes(), StandardCharsets.UTF_8));
            assertEquals(15, map.size());
            int total = map.values().stream().mapToInt(List::size).sum();
            assertEquals(228, total);
            assertTrue(map.containsKey("HUB"));
            assertTrue(map.containsKey("BACKWATER_BAYOU"));
            assertTrue(map.containsKey("LOTUS_ATOLL"));
            assertTrue(map.containsKey("TORRHUS_CANYON"));
        }
    }

    @Test
    void textureHashDecodingAndCustomMatchingWork() {
        String payload =
                "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/abc123def4567890fedcba\"}}}";
        String b64 = Base64.getEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        assertEquals("abc123def4567890fedcba", HoppityEggIdentity.extractTextureHash(b64));
        assertFalse(HoppityEggIdentity.isEggHash("abc123def4567890fedcba", List.of()));
        assertTrue(
                HoppityEggIdentity.isEggHash(
                        "abc123def4567890fedcba", List.of("ABC123DEF4567890FEDCBA")));
        assertTrue(
                HoppityEggIdentity.isEggHash(
                        "7ae6d2d31d8167bcaf95293b68a4acd872d66e751db5a34f2cbc6766a0356d0a",
                        List.of()));

        // ArmorStand head offset matches Crystal Hollows middle preset while raw feet Y does not
        var chMiddle =
                List.of(new HoppityEggIdentity.Preset("crystal_hollows_middle", 513, 70, 513));
        assertNull(HoppityEggIdentity.nearestPreset(chMiddle, 513.5, 68.5, 513.5, 1.1));
        double headY = HoppityEggIdentity.armorStandHeadY(68.5, false);
        assertNotNull(HoppityEggIdentity.nearestPreset(chMiddle, 513.5, headY, 513.5, 1.1));
    }

    @Test
    void islandMappingChatParsingAndNearestPresetWork() {
        assertEquals("HUB", HoppityEggIdentity.islandKey("hub"));
        assertEquals("BACKWATER_BAYOU", HoppityEggIdentity.islandKey("fishing_1"));
        assertEquals("LOTUS_ATOLL", HoppityEggIdentity.islandKey("lotus_atoll"));
        assertEquals("GALATEA", HoppityEggIdentity.islandKey("foraging_2"));
        assertEquals("", HoppityEggIdentity.islandKey("dynamic"));

        assertEquals(
                HoppityEggIdentity.ChatEventKind.SPAWNED,
                HoppityEggIdentity.parseChat(
                        "§dHOPPITY'S HUNT §fA §6Chocolate Breakfast Egg §fhas appeared!"));
        assertEquals(
                "Breakfast",
                HoppityEggIdentity.extractEggType(
                        "§dHOPPITY'S HUNT §fA §6Chocolate Breakfast Egg §fhas appeared!"));
        assertEquals(
                HoppityEggIdentity.ChatEventKind.FOUND,
                HoppityEggIdentity.parseChat(
                        "§dHOPPITY'S HUNT §fYou found a §aChocolate Lunch Egg§f!"));
        assertEquals(
                HoppityEggIdentity.ChatEventKind.FOUND,
                HoppityEggIdentity.parseChat(
                        "HOPPITY'S HUNT You found a Chocolate Breakfast Egg near Geonathan"
                            + " Greatforge!"));
        assertEquals(
                HoppityEggIdentity.ChatEventKind.NONE,
                HoppityEggIdentity.parseChat("HOPPITY'S HUNT You found a Hitman Egg!"));
        assertEquals(
                HoppityEggIdentity.ChatEventKind.NONE,
                HoppityEggIdentity.parseChat(
                        "§d§lHOPPITY'S HUNT §7You found §aAbigail §7(§a§lUNCOMMON§7)!"));
        assertEquals(
                HoppityEggIdentity.ChatEventKind.NONE,
                HoppityEggIdentity.parseChat("You claimed the Chronomatron rewards!"));

        var list = List.of(new HoppityEggIdentity.Preset("hub_bank", 10, 70, 20));
        assertNotNull(HoppityEggIdentity.nearestPreset(list, 10.5, 70.5, 20.5, 1.1));
        assertNull(HoppityEggIdentity.nearestPreset(list, 12.2, 70.5, 20.5, 1.1));
        assertNull(HoppityEggIdentity.nearestPreset(list, 20.0, 70.0, 20.0, 1.1));
    }

    @Test
    void configDefaultsAndNormalize() {
        var c = new OrbConfig();
        assertNotNull(c.hoppity);
        assertFalse(c.hoppity.enabled);
        assertTrue(c.hoppity.distance);
        assertTrue(c.hoppity.alerts);
        c.hoppity.customHashes = null;
        c.hoppity.normalize();
        assertNotNull(c.hoppity.customHashes);
    }

    @Test
    void excludesPowerOrbHashesAndNonEggNameplates() {
        for (String h :
                List.of(
                        "c94d0a068ea50a9de2cef23a92bca4b3678d12ca8a1815d13beac94dfd557125",
                        "82ada1c7fcc8cf35defeb944a4f8ffa9a9d260560fc7f5f5826de8085435967c",
                        "20de5e8974940375934d32f71c91ad2d5728d38e51647dcc8f39206c099a54c2",
                        "83ed4ce23933e66e04df16070644f7599eeb55307f7eafe8d92f40fb3520863c")) {
            assertTrue(HoppityEggIdentity.isExcludedHash(h), h);
            assertTrue(HoppityEggIdentity.isExcludedHash(h.toUpperCase()), h);
            assertFalse(HoppityEggIdentity.isEggHash(h, List.of(h)), h);
        }
        assertFalse(HoppityEggIdentity.isExcludedHash("abc123def4567890fedcba"));

        assertTrue(HoppityEggIdentity.isExcludedNameplate("§5Overflux §e39s"));
        assertTrue(HoppityEggIdentity.isExcludedNameplate("Plasmaflux 45s"));
        assertTrue(HoppityEggIdentity.isExcludedNameplate("Mana Flux 20s"));
        assertTrue(HoppityEggIdentity.isExcludedNameplate("Radiant 12s"));
        assertTrue(HoppityEggIdentity.isExcludedNameplate("§7[Lv100] §6Yoni12s's Hound"));
        assertTrue(HoppityEggIdentity.isExcludedNameplate("§cWarning Flare 180s"));
        assertTrue(HoppityEggIdentity.isExcludedNameplate("§7[Lv50] Zombie 100/100❤"));

        assertFalse(HoppityEggIdentity.isExcludedNameplate("Foraging 2 campfire"));
        assertFalse(HoppityEggIdentity.isExcludedNameplate("Chocolate Breakfast Egg"));
    }

    @Test
    void critParticlesMarkEggClaimedWithinRadiusAndWindow() {
        assertTrue(HoppityEggIdentity.isCritNearEgg(513.5, 70.0, 513.5, 513.5, 70.5, 513.5));
        assertTrue(HoppityEggIdentity.isCritNearEgg(513.5, 70.0, 513.5, 514.6, 71.4, 513.5));
        assertTrue(HoppityEggIdentity.isCritNearEgg(513.5, 70.0, 513.5, 513.5, 69.4, 513.5));
        assertFalse(HoppityEggIdentity.isCritNearEgg(513.5, 70.0, 513.5, 515.1, 70.5, 513.5));
        assertFalse(HoppityEggIdentity.isCritNearEgg(513.5, 70.0, 513.5, 513.5, 72.1, 513.5));
        assertFalse(HoppityEggIdentity.isCritNearEgg(513.5, 70.0, 513.5, 513.5, 69.0, 513.5));

        var tracker = new HoppityEggIdentity.CritTracker();
        assertFalse(tracker.record("preset:HUB:hub_bank", 1, 1_000L));
        assertFalse(tracker.isClaimed("preset:HUB:hub_bank"));
        assertTrue(tracker.record("preset:HUB:hub_bank", 1, 2_500L));
        assertTrue(tracker.isClaimed("preset:HUB:hub_bank"));

        assertTrue(tracker.record("preset:HUB:hub_barn", 2, 1_000L));
        assertTrue(tracker.isClaimed("preset:HUB:hub_barn"));

        assertFalse(tracker.record("as:zero", 0, 1_000L));
        assertTrue(tracker.record("as:zero", 0, 2_000L));
        assertTrue(tracker.isClaimed("as:zero"));

        assertFalse(tracker.record("as:stale", 1, 1_000L));
        assertFalse(tracker.record("as:stale", 1, 7_000L));
        assertFalse(tracker.isClaimed("as:stale"));

        tracker.prune(13_000L);
        assertTrue(tracker.isClaimed("preset:HUB:hub_bank"));
        assertFalse(tracker.record("as:stale", 1, 13_500L));

        tracker.markClaimed("as:123");
        assertTrue(tracker.isClaimed("as:123"));
        tracker.clear();
        assertFalse(tracker.isClaimed("preset:HUB:hub_bank"));
        assertFalse(tracker.isClaimed("as:123"));
    }
}

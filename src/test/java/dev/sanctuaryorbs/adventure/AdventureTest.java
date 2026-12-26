package dev.sanctuaryorbs.adventure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.mining.HollowsPatterns.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.mining.CorpseIdentity;
import dev.sanctuaryorbs.mining.CorpseObservations;
import dev.sanctuaryorbs.mining.HollowsScan;
import dev.sanctuaryorbs.mining.MineshaftCorpses;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

class AdventureTest {
    @TempDir Path dir;

    @Test
    void xalxNameplatesRequireExactIdentity() {
        for (String name : List.of("Xalx", "§e§lXalx", " §e[NPC] §fXalx "))
            assertTrue(isXalxNameplate(name), name);
        for (String name : List.of("Xalx's Goblin", "[NPC] Xalx: Hello!", "NotXalx", "", "CLICK"))
            assertFalse(isXalxNameplate(name), name);
        assertFalse(isXalxNameplate(null));
    }

    @Test
    void xalxWaitsForEntityWithoutBlockReadsAndClearsOnDisableOrWorldReset() {
        var scan = new HollowsScan();
        var p = new Pos(300, 100, 600);
        assertFalse(scan.observeXalx("Xalx", p));
        scan.update(EnumSet.of(Type.XALX), p);
        var world =
                new HollowsScan.World() {
                    public boolean loaded(int x, int z) {
                        fail("Xalx must not scan chunks");
                        return false;
                    }

                    public Block at(Pos pos) {
                        fail("Xalx must not scan blocks");
                        return null;
                    }
                };
        for (int i = 0; i < 40; i++) scan.tick(world, 4096, 100_000_000);
        assertEquals(HollowsScan.Status.WAITING, scan.status(Type.XALX));
        assertFalse(scan.observeXalx("Xalx dialogue", p));
        assertTrue(scan.observeXalx("§eXalx", p));
        assertFalse(scan.observeXalx("Xalx", p.add(0, 1, 0)));
        assertEquals(p, scan.results().get(Type.XALX));
        assertEquals(HollowsScan.Status.FOUND, scan.status(Type.XALX));
        scan.update(EnumSet.noneOf(Type.class), p);
        assertTrue(scan.results().isEmpty());
        assertFalse(scan.observeXalx("Xalx", p));
        scan.update(EnumSet.of(Type.XALX), p);
        assertTrue(scan.observeXalx("Xalx", p));
        scan.clear();
        assertTrue(scan.results().isEmpty());
        assertFalse(scan.observeXalx("Xalx", p));
    }

    @Test
    void xalxSettingsMigrateAndRoundTripWithoutChangingOtherTargets() throws Exception {
        Path p = dir.resolve("xalx.json");
        Files.writeString(
                p, "{\"hollows\":{\"targets\":{\"BLUE\":{\"enabled\":false,\"color\":123}}}}");
        var config = OrbConfig.load(p);
        var target = config.hollows.targets.get("XALX");
        assertNotNull(target);
        assertFalse(config.hollows.targets.get("BLUE").enabled);
        assertEquals(123, config.hollows.targets.get("BLUE").color);
        target.enabled = false;
        target.color = 456;
        target.discoveryOverride = true;
        target.discovery.localCoordinates = true;
        config.save(p);
        var saved = OrbConfig.load(p).hollows.targets.get("XALX");
        assertFalse(saved.enabled);
        assertEquals(456, saved.color);
        assertTrue(saved.discoveryOverride);
        assertTrue(saved.discovery.localCoordinates);
    }

    @Test
    void upgradePreservesOldModulesAndDisablesAllNewMasters() throws Exception {
        Path p = dir.resolve("old.json");
        Files.writeString(
                p,
                "{\"orbGap\":12,\"esp\":{\"enabled\":true},\"fonts\":{\"chineseScale\":1.5},\"leap\":{\"enabled\":true}}");
        var c = OrbConfig.load(p);
        assertEquals(12, c.orbGap);
        assertTrue(c.esp.enabled);
        assertTrue(c.leap.enabled);
        assertFalse(c.fishing.enabled);
        assertFalse(c.hollows.enabled);
        assertFalse(c.corpses.enabled);
        assertTrue(c.fishing.hotspots);
        assertEquals(12, c.hollows.targets.size());
        assertEquals(4, c.corpses.types.size());
    }

    @Test
    void allNewConfigsRoundTripAndPartialMapsNormalize() throws Exception {
        Path p = dir.resolve("new.json");
        var c = new OrbConfig();
        c.fishing.enabled = true;
        c.fishing.hotspots = false;
        c.fishing.hotspotColor = 123;
        c.hollows.enabled = true;
        c.hollows.tracers = true;
        c.hollows.targets.get("BLUE").color = 0xff123456;
        c.hollows.targets.get("CORLEONE").enabled = false;
        c.corpses.enabled = true;
        c.corpses.distance = false;
        c.corpses.types.get("VANGUARD").color = 0xff654321;
        c.save(p);
        var saved = OrbConfig.load(p);
        assertFalse(saved.fishing.hotspots);
        assertEquals(123, saved.fishing.hotspotColor);
        assertTrue(saved.hollows.enabled);
        assertTrue(saved.hollows.tracers);
        assertEquals(0xff123456, saved.hollows.targets.get("BLUE").color);
        assertFalse(saved.hollows.targets.get("CORLEONE").enabled);
        assertTrue(saved.corpses.enabled);
        assertFalse(saved.corpses.distance);
        assertEquals(0xff654321, saved.corpses.types.get("VANGUARD").color);
        Files.writeString(
                p,
                "{\"fishing\":{\"reelDelayMs\":-1,\"recastDelayMs\":9999},\"hollows\":{\"targets\":{\"BLUE\":null}},\"corpses\":{\"types\":null}}");
        saved = OrbConfig.load(p);
        assertTrue(saved.fishing.hotspots);
        assertEquals(12, saved.hollows.targets.size());
        assertEquals(4, saved.corpses.types.size());
    }

    @Test
    void bilingualSearchCoversEveryNewOption() {
        var c = new OrbConfig();
        for (String query :
                List.of(
                        "钓鱼",
                        "Fishing",
                        "水晶洞窟",
                        "Crystal Hollows",
                        "尸体",
                        "Mineshaft",
                        "HOTSPOT",
                        "Xalx",
                        "Corleone",
                        "Vanguard")) assertFalse(SettingsSearch.find(c, query).isEmpty(), query);
        for (var e : SettingsSearch.entries(c))
            if (Set.of("fishing", "hollows", "corpses").contains(e.section()))
                for (var lang : List.of(UiLanguage.ZH_CN, UiLanguage.EN_US))
                    assertNotEquals(e.key(), UiStrings.text(lang, "en_us", e.key()));
    }

    static View fixture(Map<Pos, Block> blocks) {
        return p -> blocks.getOrDefault(p, Block.OTHER);
    }

    static void patch(Map<Pos, Block> blocks, Pos p, int radius, int y, Block block, int count) {
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++)
                if (count-- > 0) blocks.put(p.add(x, y, z), block);
    }

    @Test
    void allElevenSourcePatternsMatchAndRejectWrongBlocks() {
        Pos p = new Pos(601, 100, 601);
        for (var t : Type.values()) {
            if (t == Type.XALX) continue; // NPC observation has no block pattern.
            Map<Pos, Block> b = new HashMap<>();
            Pos expected = p;
            switch (t) {
                case BLUE, PURPLE, YELLOW, ORANGE, GREEN -> b.put(p, Block.BARRIER);
                case FAIRY_GROTTO -> b.put(p, Block.MAGENTA);
                case WORM_FISH_SPOT -> b.put(p, Block.LAVA);
                case GOBLIN_KING -> {
                    patch(b, p, 2, 0, Block.STONE_BRICKS, 25);
                    patch(b, p, 2, 1, Block.RED_WOOL, 6);
                }
                case DRAGON_LAIR -> {
                    patch(b, p, 2, 0, Block.SMOOTH_SANDSTONE, 25);
                    patch(b, p, 2, 1, Block.RED_TERRACOTTA, 8);
                }
                case BEAR3 -> {
                    patch(b, p, 2, 0, Block.OAK_PLANKS, 25);
                    b.put(p.add(1, 1, 1), Block.FIRE);
                    b.put(p.add(-1, 1, 1), Block.FIRE);
                    b.put(p.add(1, 1, -1), Block.COBBLESTONE_WALL);
                    b.put(p.add(-1, 1, -1), Block.COBBLESTONE_WALL);
                }
                case CORLEONE -> {
                    patch(b, p, 2, 0, Block.CYAN_TERRACOTTA, 25);
                    b.put(p.add(0, 0, 4), Block.STONE_BRICKS);
                    b.put(p.add(0, 0, -4), Block.STONE_BRICKS);
                }
            }
            assertEquals(new Result(State.MATCH, expected), match(t, fixture(b), p), t.name());
            assertEquals(State.NO_MATCH, match(t, q -> Block.OTHER, p).state(), t.name());
            assertEquals(State.UNLOADED, match(t, q -> null, p).state(), t.name());
        }
    }

    @Test
    void kingAndDragonDownwardOffsetsAndNeighborLoadChecks() {
        Pos base = new Pos(303, 100, 601);
        var b = new HashMap<Pos, Block>();
        patch(b, base, 2, 0, Block.STONE_BRICKS, 25);
        patch(b, base, 2, 1, Block.RED_WOOL, 5);
        b.put(base.add(0, 1, 0), Block.RED_WOOL);
        assertEquals(base, match(Type.GOBLIN_KING, fixture(b), base.add(0, 1, 0)).position());
        assertEquals(
                State.UNLOADED,
                match(Type.GOBLIN_KING, p -> p.x() > 303 ? null : fixture(b).at(p), base).state());
        b.put(base.add(2, 1, 2), Block.RED_WOOL);
        assertEquals(State.NO_MATCH, match(Type.GOBLIN_KING, fixture(b), base).state());
        b.clear();
        patch(b, base, 2, 0, Block.SMOOTH_SANDSTONE, 25);
        patch(b, base, 2, 1, Block.RED_TERRACOTTA, 8);
        b.put(base.add(0, 1, 0), Block.RED_TERRACOTTA);
        assertEquals(base, match(Type.DRAGON_LAIR, fixture(b), base.add(0, 1, 0)).position());
    }

    @Test
    void sourceRegionsHeightsParityAndNucleusExclusion() {
        var r = Type.BLUE.regions().getFirst();
        assertEquals(new Region(528, 80, 528, 808, 173, 808), r);
        assertTrue(Type.BLUE.candidate(r, new Pos(600, 122, 600)));
        assertFalse(Type.BLUE.candidate(r, new Pos(600, 121, 600)));
        assertFalse(Type.BLUE.candidate(r, new Pos(530, 124, 530)));
        assertFalse(Type.BLUE.candidate(r, new Pos(600, 140, 600)));
        assertFalse(
                Type.FAIRY_GROTTO.candidate(
                        Type.FAIRY_GROTTO.regions().getFirst(), new Pos(600, 100, 602)));
        assertEquals(
                new Region(512, 64, 512, 824, 189, 824), Type.WORM_FISH_SPOT.regions().getFirst());
    }

    @Test
    void batchedScanWaitsForChunksDeduplicatesAndCancels() {
        var scan = new HollowsScan();
        Pos target = new Pos(600, 122, 600);
        scan.update(EnumSet.of(Type.BLUE), target);
        var unavailable =
                new HollowsScan.World() {
                    public boolean loaded(int x, int z) {
                        return false;
                    }

                    public Block at(Pos p) {
                        fail("must not read unloaded world");
                        return null;
                    }
                };
        for (int i = 0; i < 5; i++) scan.tick(unavailable, 4096, 100_000_000);
        assertTrue(scan.results().isEmpty());
        assertNotEquals(HollowsScan.Status.NOT_FOUND, scan.status(Type.BLUE));
        var loaded =
                new HollowsScan.World() {
                    public boolean loaded(int x, int z) {
                        return x == 37 && z == 37;
                    }

                    public Block at(Pos p) {
                        assertTrue(loaded(p.x() >> 4, p.z() >> 4));
                        return p.equals(target) ? Block.BARRIER : Block.OTHER;
                    }
                };
        for (int i = 0; i < 60 && !scan.results().containsKey(Type.BLUE); i++)
            scan.tick(loaded, 4096, 100_000_000);
        assertEquals(target, scan.results().get(Type.BLUE));
        assertEquals(1, scan.results().size());
        scan.update(EnumSet.of(Type.BLUE), target);
        assertEquals(1, scan.results().size());
        scan.update(EnumSet.noneOf(Type.class), target);
        assertTrue(scan.results().isEmpty());
        scan.clear();
        scan.update(EnumSet.of(Type.BLUE), target);
        assertEquals(HollowsScan.Status.SCANNING, scan.status(Type.BLUE));
    }

    @Test
    void completedEmptyScanDoesNotMeanUnloaded() {
        var scan = new HollowsScan();
        scan.update(EnumSet.of(Type.BLUE), new Pos(600, 122, 600));
        var world =
                new HollowsScan.World() {
                    public boolean loaded(int x, int z) {
                        return true;
                    }

                    public Block at(Pos p) {
                        return Block.OTHER;
                    }
                };
        for (int i = 0; i < 1000 && scan.status(Type.BLUE) != HollowsScan.Status.NOT_FOUND; i++)
            scan.tick(world, 100_000, 100_000_000);
        assertEquals(HollowsScan.Status.NOT_FOUND, scan.status(Type.BLUE));
        assertTrue(scan.results().isEmpty());
    }

    @Test
    void fourCorpseTypesRequireExactHelmetId() {
        for (var type : CorpseIdentity.values())
            assertEquals(type, CorpseIdentity.identify(type.helmet));
        assertNull(CorpseIdentity.identify("Lapis Corpse"));
        assertNull(CorpseIdentity.identify("LAPIS_ARMOR_BOOTS"));
        assertNull(CorpseIdentity.identify(""));
    }

    @Test
    void corpseObservationsDistinguishUnloadRemovalAndNewShaft() {
        var tracker = new CorpseObservations();
        UUID id = UUID.randomUUID();
        tracker.begin("shaft-a");
        assertTrue(tracker.observe(id, "LAPIS_ARMOR_HELMET", 1, 2, 3));
        tracker.finish((x, z) -> true);
        assertEquals(CorpseObservations.State.OBSERVED, tracker.values().iterator().next().state());
        tracker.begin("shaft-a");
        assertFalse(tracker.observe(id, "LAPIS_ARMOR_HELMET", 1, 2, 3));
        tracker.finish((x, z) -> true);
        tracker.begin("shaft-a");
        tracker.finish((x, z) -> false);
        assertEquals(
                CorpseObservations.State.CHUNK_UNLOADED,
                tracker.values().iterator().next().state());
        tracker.begin("shaft-a");
        tracker.finish((x, z) -> true);
        assertEquals(
                CorpseObservations.State.NOT_OBSERVED, tracker.values().iterator().next().state());
        tracker.begin("shaft-b");
        assertTrue(tracker.values().isEmpty());
        assertFalse(tracker.observe(UUID.randomUUID(), "Unknown Corpse", 1, 2, 3));
        assertTrue(tracker.values().isEmpty());
        tracker.clear();
        assertTrue(tracker.values().isEmpty());
    }

    @Test
    void corpseClaimTrackingLabelsAndBackgroundColors() {
        var tracker = new CorpseObservations();
        UUID umberNear = UUID.randomUUID(),
                umberFar = UUID.randomUUID(),
                lapisNear = UUID.randomUUID();
        tracker.begin("shaft-claim");
        tracker.observe(umberNear, "ARMOR_OF_YOG_HELMET", 10, 50, 10);
        tracker.observe(umberFar, "ARMOR_OF_YOG_HELMET", 30, 50, 10);
        tracker.observe(lapisNear, "LAPIS_ARMOR_HELMET", 11, 50, 10);
        assertFalse(tracker.isClaimed(umberNear));
        assertEquals(0, tracker.claimedCount());

        assertEquals(
                CorpseIdentity.UMBER, MineshaftCorpses.parseLootedType("  UMBER CORPSE LOOT! "));
        assertEquals(
                CorpseIdentity.LAPIS,
                MineshaftCorpses.parseLootedType("  LAPIS CORPSE LOOT!  (2)"));
        assertEquals(
                CorpseIdentity.TUNGSTEN, MineshaftCorpses.parseLootedType("TUNGSTEN CORPSE LOOT!"));
        assertEquals(
                CorpseIdentity.VANGUARD, MineshaftCorpses.parseLootedType("VANGUARD CORPSE LOOT!"));
        assertNull(MineshaftCorpses.parseLootedType("FROZEN CORPSE MILESTONE TIER V"));
        assertTrue(MineshaftCorpses.isAlreadyLootedMessage("You've already looted this corpse!"));
        assertTrue(MineshaftCorpses.isAlreadyLootedMessage("You have already looted this corpse!"));
        assertFalse(MineshaftCorpses.isAlreadyLootedMessage("You found a Lapis Corpse!"));

        // Claim nearest matching type only
        assertTrue(tracker.markClaimed(CorpseIdentity.UMBER, 10.5, 50, 10.5, 12.0));
        assertTrue(tracker.isClaimed(umberNear));
        assertFalse(tracker.isClaimed(umberFar));
        assertFalse(tracker.isClaimed(lapisNear));
        assertEquals(1, tracker.claimedCount());

        // Already-looted fallback claims nearest remaining unclaimed corpse
        assertTrue(tracker.markClaimed(null, 11, 50, 10, 8.0));
        assertTrue(tracker.isClaimed(lapisNear));
        assertEquals(2, tracker.claimedCount());

        // Unopened shows name only with green background; opened shows "已开启" with default grey
        // background
        assertEquals("Umber Corpse", MineshaftCorpses.labelFor("Umber Corpse", false, "已开启"));
        assertEquals("Umber Corpse · 已开启", MineshaftCorpses.labelFor("Umber Corpse", true, "已开启"));
        assertEquals(MineshaftCorpses.UNOPENED_BACKGROUND, MineshaftCorpses.backgroundFor(false));
        assertEquals(LocalWaypoint.DEFAULT_BACKGROUND, MineshaftCorpses.backgroundFor(true));
        assertNotEquals(
                MineshaftCorpses.backgroundFor(false), MineshaftCorpses.backgroundFor(true));

        // New shaft resets claim state
        tracker.begin("shaft-next");
        assertEquals(0, tracker.claimedCount());
        assertFalse(tracker.isClaimed(umberNear));
    }
}

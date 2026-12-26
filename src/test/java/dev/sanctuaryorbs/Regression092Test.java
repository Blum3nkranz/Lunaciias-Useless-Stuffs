package dev.sanctuaryorbs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.mining.HollowsPatterns.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.dungeon.LeapState;
import dev.sanctuaryorbs.esp.EspCondition;
import dev.sanctuaryorbs.esp.EspMatcher;
import dev.sanctuaryorbs.hud.NotificationStack;
import dev.sanctuaryorbs.mining.HollowsScan;
import dev.sanctuaryorbs.ui.SettingsSearch;

class Regression092Test {
    @Test
    void scanSetupRespectsZeroBudgetAndReusesSectionPaletteAcrossTicks() {
        var s = new HollowsScan();
        var p = new Pos(600, 122, 600);
        int[] palette = {0}, blocks = {0};
        var w =
                new HollowsScan.World() {
                    public boolean loaded(int x, int z) {
                        return x == 37 && z == 37;
                    }

                    public boolean mayContain(Type t, Pos at) {
                        palette[0]++;
                        return true;
                    }

                    public Block at(Pos at) {
                        blocks[0]++;
                        return Block.OTHER;
                    }
                };
        s.update(EnumSet.of(Type.BLUE), p);
        s.tick(w, 4096, 0);
        assertEquals(0, palette[0]);
        assertEquals(0, blocks[0]);
        for (int i = 0; i < 100; i++) s.tick(w, 8, 1_000_000_000L);
        assertTrue(blocks[0] > 50);
        assertTrue(palette[0] <= 2, "one palette query per visited section, not candidate");
        s.chunkChanged(37, 37);
        for (int i = 0; i < 100; i++) s.tick(w, 8, 1_000_000_000L);
        assertTrue(palette[0] > 2, "changed chunk invalidates palette observations");
    }

    @TempDir Path dir;

    @Test
    void emptyCountsClearImmediatelyAndDoNotRestartGrace() {
        var s = new NotificationStack();
        s.esp("ESP", "Zombie × 1", true, 0);
        long id = s.frames(0).getFirst().id();
        s.esp("ESP", "", true, 1_000_000_000L);
        assertEquals("", s.frames(1_000_000_000L).getFirst().body());
        assertEquals(id, s.frames(1_000_000_000L).getFirst().id());
        s.esp("ESP", "", true, 5_000_000_000L);
        assertTrue(s.frames(6_150_000_000L).isEmpty());
    }

    @Test
    void simpleDistancePersistsAndMigratesOldRules() throws Exception {
        var file = dir.resolve("config.json");
        Files.writeString(file, "{\"esp\":{\"rules\":[{\"nameContains\":\"Zombie\"}]}}");
        var c = OrbConfig.load(file);
        var r = c.esp.rules.getFirst();
        assertEquals(40, r.maxDistance);
        var matcher = new EspMatcher(c.esp);
        var counts = new int[1];
        assertNotNull(
                matcher.matchAndCount(new EspCondition.Subject(List.of("zombie"), 40), counts));
        assertNull(
                matcher.matchAndCount(new EspCondition.Subject(List.of("zombie"), 40.01), counts));
        assertArrayEquals(new int[] {1}, counts);
        r.maxDistance = 73;
        c.save(file);
        assertEquals(73, OrbConfig.load(file).esp.rules.getFirst().maxDistance);
        for (String query : List.of("高亮距离", "Highlight distance"))
            assertTrue(
                    SettingsSearch.find(c, query).stream()
                            .anyMatch(e -> e.key().equals("esp.max_distance")));
        r.simpleMode = false;
        r.condition = new EspCondition();
        r.condition.text = "Zombie";
        assertNotNull(
                new EspMatcher(c.esp).match(new EspCondition.Subject(List.of("zombie"), 200)));
        assertTrue(
                SettingsSearch.entries(c).stream()
                        .noneMatch(e -> e.key().equals("esp.max_distance")));
    }

    @Test
    void leapClassLabelsUseObservedClassAndClearWithWorld() {
        var state = new LeapState();
        String[] names = {"Archer", "Berserk", "Mage", "Tank", "Healer"};
        String[] letters = {"A", "B", "M", "T", "H"};
        for (int i = 0; i < names.length; i++) {
            state.tab(List.of("[400] [MVP+] Lunaciia (" + names[i] + " 50)"));
            assertEquals("Lunaciia[" + letters[i] + "]", state.targetLabel("lunaciia"));
        }
        state.tab(List.of("[400] [MVP+] Lunaciia (DEAD)"));
        assertEquals("Lunaciia[H]", state.targetLabel("Lunaciia"));
        state.reset();
        assertEquals("Lunaciia[?]", state.targetLabel("Lunaciia"));
    }

    static class World implements HollowsScan.World {
        final Map<Pos, Block> blocks = new HashMap<>();
        boolean loaded = true;
        int reads;

        public boolean loaded(int x, int z) {
            return loaded && x == 37 && z == 37;
        }

        public Block at(Pos p) {
            assertTrue(loaded(p.x() >> 4, p.z() >> 4));
            reads++;
            return blocks.getOrDefault(p, Block.OTHER);
        }

        public boolean mayContain(Type t, Pos p) {
            return blocks.keySet().stream().anyMatch(b -> b.y() >> 4 == p.y() >> 4);
        }
    }

    static void ticks(HollowsScan s, World w, int n) {
        for (int i = 0; i < n; i++) s.tick(w, 4096, 1_000_000_000L);
    }

    @Test
    void allTargetsEnabledSkipUnloadedAndEmptySectionsToFindUpperStructure() {
        var s = new HollowsScan();
        var w = new World();
        var p = new Pos(600, 122, 600);
        w.blocks.put(p, Block.BARRIER);
        w.blocks.put(new Pos(600, 180, 600), Block.MAGENTA);
        s.update(EnumSet.allOf(Type.class), p);
        ticks(s, w, 100);
        assertEquals(p, s.results().get(Type.BLUE));
        assertEquals(new Pos(600, 180, 600), s.results().get(Type.FAIRY_GROTTO));
        assertTrue(w.reads < 20000, "section palettes avoid full-height scans");
    }

    @Test
    void completedChunkRechecksLateBlocksAndReloads() {
        var s = new HollowsScan();
        var w = new World();
        var p = new Pos(600, 122, 600);
        s.update(EnumSet.of(Type.BLUE), p);
        ticks(s, w, 30);
        assertTrue(s.results().isEmpty());
        assertEquals(0, w.reads);
        w.blocks.put(p, Block.BARRIER);
        s.chunkChanged(37, 37);
        ticks(s, w, 10);
        assertEquals(p, s.results().get(Type.BLUE));
        s.clear();
        w.loaded = false;
        s.update(EnumSet.of(Type.BLUE), p);
        ticks(s, w, 30);
        assertEquals(HollowsScan.Status.WAITING, s.status(Type.BLUE));
        w.loaded = true;
        s.chunkChanged(37, 37);
        ticks(s, w, 10);
        assertEquals(p, s.results().get(Type.BLUE));
        s.update(EnumSet.noneOf(Type.class), p);
        assertTrue(s.results().isEmpty());
    }

    @Test
    void continuousBlockUpdatesNeverResetAnInProgressCursor() {
        var s = new HollowsScan();
        var w =
                new World() {
                    @Override
                    public boolean mayContain(Type t, Pos p) {
                        return true;
                    }
                };
        var p = new Pos(606, 130, 606);
        w.blocks.put(p, Block.BARRIER);
        s.update(EnumSet.of(Type.BLUE), p);
        for (int i = 0; i < 600 && !s.results().containsKey(Type.BLUE); i++) {
            s.chunkChanged(37, 37);
            s.tick(w, 1, 1_000_000_000L);
        }
        assertEquals(p, s.results().get(Type.BLUE));
    }
}

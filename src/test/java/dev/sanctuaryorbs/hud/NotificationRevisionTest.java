package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.mining.HollowsPatterns.Pos;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.esp.EspCondition;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.esp.EspMatcher;
import dev.sanctuaryorbs.mining.GrottoPaneCounter;
import dev.sanctuaryorbs.ui.SettingsSearch;

class NotificationRevisionTest {
    @TempDir Path dir;

    @Test
    void messagesUseTenSecondsButTogglesKeepTwo() {
        var s = new NotificationStack();
        s.message("notice", 0);
        s.push("toggle", true, 0);
        assertEquals(1, s.frames(2_000_000_000L).size());
        assertEquals(1, s.frames(9_850_000_000L).getFirst().opacity());
        assertTrue(s.frames(9_950_000_000L).getFirst().opacity() < 1);
        assertTrue(s.frames(10_000_000_000L).isEmpty());
    }

    @Test
    void customLifetimesDoNotRestartOtherMessages() {
        var s = new NotificationStack();
        s.message("short", 3_000_000_000L, 0);
        s.message("long", 20_000_000_000L, 1_000_000_000L);
        assertEquals("long", s.frames(3_000_000_000L).getFirst().title());
        assertTrue(s.frames(21_000_000_000L).isEmpty());
    }

    @Test
    void pinnedCountsStayBottomUpdateInPlaceAndRespectCaps() {
        var s = new NotificationStack();
        s.esp("ESP", "Zombie × 2", true, 0);
        long id = s.frames(0).getFirst().id();
        s.message("a", 1);
        s.message("b", 2);
        s.message("c", 3);
        var frames = s.frames(1_000_000_000L);
        assertEquals(3, frames.size());
        assertTrue(frames.getLast().pinned());
        assertEquals(0, frames.getLast().depth());
        assertEquals(.86, frames.getFirst().scale(), .0001);
        s.esp("ESP", "Zombie × 3", true, 15_000_000_000L);
        assertEquals(id, s.frames(15_000_000_000L).getLast().id());
        s.setLimit(1, 15_000_000_001L);
        s.message("hidden", 15_000_000_002L);
        assertEquals(1, s.frames(16_000_000_000L).size());
        assertTrue(s.frames(16_000_000_000L).getFirst().pinned());
        s.esp("ESP", "", false, 16_000_000_001L);
        assertTrue(s.frames(16_000_000_001L).isEmpty());
    }

    @Test
    void emptyGraceCanRecoverWithoutReplayAndFinallyExpires() {
        var s = new NotificationStack();
        s.esp("ESP", "Mob × 1", true, 0);
        long id = s.frames(0).getFirst().id();
        s.esp("ESP", "", true, 1_000_000_000L);
        s.esp("ESP", "", true, 4_000_000_000L);
        assertFalse(s.frames(6_000_000_000L).isEmpty());
        s.esp("ESP", "Mob × 2", true, 6_000_000_001L);
        assertEquals(id, s.frames(6_000_000_001L).getFirst().id());
        s.esp("ESP", "", true, 7_000_000_000L);
        assertTrue(s.frames(12_150_000_000L).isEmpty());
        s.esp("ESP", "", true, 13_000_000_000L);
        assertTrue(s.frames(13_000_000_000L).isEmpty());
    }

    @Test
    void capsApplyImmediatelyAndClamp() {
        var s = new NotificationStack();
        for (int i = 0; i < 5; i++) s.message("m" + i, i);
        s.setLimit(0, 10);
        assertEquals(1, s.frames(10).size());
        assertEquals("m4", s.frames(10).getFirst().title());
        s.setLimit(999, 20);
        for (int i = 0; i < 9; i++) s.message("n", 30 + i);
        assertEquals(7, s.frames(100).size());
    }

    @Test
    void settingsUpgradeRoundTripAndSearch() throws Exception {
        var path = dir.resolve("config.json");
        Files.writeString(path, "{\"orbGap\":25}");
        var c = OrbConfig.load(path);
        assertEquals(25, c.orbGap);
        assertEquals(3, c.notifications.maxVisible);
        for (var module : NotificationConfig.MODULES)
            assertEquals(10, c.notifications.duration(module));
        c.notifications.seconds.put("clickgui", 17);
        c.notifications.maxVisible = 2;
        c.save(path);
        c = OrbConfig.load(path);
        assertEquals(17, c.notifications.duration("fishing"));
        assertEquals(2, c.notifications.maxVisible);
        for (String query : List.of("全局 通知", "global duration", "通知 数量"))
            assertFalse(SettingsSearch.find(c, query).isEmpty(), query);
        Files.writeString(
                path,
                "{\"notifications\":{\"maxVisible\":99,\"seconds\":{\"fishing\":null,\"esp\":0,\"hollows\":100}}}");
        c = OrbConfig.load(path);
        assertEquals(7, c.notifications.maxVisible);
        assertEquals(10, c.notifications.duration("fishing"));
        assertEquals(10, c.notifications.duration("esp"));
        assertEquals(10, c.notifications.duration("hollows"));
    }

    @Test
    void clickGuiDurationControlsAllModulesAndKeepsToggleAndPinnedRules() {
        var c = new NotificationConfig();
        c.seconds.put("clickgui", 4);
        c.seconds.put("fishing", 30);
        for (String id : NotificationConfig.MODULES) {
            var stack = new NotificationStack();
            stack.message(id, c.duration(id) * 1_000_000_000L, 0);
            assertFalse(stack.frames(3_900_000_000L).isEmpty(), id);
            assertTrue(stack.frames(4_000_000_000L).isEmpty(), id);
        }
        var matches =
                SettingsSearch.entries(new OrbConfig()).stream()
                        .filter(e -> e.key().startsWith("notifications.duration."))
                        .toList();
        assertEquals(1, matches.size());
        assertEquals("clickgui", matches.getFirst().section());
        var stack = new NotificationStack();
        stack.push("toggle", true, 0);
        assertTrue(stack.frames(2_000_000_000L).isEmpty());
    }

    @Test
    void overlappingFiltersCountIndependentlyWithoutChangingStylePriority() {
        var c = new EspConfig();
        for (String name : List.of("Zombie", "Zombie King")) {
            var r = new EspConfig.Rule();
            r.name = r.nameContains = name;
            c.rules.add(r);
        }
        var m = new EspMatcher(c);
        var counts = new int[m.size()];
        var subject = new EspCondition.Subject(List.of("zombie king"), 5);
        assertEquals(m.match(subject), m.matchAndCount(subject, counts));
        assertArrayEquals(new int[] {1, 1}, counts);
        assertEquals("Zombie King", m.name(1));
    }

    private static class World implements GrottoPaneCounter.World {
        Set<Pos> panes = new HashSet<>();
        boolean loaded = true;

        public boolean loaded(int x, int z) {
            return loaded;
        }

        public boolean hasPanes(int x, int y, int z) {
            return panes.stream()
                    .anyMatch(p -> p.x() >> 4 == x && p.y() >> 4 == y && p.z() >> 4 == z);
        }

        public boolean pane(Pos p) {
            return panes.contains(p);
        }
    }

    private static void complete(GrottoPaneCounter c, World w) {
        for (int i = 0; i < 400; i++) c.tick(w, 4096, 1_000_000_000L);
        for (int i = 0; i < 400 && c.status() == GrottoPaneCounter.Status.SCANNING; i++)
            c.tick(w, 4096, 1_000_000_000L);
    }

    @Test
    void sphereCountsPanesAtBoundaryExcludesOutsideAndRefreshesChanges() {
        var w = new World();
        w.panes.addAll(
                List.of(
                        new Pos(0, 0, 0),
                        new Pos(64, 0, 0),
                        new Pos(-64, 0, 0),
                        new Pos(64, 1, 0),
                        new Pos(0, 65, 0)));
        var c = new GrottoPaneCounter();
        c.start(new Pos(0, 0, 0));
        complete(c, w);
        assertEquals(3, c.count());
        assertEquals(GrottoPaneCounter.Status.COMPLETE, c.status());
        w.panes.remove(new Pos(0, 0, 0));
        complete(c, w);
        assertEquals(2, c.count());
        c.clear();
        assertEquals(0, c.count());
    }

    @Test
    void unloadedRegionsAreNeverReadOrCalledComplete() {
        var w =
                new World() {
                    @Override
                    public boolean pane(Pos p) {
                        assertTrue(loaded);
                        return super.pane(p);
                    }
                };
        var c = new GrottoPaneCounter();
        c.start(new Pos(0, 0, 0));
        w.loaded = false;
        c.tick(w, 4096, 1_000_000_000L);
        assertEquals(0, c.count());
        assertEquals(GrottoPaneCounter.Status.PARTIAL, c.status());
        w.loaded = true;
        w.panes.add(new Pos(0, 0, 0));
        complete(c, w);
        assertEquals(1, c.count());
        w.loaded = false;
        complete(c, w);
        assertEquals(0, c.count());
        assertEquals(GrottoPaneCounter.Status.PARTIAL, c.status());
        c.start(new Pos(200, 0, 200));
        assertEquals(0, c.count());
    }
}

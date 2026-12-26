package dev.sanctuaryorbs.dungeon;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.dungeon.LeapConfig.Context.*;
import static dev.sanctuaryorbs.dungeon.LeapConfig.PlayerClass.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

class LeapTest {
    private LeapState dungeon(String floor) {
        var s = new LeapState();
        s.sidebar(List.of("§7The Catacombs (" + floor + ")"));
        return s;
    }

    private LeapConfig enabled() {
        var c = new LeapConfig();
        c.targets
                .values()
                .forEach(t -> {
                    t.enabled = true;
                    t.name = "Ann";
                });
        return c;
    }

    private LeapState.Position pos(double x, double y, double z) {
        return new LeapState.Position(x, y, z);
    }

    private String member(String name, String clazz) {
        return "[420] [MVP+] " + name + " 🐱 (" + clazz + ")";
    }

    @Test
    void regionPriorityCoversTheManualRoutes() {
        var s = dungeon("M7");
        var c = enabled();
        assertEquals(CRYSTAL, s.context(c, pos(80, 235, 50)));
        assertEquals(P1, s.context(c, pos(70, 220, 30)));
        assertEquals(GREEN, s.context(c, pos(30, 171, 10)));
        assertEquals(YELLOW, s.context(c, pos(30, 171, 90)));
        assertEquals(PURPLE, s.context(c, pos(100, 169, 90)));
        assertEquals(STORM, s.context(c, pos(80, 180, 40)));
        assertEquals(I4, s.context(c, pos(63, 128, 35)));
        assertEquals(MIDDLE, s.context(c, pos(80, 70, 80)));
        assertEquals(P5, s.context(c, pos(55, 70, 75)));
        assertEquals(RELIC, s.context(c, pos(55, 20, 75)));
    }

    @Test
    void predevAndPyRequireGlobalBossPhase() {
        var s = dungeon("F7");
        var c = enabled();
        assertEquals(I4, s.context(c, pos(63, 128, 35)));
        assertEquals(STORM, s.context(c, pos(55, 170, 65)));
        s.chat("[BOSS] Storm: Pathetic Maxor, just like expected.");
        assertEquals(PREDEV, s.context(c, pos(63, 128, 35)));
        assertEquals(PY, s.context(c, pos(55, 170, 65)));
        s.chat("[BOSS] Goldor: Who dares trespass into my domain?");
        assertEquals(I4, s.context(c, pos(63, 128, 35)));
    }

    @Test
    void disabledSpecificAreasFollowUpstreamFallbacks() {
        var s = dungeon("F7");
        var c = enabled();
        c.targets.get(CRYSTAL).enabled = false;
        assertEquals(P1, s.context(c, pos(80, 235, 50)));
        c.targets.get(GREEN).enabled = false;
        assertNull(
                s.context(
                        c,
                        pos(30, 171, 10))); // Storm excludes pads even when pad shortcuts are off.
        c.targets.get(I4).enabled = false;
        assertEquals(S4, s.context(c, pos(63, 128, 35)));
        c.targets.get(P5).enabled = false;
        assertNull(s.context(c, pos(55, 70, 75))); // Middle shortcut means outside the middle box.
    }

    @Test
    void sectionsUsePositionAndHaveNoS5Target() {
        var s = dungeon("M7");
        var c = enabled();
        assertEquals(S1, s.context(c, pos(100, 120, 80)));
        assertEquals(S2, s.context(c, pos(60, 120, 130)));
        assertEquals(S3, s.context(c, pos(0, 120, 100)));
        assertEquals(S4, s.context(c, pos(40, 120, 40)));
        assertNull(s.context(c, pos(55, 120, 80)));
        assertEquals(
                S1, s.context(c, pos(100, 120, 122))); // overlap keeps the original S1-first order
        assertEquals(S2, s.context(c, pos(100, 120, 122.01)));
        assertEquals(S4, s.context(c, pos(65, 128, 35))); // max edge of pre4 box is exclusive
    }

    @Test
    void otherBossFloorsNeverUseF7Coordinates() {
        var c = enabled();
        assertNull(dungeon("F6").context(c, pos(80, 235, 50)));
        assertNull(new LeapState().context(c, pos(80, 235, 50)));
        assertEquals(DOOR, dungeon("F6").context(c, pos(-100, 70, -100)));
    }

    @Test
    void doorTargetTracksBothDoorsAndBloodOption() {
        var s = dungeon("F7");
        var c = enabled();
        var p = pos(-100, 70, -100);
        assertEquals("leap.error.target", s.select(c, p, "Me").error());
        s.chat("[MVP+] Ann opened a WITHER door!");
        assertEquals("Ann", s.select(c, p, "Me").name());
        s.chat("Bob opened a Blood door!");
        assertEquals("Bob", s.select(c, p, "Me").name());
        c.disableAfterBloodOpen = true;
        assertNull(s.context(c, p));
    }

    @Test
    void chatDoesNotOverridePositionAndFakePlayerBossChatIsIgnored() {
        var s = dungeon("F7");
        var c = enabled();
        s.chat("Party > Ann: [BOSS] Storm: Pathetic Maxor, just like expected.");
        assertEquals(I4, s.context(c, pos(63, 128, 35)));
        s.chat("[BOSS] Necron: You went further than any human before, congratulations.");
        assertEquals(S1, s.context(c, pos(100, 120, 80)));
    }

    @Test
    void nameMatchingIsExactCaseInsensitiveAndRankAware() {
        assertTrue(LeapState.menuNameMatches("§a[MVP+] §bAnn", "ann"));
        assertFalse(LeapState.menuNameMatches("Anna", "Ann"));
        assertFalse(LeapState.menuNameMatches("Teleport to Ann", "Ann"));
        assertFalse(LeapState.menuNameMatches("Ann (DEAD)", "Ann"));
    }

    @Test
    void classSelectsUniqueLivingTeammateAndRejectsAmbiguity() {
        var s = dungeon("M7");
        var c = enabled();
        c.mode = LeapConfig.Mode.CLASS;
        var p = pos(0, 120, 100);
        s.tab(
                List.of(
                        member("Me", "Mage XX"),
                        member("Ann", "Mage XX"),
                        member("Bob", "Healer XX")));
        assertEquals("Ann", s.select(c, p, "Me").name());
        s.tab(List.of(member("Ann", "Mage XX"), member("Bob", "Mage XX")));
        assertEquals("leap.error.ambiguous", s.select(c, p, "Me").error());
        s.tab(List.of(member("Ann", "DEAD"), member("Bob", "Mage XX")));
        assertEquals("Bob", s.select(c, p, "Me").name());
        s.tab(List.of(member("Ann", "DEAD")));
        assertEquals("leap.error.unavailable", s.select(c, p, "Me").error());
    }

    @Test
    void namesRejectSelfAndKnownDeadTargets() {
        var s = dungeon("F7");
        var c = enabled();
        var p = pos(100, 120, 80);
        assertEquals("leap.error.self", s.select(c, p, "ann").error());
        s.tab(List.of(member("Ann", "DEAD")));
        assertEquals("leap.error.unavailable", s.select(c, p, "Me").error());
        s.tab(List.of(member("Ann", "Healer XX")));
        assertTrue(s.select(c, p, "Me").ready());
    }

    @Test
    void melodyUsesPartyMemberOnlyAndResets() {
        var s = dungeon("M7");
        var c = enabled();
        c.melodyTarget = true;
        var p = pos(63, 128, 35);
        s.tab(List.of(member("Mel", "Archer XX")));
        s.chat("Party > Stranger: Melody 1/3");
        assertEquals("Ann", s.select(c, p, "Me").name());
        s.chat("Party > [MVP+] Mel: Melody 1/3");
        assertEquals("Mel", s.select(c, p, "Me").name());
        s.reset();
        s.sidebar(List.of("The Catacombs (M7)"));
        assertEquals("Ann", s.select(c, p, "Me").name());
    }

    @Test
    void leavingOrChangingDungeonClearsPreviousRun() {
        var s = dungeon("F7");
        var c = enabled();
        var p = pos(-100, 70, -100);
        s.chat("Ann opened a WITHER door!");
        s.sidebar(List.of("Village"));
        assertFalse(s.inDungeon());
        s.sidebar(List.of("The Catacombs (M7)"));
        assertEquals("leap.error.target", s.select(c, p, "Me").error());
    }

    @Test
    void oldNullAndPartialConfigsMigrateWithoutEnablingFeature(@TempDir Path dir) throws Exception {
        var path = dir.resolve("old.json");
        for (String json :
                List.of(
                        "{}",
                        "{\"leap\":null}",
                        "{\"leap\":{\"mode\":null,\"targets\":{\"S1\":null}}}")) {
            Files.writeString(path, json);
            var c = OrbConfig.load(path).leap;
            assertFalse(c.enabled);
            assertEquals(HEALER, c.targets.get(S1).playerClass);
            assertEquals(ARCHER, c.targets.get(S2).playerClass);
            assertEquals(MAGE, c.targets.get(S4).playerClass);
            assertTrue(c.targets.values().stream().noneMatch(t -> t.enabled));
            assertEquals(17, c.targets.size());
        }
    }

    @Test
    void configPersistsModesAndTargetsWithoutAutomationFields(@TempDir Path dir) throws Exception {
        var c = new OrbConfig();
        c.leap.enabled = true;
        c.leap.menuOnly = true;
        c.leap.mode = LeapConfig.Mode.CLASS;
        c.leap.targets.get(S1).name = "Tester";
        c.leap.targets.get(S1).enabled = true;
        var path = dir.resolve("settings.json");
        c.save(path);
        var loaded = OrbConfig.load(path).leap;
        assertTrue(loaded.enabled && loaded.menuOnly && loaded.targets.get(S1).enabled);
        assertEquals("Tester", loaded.targets.get(S1).name);
        assertEquals(LeapConfig.Mode.CLASS, loaded.mode);
        assertFalse(Files.readString(path).contains("doorOpenerAuto"));
    }

    @Test
    void bilingualSearchAndStringsCoverAllTargets() {
        var c = new OrbConfig();
        c.leap.targets.get(S1).name = "MyHealer";
        for (String query : List.of("快捷 Leap", "Leap menu", "S1", "更合法", "MyHealer"))
            assertTrue(
                    SettingsSearch.find(c, query).stream()
                            .anyMatch(e -> e.section().equals("leap")),
                    query);
        for (var language : List.of(UiLanguage.ZH_CN, UiLanguage.EN_US))
            for (var context : LeapConfig.Context.values())
                assertNotEquals(context.key(), UiStrings.text(language, "en_us", context.key()));
    }
}

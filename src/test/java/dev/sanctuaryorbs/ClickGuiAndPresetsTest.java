package dev.sanctuaryorbs;

import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.dungeon.LeapConfig.PlayerClass.*;
import static dev.sanctuaryorbs.dungeon.LeapConfig.Context.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.dungeon.LeapConfig;
import dev.sanctuaryorbs.esp.EspCondition;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.esp.EspMatcher;
import dev.sanctuaryorbs.hud.HudFrameCache;
import dev.sanctuaryorbs.hud.HudPainter;
import dev.sanctuaryorbs.ui.ClickGuiConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;

class ClickGuiAndPresetsTest {
    @TempDir Path dir;

    @Test
    void oldStylesMigrateWithoutLosingSettings() throws Exception {
        for (String style : List.of("NOAMM", "DROPDOWN", "SIDEBAR")) {
            Path file = dir.resolve(style + ".json");
            Files.writeString(
                    file,
                    "{\"clickGui\":{\"style\":\""
                            + style
                            + "\",\"accent\":-15584170,\"opacity\":0.65,\"rounding\":7}}");
            var c = OrbConfig.load(file);
            assertEquals(
                    style.equals("SIDEBAR")
                            ? ClickGuiConfig.Style.SIDEBAR
                            : ClickGuiConfig.Style.DROPDOWN,
                    c.clickGui.style);
            assertEquals(-15584170, c.clickGui.accent);
            assertEquals(.65, c.clickGui.opacity);
            assertEquals(7, c.clickGui.rounding);
            c.save(file);
            assertFalse(Files.readString(file).contains("NOAMM"));
        }
        assertEquals(2, ClickGuiConfig.Style.values().length);
        assertEquals(ClickGuiConfig.Style.SIDEBAR, ClickGuiConfig.Style.DROPDOWN.next());
    }

    @Test
    void languageSearchNavigatesToClickGui() {
        var c = new OrbConfig();
        for (String query : List.of("语言", "language", "通用设置")) {
            assertTrue(
                    SettingsSearch.find(c, query).stream()
                            .anyMatch(e ->
                                    e.key().equals("lus.language")
                                            && e.section().equals("clickgui")));
        }
        assertTrue(
                SettingsSearch.entries(c).stream().noneMatch(e -> e.section().equals("general")));
    }

    private EspCondition.Subject mob(String name) {
        return new EspCondition.Subject(List.of(EspCondition.normalizeName(name)), 10);
    }

    @Test
    void simpleModeIgnoresBlocksAndEmptyNamesNeverMatch() {
        var c = new EspConfig();
        assertTrue(new EspConfig.Rule().simpleMode);
        var r = new EspConfig.Rule();
        r.condition = new EspCondition();
        r.condition.text = "Skeleton";
        c.rules.add(r);
        assertTrue(new EspMatcher(c).empty());
        r.nameContains = "ZoMbIe";
        var simple = new EspMatcher(c);
        assertNotNull(simple.match(mob("§a[Lv12] Zombie")));
        assertNull(simple.match(mob("Skeleton")));
        r.simpleMode = false;
        var advanced = new EspMatcher(c);
        assertNotNull(advanced.match(mob("Skeleton")));
        assertNull(advanced.match(mob("Zombie")));
        assertEquals("ZoMbIe", r.nameContains);
        assertEquals("Skeleton", r.condition.text);
    }

    @Test
    void oldAdvancedConfigPreservesBehaviorAndNewConfigsDefaultSimple() throws Exception {
        Path file = dir.resolve("old.json");
        Files.writeString(
                file,
                "{\"esp\":{\"rules\":[{\"condition\":{\"type\":\"NAME_CONTAINS\",\"text\":\"Zombie\"}}]}}");
        var old = OrbConfig.load(file);
        assertFalse(old.esp.rules.getFirst().simpleMode);
        assertNotNull(new EspMatcher(old.esp).match(mob("Zombie")));
        assertTrue(new EspConfig.Rule().simpleMode);
        old.esp.rules.getFirst().simpleMode = true;
        old.esp.rules.getFirst().nameContains = "Skeleton";
        old.save(file);
        var saved = OrbConfig.load(file);
        assertTrue(saved.esp.rules.getFirst().simpleMode);
        assertNotNull(new EspMatcher(saved.esp).match(mob("Skeleton")));
    }

    @Test
    void eachClassKeepsIndependentTargetsAndModeAcrossReload() {
        var c = new OrbConfig();
        c.leap.targets.get(S1).name = "Original";
        for (var playerClass : List.of(HEALER, MAGE, BERSERK, ARCHER, TANK)) {
            c.leap.selectPreset(playerClass);
            assertFalse(c.leap.targets.get(P1).enabled);
            c.leap.mode = LeapConfig.Mode.NAME;
            c.leap.targets.get(P1).enabled = true;
            c.leap.targets.get(P1).name = playerClass.name();
            c.leap.melodyTarget = playerClass == MAGE;
        }
        Path file = dir.resolve("presets.json");
        c.save(file);
        c = OrbConfig.load(file);
        assertEquals(TANK, c.leap.preset);
        assertEquals("TANK", c.leap.targets.get(P1).name);
        for (var playerClass : List.of(HEALER, MAGE, BERSERK, ARCHER, TANK)) {
            c.leap.selectPreset(playerClass);
            assertTrue(c.leap.enabled(P1));
            assertEquals(playerClass.name(), c.leap.targets.get(P1).name);
            assertEquals(LeapConfig.Mode.NAME, c.leap.mode);
            assertEquals(playerClass == MAGE, c.leap.melodyTarget);
        }
        c.leap.selectPreset(UNKNOWN);
        assertEquals("Original", c.leap.targets.get(S1).name);
        assertFalse(c.leap.enabled(P1));
    }

    @Test
    void oldLeapTargetsRemainTheCustomPreset() throws Exception {
        var file = dir.resolve("leap.json");
        Files.writeString(
                file,
                "{\"leap\":{\"mode\":\"NAME\",\"targets\":{\"S1\":{\"enabled\":true,\"name\":\"Alice\"}}}}");
        var c = OrbConfig.load(file).leap;
        c.selectPreset(MAGE);
        c.selectPreset(UNKNOWN);
        assertTrue(c.enabled(S1));
        assertEquals("Alice", c.targets.get(S1).name);
    }

    @Test
    void guiThemePersistsAndInvalidValuesNormalize() {
        var c = new OrbConfig();
        c.clickGui.style = ClickGuiConfig.Style.DROPDOWN;
        c.clickGui.accent = 0xff12abcd;
        c.clickGui.opacity = .6;
        c.clickGui.rounding = 0;
        Path file = dir.resolve("gui.json");
        c.save(file);
        var saved = OrbConfig.load(file).clickGui;
        assertEquals(c.clickGui.style, saved.style);
        assertEquals(c.clickGui.accent, saved.accent);
        assertEquals(.6, saved.opacity);
        assertEquals(0, saved.rounding);
        saved.opacity = Double.NaN;
        saved.rounding = 100;
        saved.style = null;
        saved.normalize();
        assertEquals(.95, saved.opacity);
        assertEquals(10, saved.rounding);
        assertNotNull(saved.style);
    }

    @Test
    void bilingualSearchFindsNewOptionsAndActiveFilter() {
        var c = new OrbConfig();
        var r = new EspConfig.Rule();
        r.nameContains = "Crypt Ghoul";
        c.esp.rules.add(r);
        assertTrue(
                SettingsSearch.find(c, "职业预设").stream()
                        .anyMatch(e -> e.key().equals("leap.preset")));
        assertTrue(
                SettingsSearch.find(c, "ClickGUI color").stream()
                        .anyMatch(e -> e.key().equals("clickgui.accent")));
        assertTrue(
                SettingsSearch.find(c, "简易设置").stream()
                        .anyMatch(e -> e.key().equals("esp.simple")));
        assertTrue(
                SettingsSearch.find(c, "Crypt Ghoul").stream()
                        .anyMatch(e -> e.rule() == r && e.key().equals("esp.name_contains")));
    }

    @Test
    void noHotbarConnectorsAtAnySupportedScale() {
        assertEquals(1, HudFrameCache.DENSITY);
        for (double scale : new double[] {.65, 1, 1.25}) {
            var cache = new HudFrameCache();
            cache.update(0, scale, true, false, .5, new HudPainter.Fills(1, 1, 1, 1, 1));
            int center = HudFrameCache.WIDTH / 2;
            for (int sign : new int[] {-1, 1}) {
                for (int offset = 96; offset < 94 + (81 - 42) * scale; offset++) {
                    for (int y = (int) (HudFrameCache.HEIGHT - 32 * scale);
                            y < HudFrameCache.HEIGHT;
                            y++) {
                        int color =
                                cache.raster
                                        .pixelsABGR()[
                                        y * cache.raster.width + center + sign * offset];
                        assertEquals(
                                0, color, "No connector at scale=" + scale + " offset=" + offset);
                    }
                }
            }
        }
    }
}

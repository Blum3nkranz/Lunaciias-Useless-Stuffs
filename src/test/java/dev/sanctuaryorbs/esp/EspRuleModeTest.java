package dev.sanctuaryorbs.esp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;

class EspRuleModeTest {
    @TempDir Path temp;

    private static EspCondition.Subject mob(String name) {
        return new EspCondition.Subject(List.of(EspCondition.normalizeName(name)), 10);
    }

    @Test
    void simpleAndAdvancedRulesMatchTogetherAndKeepTheirInactiveValues() {
        var c = new OrbConfig();
        var a = new EspConfig.Rule();
        a.name = "Simple";
        a.nameContains = "Zombie";
        a.color = "#FF0000";
        a.condition = new EspCondition();
        a.condition.text = "Unused";
        var b = new EspConfig.Rule();
        b.name = "Advanced";
        b.simpleMode = false;
        b.nameContains = "Hidden";
        b.color = "#00FF00";
        b.condition = new EspCondition();
        b.condition.text = "Skeleton";
        c.esp.rules.add(a);
        c.esp.rules.add(b);
        var matcher = new EspMatcher(c.esp);
        assertEquals(0xffff0000, matcher.match(mob("Zombie")).color());
        assertEquals(0xff00ff00, matcher.match(mob("Skeleton")).color());
        assertNull(matcher.match(mob("Unused")));
        assertNull(matcher.match(mob("Hidden")));
        a.simpleMode = false;
        assertNotNull(new EspMatcher(c.esp).match(mob("Unused")));
        assertFalse(b.simpleMode);
        a.simpleMode = true;
        assertEquals("Unused", a.condition.text);
        assertEquals("Zombie", a.nameContains);
        var file = temp.resolve("mixed.json");
        c.save(file);
        var loaded = OrbConfig.load(file);
        assertTrue(loaded.esp.rules.getFirst().simpleMode);
        assertFalse(loaded.esp.rules.getLast().simpleMode);
        assertNotNull(new EspMatcher(loaded.esp).match(mob("Skeleton")));
        assertTrue(
                SettingsSearch.find(c, "Simple 简易设置").stream()
                        .anyMatch(e -> e.rule() == a && e.key().equals("esp.simple")));
        assertTrue(
                SettingsSearch.entries(c).stream()
                        .noneMatch(e -> e.key().equals("esp.simple") && e.rule() == null));
    }

    @Test
    void bothLegacyGlobalModesMigrateAndExplicitRuleChoiceWins() throws Exception {
        var file = temp.resolve("legacy.json");
        for (boolean oldMode : new boolean[] {false, true}) {
            Files.writeString(
                    file,
                    "{\"esp\":{\"simpleMode\":"
                            + oldMode
                            + ",\"rules\":[{\"nameContains\":\"Zombie\",\"condition\":{\"type\":\"NAME_CONTAINS\",\"text\":\"Skeleton\"}},{\"simpleMode\":"
                            + !oldMode
                            + "}]}}");
            var c = OrbConfig.load(file);
            assertEquals(oldMode, c.esp.rules.getFirst().simpleMode);
            assertEquals(!oldMode, c.esp.rules.getLast().simpleMode);
            assertNotNull(new EspMatcher(c.esp).match(mob(oldMode ? "Zombie" : "Skeleton")));
            c.save(file);
            var esp =
                    com.google.gson.JsonParser.parseString(Files.readString(file))
                            .getAsJsonObject()
                            .getAsJsonObject("esp");
            assertFalse(esp.has("simpleMode"));
            assertTrue(new EspConfig.Rule().simpleMode);
        }
    }
}

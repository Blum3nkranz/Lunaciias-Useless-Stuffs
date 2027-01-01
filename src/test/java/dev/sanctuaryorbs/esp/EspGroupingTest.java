package dev.sanctuaryorbs.esp;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.core.ConfigShareCodec;
import java.util.List;
import org.junit.jupiter.api.Test;

class EspGroupingTest {
    @Test
    void conditionTypesAndPresetsRemainClean() {
        assertEquals(9, EspCondition.Type.values().length);
        assertEquals(4, EspPresets.ALL.size());
        for (var preset : EspPresets.ALL) {
            var temp = new EspConfig();
            temp.rules.add(preset.factory().get());
            temp.normalize();
            assertFalse(new EspMatcher(temp).empty(), "Preset empty: " + preset.id());
        }
    }

    @Test
    void groupingHelpersAndShareCodecRoundTripWork() {
        var config = new EspConfig();
        var a1 = new EspConfig.Rule();
        a1.name = "A1";
        a1.group = "  Dungeon   Mobs ";
        var b1 = new EspConfig.Rule();
        b1.name = "B1";
        b1.group = "Boss";
        var a2 = new EspConfig.Rule();
        a2.name = "A2";
        a2.group = "Dungeon Mobs";
        a2.nameContains = "shadow";
        a2.throughWalls = true;
        config.rules.addAll(List.of(a1, b1, a2));
        config.normalize();

        assertEquals("Dungeon Mobs", a1.group);
        assertEquals(List.of("Dungeon Mobs", "Boss"), ConditionModules.groupNames(config));
        assertEquals(3, ConditionModules.insertIndexForGroup(config, "Dungeon Mobs"));
        assertEquals(2, ConditionModules.insertIndexForGroup(config, "Boss"));

        assertTrue(ConditionModules.moveWithinGroup(config, a2, -1));
        assertSame(a2, config.rules.get(0));
        assertSame(b1, config.rules.get(1));
        assertSame(a1, config.rules.get(2));
        assertFalse(ConditionModules.moveWithinGroup(config, a2, -1));

        String exported = ConfigShareCodec.exportEspRules(List.of(a2));
        var imported = ConfigShareCodec.importEspRules(exported);
        assertEquals(1, imported.size());
        assertEquals("Dungeon Mobs", imported.getFirst().group);
        assertEquals("shadow", imported.getFirst().nameContains);
        assertTrue(imported.getFirst().throughWalls);
    }
}

package dev.sanctuaryorbs;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.esp.EspCondition.Type.*;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.esp.ConditionModules;
import dev.sanctuaryorbs.esp.EspCondition;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.esp.EspMatcher;
import dev.sanctuaryorbs.ui.ColorMath;
import dev.sanctuaryorbs.ui.SettingsSearch;

class SidebarAndBlocksTest {
    private EspCondition name(String value) {
        var n = ConditionModules.create(NAME_CONTAINS);
        n.text = value;
        return n;
    }

    private EspCondition.Subject subject(String name) {
        return new EspCondition.Subject(List.of(EspCondition.normalizeName(name)), 10);
    }

    @Test
    void hsvPrimaryColorsAndBounds() {
        assertEquals(0xffff0000, ColorMath.rgb(0, 1, 1));
        assertEquals(0xff00ff00, ColorMath.rgb(1d / 3, 1, 1));
        assertEquals(0xff0000ff, ColorMath.rgb(2d / 3, 1, 1));
        assertEquals(0xffffffff, ColorMath.rgb(.7, 0, 1));
        assertEquals(0xff000000, ColorMath.rgb(.7, 1, 0));
        assertEquals(ColorMath.rgb(0, 1, 1), ColorMath.rgb(1, 2, 2));
    }

    @Test
    void hsvRoundTripsEveryRgbLatticeColor() {
        for (int r = 0; r <= 255; r += 17)
            for (int g = 0; g <= 255; g += 17)
                for (int b = 0; b <= 255; b += 17) {
                    int rgb = 0xff000000 | r << 16 | g << 8 | b;
                    var hsv = ColorMath.hsv(rgb);
                    assertEquals(rgb, ColorMath.rgb(hsv[0], hsv[1], hsv[2]));
                }
    }

    @Test
    void oldLeafStaysStandalone() {
        var rule = new EspConfig.Rule();
        rule.simpleMode = false;
        rule.condition = name("Zombie");
        ConditionModules.root(rule);
        assertEquals(NAME_CONTAINS, rule.condition.type);
        assertTrue(rule.condition.compile().test(subject("Zombie")));
        assertFalse(rule.condition.compile().test(subject("Skeleton")));
    }

    @Test
    void oldNotStaysStandalone() {
        var rule = new EspConfig.Rule();
        rule.simpleMode = false;
        rule.condition = ConditionModules.toggleNot(name("Boss"));
        ConditionModules.root(rule);
        assertEquals(NOT, rule.condition.type);
        assertTrue(rule.condition.compile().test(subject("Zombie")));
        assertFalse(rule.condition.compile().test(subject("Boss")));
    }

    @Test
    void oldOrAndBlankStartArePreserved() {
        var rule = new EspConfig.Rule();
        rule.simpleMode = false;
        rule.condition = ConditionModules.create(OR);
        rule.condition.children.add(name("a"));
        rule.condition.children.add(name("b"));
        var original = rule.condition;
        assertSame(original, ConditionModules.root(rule));
        assertTrue(original.compile().test(subject("b")));
        var blank = new EspConfig.Rule();
        assertNull(ConditionModules.root(blank));
    }

    @Test
    void emptyWorkspaceAcceptsEachLeafWithoutAGroup() {
        for (var type : List.of(NAME_CONTAINS, DISTANCE_GT, DISTANCE_LT)) {
            var rule = new EspConfig.Rule();
            rule.simpleMode = false;
            var leaf = ConditionModules.create(type);
            leaf.text = "Zombie";
            assertTrue(ConditionModules.place(rule, leaf, null, null));
            assertSame(leaf, rule.condition);
            assertTrue(rule.condition.valid());
            assertFalse(ConditionModules.place(rule, name("Other"), null, leaf));
            assertSame(leaf, rule.condition);
        }
    }

    @Test
    void explicitLogicWrapPreservesStandaloneLeaf() {
        for (var type : List.of(AND, OR, NOT)) {
            var rule = new EspConfig.Rule();
            rule.simpleMode = false;
            var leaf = name("Zombie");
            rule.condition = leaf;
            var group = ConditionModules.create(type);
            assertTrue(ConditionModules.place(rule, group, null, leaf));
            assertSame(group, rule.condition);
            assertEquals(List.of(leaf), group.children);
            assertEquals(type != NOT, rule.condition.compile().test(subject("Zombie")));
        }
    }

    @Test
    void emptyAndStandaloneConditionsSurviveSaveReload(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        var config = new OrbConfig();
        config.esp.rules.add(new EspConfig.Rule());
        var single = new EspConfig.Rule();
        single.simpleMode = false;
        single.condition = name("Zombie");
        config.esp.rules.add(single);
        var file = dir.resolve("config.json");
        config.save(file);
        var loaded = OrbConfig.load(file);
        assertNull(loaded.esp.rules.getFirst().condition);
        assertEquals(NAME_CONTAINS, loaded.esp.rules.get(1).condition.type);
        assertNotNull(new EspMatcher(loaded.esp).match(subject("Zombie")));
        assertNull(new EspMatcher(loaded.esp).match(subject("Skeleton")));
    }

    @Test
    void dragIntoGroupMovesWithoutDuplicating() {
        var root = ConditionModules.create(AND);
        var nested = ConditionModules.create(OR);
        var leaf = name("Zombie");
        root.children.add(leaf);
        root.children.add(nested);
        assertTrue(ConditionModules.insert(root, leaf, root, nested));
        assertEquals(List.of(nested), root.children);
        assertEquals(List.of(leaf), nested.children);
        assertTrue(root.compile().test(subject("Zombie")));
    }

    @Test
    void refusesSelfAndDescendantDropsWithoutLosingAnything() {
        var root = ConditionModules.create(AND);
        var group = ConditionModules.create(OR);
        var child = ConditionModules.create(AND);
        root.children.add(group);
        group.children.add(child);
        assertFalse(ConditionModules.insert(root, group, root, group));
        assertFalse(ConditionModules.insert(root, group, root, child));
        assertSame(group, root.children.getFirst());
        assertSame(child, group.children.getFirst());
    }

    @Test
    void notSlotAcceptsOneOperandOnly() {
        var root = ConditionModules.create(AND);
        var not = ConditionModules.create(NOT);
        root.children.add(not);
        assertTrue(ConditionModules.insert(root, name("Boss"), null, not));
        assertFalse(ConditionModules.insert(root, name("Zombie"), null, not));
        assertTrue(root.compile().test(subject("Zombie")));
        assertFalse(root.compile().test(subject("Boss")));
    }

    @Test
    void removingNotPreservesItsOperand() {
        var leaf = name("a");
        assertSame(leaf, ConditionModules.toggleNot(ConditionModules.toggleNot(leaf)));
    }

    @Test
    void invalidMoveDoesNotDetachSource() {
        var root = ConditionModules.create(AND);
        var a = name("A");
        var b = name("B");
        root.children.add(a);
        root.children.add(b);
        assertFalse(ConditionModules.insert(root, a, root, b));
        assertEquals(2, root.children.size());
        assertFalse(ConditionModules.insert(root, a, root, ConditionModules.create(OR)));
        assertEquals(2, root.children.size());
    }

    @Test
    void overviewPriorityChangesMatchWinner() {
        var c = new EspConfig();
        var a = new EspConfig.Rule();
        a.simpleMode = false;
        a.color = "#FF0000";
        a.condition = name("a");
        var b = new EspConfig.Rule();
        b.simpleMode = false;
        b.color = "#00FF00";
        b.condition = name("a");
        c.rules.add(a);
        c.rules.add(b);
        assertFalse(ConditionModules.move(c, a, -1));
        assertEquals(0xffff0000, new EspMatcher(c).match(subject("a")).color());
        assertTrue(ConditionModules.move(c, b, -1));
        assertEquals(0xff00ff00, new EspMatcher(c).match(subject("a")).color());
        assertFalse(ConditionModules.move(c, a, 1));
    }

    @Test
    void bilingualSearchFindsFeatureAndOptions() {
        var c = new OrbConfig();
        assertTrue(
                SettingsSearch.find(c, "动画").stream()
                        .anyMatch(e -> e.key().equals("orbhud.animate")));
        assertTrue(
                SettingsSearch.find(c, "animate").stream()
                        .anyMatch(e -> e.key().equals("orbhud.animate")));
        assertEquals(
                BuildEdition.CHEAT,
                SettingsSearch.find(c, "ESP 穿墙").stream()
                        .anyMatch(e -> e.key().equals("esp.through_walls")));
        assertTrue(SettingsSearch.find(c, "something nonexistent").isEmpty());
        assertTrue(SettingsSearch.find(c, " ").isEmpty());
    }

    @Test
    void searchFindsRuleFieldsAndMonsterParameters() {
        var c = new OrbConfig();
        var rule = new EspConfig.Rule();
        rule.simpleMode = false;
        rule.name = "Crypts";
        rule.condition = name("Zombie");
        c.esp.rules.add(rule);
        assertTrue(
                SettingsSearch.find(c, "Crypts color").stream()
                        .anyMatch(e -> e.rule() == rule && e.key().equals("esp.color")));
        var result = SettingsSearch.find(c, "Zombie");
        assertEquals(1, result.size());
        assertSame(rule, result.getFirst().rule());
        assertEquals("esp.edit_conditions", result.getFirst().key());
    }
}

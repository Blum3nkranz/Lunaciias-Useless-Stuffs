package dev.sanctuaryorbs.esp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.esp.EspCondition.Type.*;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.OrbConfig;

class EspTest {
    @TempDir Path temp;

    private static EspCondition name(String text) {
        var n = new EspCondition();
        n.text = text;
        return n;
    }

    private static EspCondition distance(EspCondition.Type type, double blocks) {
        var n = new EspCondition();
        n.type = type;
        n.distance = blocks;
        return n;
    }

    private static EspCondition group(EspCondition.Type type, EspCondition... children) {
        var n = new EspCondition();
        n.type = type;
        n.children = new ArrayList<>(List.of(children));
        return n;
    }

    private static EspCondition.Subject subject(String text, double distance) {
        return new EspCondition.Subject(List.of(EspCondition.normalizeName(text)), distance);
    }

    @Test
    void namesIgnoreColorsAndCaseButUseSubstringMatching() {
        var test = name("ZomBie").compile();
        assertTrue(test.test(subject("§a[Lv12] ZOMBIE §c100❤", 12)));
        assertFalse(test.test(subject("Skeleton", 12)));
        assertTrue(name("僵尸").compile().test(subject("§c僵尸王", 4)));
    }

    @Test
    void comparisonsAreStrictAndFractional() {
        var gt = distance(DISTANCE_GT, 10).compile();
        var lt = distance(DISTANCE_LT, 10).compile();
        assertFalse(gt.test(subject("", 10)));
        assertFalse(lt.test(subject("", 10)));
        assertTrue(gt.test(subject("", 10.01)));
        assertTrue(lt.test(subject("", 9.99)));
    }

    @Test
    void nestedAndOrNotMatchesRequestedExample() {
        var expr =
                group(
                                AND,
                                group(OR, name("Zombie"), name("Skeleton")),
                                distance(DISTANCE_LT, 50),
                                group(NOT, name("Boss")))
                        .compile();
        assertTrue(expr.test(subject("Zombie", 30)));
        assertTrue(expr.test(subject("Skeleton", 49)));
        assertFalse(expr.test(subject("Zombie Boss", 30)));
        assertFalse(expr.test(subject("Skeleton", 50)));
        assertFalse(expr.test(subject("Creeper", 10)));
    }

    @Test
    void doubleNegationAndDeMorganWork() {
        var a = group(NOT, group(OR, name("A"), name("B"))).compile();
        var b = group(AND, group(NOT, name("A")), group(NOT, name("B"))).compile();
        for (String s : List.of("a", "b", "ab", "c"))
            assertEquals(a.test(subject(s, 1)), b.test(subject(s, 1)));
        assertTrue(group(NOT, group(NOT, name("A"))).compile().test(subject("A", 1)));
    }

    @Test
    void incompleteTreesNeverBecomeMatchAllUnderNot() {
        for (var expr :
                List.of(
                        name(""),
                        name("§c"),
                        group(AND),
                        group(OR),
                        group(NOT),
                        group(NOT, name("")),
                        group(NOT, name("A"), name("B")),
                        group(OR, name("A"), name("")))) {
            assertFalse(expr.valid());
            assertFalse(expr.compile().test(subject("A", 1)));
        }
    }

    @Test
    void invalidDistancesAndDeepConfigDoNotCompile() {
        for (double value : new double[] {-1, Double.NaN, Double.POSITIVE_INFINITY})
            assertFalse(distance(DISTANCE_GT, value).valid());
        var tree = name("A");
        for (int i = 0; i < 40; i++) tree = group(NOT, tree);
        assertFalse(tree.valid());
        assertFalse(tree.compile().test(subject("A", 1)));
    }

    @Test
    void switchingMultiChildGroupToNotPreservesChildren() {
        var tree = group(OR, name("A"), name("B"));
        tree.changeType(NOT);
        assertEquals(1, tree.children.size());
        assertEquals(AND, tree.children.getFirst().type);
        assertEquals(2, tree.children.getFirst().children.size());
        assertTrue(tree.valid());
    }

    @Test
    void labelsAndEntityNamesAreBothSearchable() {
        var subject = new EspCondition.Subject(List.of("zombie", "[lv50] crypt ghoul"), 15);
        assertTrue(name("Crypt Ghoul").compile().test(subject));
        assertTrue(name("Zombie").compile().test(subject));
    }

    @Test
    void playerPetLabelsAreIgnored() {
        for (String pet :
                List.of(
                        "§8[§7Lv100§8] §6Lunaciia's Golden Dragon",
                        "§8[§7Lv200§8] §6CatGirlMageVII's Black Cat ✦",
                        "[Lvl 100] Alex’s Griffin",
                        "[Lv100] Chris' Enderman"))
            assertTrue(CustomEsp.isPlayerPetLabel(EspCondition.normalizeName(pet)), pet);
        for (String mob :
                List.of(
                        "§8[§7Lv12§8] §cZombie §a100§f/§a100§c❤",
                        "§c§lLord Jawbus §a600M❤",
                        "[Lv50] Crypt Ghoul",
                        "Spawned by: Lunaciia"))
            assertFalse(CustomEsp.isPlayerPetLabel(EspCondition.normalizeName(mob)), mob);
        for (String pet :
                List.of(
                        "§8[§7Lv94§8] §6Glacite Golem",
                        "§8[§7Lv200§8] §6Golden Dragon",
                        "[Lv100] Black Cat ✦"))
            assertTrue(CustomEsp.isPetLikeLevelLabel(EspCondition.normalizeName(pet)), pet);
        for (String mob :
                List.of(
                        "§8[§7Lv45§8] §cGlacite Walker §a5000§f/§a5000§c❤",
                        "§8[§7Lv12§8] §cZombie §a100/100",
                        "Lapis Corpse"))
            assertFalse(CustomEsp.isPetLikeLevelLabel(EspCondition.normalizeName(mob)), mob);
    }

    @Test
    void locationAndDungeonPhaseMatchingWorks() {
        assertTrue(EspLocation.matches("any", false, "", "dungeon:clear"));
        assertTrue(EspLocation.matches("", true, "hub", "dungeon:clear"));
        assertTrue(EspLocation.matches("mineshaft", true, "mineshaft", "dungeon:clear"));
        assertFalse(EspLocation.matches("mineshaft", true, "mining_3", "dungeon:clear"));
        assertTrue(EspLocation.matches("unknown", false, "", "dungeon:clear"));
        assertTrue(EspLocation.matches("unknown", true, "some_future_island", "dungeon:clear"));
        assertFalse(EspLocation.matches("unknown", true, "hub", "dungeon:clear"));
        assertTrue(EspLocation.matches("dungeon", true, "dungeon", "dungeon:f7_storm"));
        assertTrue(EspLocation.matches("dungeon:f7_storm", true, "dungeon", "dungeon:f7_storm"));
        assertFalse(EspLocation.matches("dungeon:f7_storm", true, "dungeon", "dungeon:f7_necron"));
        assertFalse(
                EspLocation.matches("dungeon:f7_storm", true, "dungeon_hub", "dungeon:f7_storm"));

        assertEquals(6, EspLocation.parseFloor("§7⏣ §cThe Catacombs (F6)"));
        assertEquals(7, EspLocation.parseFloor("The Catacombs (M7)"));
        assertEquals(0, EspLocation.parseFloor("Glacite Tunnels"));

        assertEquals(
                "dungeon:f1_boss",
                EspLocation.transitionPhase(
                        1, "dungeon:clear", "[BOSS] Bonzo: Gratz for making it this far"));
        assertEquals(
                "dungeon:f5_boss",
                EspLocation.transitionPhase(
                        5,
                        "dungeon:clear",
                        "[BOSS] Livid: Welcome, you've arrived right on time."));
        assertEquals(
                "dungeon:f6_terracottas",
                EspLocation.transitionPhase(
                        6, "dungeon:clear", "[BOSS] Sadan: So you made it all the way here..."));
        assertEquals(
                "dungeon:f6_giants",
                EspLocation.transitionPhase(6, "dungeon:f6_terracottas", "[BOSS] Sadan: ENOUGH!"));
        assertEquals(
                "dungeon:f6_cleared",
                EspLocation.transitionPhase(6, "dungeon:f6_giants", "> EXTRA STATS <"));
        assertEquals(
                "dungeon:f7_maxor",
                EspLocation.transitionPhase(7, "dungeon:clear", "[BOSS] Maxor: WELL! WELL! WELL!"));
        assertEquals(
                "dungeon:f7_storm",
                EspLocation.transitionPhase(7, "dungeon:f7_maxor", "[BOSS] Storm: Pathetic Maxor"));
        assertEquals(
                "dungeon:f7_terminals",
                EspLocation.transitionPhase(
                        7, "dungeon:f7_storm", "[BOSS] Goldor: Who dares trespass"));
        assertEquals(
                "dungeon:f7_goldor",
                EspLocation.transitionPhase(
                        7, "dungeon:f7_terminals", "The Core entrance is opening!"));
        assertEquals(
                "dungeon:f7_necron",
                EspLocation.transitionPhase(
                        7,
                        "dungeon:f7_goldor",
                        "[BOSS] Necron: You went further than any human before"));
        assertEquals(
                "dungeon:f7_cleared",
                EspLocation.transitionPhase(7, "dungeon:f7_necron", "Defeated Necron in 04:12"));

        var locCond = new EspCondition();
        locCond.type = IN_LOCATION;
        locCond.location = "dungeon:f7_terminals";
        assertTrue(locCond.valid());
        var expr = group(AND, name("Goldor"), locCond).compile();
        assertTrue(
                expr.test(
                        new EspCondition.Subject(
                                List.of("goldor"), 10, true, "dungeon", "dungeon:f7_terminals")));
        assertFalse(
                expr.test(
                        new EspCondition.Subject(
                                List.of("goldor"), 10, true, "dungeon", "dungeon:f7_storm")));

        var invalid = new EspCondition();
        invalid.type = IN_LOCATION;
        invalid.location = "invalid_zone";
        assertFalse(invalid.valid());

        var cfg = new EspConfig();
        var r = new EspConfig.Rule();
        r.simpleMode = true;
        r.nameContains = "corpse";
        r.location = "mineshaft";
        r.maxDistance = 50;
        cfg.rules.add(r);
        var matcher = new EspMatcher(cfg);
        assertNotNull(
                matcher.match(
                        new EspCondition.Subject(
                                List.of("lapis corpse"), 10, true, "mineshaft", "dungeon:clear")));
        assertNull(
                matcher.match(
                        new EspCondition.Subject(
                                List.of("lapis corpse"), 10, true, "hub", "dungeon:clear")));
    }

    @Test
    void firstMatchingRuleWinsWithIndependentStyle() {
        var config = new EspConfig();
        var a = new EspConfig.Rule();
        a.simpleMode = false;
        a.condition = name("Zombie");
        a.color = "#FF0000";
        a.width = 4;
        a.tracer = true;
        var b = new EspConfig.Rule();
        b.simpleMode = false;
        b.condition = distance(DISTANCE_LT, 100);
        b.color = "#00FF00";
        b.width = 1;
        config.rules.add(a);
        config.rules.add(b);
        var matcher = new EspMatcher(config);
        assertEquals(
                new EspMatcher.Style(0xffff0000, 4, true), matcher.match(subject("Zombie", 30)));
        assertEquals(
                new EspMatcher.Style(0xff00ff00, 1, false), matcher.match(subject("Skeleton", 30)));
        java.util.Collections.swap(config.rules, 0, 1);
        assertEquals(0xff00ff00, new EspMatcher(config).match(subject("Zombie", 30)).color());
    }

    @Test
    void disabledAndIncompleteRulesAreSkipped() {
        var config = new EspConfig();
        var a = new EspConfig.Rule();
        a.simpleMode = false;
        a.condition = name("Zombie");
        a.enabled = false;
        config.rules.add(a);
        config.rules.add(new EspConfig.Rule());
        var matcher = new EspMatcher(config);
        assertTrue(matcher.empty());
        assertNull(matcher.match(subject("Zombie", 1)));
    }

    @Test
    void conditionsAreCompiledSnapshots() {
        var tree = name("Zombie");
        var compiled = tree.compile();
        tree.text = "Skeleton";
        assertTrue(compiled.test(subject("Zombie", 1)));
        assertFalse(tree.compile().test(subject("Zombie", 1)));
    }

    @Test
    void oldConfigAndEspSettingsRoundTrip() throws Exception {
        var path = temp.resolve("config.json");
        Files.writeString(path, "{\"orbScale\":0.9}");
        var c = OrbConfig.load(path);
        assertFalse(c.esp.enabled);
        assertTrue(c.esp.depthCheck);
        assertTrue(c.esp.rules.isEmpty());
        c.esp.enabled = true;
        c.esp.depthCheck = false;
        var r = new EspConfig.Rule();
        r.simpleMode = false;
        r.name = "Crypts";
        r.color = "#123ABC";
        r.width = 3.5f;
        r.tracer = true;
        r.condition = group(AND, name("Zombie"), distance(DISTANCE_LT, 30));
        c.esp.rules.add(r);
        c.save(path);
        var result = OrbConfig.load(path);
        assertEquals(.9, result.orbScale);
        assertTrue(result.esp.enabled);
        assertEquals(!BuildEdition.CHEAT, result.esp.depthCheck);
        var style = new EspMatcher(result.esp).match(subject("Zombie", 20));
        assertEquals(new EspMatcher.Style(0xff123abc, 3.5f, true), style);
    }

    @Test
    void colorValidationAndWidthNormalization() {
        assertEquals(0xffff0080, EspConfig.parseColor("#ff0080"));
        assertEquals(0xff000000, EspConfig.parseColor("000000"));
        assertFalse(EspConfig.validColor("#xyz000"));
        assertFalse(EspConfig.validColor("#12345"));
        var config = new EspConfig();
        var r = new EspConfig.Rule();
        r.simpleMode = false;
        r.width = 99;
        r.color = "invalid";
        config.rules.add(r);
        config.normalize();
        assertEquals(10, r.width);
        assertEquals("#55FFFF", r.color);
    }

    @Test
    void boxHasExactlyTwelveUniqueNonzeroEdges() {
        var edges = new java.util.HashSet<String>();
        var corners = new java.util.HashSet<String>();
        EspGeometry.box(
                (x0, y0, z0, x1, y1, z1) -> {
                    String a = x0 + "," + y0 + "," + z0, b = x1 + "," + y1 + "," + z1;
                    assertNotEquals(a, b);
                    edges.add(a.compareTo(b) < 0 ? a + ":" + b : b + ":" + a);
                    corners.add(a);
                    corners.add(b);
                },
                -1,
                0,
                -1,
                1,
                2,
                1);
        assertEquals(12, edges.size());
        assertEquals(8, corners.size());
    }

    @Test
    void pipelinesUsePerVertexWidthAndDoNotWriteDepth() {
        var visible = EspRenderer.type("esp_test_depth", true).pipeline();
        var through = EspRenderer.type("esp_test_through", false).pipeline();
        assertNotNull(visible.getDepthStencilState());
        assertFalse(visible.getDepthStencilState().writeDepth());
        assertNull(through.getDepthStencilState());
        assertEquals(
                com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH,
                visible.getVertexFormatBinding(0));
    }
}

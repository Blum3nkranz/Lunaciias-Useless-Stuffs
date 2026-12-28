package dev.sanctuaryorbs.hud.numeric;

import static dev.sanctuaryorbs.hud.numeric.NumericLayout.*;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.*;
import dev.sanctuaryorbs.hud.numeric.NumericConfig.*;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

class NumericHudTest {
    @Test
    void separatesAbsorptionAndOverflow() {
        var update = ActionBarParser.parse("2,700/6,000❤  1,150❈  620/800✎ Mana 300ʬ  124/124♨");
        var hp = ResourceMath.health(update.health(), 5, 20);
        var d =
                new HudPainter.Data(
                        hp.life(),
                        hp.shield(),
                        update.mana(),
                        update.overflow(),
                        update.vitality(),
                        update.defense(),
                        398,
                        .67);
        var c = new NumericConfig();
        assertEquals(
                List.of(
                        "1,500 / 6,000",
                        "1,150",
                        "92.0%",
                        "620 / 800",
                        "+1,200",
                        "+300",
                        "124 / 124",
                        "Lv.398 · 67%"),
                c.entries.stream().map(e -> read(e, d).text()).toList());
        assertEquals(2, read(c.entries.getFirst(), d).band());
        assertEquals(.775, read(c.entries.get(3), d).progress(), 1e-7);
    }

    @Test
    void customColorsAndInclusiveThresholds() {
        var hp = new Entry(Stat.HP);
        for (int[] sample :
                new int[][] {{0, 2}, {1500, 2}, {1501, 1}, {3000, 1}, {3001, 0}, {6000, 0}})
            assertEquals(sample[1], read(hp, demo(sample[0])).band());
        hp.danger = 0xffabcdef;
        hp.low = 40;
        assertEquals(hp.danger, hp.tint(read(hp, demo(2400)).band()));
        hp.adaptive = false;
        assertEquals(0, read(hp, demo(1)).band());
        var def = new Entry(Stat.DEF);
        def.adaptive = true;
        def.warn = 1150;
        assertEquals(1, read(def, demo(6000)).band());
        var dr = new Entry(Stat.DR);
        dr.adaptive = true;
        dr.warn = 92;
        assertEquals(1, read(dr, demo(6000)).band());
    }

    @Test
    void missingOrStaleNeverTriggersAlarm() {
        var state = new OrbState();
        assertTrue(Double.isNaN(state.freshDefense(0)));
        state.update(ActionBarParser.parse("0❈"), 1000);
        assertEquals(0, state.freshDefense(12999));
        state.update(ActionBarParser.parse("350/500❤"), 13000);
        assertTrue(Double.isNaN(state.freshDefense(13000)));
        state.clear();
        assertTrue(Double.isNaN(state.freshDefense(1001)));
        var d = new HudPainter.Data(null, 0, null, 0, null, Double.NaN, 0, 0);
        for (Entry e : new NumericConfig().entries) {
            if (e.stat == Stat.XP) continue;
            e.adaptive = true;
            var r = read(e, d);
            assertFalse(r.known());
            assertEquals("—", r.text());
            assertEquals(0, r.band());
            assertEquals(-1, r.progress());
        }
    }

    @Test
    void allFormatsAndLocales() {
        for (var e : new NumericConfig().entries)
            for (var f : e.stat.formats) {
                e.format = f;
                assertFalse(read(e, demo(0)).text().isBlank());
                for (String locale : List.of("zh_cn", "en_us"))
                    for (var key : List.of(e.stat.name(), f.name())) {
                        String id = "num." + key.toLowerCase(Locale.ROOT);
                        assertNotEquals(id, UiStrings.text(UiLanguage.AUTO, locale, id));
                    }
            }
    }

    private List<Box> layout(NumericConfig c, int hp, int w, int h) {
        return arrange(c, demo(hp), w, h, s -> s.length() * 6);
    }

    @Test
    void stableDimensionsSortingAndHiding() {
        var c = new NumericConfig();
        var full = layout(c, 6000, 450, 260);
        var low = layout(c, 1, 450, 260);
        assertEquals(6, full.size());
        for (int i = 0; i < 6; i++) {
            assertEquals(full.get(i).x(), low.get(i).x());
            assertEquals(full.get(i).width(), low.get(i).width());
            assertEquals(i < 3, full.get(i).y() == full.getFirst().y());
        }
        c.move(7, 0);
        assertEquals(Stat.HP, layout(c, 6000, 450, 260).getFirst().entry().stat);
        c.entries.getFirst().visible = true;
        assertEquals(Stat.XP, layout(c, 6000, 450, 260).getFirst().entry().stat);
        c.entries.forEach(e -> e.visible = false);
        assertTrue(layout(c, 0, 320, 240).isEmpty());
    }

    @Test
    void allLayoutsClampAtEdgesAndResize() {
        var c = new NumericConfig();
        c.zoom = 160;
        c.labels = true;
        c.entries.forEach(e -> e.visible = true);
        for (Layout l : Layout.values()) {
            c.layout = l;
            for (int w : List.of(320, 580, 1280))
                for (int h : List.of(240, 440)) {
                    for (var b : layout(c, 433, w, h)) {
                        assertTrue(b.x() >= 0 && b.y() >= 0);
                        assertTrue(b.x() + b.width() * b.scale() <= w + .001);
                        assertTrue(b.y() + b.height() * b.scale() <= h + .001);
                    }
                }
        }
    }

    @Test
    void individualDragKeepsGroupAnchor() {
        var c = new NumericConfig();
        var group = layout(c, 500, 600, 300).getFirst();
        group.drag(c, c.x, c.y, 900, -900);
        assertEquals(1, c.x);
        assertEquals(0, c.y);
        c.layout = Layout.FREE;
        var b = layout(c, 500, 600, 300).getFirst();
        var e = b.entry();
        b.drag(c, e.x, e.y, -900, 900);
        assertEquals(0, e.x);
        assertEquals(1, e.y);
        assertEquals(1, c.x);
        assertNotEquals(0, c.entries.get(1).x);
        c.resetPosition();
        assertEquals(.045, e.x);
        assertEquals(1, c.x);
    }

    @Test
    void oldProfilesAndOrbLayoutSurvive(@TempDir Path dir) throws Exception {
        var path = dir.resolve("config.json");
        Files.writeString(path, "{\"orbScale\":0.85,\"style\":\"PINK\"}");
        var c = OrbConfig.load(path);
        assertFalse(c.numericHud.enabled);
        var old = HudLayout.resolve(c, 500, 300);
        assertTrue(old.enabled(HudComponent.HEALTH));
        c.numericHud.enabled = true;
        c.numericHud.move(0, 3);
        var e = c.numericHud.entries.get(3);
        e.low = 22;
        e.danger = 0xff12abcd;
        e.x = .31;
        e.format = Format.BOTH;
        var changed = HudLayout.resolve(c, 500, 300);
        for (var component :
                List.of(HudComponent.HEALTH, HudComponent.MANA, HudComponent.EXPERIENCE))
            assertFalse(changed.enabled(component));
        c.save(path);
        c = OrbConfig.load(path);
        assertEquals(HudStyle.PINK, c.style);
        assertEquals(.85, c.orbScale);
        assertTrue(c.numericHud.enabled);
        var entry = c.numericHud.entries.get(3);
        assertEquals(Stat.HP, entry.stat);
        assertEquals(.31, entry.x);
        assertEquals(22, entry.low);
        assertEquals(0xff12abcd, entry.danger);
        assertEquals(Format.BOTH, entry.format);
        c.numericHud.enabled = false;
        assertEquals(
                old.bounds(HudComponent.HEALTH),
                HudLayout.resolve(c, 500, 300).bounds(HudComponent.HEALTH));
    }

    @Test
    void repairsInvalidSettings() {
        var c = new NumericConfig();
        c.entries.clear();
        var e = new Entry(Stat.HP);
        e.low = 80;
        e.warn = 40;
        e.format = Format.LEVEL;
        c.entries.add(e);
        c.entries.add(null);
        c.entries.add(e);
        c.zoom = 500;
        c.opacity = -10;
        c.layout = null;
        c.x = Double.NaN;
        c.normalize();
        assertEquals(8, c.entries.size());
        assertEquals(Layout.TWO, c.layout);
        assertEquals(160, c.zoom);
        assertEquals(0, c.opacity);
        assertEquals(.5, c.x);
        assertTrue(e.valid());
        assertEquals(Format.FULL, e.format);
    }
}

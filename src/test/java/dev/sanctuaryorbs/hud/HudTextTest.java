package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

class HudTextTest {
    @TempDir Path temp;
    private static final HudPainter.Data DATA =
            new HudPainter.Data(
                    new ActionBarParser.Resource(5647, 6000),
                    1400,
                    new ActionBarParser.Resource(863, 1342),
                    600,
                    new ActionBarParser.Resource(74, 124),
                    1047,
                    398,
                    .67);

    private record Label(String text, double x, double y, double scale, double maxWidth) {}

    private List<Label> draw(OrbConfig config) {
        var labels = new ArrayList<Label>();
        HudPainter.paintText(
                (t, x, y, s, w, c) -> labels.add(new Label(t, x, y, s, w)),
                576,
                240,
                1,
                config.showNumbers,
                DATA,
                config.style,
                HudOptions.of(config),
                config.hudText);
        return labels;
    }

    private Label label(List<Label> labels, String text) {
        return labels.stream().filter(l -> l.text.equals(text)).findFirst().orElseThrow();
    }

    @Test
    void oldConfigurationKeepsLayoutAndNewTextSettingsSurviveRestart() throws Exception {
        Path file = temp.resolve("orb.json");
        Files.writeString(
                file, "{\"lifeColor\":-65536,\"fonts\":{\"chinese\":\"宋体\",\"latin\":\"华文楷体\"}}");
        var config = OrbConfig.load(file);
        assertEquals(draw(new OrbConfig()), draw(config));
        var t = config.hudText;
        t.showDefense = false;
        t.showReduction = true;
        t.defense = .8;
        t.reduction = 1.2;
        t.life = 1.5;
        t.lifeMax = .75;
        t.shield = 1.1;
        t.mana = 1.2;
        t.manaMax = .6;
        t.overflow = .9;
        t.vitality = 1.3;
        t.vitalityMax = .7;
        t.level = 1.4;
        config.save(file);
        var loaded = OrbConfig.load(file);
        assertEquals(draw(config), draw(loaded));
        assertEquals(.8, loaded.hudText.defense);
        assertEquals(-65536, loaded.lifeColor);
    }

    @Test
    void defenseAndReductionSwitchIndependentlyAndFollowLifeOrbVisibility() {
        var c = new OrbConfig();
        c.showNumbers = false;
        for (boolean defense : new boolean[] {false, true})
            for (boolean reduction : new boolean[] {false, true}) {
                c.hudText.showDefense = defense;
                c.hudText.showReduction = reduction;
                String text = draw(c).toString();
                assertEquals(defense, text.contains("DEF"));
                assertEquals(reduction, text.contains("91.3%"));
                assertEquals(defense && reduction, text.contains(" · "));
                assertTrue(text.contains("398"));
                c.lifeOrb = false;
                text = draw(c).toString();
                assertFalse(text.contains("DEF"));
                assertFalse(text.contains("91.3%"));
                c.lifeOrb = true;
            }
    }

    @Test
    void eachResourceFontCanChangeWithoutResizingOtherResourceFonts() {
        var c = new OrbConfig();
        var original = draw(c);
        c.hudText.life = 1.5;
        var changed = draw(c);
        assertEquals(1.5 * label(original, "5,647").scale, label(changed, "5,647").scale, 1e-9);
        for (String text :
                List.of("/ 6,000", "+1,400", "863", "/1,342", "+600", "74", "/124", "398"))
            assertEquals(label(original, text).scale, label(changed, text).scale);
        c.hudText.shield = .7;
        c.hudText.lifeMax = .8;
        c.hudText.mana = 1.1;
        c.hudText.manaMax = .7;
        c.hudText.overflow = 1.1;
        c.hudText.vitality = 1.4;
        c.hudText.vitalityMax = .6;
        c.hudText.level = 1.2;
        changed = draw(c);
        var factors =
                Map.of(
                        "+1,400", .7, "/ 6,000", .8, "863", 1.1, "/1,342", .7, "+600", 1.1, "74",
                        1.4, "/124", .6, "398", 1.2);
        for (var entry : factors.entrySet())
            assertEquals(
                    label(original, entry.getKey()).scale * entry.getValue(),
                    label(changed, entry.getKey()).scale,
                    1e-9);
        c.hudText.defense = .75;
        c.hudText.reduction = 1.2;
        changed = draw(c);
        var defense = label(changed, "1,047 DEF");
        var reduction = label(changed, "91.3%");
        assertEquals(.75 / 1.2, defense.scale / reduction.scale, 1e-9);
        assertEquals(defense.y + 9 * defense.scale, reduction.y + 9 * reduction.scale, 1e-9);
        assertTrue(defense.x + defense.maxWidth / 2 < reduction.x - reduction.maxWidth / 2);
    }

    @Test
    void largeFontsKeepValueRowsApartAndTheLevelCentered() {
        var c = new OrbConfig();
        var oldLevel = label(draw(c), "398");
        c.hudText.life = 2;
        c.hudText.lifeMax = 2;
        c.hudText.mana = 2;
        c.hudText.manaMax = 2;
        c.hudText.vitality = 2;
        c.hudText.vitalityMax = 2;
        c.hudText.level = 2;
        for (var style : HudStyle.values()) {
            c.style = style;
            var labels = draw(c);
            for (String[] pair :
                    new String[][] {{"5,647", "/ 6,000"}, {"863", "/1,342"}, {"74", "/124"}}) {
                var a = label(labels, pair[0]);
                var b = label(labels, pair[1]);
                assertTrue(a.y + 9 * a.scale + 1.99 <= b.y);
            }
            var level = label(labels, "398");
            assertEquals(oldLevel.y + 4.5 * oldLevel.scale, level.y + 4.5 * level.scale, 1e-9);
        }
    }

    @Test
    void textControlsAreSearchableAndNeverInvalidateArtwork() {
        for (var language : List.of(UiLanguage.ZH_CN, UiLanguage.EN_US))
            assertTrue(UiStrings.text(language, "en_us", "hud.text.hint").contains("50%–200%"));
        var c = new OrbConfig();
        var options = HudOptions.of(c);
        var cache = new HudFrameCache();
        var fills = HudPainter.Fills.of(DATA, options);
        assertTrue(cache.update(0, 1, true, false, .67, fills, HudStyle.GOTHIC, options));
        c.hudText.showDefense = false;
        c.hudText.showReduction = false;
        c.hudText.life = 1.6;
        c.hudText.level = .5;
        assertEquals(options, HudOptions.of(c));
        assertFalse(
                cache.update(
                        49_000_000L,
                        1,
                        true,
                        false,
                        .67,
                        fills,
                        HudStyle.GOTHIC,
                        HudOptions.of(c)));
        for (var pair :
                List.of(
                        new String[] {"防御 字号", "hud.text.defense"},
                        new String[] {"血量 字体大小", "hud.text.life"},
                        new String[] {"mana font size", "hud.text.mana"},
                        new String[] {"damage reduction", "hud.reduction"},
                        new String[] {"等级 字号", "hud.text.level"}))
            assertTrue(
                    SettingsSearch.find(c, pair[0]).stream().anyMatch(e -> e.key().equals(pair[1])),
                    pair[0]);
    }
}

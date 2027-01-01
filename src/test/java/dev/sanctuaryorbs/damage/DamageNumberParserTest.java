package dev.sanctuaryorbs.damage;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.damage.DamageNumberParser.Kind;
import dev.sanctuaryorbs.damage.DamageNumberParser.ParsedDamage;
import java.util.ArrayList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

class DamageNumberParserTest {
    @Test
    void formatsCompactNumbersWithRoundingAndCarry() {
        assertEquals("0", DamageNumberParser.formatNumber(0, true, 1));
        assertEquals("999", DamageNumberParser.formatNumber(999, true, 1));
        assertEquals("1k", DamageNumberParser.formatNumber(1_000, true, 1));
        assertEquals("300k", DamageNumberParser.formatNumber(300_000, true, 1));
        assertEquals("1m", DamageNumberParser.formatNumber(1_000_000, true, 1));
        assertEquals("1.3m", DamageNumberParser.formatNumber(1_250_000, true, 1));
        assertEquals("1.25m", DamageNumberParser.formatNumber(1_250_000, true, 2));
        assertEquals("1m", DamageNumberParser.formatNumber(1_250_000, true, 0));
        assertEquals("1.5m", DamageNumberParser.formatNumber(1_500_000, true, 2));
        assertEquals("1m", DamageNumberParser.formatNumber(999_999, true, 1));
        assertEquals("1b", DamageNumberParser.formatNumber(1_000_000_000, true, 1));
        assertEquals("2.4t", DamageNumberParser.formatNumber(2_400_000_000_000L, true, 1));
        assertEquals("1,234,567", DamageNumberParser.formatNumber(1_234_567, false, 1));
    }

    @Test
    void parsesAllHypixelDamageTypesAccurately() {
        ParsedDamage normal = DamageNumberParser.parseRaw("\u00a771,234", 0xAAAAAA);
        assertNotNull(normal);
        assertEquals(1234L, normal.value());
        assertEquals(Kind.NORMAL, normal.kind());
        assertFalse(normal.crit());
        assertEquals(0xAAAAAA, normal.primaryRgb());

        ParsedDamage crit = DamageNumberParser.parseRaw("\u00a7f\u2727\u00a7e1\u00a76,\u00a7c000\u00a7f,000\u2727", 0xAAAAAA);
        assertNotNull(crit);
        assertEquals(1_000_000L, crit.value());
        assertEquals(Kind.CRIT, crit.kind());
        assertTrue(crit.crit());
        assertFalse(crit.overload());

        ParsedDamage overload = DamageNumberParser.parseRaw("\u00a7b\u272f\u00a7d300,000\u00a7b\u272f", 0xAAAAAA);
        assertNotNull(overload);
        assertEquals(300_000L, overload.value());
        assertEquals(Kind.OVERLOAD, overload.kind());
        assertTrue(overload.crit());
        assertTrue(overload.overload());

        ParsedDamage thunder = DamageNumberParser.parseRaw("\u00a7345,678", 0xAAAAAA);
        assertNotNull(thunder);
        assertEquals(45_678L, thunder.value());
        assertEquals(Kind.LIGHTNING, thunder.kind());
        assertEquals(0x00AAAA, thunder.primaryRgb());

        ParsedDamage thunderSym = DamageNumberParser.parseRaw("\u00a7b12,345\u26a1", 0xAAAAAA);
        assertNotNull(thunderSym);
        assertEquals(Kind.LIGHTNING, thunderSym.kind());

        ParsedDamage fire = DamageNumberParser.parseRaw("\u00a7622,500", 0xAAAAAA);
        assertNotNull(fire);
        assertEquals(22_500L, fire.value());
        assertEquals(Kind.FIRE, fire.kind());
        assertEquals(0xFFAA00, fire.primaryRgb());

        ParsedDamage fireSym = DamageNumberParser.parseRaw("\u00a7c8,888\u2604", 0xAAAAAA);
        assertNotNull(fireSym);
        assertEquals(Kind.FIRE, fireSym.kind());

        ParsedDamage poison = DamageNumberParser.parseRaw("\u00a725,000", 0xAAAAAA);
        assertNotNull(poison);
        assertEquals(Kind.POISON, poison.kind());

        ParsedDamage ferocity = DamageNumberParser.parseRaw("\u00a7c75,000\u2694", 0xAAAAAA);
        assertNotNull(ferocity);
        assertEquals(Kind.OTHER, ferocity.kind());
    }

    @Test
    void rejectsHealingHealthBarsAndSlayerCounters() {
        assertNull(DamageNumberParser.parseRaw("\u00a7a+1,234\u2764", 0x55FF55));
        assertNull(DamageNumberParser.parseRaw("[Lv100] Zealot 13k/13k\u2764", 0xFF5555));
        assertNull(DamageNumberParser.parseRaw("15 Hits", 0xFFFFFF));
        assertNull(DamageNumberParser.parseRaw("4s", 0xFFFF55));
        assertNull(DamageNumberParser.parseRaw("0", 0xAAAAAA));
        assertNull(DamageNumberParser.parseRaw("", 0xAAAAAA));
        assertNull(DamageNumberParser.parseRaw("   ", 0xAAAAAA));
        assertNull(DamageNumberParser.parseRaw("123/456", 0xFFFFFF));
        assertNull(DamageNumberParser.parseRaw("100%", 0xFFFFFF));
    }

    @Test
    void extractsComponentStyleColorsAndRebuildsCompactComponents() {
        Component fireComp = Component.literal("300,000").withColor(0xFFAA00);
        ParsedDamage parsed = DamageNumberParser.parse(fireComp);
        assertNotNull(parsed);
        assertEquals(Kind.FIRE, parsed.kind());
        assertEquals(0xFFAA00, parsed.primaryRgb());

        Component compacted = DamageNumberParser.buildCompactComponent(parsed, 1);
        assertEquals("300k", compacted.getString());
        var styles = collectStyles(compacted);
        assertEquals(0xFFAA00, styles.getFirst().getColor().getValue());

        ParsedDamage critParsed = DamageNumberParser.parseRaw("\u27271,000,000\u2727", 0xFFFFFF);
        Component critCompact = DamageNumberParser.buildCompactComponent(critParsed, 1);
        assertEquals("\u27271m\u2727", critCompact.getString());
        assertTrue(collectStyles(critCompact).size() >= 4);

        Component merged =
                DamageNumberParser.buildMergedComponent(1_500_000L, true, false, 0xFFAA00, true, 1);
        assertEquals("\u27271.5m\u2727", merged.getString());
    }

    private static ArrayList<Style> collectStyles(Component c) {
        var list = new ArrayList<Style>();
        c.getVisualOrderText()
                .accept(
                        (i, style, cp) -> {
                            list.add(style);
                            return true;
                        });
        return list;
    }
}

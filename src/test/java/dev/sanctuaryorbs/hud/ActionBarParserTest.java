package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ActionBarParserTest {
    @Test
    void traditionalIconsAndThousandsSeparators() {
        var p =
                ActionBarParser.parse(
                        "§c18,420/24,600❤     §a1,248❈ Defense     §b780/1,250✎ Mana");
        assertEquals(18420, p.health().current());
        assertEquals(24600, p.health().max());
        assertEquals(780, p.mana().current());
        assertEquals(1250, p.mana().max());
        assertEquals(1248, p.defense());
    }

    @Test
    void resourcePackIconsAndOverflow() {
        var p = ActionBarParser.parse("1400/1200\uE010   480\uE008   50/300\uE003 120\uE017");
        assertEquals(1, p.health().ratio());
        assertEquals(120, p.overflow());
        assertEquals(480, p.defense());
    }

    @Test
    void legacyOverflowAndHealingSuffix() {
        var p = ActionBarParser.parse("890/1000❤+25▃   200/450✎ 99ʬ");
        assertEquals(890, p.health().current());
        assertEquals(99, p.overflow());
    }

    @Test
    void emptyAndUnrelatedMessagesAreNotStats() {
        assertNull(ActionBarParser.parse("").health());
        var p = ActionBarParser.parse("-50 Mana (Instant Transmission)   +10 Combat (50/100)");
        assertNull(p.health());
        assertNull(p.mana());
    }

    @Test
    void zeroResourcesAreValid() {
        var p = ActionBarParser.parse("0/1,000❤  0/100✎ Mana");
        assertEquals(0, p.health().ratio());
        assertEquals(0, p.mana().ratio());
    }

    @Test
    void zeroMaximumIsRejected() {
        var p = ActionBarParser.parse("10/0❤  10/0✎");
        assertNull(p.health());
        assertNull(p.mana());
    }

    @Test
    void whitespaceAndFormattingInsideValue() {
        var p = ActionBarParser.parse("§c1,§f000\u00a0/ 2,000 ❤   12.5 / 100 ✎ Mana");
        assertEquals(1000, p.health().current());
        assertEquals(12.5, p.mana().current());
    }

    @Test
    void partialUpdatesPreserveOtherResource() {
        var state = new OrbState();
        state.update(ActionBarParser.parse("100/200❤  80/100✎"), 1000);
        state.update(ActionBarParser.parse("25/100✎"), 2000);
        assertEquals(100, state.health.current());
        assertEquals(25, state.mana.current());
        assertTrue(state.fresh(2000));
    }

    @Test
    void eachResourceExpiresIndependently() {
        var state = new OrbState();
        state.update(ActionBarParser.parse("100/200❤  80/100✎"), 1000);
        state.update(ActionBarParser.parse("25/100✎"), 12000);
        assertFalse(state.fresh(13000));
    }

    @Test
    void disconnectClearsStats() {
        var state = new OrbState();
        state.update(ActionBarParser.parse("100/200❤  80/100✎ 5ʬ"), 1000);
        state.clear();
        assertNull(state.health);
        assertNull(state.mana);
        assertEquals(0, state.overflow);
        assertFalse(state.fresh(1001));
    }

    @Test
    void manaWithoutOverflowResetsOverflow() {
        var state = new OrbState();
        state.update(ActionBarParser.parse("80/100✎ 5ʬ"), 1000);
        state.update(ActionBarParser.parse("80/100✎ Mana"), 1100);
        assertEquals(0, state.overflow);
    }

    @Test
    void riftTimerIsNotHealth() {
        var p = ActionBarParser.parse("5m20sф Left   100/100✎ Mana");
        assertNull(p.health());
        assertNotNull(p.mana());
    }
}

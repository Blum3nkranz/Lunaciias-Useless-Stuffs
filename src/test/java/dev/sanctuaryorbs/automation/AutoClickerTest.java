package dev.sanctuaryorbs.automation;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

class AutoClickerTest {
    @TempDir Path temp;

    @Test
    void fixedRatesKeepLongTermPrecisionAndCapEachTick() {
        for (int cps : new int[] {1, 8, 12, 15, 20}) {
            var clock = new AutoClickSchedule();
            int clicks = 0, seconds = 120;
            for (int tick = 0; tick < 20 * seconds; tick++) {
                if (clock.advance(tick, cps)) clicks++;
                assertFalse(clock.advance(tick, cps), "second invocation in the same tick");
            }
            assertTrue(Math.abs(clicks - cps * seconds) <= 1, cps + " CPS -> " + clicks);
        }
    }

    @Test
    void sampledRangeKeepsEveryRemainderAndButtonsStayIndependent() {
        var left = new AutoClickSchedule();
        var right = new AutoClickSchedule();
        var random = new Random(88);
        int sum = 0, l = 0, r = 0, ticks = 2400;
        for (int tick = 0; tick < ticks; tick++) {
            int cps = 8 + random.nextInt(5);
            if (tick > 0) sum += cps;
            if (left.advance(tick, cps)) l++;
            if (right.advance(tick, 15)) r++;
        }
        assertEquals(1 + sum / 20, l);
        assertTrue(l >= ticks * 8 / 20 && l <= ticks * 12 / 20 + 1);
        assertEquals(1800, r);
        left.reset();
        assertTrue(right.advance(ticks, 15));
        assertTrue(left.advance(ticks, 8));
    }

    @Test
    void termRatesAndPauseDoNotCarryCreditOrCatchUp() {
        for (int cps = 5; cps <= 10; cps++) {
            var clock = new AutoClickSchedule();
            int clicks = 0;
            for (int t = 0; t < 2000; t++) if (clock.advance(t, cps)) clicks++;
            assertEquals(cps * 100, clicks);
        }
        var clock = new AutoClickSchedule();
        assertTrue(clock.advance(1, 12));
        assertFalse(clock.advance(2, 12));
        clock.reset();
        assertFalse(clock.advance(2, 12), "reset cannot produce another click in the same tick");
        assertTrue(clock.advance(10000, 12), "resume has one immediate click");
        assertFalse(clock.advance(10000, 12));
        assertFalse(clock.advance(10001, 12), "old 12/20 credit was discarded");
        assertTrue(clock.advance(10002, 12));
        assertFalse(clock.advance(99999, 12), "elapsed wall/tick gap does not add credits");
    }

    @Test
    void oldConfigIsUnrestrictedAndNewListsSaveIndependently() throws Exception {
        var path = temp.resolve("config.json");
        Files.writeString(
                path,
                "{\"leftClicker\":{\"enabled\":true,\"minCps\":12,\"maxCps\":15},\"rightClicker\":{\"gui\":true}}");
        var config = OrbConfig.load(path);
        var l = config.leftClicker;
        var r = config.rightClicker;
        assertFalse(l.whitelistEnabled);
        assertTrue(l.permitsItem(null));
        assertTrue(r.gui);
        assertEquals(12, l.minCps);
        assertEquals(15, l.maxCps);
        l.whitelistEnabled = true;
        assertFalse(l.requested(true, true, null));
        var a = AutoClickerConfig.identity("abc", "TERMINATOR", "Terminator");
        var b = AutoClickerConfig.identity("def", "TERMINATOR", "Terminator");
        assertTrue(l.addItem(a));
        assertFalse(l.addItem(a));
        assertFalse(l.addItem(null));
        assertTrue(l.requested(true, false, a));
        assertTrue(l.requested(false, true, a));
        assertFalse(l.requested(true, true, b));
        assertTrue(r.permitsItem(b));
        r.whitelistEnabled = true;
        r.addItem(b);
        assertFalse(r.permitsItem(a));
        config.save(path);
        var saved = OrbConfig.load(path);
        assertEquals(List.of(a), saved.leftClicker.whitelist);
        assertEquals(List.of(b), saved.rightClicker.whitelist);
        assertTrue(saved.leftClicker.whitelistEnabled && saved.rightClicker.whitelistEnabled);
        saved.leftClicker.whitelist.clear();
        assertFalse(saved.leftClicker.permitsItem(a));
        assertTrue(saved.rightClicker.permitsItem(b));
    }

    @Test
    void identityPriorityKeepsUuidSpecificAndNamesReadable() {
        var specific = AutoClickerConfig.identity("ABC", "SWORD", "Sword");
        assertEquals("uuid", specific.kind());
        assertEquals("abc", specific.value());
        assertEquals("Sword", specific.label());
        assertTrue(specific.sameItem(AutoClickerConfig.identity("abc", "OTHER", "Renamed")));
        assertFalse(specific.sameItem(AutoClickerConfig.identity("def", "SWORD", "Sword")));
        var id = AutoClickerConfig.identity("", "SWORD", "Sword");
        assertEquals("id", id.kind());
        assertTrue(id.sameItem(AutoClickerConfig.identity(null, "SWORD", "New name")));
        var name = AutoClickerConfig.identity(null, "", "Sword");
        assertEquals("name", name.kind());
        assertFalse(id.sameItem(name));
        assertNull(AutoClickerConfig.identity(null, null, ""));
    }

    @Test
    void normalizedRangesAndSearchRemainAvailable() {
        var c = new AutoClickerConfig();
        c.minCps = -1;
        c.maxCps = 25;
        c.termCps = 99;
        c.whitelist = null;
        c.normalize();
        assertEquals(1, c.minCps);
        assertEquals(20, c.maxCps);
        assertEquals(10, c.termCps);
        assertTrue(c.whitelist.isEmpty());
        for (String query : List.of("白名单", "whitelist", "主手", "UUID")) {
            var hits = SettingsSearch.find(new OrbConfig(), query);
            assertTrue(hits.stream().anyMatch(e -> e.section().equals("leftclicker")), query);
            assertTrue(hits.stream().anyMatch(e -> e.section().equals("rightclicker")), query);
        }
        for (String key :
                List.of(
                        "clicker.whitelist",
                        "clicker.whitelist.identity",
                        "clicker.whitelist.add",
                        "clicker.whitelist.clear",
                        "clicker.whitelist.remove",
                        "clicker.whitelist.empty"))
            for (var lang : List.of(UiLanguage.ZH_CN, UiLanguage.EN_US))
                assertNotEquals(key, UiStrings.text(lang, "en_us", key));
    }
}

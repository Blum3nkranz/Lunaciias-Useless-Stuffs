package dev.sanctuaryorbs.core;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.hud.NotificationStack;
import dev.sanctuaryorbs.mining.CorpseIdentity;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

class DiscoveryTest {
    static String bare(String command) {
        assertTrue(command.matches("(?s).+ \\[[a-z]{5}\\]"), command);
        return command.substring(0, command.length() - 8);
    }

    static List<String> bare(List<String> commands) {
        return commands.stream().map(DiscoveryTest::bare).toList();
    }

    @TempDir Path dir;

    // #if CHEAT
    @Test
    void oldConfigsDefaultOffAndPerTargetChoicesPersist() throws Exception {
        var path = dir.resolve("config.json");
        Files.writeString(
                path,
                "{\"esp\":{\"rules\":[{\"nameContains\":\"Zombie\"}]},\"hollows\":{\"targets\":{\"BLUE\":{\"color\":123}}}}");
        var c = OrbConfig.load(path);
        var rule = c.esp.rules.getFirst();
        assertFalse(rule.discovery.sendCoordinates);
        assertFalse(rule.discovery.localCoordinates);
        assertEquals(123, c.hollows.targets.get("BLUE").color);
        for (var mark : c.hollows.targets.values()) {
            assertNotNull(mark.discovery);
            assertFalse(mark.discovery.sendCoordinates);
            assertFalse(mark.discovery.localCoordinates);
        }
        rule.discovery.localCoordinates = true;
        rule.discovery.channel = DiscoveryConfig.Channel.COOP;
        c.hollows.targets.get("BLUE").discovery.sendCoordinates = true;
        c.hollows.targets.get("BLUE").discovery.channel = DiscoveryConfig.Channel.GUILD;
        c.notifications.maxVisible = 7;
        c.save(path);
        c = OrbConfig.load(path);
        assertTrue(c.esp.rules.getFirst().discovery.localCoordinates);
        assertEquals(DiscoveryConfig.Channel.COOP, c.esp.rules.getFirst().discovery.channel);
        assertEquals(
                DiscoveryConfig.Channel.GUILD, c.hollows.targets.get("BLUE").discovery.channel);
        assertFalse(c.hollows.targets.get("PURPLE").discovery.sendCoordinates);
        assertEquals(7, c.notifications.maxVisible);
        for (String q : List.of("自动发送坐标", "local coordinates", "Fairy Grotto channel"))
            assertFalse(SettingsSearch.find(c, q).isEmpty(), q);
    }

    @Test
    void moduleDefaultsAndExplicitOverridesAreIndependentAndPersist() throws Exception {
        var c = new OrbConfig();
        var r = new EspConfig.Rule();
        c.esp.rules.add(r);
        var target = c.hollows.targets.get("PURPLE");
        assertFalse(r.discoveryOverride);
        assertFalse(target.discoveryOverride);
        c.esp.discovery.sendCoordinates = true;
        c.esp.discovery.channel = DiscoveryConfig.Channel.GUILD;
        c.hollows.discovery.localCoordinates = true;
        assertSame(c.esp.discovery, r.effectiveDiscovery(c.esp.discovery));
        assertSame(c.hollows.discovery, target.effectiveDiscovery(c.hollows.discovery));
        r.discoveryOverride = true;
        target.discoveryOverride = true;
        assertFalse(r.effectiveDiscovery(c.esp.discovery).sendCoordinates);
        assertFalse(target.effectiveDiscovery(c.hollows.discovery).localCoordinates);
        r.discovery.localCoordinates = true;
        target.discovery.sendCoordinates = true;
        target.discovery.channel = DiscoveryConfig.Channel.COOP;
        var path = dir.resolve("inheritance.json");
        c.save(path);
        var saved = OrbConfig.load(path);
        assertTrue(saved.esp.rules.getFirst().discoveryOverride);
        assertTrue(saved.esp.discovery.sendCoordinates);
        assertTrue(saved.esp.rules.getFirst().discovery.localCoordinates);
        assertEquals(DiscoveryConfig.Channel.GUILD, saved.esp.discovery.channel);
        var restored = saved.hollows.targets.get("PURPLE");
        assertTrue(restored.discoveryOverride);
        assertEquals(DiscoveryConfig.Channel.COOP, restored.discovery.channel);
        restored.discoveryOverride = false;
        assertTrue(restored.effectiveDiscovery(saved.hollows.discovery).localCoordinates);
        assertEquals(DiscoveryConfig.Channel.COOP, restored.discovery.channel);
        Files.writeString(
                path,
                "{\"esp\":{\"rules\":[{\"discovery\":{\"sendCoordinates\":true}}]},\"hollows\":{\"targets\":{\"PURPLE\":{\"discovery\":{\"localCoordinates\":true}}}}}");
        saved = OrbConfig.load(path);
        assertFalse(saved.esp.rules.getFirst().discoveryOverride);
        assertFalse(saved.esp.discovery.sendCoordinates);
        assertTrue(saved.esp.rules.getFirst().discovery.sendCoordinates);
        assertFalse(saved.hollows.targets.get("PURPLE").discoveryOverride);
    }

    // #endif
    @Test
    void queuedMessagesUseCurrentlySelectedInheritedSettings() {
        var state = new DiscoveryMessages();
        var c = new EspConfig();
        var rule = new EspConfig.Rule();
        var sent = new ArrayList<String>();
        var local = new ArrayList<String>();
        c.discovery.sendCoordinates = true;
        c.discovery.localCoordinates = true;
        c.discovery.channel = DiscoveryConfig.Channel.GUILD;
        var key = new DiscoveryMessages.Key(rule, UUID.randomUUID());
        state.observe(
                key, () -> rule.effectiveDiscovery(c.discovery), "Target", () -> true, local::add);
        assertEquals(List.of("Target"), local);
        rule.discoveryOverride = true;
        state.tick(0, sent::add);
        assertTrue(sent.isEmpty());
        rule.discoveryOverride = false;
        state.observe(
                key, () -> rule.effectiveDiscovery(c.discovery), "Target", () -> true, local::add);
        rule.discoveryOverride = true;
        rule.discovery.sendCoordinates = true;
        rule.discovery.channel = DiscoveryConfig.Channel.COOP;
        state.tick(0, sent::add);
        assertEquals(List.of("cc Target"), bare(sent));
        assertEquals(1, local.size());
        state.clear();
        rule.discoveryOverride = false;
        state.observe(
                key, () -> rule.effectiveDiscovery(c.discovery), "Again", () -> true, local::add);
        c.discovery.sendCoordinates = false;
        state.tick(2_000_000_000L, sent::add);
        assertEquals(1, sent.size());
    }

    @Test
    void searchRoutesToModuleOrVisibleChildOverrideAndLabelsRemoveLocalSuffix() {
        var c = new OrbConfig();
        var r = new EspConfig.Rule();
        r.name = "My filter";
        c.esp.rules.add(r);
        var entries = SettingsSearch.entries(c);
        assertTrue(
                entries.stream()
                        .anyMatch(e ->
                                e.section().equals("esp")
                                        && e.rule() == null
                                        && e.key().equals("esp.send_coords")));
        assertEquals(
                BuildEdition.CHEAT,
                entries.stream().anyMatch(e -> e.key().equals("hollows.local_coords")));
        assertFalse(
                entries.stream()
                        .anyMatch(e -> e.rule() == r && e.key().equals("esp.coords_channel")));
        assertTrue(
                SettingsSearch.find(c, "My filter channel").stream()
                        .anyMatch(e -> e.key().equals("esp.discovery_override")));
        assertEquals(
                BuildEdition.CHEAT,
                SettingsSearch.find(c, "Jungle Temple channel").stream()
                        .anyMatch(e -> e.key().endsWith(".discovery_override")));
        r.discoveryOverride = true;
        assertTrue(
                SettingsSearch.entries(c).stream()
                        .anyMatch(e -> e.rule() == r && e.key().equals("esp.coords_channel")));
        assertEquals("发现时在聊天框显示坐标", UiStrings.text(UiLanguage.ZH_CN, "zh_cn", "discovery.local"));
    }

    @Test
    void fishingAndCorpseOldConfigsGainDisabledOutputsWithoutLosingStyles() throws Exception {
        var path = dir.resolve("old-adventure.json");
        Files.writeString(
                path,
                "{\"fishing\":{\"bigAlerts\":false,\"bigColor\":123},\"corpses\":{\"enabled\":true,\"types\":{\"LAPIS\":{\"enabled\":false,\"color\":456}}}}");
        var c = OrbConfig.load(path);
        assertTrue(c.fishing.hotspots);
        assertTrue(c.corpses.enabled);
        assertFalse(c.corpses.discovery.sendCoordinates);
        assertFalse(c.corpses.discovery.localCoordinates);
        assertFalse(c.corpses.types.get("LAPIS").enabled);
        assertEquals(456, c.corpses.types.get("LAPIS").color);
        for (var type : CorpseIdentity.values()) {
            var mark = c.corpses.types.get(type.name());
            assertFalse(mark.discoveryOverride);
            assertNotNull(mark.discovery);
            assertSame(c.corpses.discovery, mark.effectiveDiscovery(c.corpses.discovery));
        }
    }

    @Test
    void corpseTypeOverridesAndFishingOutputsPersistIndependently() throws Exception {
        var c = new OrbConfig();
        c.corpses.discovery.localCoordinates = true;
        c.corpses.discovery.sendCoordinates = true;
        c.corpses.discovery.channel = DiscoveryConfig.Channel.PARTY;
        var lapis = c.corpses.types.get("LAPIS");
        lapis.discoveryOverride = true;
        lapis.discovery.channel = DiscoveryConfig.Channel.COOP;
        assertFalse(lapis.effectiveDiscovery(c.corpses.discovery).sendCoordinates);
        assertFalse(lapis.effectiveDiscovery(c.corpses.discovery).localCoordinates);
        var path = dir.resolve("new-adventure.json");
        c.save(path);
        var saved = OrbConfig.load(path);
        var restored = saved.corpses.types.get("LAPIS");
        assertTrue(restored.discoveryOverride);
        assertEquals(DiscoveryConfig.Channel.COOP, restored.discovery.channel);
        assertTrue(
                saved.corpses
                        .types
                        .get("UMBER")
                        .effectiveDiscovery(saved.corpses.discovery)
                        .localCoordinates);
        restored.discoveryOverride = false;
        assertTrue(restored.effectiveDiscovery(saved.corpses.discovery).sendCoordinates);
        assertEquals(DiscoveryConfig.Channel.COOP, restored.discovery.channel);
    }

    @Test
    void adventureCoordinateSearchFindsGlobalsAndCorpseOverrides() {
        var c = new OrbConfig();
        for (String query : List.of("尸体 自动发送坐标", "corpse local coordinates", "Vanguard channel"))
            assertFalse(SettingsSearch.find(c, query).isEmpty(), query);
        assertTrue(
                SettingsSearch.find(c, "Vanguard channel").stream()
                        .anyMatch(e -> e.key().equals("corpses.type.vanguard.discovery_override")));
        assertFalse(
                SettingsSearch.entries(c).stream()
                        .anyMatch(e -> e.key().equals("corpses.type.vanguard.send_coords")));
        c.corpses.types.get("VANGUARD").discoveryOverride = true;
        assertTrue(
                SettingsSearch.entries(c).stream()
                        .anyMatch(e -> e.key().equals("corpses.type.vanguard.send_coords")));
    }

    @Test
    void localOnlyNeverQueuesNetworkAndOutputsAreIndependentlyDeduplicated() {
        var state = new DiscoveryMessages();
        var config = new DiscoveryConfig();
        config.localCoordinates = true;
        var key = new DiscoveryMessages.Key("filter", UUID.randomUUID());
        var local = new ArrayList<String>();
        var sent = new ArrayList<String>();
        String text = DiscoveryMessages.text("Zombie", -17, 99, 17);
        assertEquals("x: -17, y: 99, z: 17 | (Zombie)", text);
        for (int i = 0; i < 100; i++) state.observe(key, config, text, () -> true, local::add);
        state.tick(0, sent::add);
        assertEquals(List.of(text), local);
        assertTrue(sent.isEmpty());
        config.sendCoordinates = true;
        state.observe(key, config, text, () -> true, local::add);
        state.tick(0, sent::add);
        assertEquals(List.of("pc " + text), bare(sent));
        assertEquals(1, local.size());
        config.channel = DiscoveryConfig.Channel.ALL;
        state.observe(key, config, text, () -> true, local::add);
        state.tick(9_000_000_000L, sent::add);
        assertEquals(1, sent.size());
        state.clear();
        state.observe(key, config, text, () -> true, local::add);
        state.tick(0, sent::add);
        assertEquals(2, local.size());
        assertEquals("ac " + text, bare(sent.getLast()));
    }

    @Test
    void overlappingRulesAndNewUuidsAreSeparateDiscoveriesAndCommandsArePaced() {
        var state = new DiscoveryMessages();
        var c = new DiscoveryConfig();
        c.sendCoordinates = true;
        var sent = new ArrayList<String>();
        var id = UUID.randomUUID();
        state.observe(new DiscoveryMessages.Key("first", id), c, "A", () -> true, s -> fail());
        state.observe(new DiscoveryMessages.Key("second", id), c, "B", () -> true, s -> fail());
        state.observe(
                new DiscoveryMessages.Key("first", UUID.randomUUID()),
                c,
                "C",
                () -> true,
                s -> fail());
        state.tick(0, sent::add);
        state.tick(500_000_000L, sent::add);
        assertEquals(List.of("pc A"), bare(sent));
        state.tick(1_999_999_999L, sent::add);
        assertEquals(1, sent.size());
        state.tick(2_000_000_000L, sent::add);
        state.tick(3_999_999_999L, sent::add);
        assertEquals(2, sent.size());
        state.tick(4_000_000_000L, sent::add);
        assertEquals(List.of("pc A", "pc B", "pc C"), bare(sent));
    }

    @Test
    void pendingInvalidTargetsDisabledOptionsAndWorldResetNeverSend() {
        var state = new DiscoveryMessages();
        var c = new DiscoveryConfig();
        c.sendCoordinates = true;
        var key = new DiscoveryMessages.Key("rule", "entity");
        var valid = new boolean[] {false};
        var sent = new ArrayList<String>();
        state.observe(key, c, "stale", () -> valid[0], s -> fail());
        state.tick(0, sent::add);
        assertTrue(sent.isEmpty());
        valid[0] = true;
        state.observe(key, c, "current", () -> valid[0], s -> fail());
        c.sendCoordinates = false;
        state.tick(0, sent::add);
        assertTrue(sent.isEmpty());
        c.sendCoordinates = true;
        state.observe(key, c, "reset", () -> true, s -> fail());
        state.clear();
        state.tick(0, sent::add);
        assertTrue(sent.isEmpty());
    }

    @Test
    void channelsUseExplicitCommandsAndNamesCannotIntroduceNewLines() {
        String[] commands = {"ac", "pc", "gc", "cc"};
        int i = 0;
        for (var channel : DiscoveryConfig.Channel.values()) {
            var state = new DiscoveryMessages();
            var c = new DiscoveryConfig();
            c.sendCoordinates = true;
            c.channel = channel;
            var sent = new ArrayList<String>();
            state.observe(
                    new DiscoveryMessages.Key("source", "target"),
                    c,
                    "Name · x: -1, y: 0, z: 1",
                    () -> true,
                    s -> fail());
            state.tick(0, sent::add);
            assertTrue(sent.getFirst().startsWith(commands[i++] + " "));
        }
        String text = DiscoveryMessages.text("§aName\n/cc test\r\t", -17, 99, 17);
        assertFalse(text.contains("\n"));
        assertFalse(text.contains("§"));
        assertTrue(
                DiscoveryMessages.text("😀".repeat(180), Integer.MIN_VALUE, 99, Integer.MAX_VALUE)
                                .length()
                        < 250);
    }

    @Test
    void allSevenLimitsKeepRequestedNewestCardsUnscaledIncludingPinned() {
        for (int limit = 1; limit <= 7; limit++) {
            var s = new NotificationStack();
            s.setLimit(limit, 0);
            s.esp("ESP", "Mob × 1", true, 0);
            for (int i = 0; i < 9; i++) s.message("Message " + i, i + 1);
            var frames = s.frames(500_000_000L);
            assertEquals(limit, frames.size());
            assertTrue(frames.getLast().pinned());
            int unscaled = limit >= 6 ? 3 : limit >= 4 ? 2 : 1;
            for (int i = 0; i < frames.size(); i++) {
                int depth = frames.size() - i - 1;
                if (depth < unscaled) assertEquals(1, frames.get(i).scale(), 1e-9);
                else assertTrue(frames.get(i).scale() < 1);
            }
            s.setLimit(1, 600_000_000L);
            assertEquals(1, s.frames(600_000_000L).size());
        }
    }

    @Test
    void parseResendArgValidatesCountAndSeconds() {
        assertEquals(
                new DiscoveryMessages.ResendSpec(false, 3), DiscoveryMessages.parseResendArg("3"));
        assertEquals(
                new DiscoveryMessages.ResendSpec(true, 10),
                DiscoveryMessages.parseResendArg("10s"));
        assertEquals(
                new DiscoveryMessages.ResendSpec(true, 15),
                DiscoveryMessages.parseResendArg(" 15S "));
        assertNull(DiscoveryMessages.parseResendArg("0"));
        assertNull(DiscoveryMessages.parseResendArg("-1"));
        assertNull(DiscoveryMessages.parseResendArg("0s"));
        assertNull(DiscoveryMessages.parseResendArg("abc"));
        assertNull(DiscoveryMessages.parseResendArg(""));
        assertNull(DiscoveryMessages.parseResendArg(null));
        assertNull(DiscoveryMessages.parseResendArg("999"));
    }

    @Test
    void resendSupportsCountAndSecondsForSingleAndGroupDiscoveries() {
        var state = new DiscoveryMessages();
        var party = new DiscoveryConfig();
        party.sendCoordinates = true;
        party.channel = DiscoveryConfig.Channel.PARTY;
        var guild = new DiscoveryConfig();
        guild.sendCoordinates = true;
        guild.channel = DiscoveryConfig.Channel.GUILD;

        var sent = new ArrayList<String>();
        long t0 = 1_000_000_000L;

        // 1) Corpse/Hollows single discovery at t0
        state.observe(
                new DiscoveryMessages.Key("corpse", "c1"),
                party,
                DiscoveryMessages.text("Vanguard", 10, 20, 30),
                () -> true,
                s -> fail());
        state.tick(t0, sent::add);

        // 2) Second single discovery at t0 + 5s
        state.observe(
                new DiscoveryMessages.Key("hollows", "h1"),
                guild,
                DiscoveryMessages.text("Grotto", 40, 50, 60),
                () -> true,
                s -> fail());
        state.tick(t0 + 5_000_000_000L, sent::add);

        // 3) Group ESP discovery (sent after GROUP_WINDOW = 2s)
        long gStart = t0 + 10_000_000_000L;
        state.observeGroup(
                new DiscoveryMessages.Key("esp1", "e1"),
                () -> party,
                "Rare Mob",
                70,
                80,
                90,
                12.0,
                () -> true,
                s -> fail(),
                (label, count) -> label + " x" + count,
                gStart);
        state.tick(gStart + DiscoveryMessages.GROUP_WINDOW, sent::add);

        assertEquals(3, sent.size());
        var originals = new ArrayList<>(sent);
        sent.clear();

        // Resend by count (last 2 -> hollows h1 then esp1 group, chronological)
        long r1 = t0 + 15_000_000_000L;
        assertEquals(2, state.resend(DiscoveryMessages.parseResendArg("2"), r1));
        state.tick(r1, sent::add);
        assertEquals(1, sent.size());
        // Must respect SEND_INTERVAL = 2s
        state.tick(r1 + DiscoveryMessages.SEND_INTERVAL - 1, sent::add);
        assertEquals(1, sent.size());
        state.tick(r1 + DiscoveryMessages.SEND_INTERVAL, sent::add);
        assertEquals(2, sent.size());
        assertEquals(bare(originals.get(1)), bare(sent.get(0)));
        assertEquals(bare(originals.get(2)), bare(sent.get(1)));
        // Ensure random suffix is valid format (bare() asserts [a-z]{5})

        // Resend by seconds (last 10s from t0 + 15s includes t0+5s and t0+12s, excludes t0)
        sent.clear();
        long r2 = t0 + 15_000_000_000L;
        assertEquals(2, state.resend(DiscoveryMessages.parseResendArg("10s"), r2));
        // Repeated resend must not grow history beyond the original 3 entries
        assertEquals(3, state.resend(DiscoveryMessages.parseResendArg("10"), r2));
    }
}

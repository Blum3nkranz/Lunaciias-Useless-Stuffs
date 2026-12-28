package dev.sanctuaryorbs.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class SeleneTelemetryTest {
    @Test
    void sessionIdIsStableUuid() {
        String first = SeleneTelemetry.sessionId();
        String second = SeleneTelemetry.sessionId();
        assertEquals(first, second);
        assertEquals(first, UUID.fromString(first).toString());
    }

    @Test
    void mirrorHostMatchesOnlyRepoLunaciiaTop() {
        assertTrue(SeleneTelemetry.isMirrorHost("https://repo.lunaciia.top/market/lowestbins.json.gz"));
        assertTrue(SeleneTelemetry.isMirrorHost("https://REPO.LUNACIIA.TOP/updates/releases.json"));
        assertFalse(SeleneTelemetry.isMirrorHost("https://api.hypixel.net/v2/skyblock/bazaar"));
        assertFalse(SeleneTelemetry.isMirrorHost("https://hysky.de/api/auctions/lowestbins"));
        assertFalse(SeleneTelemetry.isMirrorHost("https://api.github.com/repos/Blum3nkranz/Selene/releases"));
        assertFalse(SeleneTelemetry.isMirrorHost("https://repo.lunaciia.top.evil.example/market/x"));
        assertFalse(SeleneTelemetry.isMirrorHost("not a valid url"));
        assertFalse(SeleneTelemetry.isMirrorHost(null));
        assertFalse(SeleneTelemetry.isMirrorHost(""));
    }

    @Test
    void mirrorSessionHeaderRespectsHost() {
        assertNotNull(
                SeleneTelemetry.mirrorSessionHeader("https://repo.lunaciia.top/market/bazaar.json.gz"));
        assertNull(SeleneTelemetry.mirrorSessionHeader("https://api.hypixel.net/v2/skyblock/bazaar"));
    }

    @Test
    void buildsValidPingAndLeavePayloads() {
        String pingJson =
                SeleneTelemetry.buildPingPayload(
                        "sess-12345678",
                        "Steve_\"Test\"",
                        "00000000-0000-4000-8000-000000000001",
                        "1.1.1+26.3",
                        "26.3",
                        true);
        var ping = JsonParser.parseString(pingJson).getAsJsonObject();
        assertEquals("sess-12345678", ping.get("sessionId").getAsString());
        assertEquals("Steve_\"Test\"", ping.get("playerName").getAsString());
        assertEquals("00000000-0000-4000-8000-000000000001", ping.get("playerUuid").getAsString());
        assertEquals("1.1.1+26.3", ping.get("modVersion").getAsString());
        assertEquals("26.3", ping.get("mcVersion").getAsString());
        assertTrue(ping.get("onSkyblock").getAsBoolean());

        String emptyPingJson = SeleneTelemetry.buildPingPayload(null, null, null, null, null, false);
        var emptyPing = JsonParser.parseString(emptyPingJson).getAsJsonObject();
        assertEquals("", emptyPing.get("sessionId").getAsString());
        assertEquals("", emptyPing.get("playerName").getAsString());
        assertFalse(emptyPing.get("onSkyblock").getAsBoolean());

        String leaveJson = SeleneTelemetry.buildLeavePayload("sess-12345678");
        var leave = JsonParser.parseString(leaveJson).getAsJsonObject();
        assertEquals("sess-12345678", leave.get("sessionId").getAsString());
    }

    @Test
    void shouldSendPingChecksTimeAndInFlight() {
        assertTrue(SeleneTelemetry.shouldSendPing(1000L, 0L, false));
        assertTrue(SeleneTelemetry.shouldSendPing(1000L, 1000L, false));
        assertFalse(SeleneTelemetry.shouldSendPing(999L, 1000L, false));
        assertFalse(SeleneTelemetry.shouldSendPing(5000L, 1000L, true));
    }

    @Test
    void legacyConfigDefaultsTelemetryEnabledToTrue(@TempDir Path tempDir) throws Exception {
        Path cfg = tempDir.resolve("sanctuary-orbs.json");
        Files.writeString(cfg, "{\"checkUpdates\":false}");
        OrbConfig loaded = OrbConfig.load(cfg);
        assertFalse(loaded.checkUpdates);
        assertTrue(loaded.telemetryEnabled);
    }
}

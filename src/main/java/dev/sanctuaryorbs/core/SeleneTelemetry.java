package dev.sanctuaryorbs.core;

import com.google.gson.JsonObject;
import dev.sanctuaryorbs.OrbHudClient;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reports anonymous session ID, player identity, and version heartbeats to the self-hosted Selene
 * statistics endpoint so concurrent online counts and daily active users can be measured accurately.
 */
public final class SeleneTelemetry {
    private static final Logger LOGGER = LoggerFactory.getLogger("selene-telemetry");
    private static final String MIRROR_HOST = "repo.lunaciia.top";
    public static final String PING_URL = "https://" + MIRROR_HOST + "/selene/ping";
    public static final String LEAVE_URL = "https://" + MIRROR_HOST + "/selene/leave";

    static final long HEARTBEAT_INTERVAL_MS = 120_000L;
    static final long RETRY_BACKOFF_MS = 60_000L;
    private static final long JOIN_COOLDOWN_MS = 15_000L;
    private static final long JOIN_DELAY_MS = 3_000L;

    private static final String SESSION_ID = UUID.randomUUID().toString();
    private static final AtomicBoolean IN_FLIGHT = new AtomicBoolean();
    private static volatile long nextPingAt;
    private static volatile long lastAttemptAt;
    private static volatile boolean sentAny;

    private SeleneTelemetry() {}

    public static String sessionId() {
        return SESSION_ID;
    }

    public static boolean isMirrorHost(String url) {
        if (url == null || url.isBlank()) return false;
        try {
            String host = URI.create(url).getHost();
            return host != null && host.equalsIgnoreCase(MIRROR_HOST);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    public static String mirrorSessionHeader(String url) {
        if (!isMirrorHost(url)) return null;
        if (OrbHudClient.config != null && !OrbHudClient.config.telemetryEnabled) return null;
        return SESSION_ID;
    }

    static boolean shouldSendPing(long nowMs, long nextPingAtMs, boolean inFlight) {
        return !inFlight && nowMs >= nextPingAtMs;
    }

    static String buildPingPayload(
            String sessionId,
            String playerName,
            String playerUuid,
            String modVersion,
            String mcVersion,
            boolean onSkyblock) {
        var obj = new JsonObject();
        obj.addProperty("sessionId", sessionId == null ? "" : sessionId);
        obj.addProperty("playerName", playerName == null ? "" : playerName);
        obj.addProperty("playerUuid", playerUuid == null ? "" : playerUuid);
        obj.addProperty("modVersion", modVersion == null ? "" : modVersion);
        obj.addProperty("mcVersion", mcVersion == null ? "" : mcVersion);
        obj.addProperty("onSkyblock", onSkyblock);
        return obj.toString();
    }

    static String buildLeavePayload(String sessionId) {
        var obj = new JsonObject();
        obj.addProperty("sessionId", sessionId == null ? "" : sessionId);
        return obj.toString();
    }

    public static void onJoin() {
        if (OrbHudClient.config == null || !OrbHudClient.config.telemetryEnabled) return;
        long now = System.currentTimeMillis();
        long earliest = lastAttemptAt > 0L ? lastAttemptAt + JOIN_COOLDOWN_MS : now;
        long target = Math.max(earliest, now + JOIN_DELAY_MS);
        long cur = nextPingAt;
        if (cur == 0L || target < cur) {
            nextPingAt = target;
        }
    }

    public static void tick(Minecraft client) {
        if (client == null) return;
        if (OrbHudClient.config == null || !OrbHudClient.config.telemetryEnabled) {
            if (sentAny) {
                sentAny = false;
                sendLeaveAsync();
            }
            return;
        }
        long now = System.currentTimeMillis();
        if (!shouldSendPing(now, nextPingAt, IN_FLIGHT.get())) return;
        if (!IN_FLIGHT.compareAndSet(false, true)) return;

        lastAttemptAt = now;
        nextPingAt = now + RETRY_BACKOFF_MS;

        var user = client.getUser();
        String playerName = user != null && user.getName() != null ? user.getName() : "";
        String playerUuid =
                user != null && user.getProfileId() != null ? user.getProfileId().toString() : "";
        String modVersion = ModHttp.modVersion();
        String mcVersion = "26.3";
        boolean onSkyblock = OrbHudClient.onSkyblock();

        String payload =
                buildPingPayload(
                        SESSION_ID, playerName, playerUuid, modVersion, mcVersion, onSkyblock);
        HttpRequest req =
                HttpRequest.newBuilder(URI.create(PING_URL))
                        .timeout(Duration.ofSeconds(5))
                        .header("Content-Type", "application/json")
                        .header("User-Agent", ModHttp.userAgent("Selene-Telemetry"))
                        .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                        .build();

        try {
            ModHttp.client()
                    .sendAsync(req, HttpResponse.BodyHandlers.discarding())
                    .whenComplete((resp, err) -> {
                        try {
                            if (err == null
                                    && resp != null
                                    && resp.statusCode() >= 200
                                    && resp.statusCode() < 300) {
                                sentAny = true;
                                nextPingAt = System.currentTimeMillis() + HEARTBEAT_INTERVAL_MS;
                            } else {
                                nextPingAt = System.currentTimeMillis() + RETRY_BACKOFF_MS;
                                LOGGER.debug(
                                        "Telemetry ping failed: status={} err={}",
                                        resp == null ? "none" : resp.statusCode(),
                                        err == null ? "none" : err.toString());
                            }
                        } finally {
                            IN_FLIGHT.set(false);
                        }
                    });
        } catch (Throwable t) {
            IN_FLIGHT.set(false);
            nextPingAt = System.currentTimeMillis() + RETRY_BACKOFF_MS;
            LOGGER.debug("Telemetry ping skipped: {}", t.toString());
        }
    }

    public static void shutdown() {
        if (!sentAny) return;
        sentAny = false;
        try {
            HttpRequest req = buildLeaveRequest(Duration.ofMillis(1500));
            ModHttp.client().send(req, HttpResponse.BodyHandlers.discarding());
        } catch (Throwable t) {
            LOGGER.debug("Telemetry leave skipped: {}", t.toString());
        }
    }

    private static void sendLeaveAsync() {
        try {
            HttpRequest req = buildLeaveRequest(Duration.ofSeconds(3));
            ModHttp.client()
                    .sendAsync(req, HttpResponse.BodyHandlers.discarding())
                    .whenComplete((resp, err) -> {
                        if (err != null) {
                            LOGGER.debug("Telemetry leave failed: {}", err.toString());
                        }
                    });
        } catch (Throwable t) {
            LOGGER.debug("Telemetry leave skipped: {}", t.toString());
        }
    }

    private static HttpRequest buildLeaveRequest(Duration timeout) {
        return HttpRequest.newBuilder(URI.create(LEAVE_URL))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("User-Agent", ModHttp.userAgent("Selene-Telemetry"))
                .POST(
                        HttpRequest.BodyPublishers.ofString(
                                buildLeavePayload(SESSION_ID), StandardCharsets.UTF_8))
                .build();
    }
}

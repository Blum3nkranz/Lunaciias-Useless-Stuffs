package dev.sanctuaryorbs.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.ui.UiText;

/**
 * Odin / NoammAddons-style GitHub Releases update checker for LUS. Pure comparison & JSON parsing
 * helpers are client-independent for JUnit testing.
 */
public final class UpdateChecker {
    private static final Logger LOGGER = LoggerFactory.getLogger("lus-updates");
    public static final String REPO = "Blum3nkranz/Lunaciias-Useless-Stuffs";
    public static final String API_URL =
            "https://api.github.com/repos/" + REPO + "/releases?per_page=10";
    public static final String ECS_URL = "https://repo.lunaciia.top/updates/releases.json";
    public static final String LATEST_URL = "https://github.com/" + REPO + "/releases/latest";
    public static final String RELEASES_URL = "https://github.com/" + REPO + "/releases";

    private static final Pattern ASSET_VERSION =
            Pattern.compile("(?i)-(\\d+(?:\\.\\d+)+)(?:-(?:cheat|legit))?\\+");
    private static final Pattern LEADING_NUMBERS = Pattern.compile("^(\\d+(?:\\.\\d+)*)");
    private static final Pattern MC_TAGGED_JAR =
            Pattern.compile("(?i)\\+([0-9]+(?:\\.[0-9]+)*)\\.jar$");

    private static final HttpClient HTTP =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
    private static final HttpClient NO_REDIRECT_HTTP =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    private static volatile UpdateInfo availableUpdate;
    private static volatile boolean announced;
    private static volatile long pendingAnnounceAt;

    public record UpdateInfo(
            String currentVersion,
            String latestVersion,
            String tagName,
            String title,
            String releaseUrl,
            String directJarUrl,
            String summary) {}

    private UpdateChecker() {}

    static String extractMcVersion(String version) {
        if (version == null) return "";
        int plus = version.indexOf('+');
        if (plus < 0 || plus + 1 >= version.length()) return "";
        return version.substring(plus + 1).strip();
    }

    static String extractEdition(String version) {
        if (version != null) {
            String lower = version.toLowerCase(Locale.ROOT);
            if (lower.contains("-cheat")) return "cheat";
            if (lower.contains("-legit")) return "legit";
        }
        return BuildEdition.CHEAT ? "cheat" : "legit";
    }

    static int[] parseVersionNumbers(String raw) {
        if (raw == null) return new int[0];
        String s = raw.strip();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        int plus = s.indexOf('+');
        if (plus >= 0) s = s.substring(0, plus);
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        Matcher m = LEADING_NUMBERS.matcher(s.strip());
        if (!m.find()) return new int[0];
        String[] parts = m.group(1).split("\\.");
        var nums = new ArrayList<Integer>(parts.length);
        for (String part : parts) {
            try {
                nums.add(Integer.parseInt(part));
            } catch (NumberFormatException ignored) {
                break;
            }
        }
        return nums.stream().mapToInt(Integer::intValue).toArray();
    }

    static int compareVersions(String a, String b) {
        int[] pa = parseVersionNumbers(a);
        int[] pb = parseVersionNumbers(b);
        int max = Math.max(pa.length, pb.length);
        for (int i = 0; i < max; i++) {
            int va = i < pa.length ? pa[i] : 0;
            int vb = i < pb.length ? pb[i] : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    static String extractAssetVersion(String filename) {
        if (filename == null) return "";
        Matcher m = ASSET_VERSION.matcher(filename);
        return m.find() ? m.group(1) : "";
    }

    static String firstSummaryLine(String body) {
        if (body == null || body.isBlank()) return "";
        for (String line : body.split("\\R")) {
            String trimmed = line.strip();
            if (trimmed.isEmpty()) continue;
            trimmed = trimmed.replaceAll("^[#*\\->\\s]+", "").strip();
            if (trimmed.isEmpty()) continue;
            return trimmed.length() > 120 ? trimmed.substring(0, 117) + "..." : trimmed;
        }
        return "";
    }

    public static UpdateInfo findUpdate(String jsonBody, String currentVersion) {
        if (jsonBody == null || jsonBody.isBlank()) return null;
        JsonElement root;
        try {
            root = JsonParser.parseString(jsonBody);
        } catch (Exception e) {
            return null;
        }
        if (!root.isJsonArray()) return null;
        JsonArray releases = root.getAsJsonArray();
        String mcVer = extractMcVersion(currentVersion);
        String edition = extractEdition(currentVersion);

        UpdateInfo best = null;
        for (JsonElement elem : releases) {
            if (!elem.isJsonObject()) continue;
            JsonObject obj = elem.getAsJsonObject();
            if (boolField(obj, "draft") || boolField(obj, "prerelease")) continue;

            String tag = strField(obj, "tag_name");
            String title = strField(obj, "name");
            String htmlUrl = strField(obj, "html_url");
            if (htmlUrl.isEmpty()) htmlUrl = RELEASES_URL;
            String body = strField(obj, "body");

            boolean hasMcTaggedJar = false;
            String exactAssetName = "";
            String exactAssetUrl = "";
            String fallbackAssetName = "";
            String fallbackAssetUrl = "";

            if (obj.has("assets") && obj.get("assets").isJsonArray()) {
                for (JsonElement ae : obj.getAsJsonArray("assets")) {
                    if (!ae.isJsonObject()) continue;
                    JsonObject asset = ae.getAsJsonObject();
                    String name = strField(asset, "name");
                    String url = strField(asset, "browser_download_url");
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (!lower.endsWith(".jar")) continue;
                    if (MC_TAGGED_JAR.matcher(name).find()) {
                        hasMcTaggedJar = true;
                    }
                    if (!mcVer.isEmpty()
                            && lower.endsWith("+" + mcVer.toLowerCase(Locale.ROOT) + ".jar")) {
                        if (lower.contains("-" + edition + "+")) {
                            exactAssetName = name;
                            exactAssetUrl = url;
                        } else if (fallbackAssetUrl.isEmpty()) {
                            fallbackAssetName = name;
                            fallbackAssetUrl = url;
                        }
                    }
                }
            }

            String matchedName = !exactAssetName.isEmpty() ? exactAssetName : fallbackAssetName;
            String matchedUrl = !exactAssetUrl.isEmpty() ? exactAssetUrl : fallbackAssetUrl;

            // Skip releases that contain MC-tagged JARs exclusively for other Minecraft versions.
            if (!mcVer.isEmpty() && hasMcTaggedJar && matchedUrl.isEmpty()) {
                continue;
            }

            String candidateVersion = extractAssetVersion(matchedName);
            if (candidateVersion.isEmpty()) candidateVersion = tag;
            if (compareVersions(candidateVersion, currentVersion) <= 0) continue;

            if (best == null || compareVersions(candidateVersion, best.latestVersion()) > 0) {
                String cleanLatest =
                        candidateVersion.startsWith("v") || candidateVersion.startsWith("V")
                                ? candidateVersion.substring(1)
                                : candidateVersion;
                best =
                        new UpdateInfo(
                                currentVersion,
                                cleanLatest,
                                tag,
                                title.isEmpty() ? tag : title,
                                htmlUrl,
                                matchedUrl,
                                firstSummaryLine(body));
            }
        }
        return best;
    }

    private static boolean boolField(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsBoolean();
    }

    private static String strField(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull() && obj.get(key).isJsonPrimitive()
                ? obj.get(key).getAsString()
                : "";
    }

    static String currentModVersion() {
        return FabricLoader.getInstance()
                .getModContainer("sanctuary_orbs")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("1.0.3");
    }

    static UpdateInfo findUpdateFromRedirect(String locationHeader, String currentVersion) {
        if (locationHeader == null || locationHeader.isBlank()) return null;
        int marker = locationHeader.lastIndexOf("/releases/tag/");
        if (marker < 0) return null;
        String tag = locationHeader.substring(marker + "/releases/tag/".length()).strip();
        int q = tag.indexOf('?');
        if (q >= 0) tag = tag.substring(0, q);
        if (tag.isEmpty()) return null;
        if (compareVersions(tag, currentVersion) <= 0) return null;
        String cleanLatest = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
        int dash = cleanLatest.indexOf('-');
        if (dash >= 0) cleanLatest = cleanLatest.substring(0, dash);
        return new UpdateInfo(currentVersion, cleanLatest, tag, tag, locationHeader, "", "");
    }

    private static UpdateInfo fetchJsonEndpoint(String url, String currentVersion)
            throws Exception {
        HttpRequest req =
                HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(5))
                        .header("Accept", "application/vnd.github+json, application/json")
                        .header("User-Agent", "LUS-UpdateChecker")
                        .GET()
                        .build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException(url + " returned HTTP " + resp.statusCode());
        }
        return findUpdate(resp.body(), currentVersion);
    }

    private static UpdateInfo fetchRedirectFallback(String currentVersion) throws Exception {
        HttpRequest req =
                HttpRequest.newBuilder(URI.create(LATEST_URL))
                        .timeout(Duration.ofSeconds(5))
                        .header("User-Agent", "LUS-UpdateChecker")
                        .GET()
                        .build();
        HttpResponse<Void> resp =
                NO_REDIRECT_HTTP.send(req, HttpResponse.BodyHandlers.discarding());
        if (resp.statusCode() < 300 || resp.statusCode() >= 400) {
            throw new IllegalStateException(LATEST_URL + " returned HTTP " + resp.statusCode());
        }
        String location = resp.headers().firstValue("Location").orElse("");
        return findUpdateFromRedirect(location, currentVersion);
    }

    private static UpdateInfo fetchLatest(String currentVersion) throws Exception {
        Exception lastError;
        try {
            return fetchJsonEndpoint(API_URL, currentVersion);
        } catch (Exception e) {
            lastError = e;
            LOGGER.debug("GitHub API update check failed, falling back to ECS: {}", e.toString());
        }
        try {
            return fetchJsonEndpoint(ECS_URL, currentVersion);
        } catch (Exception e) {
            lastError = e;
            LOGGER.debug(
                    "ECS update check failed, falling back to releases/latest redirect: {}",
                    e.toString());
        }
        try {
            return fetchRedirectFallback(currentVersion);
        } catch (Exception e) {
            lastError = e;
            LOGGER.debug("Redirect fallback update check failed: {}", e.toString());
        }
        throw lastError;
    }

    public static void startAsyncCheck() {
        if (OrbHudClient.config == null || !OrbHudClient.config.checkUpdates) return;
        String current = currentModVersion();
        CompletableFuture.runAsync(() -> {
            try {
                availableUpdate = fetchLatest(current);
            } catch (Throwable t) {
                LOGGER.debug("Update check skipped: {}", t.toString());
            }
        });
    }

    public static void onJoin() {
        if (!announced) {
            pendingAnnounceAt = System.currentTimeMillis() + 3000L;
        }
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (announced || OrbHudClient.config == null || !OrbHudClient.config.checkUpdates) return;
        UpdateInfo info = availableUpdate;
        if (info == null || mc == null || mc.player == null) return;
        long at = pendingAnnounceAt;
        if (at <= 0 || System.currentTimeMillis() < at) return;
        announced = true;
        pendingAnnounceAt = 0;
        sendUpdateChat(info);
        NotificationHud.message(
                "clickgui", UiText.of("updates.toast", info.latestVersion()).getString());
    }

    public static void checkNow() {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        mc.player.sendSystemMessage(UiText.of("updates.checking"));
        String current = currentModVersion();
        CompletableFuture.runAsync(() -> {
            UpdateInfo info;
            try {
                info = fetchLatest(current);
            } catch (Throwable t) {
                LOGGER.debug("Manual update check failed: {}", t.toString());
                mc.execute(() -> {
                    if (mc.player != null) mc.player.sendSystemMessage(UiText.of("updates.failed"));
                });
                return;
            }
            mc.execute(() -> {
                if (mc.player == null) return;
                if (info != null) {
                    availableUpdate = info;
                    announced = true;
                    sendUpdateChat(info);
                } else {
                    mc.player.sendSystemMessage(UiText.of("updates.up_to_date", current));
                }
            });
        });
    }

    private static void sendUpdateChat(UpdateInfo info) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Component divider = Component.literal("§8§m----------------------------------------");
        mc.player.sendSystemMessage(divider);
        mc.player.sendSystemMessage(
                UiText.of("updates.available", info.currentVersion(), info.latestVersion()));
        if (!info.summary().isEmpty()) {
            mc.player.sendSystemMessage(Component.literal("§7" + info.summary()));
        }

        var releaseBtn =
                UiText.of("updates.open_release")
                        .copy()
                        .withStyle(s ->
                                s.withClickEvent(
                                                new ClickEvent.OpenUrl(
                                                        URI.create(info.releaseUrl())))
                                        .withHoverEvent(
                                                new HoverEvent.ShowText(
                                                        UiText.of("updates.open_release.hover"))));
        var actions = Component.empty().append(releaseBtn);
        if (!info.directJarUrl().isEmpty()) {
            String fileName =
                    info.directJarUrl().substring(info.directJarUrl().lastIndexOf('/') + 1);
            var jarBtn =
                    UiText.of("updates.download_jar")
                            .copy()
                            .withStyle(s ->
                                    s.withClickEvent(
                                                    new ClickEvent.OpenUrl(
                                                            URI.create(info.directJarUrl())))
                                            .withHoverEvent(
                                                    new HoverEvent.ShowText(
                                                            UiText.of(
                                                                    "updates.download_jar.hover",
                                                                    fileName))));
            actions.append(Component.literal("  ")).append(jarBtn);
        }
        mc.player.sendSystemMessage(actions);
        mc.player.sendSystemMessage(divider);
    }
}

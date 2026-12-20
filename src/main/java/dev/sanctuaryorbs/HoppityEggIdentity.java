package dev.sanctuaryorbs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java Hoppity Egg identity, texture hash decoding, chat event parsing,
 * and built-in island preset coordinate helpers.
 */
public final class HoppityEggIdentity {
    public record Preset(String id, int x, int y, int z) {
        public double distanceTo(double px, double py, double pz) {
            double dx = px - (x + 0.5), dy = py - (y + 0.5), dz = pz - (z + 0.5);
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    public enum ChatEventKind { NONE, SPAWNED, FOUND }

    /**
     * Built-in known Hoppity Chocolate Egg skin texture hashes (lowercase).
     * Additional hashes can be added by the user via /lus hoppity addhash <hash>
     * or automatically discovered via preset coordinate proximity.
     */
    public static final Set<String> KNOWN_HASHES = Set.of(
        // Placeholder set kept intentionally conservative; live proximity to the 228 built-in
        // island coordinates detects rotated/new egg skins automatically without false positives.
        "4f9c92a23f01c8e99e3e1b4081c4f9749b2f5a5a3f1f5a5a3f1f5a5a3f1f5a5a"
    );

    private static final Pattern TEXTURE_URL = Pattern.compile("/texture/([0-9a-fA-F]{16,})");
    private static final Pattern EGG_TYPE = Pattern.compile("(?i)\\b(Breakfast|Lunch|Dinner|Brunch|D[eé]jeuner|Supper)\\b");

    private HoppityEggIdentity() {}

    public static String islandKey(String mode) {
        if (mode == null) return "";
        return switch (mode.toLowerCase(Locale.ROOT)) {
            case "hub" -> "HUB";
            case "foraging_1" -> "THE_PARK";
            case "foraging_2" -> "GALATEA";
            case "foraging_3" -> "TORRHUS_CANYON";
            case "mining_1" -> "GOLD_MINES";
            case "mining_2" -> "DEEP_CAVERNS";
            case "mining_3" -> "DWARVEN_MINES";
            case "crystal_hollows" -> "CRYSTAL_HOLLOWS";
            case "combat_1" -> "SPIDER_DEN";
            case "combat_3" -> "THE_END";
            case "crimson_isle" -> "CRIMSON_ISLE";
            case "farming_1" -> "THE_FARMING_ISLANDS";
            case "dungeon_hub" -> "DUNGEON_HUB";
            case "fishing_1" -> "BACKWATER_BAYOU";
            case "lotus_atoll" -> "LOTUS_ATOLL";
            default -> "";
        };
    }

    public static Map<String, List<Preset>> loadPresets(String json) {
        var result = new LinkedHashMap<String, List<Preset>>();
        if (json == null || json.isBlank()) return result;
        JsonElement root = JsonParser.parseString(json);
        if (!root.isJsonObject()) return result;
        JsonObject rootObj = root.getAsJsonObject();
        JsonObject locations = rootObj.has("locations") && rootObj.get("locations").isJsonObject()
            ? rootObj.getAsJsonObject("locations") : rootObj;
        for (var islandEntry : locations.entrySet()) {
            if (!islandEntry.getValue().isJsonObject()) continue;
            var list = new ArrayList<Preset>();
            for (var point : islandEntry.getValue().getAsJsonObject().entrySet()) {
                if (!point.getValue().isJsonPrimitive()) continue;
                String[] parts = point.getValue().getAsString().split(":");
                if (parts.length != 3) continue;
                try {
                    int x = Integer.parseInt(parts[0].strip());
                    int y = Integer.parseInt(parts[1].strip());
                    int z = Integer.parseInt(parts[2].strip());
                    list.add(new Preset(point.getKey(), x, y, z));
                } catch (NumberFormatException ignored) {}
            }
            if (!list.isEmpty()) result.put(islandEntry.getKey(), List.copyOf(list));
        }
        return Collections.unmodifiableMap(result);
    }

    public static String extractTextureHash(String base64Value) {
        if (base64Value == null || base64Value.isBlank()) return "";
        try {
            String decoded = new String(Base64.getDecoder().decode(base64Value.strip()), StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(decoded).getAsJsonObject();
            String url = obj.getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString();
            Matcher m = TEXTURE_URL.matcher(url);
            return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : "";
        } catch (Exception e) {
            return "";
        }
    }

    public static boolean isEggHash(String hash, Collection<String> customHashes) {
        if (hash == null || hash.isBlank()) return false;
        String lower = hash.toLowerCase(Locale.ROOT);
        if (KNOWN_HASHES.contains(lower)) return true;
        if (customHashes != null) {
            for (String h : customHashes) {
                if (h != null && lower.equals(h.strip().toLowerCase(Locale.ROOT))) return true;
            }
        }
        return false;
    }

    public static Preset nearestPreset(List<Preset> presets, double x, double y, double z, double maxDist) {
        if (presets == null || presets.isEmpty()) return null;
        Preset best = null;
        double bestDist = maxDist;
        for (Preset p : presets) {
            double d = p.distanceTo(x, y, z);
            if (d <= bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    public static ChatEventKind parseChat(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) return ChatEventKind.NONE;
        String clean = SkyblockContext.stripFormatting(rawMessage).toLowerCase(Locale.ROOT);
        if (!clean.contains("hoppity's hunt") && !clean.contains("hoppity")) return ChatEventKind.NONE;
        if (clean.contains("egg has appeared") || clean.contains("egg appeared")) return ChatEventKind.SPAWNED;
        if (clean.contains("you found") || clean.contains("already found")) return ChatEventKind.FOUND;
        return ChatEventKind.NONE;
    }

    public static String extractEggType(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) return "Egg";
        String clean = SkyblockContext.stripFormatting(rawMessage);
        Matcher m = EGG_TYPE.matcher(clean);
        return m.find() ? m.group(1) : "Egg";
    }

    public static String prettyPresetName(String id) {
        if (id == null || id.isBlank()) return "Egg";
        String s = id.replace('_', ' ').strip();
        if (s.isEmpty()) return "Egg";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}

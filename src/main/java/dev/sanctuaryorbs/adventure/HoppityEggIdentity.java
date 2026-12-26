package dev.sanctuaryorbs.adventure;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.esp.EspCondition;

/**
 * Pure Java Hoppity Egg identity, texture hash decoding, chat event parsing, and built-in island
 * preset coordinate helpers.
 */
public final class HoppityEggIdentity {
    public record Preset(String id, int x, int y, int z) {
        public double distanceTo(double px, double py, double pz) {
            double dx = px - (x + 0.5), dy = py - (y + 0.5), dz = pz - (z + 0.5);
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    public enum ChatEventKind {
        NONE,
        SPAWNED,
        FOUND
    }

    /**
     * Built-in known Hoppity Chocolate Egg skin texture hashes (lowercase). Additional hashes can
     * be added by the user via /lus hoppity addhash <hash> or automatically discovered via preset
     * coordinate proximity.
     */
    public static final Set<String> KNOWN_HASHES =
            Set.of(
                    // Live-verified Hypixel SkyBlock Hoppity Chocolate Egg skin texture hash.
                    "7ae6d2d31d8167bcaf95293b68a4acd872d66e751db5a34f2cbc6766a0356d0a");

    /** Verified SkyBlock Power Orb skull texture hashes that must never be mistaken for eggs. */
    public static final Set<String> EXCLUDED_HASHES =
            Set.of(
                    "c94d0a068ea50a9de2cef23a92bca4b3678d12ca8a1815d13beac94dfd557125", // Radiant
                                                                                        // Power Orb
                    "82ada1c7fcc8cf35defeb944a4f8ffa9a9d260560fc7f5f5826de8085435967c", // Mana Flux
                                                                                        // Power Orb
                    "20de5e8974940375934d32f71c91ad2d5728d38e51647dcc8f39206c099a54c2", // Overflux
                                                                                        // Power Orb
                    "83ed4ce23933e66e04df16070644f7599eeb55307f7eafe8d92f40fb3520863c" // Plasmaflux
                                                                                       // Power Orb
                    );

    private static final Pattern TEXTURE_URL = Pattern.compile("/texture/([0-9a-fA-F]{16,})");
    private static final Pattern EGG_TYPE =
            Pattern.compile("(?i)\\b(Breakfast|Lunch|Dinner|Brunch|D[eé]jeuner|Supper)\\b");
    private static final Pattern EXCLUDED_NAMEPLATE =
            Pattern.compile(
                    "(?i)^(?:radiant|mana\\s*flux|overflux|plasmaflux|warning\\s*flare|alert\\s*flare|sos\\s*flare)\\b");
    private static final Pattern LEVEL_PREFIX = Pattern.compile("(?i)^\\[lvl?\\s*\\d+]");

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
        JsonObject locations =
                rootObj.has("locations") && rootObj.get("locations").isJsonObject()
                        ? rootObj.getAsJsonObject("locations")
                        : rootObj;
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
                } catch (NumberFormatException ignored) {
                }
            }
            if (!list.isEmpty()) result.put(islandEntry.getKey(), List.copyOf(list));
        }
        return Collections.unmodifiableMap(result);
    }

    public static String extractTextureHash(String base64Value) {
        if (base64Value == null || base64Value.isBlank()) return "";
        try {
            String decoded =
                    new String(
                            Base64.getDecoder().decode(base64Value.strip()),
                            StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(decoded).getAsJsonObject();
            String url =
                    obj.getAsJsonObject("textures")
                            .getAsJsonObject("SKIN")
                            .get("url")
                            .getAsString();
            Matcher m = TEXTURE_URL.matcher(url);
            return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : "";
        } catch (Exception e) {
            return "";
        }
    }

    public static boolean isEggHash(String hash, Collection<String> customHashes) {
        if (hash == null || hash.isBlank()) return false;
        String lower = hash.toLowerCase(Locale.ROOT);
        if (EXCLUDED_HASHES.contains(lower)) return false;
        if (KNOWN_HASHES.contains(lower)) return true;
        if (customHashes != null) {
            for (String h : customHashes) {
                if (h != null && lower.equals(h.strip().toLowerCase(Locale.ROOT))) return true;
            }
        }
        return false;
    }

    public static double armorStandHeadY(double feetY, boolean small) {
        return feetY + (small ? 0.75 : 1.65);
    }

    public static boolean isExcludedHash(String hash) {
        return hash != null
                && !hash.isBlank()
                && EXCLUDED_HASHES.contains(hash.strip().toLowerCase(Locale.ROOT));
    }

    public static boolean isExcludedNameplate(String rawText) {
        if (rawText == null || rawText.isBlank()) return false;
        String clean = SkyblockContext.stripFormatting(rawText).strip();
        if (clean.isEmpty()) return false;
        if (clean.indexOf('❤') >= 0 || clean.indexOf('♥') >= 0) return true;
        if (EXCLUDED_NAMEPLATE.matcher(clean).find()) return true;
        if (LEVEL_PREFIX.matcher(clean).find()) return true;
        return CustomEsp.isPlayerPetLabel(EspCondition.normalizeName(clean));
    }

    public static Preset nearestPreset(
            List<Preset> presets, double x, double y, double z, double maxDist) {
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
        if (!clean.contains("hoppity's hunt") && !clean.contains("hoppity"))
            return ChatEventKind.NONE;
        if (clean.contains("egg has appeared") || clean.contains("egg appeared"))
            return ChatEventKind.SPAWNED;
        if ((clean.contains("you found") || clean.contains("already found"))
                && clean.contains("egg")
                && !clean.contains("hitman")) return ChatEventKind.FOUND;
        return ChatEventKind.NONE;
    }

    public static String extractEggType(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) return "Egg";
        String clean = SkyblockContext.stripFormatting(rawMessage);
        Matcher m = EGG_TYPE.matcher(clean);
        return m.find() ? m.group(1) : "Egg";
    }

    public static final double CRIT_HORIZONTAL_RADIUS = 1.35;
    public static final double CRIT_VERTICAL_BELOW = 0.75;
    public static final double CRIT_VERTICAL_ABOVE = 1.75;
    public static final long CRIT_WINDOW_MS = 5_000L;
    public static final int CRIT_CONFIRM_HITS = 2;

    /**
     * Checks whether a crit particle sits around an observed egg head position. {@code eggBaseY} is
     * {@code Math.floor(headY)} for ArmorStand eggs or block Y for skull blocks, so {@code
     * [eggBaseY - 0.75, eggBaseY + 1.75]} centers on {@code eggBaseY + 0.5 ± 1.25}.
     */
    public static boolean isCritNearEgg(
            double eggX, double eggBaseY, double eggZ, double px, double py, double pz) {
        double dx = px - eggX;
        double dz = pz - eggZ;
        if (dx * dx + dz * dz > CRIT_HORIZONTAL_RADIUS * CRIT_HORIZONTAL_RADIUS) return false;
        return py >= eggBaseY - CRIT_VERTICAL_BELOW && py <= eggBaseY + CRIT_VERTICAL_ABOVE;
    }

    /** Tracks repeated crit particles per egg key to suppress already-claimed Hoppity Eggs. */
    public static final class CritTracker {
        private static final class Sample {
            int hits;
            long firstMs;

            Sample(int hits, long firstMs) {
                this.hits = hits;
                this.firstMs = firstMs;
            }
        }

        private final Map<String, Sample> pending = new HashMap<>();
        private final Set<String> claimed = new HashSet<>();

        public boolean record(String key, int packetCount, long nowMs) {
            if (key == null || key.isEmpty()) return false;
            if (claimed.contains(key)) return true;
            int add = Math.max(1, packetCount);
            Sample s = pending.get(key);
            if (s == null || nowMs - s.firstMs > CRIT_WINDOW_MS) {
                s = new Sample(add, nowMs);
                pending.put(key, s);
            } else {
                s.hits += add;
            }
            if (s.hits >= CRIT_CONFIRM_HITS) {
                pending.remove(key);
                claimed.add(key);
                return true;
            }
            return false;
        }

        public void markClaimed(String key) {
            if (key == null || key.isEmpty()) return;
            pending.remove(key);
            claimed.add(key);
        }

        public boolean isClaimed(String key) {
            return key != null && claimed.contains(key);
        }

        public void prune(long nowMs) {
            pending.values().removeIf(s -> nowMs - s.firstMs > CRIT_WINDOW_MS);
        }

        public void clear() {
            pending.clear();
            claimed.clear();
        }
    }

    public static String prettyPresetName(String id) {
        if (id == null || id.isBlank()) return "Egg";
        String s = id.replace('_', ' ').strip();
        if (s.isEmpty()) return "Egg";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}

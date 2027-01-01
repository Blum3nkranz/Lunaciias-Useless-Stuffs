package dev.sanctuaryorbs.safari;

import dev.sanctuaryorbs.core.SkyblockContext;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure catalog of all 37 official Hypixel Critter Safari critters, rarity tiers, and skull
 * texture extraction helpers.
 */
public final class SafariCritterCatalog {
    public static final String BIOME_CAVERN = "hypixel:cavern";
    public static final String BIOME_FOREST = "hypixel:forest";
    public static final String BIOME_HAUNTED = "hypixel:haunted";
    public static final String BIOME_ICY = "hypixel:icy";
    public static final String BIOME_ICY_CAVES = "hypixel:icy_caves";

    public static final String ROCKMITE_MOUND_HASH =
            "5dbaab74d1acd0abe9d04abe9928725de5d4495fcb63b647228caf6944c20800";

    public enum Tier {
        COMMON("common", 0),
        UNCOMMON("uncommon", 1),
        RARE("rare", 2),
        EPIC("epic", 3),
        LEGENDARY("legendary", 4);

        public final String id;
        public final int rank;

        Tier(String id, int rank) {
            this.id = id;
            this.rank = rank;
        }
    }

    public record Critter(String id, String displayName, String biome, Tier tier) {}

    public static final List<Critter> CRITTERS =
            List.of(
                    // Cavern (9)
                    new Critter("cavernfish", "Cavernfish", BIOME_CAVERN, Tier.COMMON),
                    new Critter("flitter", "Flitter", BIOME_CAVERN, Tier.COMMON),
                    new Critter("shyworm", "Shyworm", BIOME_CAVERN, Tier.COMMON),
                    new Critter("driftling", "Driftling", BIOME_CAVERN, Tier.UNCOMMON),
                    new Critter("chuckwalla", "Chuckwalla", BIOME_CAVERN, Tier.RARE),
                    new Critter("rockmite", "Rockmite", BIOME_CAVERN, Tier.RARE),
                    new Critter("scrappy", "Scrappy", BIOME_CAVERN, Tier.RARE),
                    new Critter("snoozle", "Snoozle", BIOME_CAVERN, Tier.RARE),
                    new Critter("gemzie", "Gemzie", BIOME_CAVERN, Tier.EPIC),
                    // Forest (9)
                    new Critter("foxtrot", "Foxtrot", BIOME_FOREST, Tier.COMMON),
                    new Critter("bluebird", "Bluebird", BIOME_FOREST, Tier.UNCOMMON),
                    new Critter("honeybug", "Honeybug", BIOME_FOREST, Tier.UNCOMMON),
                    new Critter("treefrog", "Treefrog", BIOME_FOREST, Tier.UNCOMMON),
                    new Critter("woodchucker", "Woodchucker", BIOME_FOREST, Tier.UNCOMMON),
                    new Critter("fluffling", "Fluffling", BIOME_FOREST, Tier.RARE),
                    new Critter("hideonfloor", "Hideonfloor", BIOME_FOREST, Tier.RARE),
                    new Critter("parakeet", "Parakeet", BIOME_FOREST, Tier.RARE),
                    new Critter("macaw", "Macaw", BIOME_FOREST, Tier.LEGENDARY),
                    // Haunted (10)
                    new Critter("areita", "Areita", BIOME_HAUNTED, Tier.UNCOMMON),
                    new Critter("bloodbat", "Bloodbat", BIOME_HAUNTED, Tier.UNCOMMON),
                    new Critter("duplico", "Duplico", BIOME_HAUNTED, Tier.UNCOMMON),
                    new Critter("gazer", "Gazer", BIOME_HAUNTED, Tier.UNCOMMON),
                    new Critter("litterbug", "Litterbug", BIOME_HAUNTED, Tier.UNCOMMON),
                    new Critter("solsnatcher", "Solsnatcher", BIOME_HAUNTED, Tier.UNCOMMON),
                    new Critter("gimmiegold", "Gimmiegold", BIOME_HAUNTED, Tier.RARE),
                    new Critter("hideonwall", "Hideonwall", BIOME_HAUNTED, Tier.RARE),
                    new Critter("hideyho", "Hideyho", BIOME_HAUNTED, Tier.RARE),
                    new Critter("doomspiral", "Doomspiral", BIOME_HAUNTED, Tier.LEGENDARY),
                    // Icy (9)
                    new Critter("strongarm", "Strongarm", BIOME_ICY, Tier.COMMON),
                    new Critter("tepid", "Tepid", BIOME_ICY, Tier.COMMON),
                    new Critter("polaris", "Polaris", BIOME_ICY, Tier.UNCOMMON),
                    new Critter("shuddersquid", "Shuddersquid", BIOME_ICY, Tier.UNCOMMON),
                    new Critter("billygoat", "Billygoat", BIOME_ICY, Tier.RARE),
                    new Critter("mantis_shrimp", "Mantis Shrimp", BIOME_ICY, Tier.RARE),
                    new Critter("nozzlenose", "Nozzlenose", BIOME_ICY, Tier.RARE),
                    new Critter("troodon", "Troodon", BIOME_ICY, Tier.RARE),
                    new Critter("wumpa", "Wumpa", BIOME_ICY, Tier.LEGENDARY));

    private static final Map<String, Critter> CRITTERS_BY_ID;
    private static final Map<String, Critter> CRITTERS_BY_NAME;
    private static final List<Critter> CRITTERS_BY_NAME_DESC;
    private static final Map<String, Pattern> CRITTER_WORD_PATTERNS;
    private static final Pattern SPARKLING_WORD =
            Pattern.compile("(?<![a-z0-9])sparkling(?![a-z0-9])");
    private static final Pattern TEXTURE_HASH =
            Pattern.compile("/texture/([0-9a-fA-F]{32,128})");

    static {
        var byId = new LinkedHashMap<String, Critter>(CRITTERS.size() * 2);
        var byName = new LinkedHashMap<String, Critter>(CRITTERS.size() * 2);
        var patterns = new LinkedHashMap<String, Pattern>(CRITTERS.size() * 2);
        for (var c : CRITTERS) {
            byId.put(c.id, c);
            String lowerName = c.displayName.toLowerCase(Locale.ROOT);
            byName.put(lowerName, c);
            patterns.put(
                    c.id,
                    Pattern.compile(
                            "(?<![a-z0-9])" + Pattern.quote(lowerName) + "(?![a-z0-9])"));
        }
        CRITTERS_BY_ID = Collections.unmodifiableMap(byId);
        CRITTERS_BY_NAME = Collections.unmodifiableMap(byName);
        CRITTERS_BY_NAME_DESC =
                CRITTERS.stream()
                        .sorted(
                                Comparator.comparingInt((Critter c) -> c.displayName.length())
                                        .reversed())
                        .toList();
        CRITTER_WORD_PATTERNS = Collections.unmodifiableMap(patterns);
    }

    private SafariCritterCatalog() {}

    public static Critter critterById(String id) {
        if (id == null || id.isBlank()) return null;
        return CRITTERS_BY_ID.get(id.trim().toLowerCase(Locale.ROOT));
    }

    public static Critter critterForHidden(String hiddenId) {
        if (hiddenId == null || hiddenId.isBlank()) return null;
        return switch (hiddenId.trim().toLowerCase(Locale.ROOT)) {
            case "rockmite_mound" -> CRITTERS_BY_ID.get("rockmite");
            case "hideonfloor" -> CRITTERS_BY_ID.get("hideonfloor");
            case "hideonwall" -> CRITTERS_BY_ID.get("hideonwall");
            case "duplico" -> CRITTERS_BY_ID.get("duplico");
            case "bloodbat" -> CRITTERS_BY_ID.get("bloodbat");
            case "hideyho" -> CRITTERS_BY_ID.get("hideyho");
            default -> null;
        };
    }

    public static Critter findByName(String rawName) {
        if (rawName == null || rawName.isBlank()) return null;
        String clean = SkyblockContext.stripFormatting(rawName).trim().toLowerCase(Locale.ROOT);
        if (clean.startsWith("sparkling ")) {
            clean = clean.substring("sparkling ".length()).trim();
        }
        while (!clean.isEmpty()) {
            char last = clean.charAt(clean.length() - 1);
            if (last == '!' || last == ',' || last == '.') {
                clean = clean.substring(0, clean.length() - 1).trim();
            } else {
                break;
            }
        }
        return CRITTERS_BY_NAME.get(clean);
    }

    public static Critter findInNames(List<String> normalizedNames) {
        if (normalizedNames == null || normalizedNames.isEmpty()) return null;
        for (Critter critter : CRITTERS_BY_NAME_DESC) {
            Pattern p = CRITTER_WORD_PATTERNS.get(critter.id);
            for (String name : normalizedNames) {
                if (name == null || name.isEmpty()) continue;
                if (p.matcher(name).find()) return critter;
            }
        }
        return null;
    }

    public static boolean isSparklingNames(List<String> normalizedNames) {
        if (normalizedNames == null || normalizedNames.isEmpty()) return false;
        for (String name : normalizedNames) {
            if (name == null || name.isEmpty()) continue;
            if (SPARKLING_WORD.matcher(name).find()) return true;
        }
        return false;
    }

    public static String extractTextureHash(String base64Value) {
        if (base64Value == null || base64Value.isBlank()) return "";
        try {
            byte[] decoded = Base64.getDecoder().decode(base64Value.trim());
            String json = new String(decoded, StandardCharsets.UTF_8);
            Matcher m = TEXTURE_HASH.matcher(json);
            if (m.find()) return m.group(1).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException ignored) {
        }
        return "";
    }

    public static boolean isRockmiteMoundHash(String hash) {
        return hash != null && ROCKMITE_MOUND_HASH.equalsIgnoreCase(hash.trim());
    }
}

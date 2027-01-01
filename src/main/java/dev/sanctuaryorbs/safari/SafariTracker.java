package dev.sanctuaryorbs.safari;

import dev.sanctuaryorbs.core.SkyblockContext;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure per-Safari-instance tracker of unique critters caught/lootshared by the local player.
 * Resets on world change, disconnect, leaving Safari, or manual reset.
 */
public final class SafariTracker {
    private static final Pattern PERSONAL_CAPTURE =
            Pattern.compile(
                    "^CAPTURE!\\s+You\\s+(?:caught|found)\\s+(?:an?|the)\\s+(?:SPARKLING\\s+)?([A-Za-z ]+?)(?:,?\\s+and\\s+.*|!)$",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern LOOT_SHARE_NORMAL =
            Pattern.compile(
                    "^LOOT SHARE!\\s+You received (?:an?\\s+)?(?:\\d+x\\s+)?([A-Za-z ]+?)\\s+Shard from \\w{1,16} (?:catching|finding) (?:an?|the)\\s+(?:SPARKLING\\s+)?([A-Za-z ]+?)!$",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern LOOT_SHARE_SPARKLING =
            Pattern.compile(
                    "^LOOT SHARE!\\s+You received a Rainbow Feather and \\d+x ([A-Za-z ]+?)\\s+Shard from \\w{1,16} (?:catching|finding) (?:an?|the)\\s+(?:SPARKLING\\s+)?([A-Za-z ]+?)!$",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern HIDEYHO_FOUND =
            Pattern.compile("^\\[MOB]\\s+Hideyho:\\s+Aah!\\s+You found me!$", Pattern.CASE_INSENSITIVE);

    private static final Set<String> CAUGHT = ConcurrentHashMap.newKeySet();

    private SafariTracker() {}

    public static boolean onMessage(String raw) {
        if (raw == null || raw.isBlank()) return false;
        String clean = SkyblockContext.stripFormatting(raw).trim();
        if (clean.isEmpty()) return false;

        if (HIDEYHO_FOUND.matcher(clean).matches()) {
            return markCaught("hideyho");
        }

        Matcher personal = PERSONAL_CAPTURE.matcher(clean);
        if (personal.matches()) {
            return markByName(personal.group(1));
        }

        Matcher lsSparkling = LOOT_SHARE_SPARKLING.matcher(clean);
        if (lsSparkling.matches()) {
            return markByName(lsSparkling.group(2));
        }

        Matcher lsNormal = LOOT_SHARE_NORMAL.matcher(clean);
        if (lsNormal.matches()) {
            return markByName(lsNormal.group(2));
        }

        return false;
    }

    private static boolean markByName(String rawName) {
        var critter = SafariCritterCatalog.findByName(rawName);
        return critter != null && markCaught(critter.id());
    }

    public static boolean markCaught(String critterId) {
        var critter = SafariCritterCatalog.critterById(critterId);
        if (critter == null) return false;
        return CAUGHT.add(critter.id());
    }

    public static boolean isCaught(String critterId) {
        if (critterId == null || critterId.isBlank()) return false;
        return CAUGHT.contains(critterId.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean isUncaught(String critterId) {
        var critter = SafariCritterCatalog.critterById(critterId);
        return critter != null && !CAUGHT.contains(critter.id());
    }

    public static int caughtCount() {
        return CAUGHT.size();
    }

    public static Set<String> caughtSnapshot() {
        return Set.copyOf(CAUGHT);
    }

    public static void reset() {
        CAUGHT.clear();
    }
}

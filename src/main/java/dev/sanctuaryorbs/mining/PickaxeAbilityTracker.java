package dev.sanctuaryorbs.mining;

import dev.sanctuaryorbs.core.SkyblockContext;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure tracker for Hypixel SkyBlock HOTM Pickaxe Ability active duration, cooldown, and ready state. */
public final class PickaxeAbilityTracker {
    public enum Mode {
        ACTIVE,
        COOLDOWN,
        READY
    }

    public record ActiveState(String abilityName, long startedAtMs, long durationMs) {
        public long remainingMs(long nowMs) {
            return Math.max(0L, startedAtMs + durationMs - nowMs);
        }

        public double progress(long nowMs) {
            if (durationMs <= 0L) return 0.0;
            return Math.clamp((double) remainingMs(nowMs) / (double) durationMs, 0.0, 1.0);
        }
    }

    public record DisplayState(Mode mode, String abilityName, long remainingMs, long totalMs) {
        public double progress() {
            return switch (mode) {
                case ACTIVE ->
                        totalMs <= 0L
                                ? 0.0
                                : Math.clamp((double) remainingMs / (double) totalMs, 0.0, 1.0);
                case COOLDOWN ->
                        totalMs <= 0L
                                ? 1.0
                                : Math.clamp(
                                        1.0 - (double) remainingMs / (double) totalMs, 0.0, 1.0);
                case READY -> 1.0;
            };
        }
    }

    public record TabObservation(String abilityName, boolean ready, long cooldownMs) {}

    private static final Pattern USED_PATTERN =
            Pattern.compile("^You used your (.+?)(?: Pickaxe Ability)?!$");
    private static final Pattern EXPIRED_PATTERN =
            Pattern.compile("^Your (.+?) has expired[!.]?$");
    private static final Pattern AVAILABLE_PATTERN =
            Pattern.compile("^(.+?) is now available[!.]?$");
    private static final Pattern ON_COOLDOWN_PATTERN =
            Pattern.compile("^Your Pickaxe ability is on cooldown for (.+?)[!.]?$");
    private static final Pattern DURATION_PATTERN =
            Pattern.compile(
                    "(?i)(?:for|duration:?|lasts)\\s+(\\d+(?:\\.\\d+)?)\\s*s(?:ec(?:ond)?s?)?(?:\\b|\\.)");
    private static final Pattern COOLDOWN_PATTERN =
            Pattern.compile("(?i)cooldown:\\s*(\\d+(?:\\.\\d+)?)\\s*s(?:ec(?:ond)?s?)?\\b");
    private static final Pattern ABILITY_HEADER =
            Pattern.compile("(?i)(?:pickaxe ability|\\bability:)");
    private static final Pattern NAME_STATUS_PATTERN =
            Pattern.compile("^(.+?):\\s*(.+)$");
    private static final Pattern DURATION_TOKEN =
            Pattern.compile("(?i)(\\d+(?:\\.\\d+)?)\\s*([hms])");

    private static final Map<String, Long> DEFAULT_DURATIONS_MS =
            Map.ofEntries(
                    Map.entry("mining speed boost", 20_000L),
                    Map.entry("maniac miner", 25_000L),
                    Map.entry("sheer force", 20_000L),
                    Map.entry("gemstone infusion", 20_000L),
                    Map.entry("tunnel vision", 30_000L),
                    Map.entry("anomalous desire", 30_000L),
                    Map.entry("vein seeker", 14_000L),
                    Map.entry("pickobulus", 0L));

    private static final Map<String, Long> DEFAULT_COOLDOWNS_MS =
            Map.ofEntries(
                    Map.entry("mining speed boost", 120_000L),
                    Map.entry("maniac miner", 120_000L),
                    Map.entry("sheer force", 120_000L),
                    Map.entry("gemstone infusion", 120_000L),
                    Map.entry("tunnel vision", 120_000L),
                    Map.entry("anomalous desire", 120_000L),
                    Map.entry("vein seeker", 60_000L),
                    Map.entry("pickobulus", 110_000L));

    private static final long FALLBACK_COOLDOWN_MS = 120_000L;

    private final Map<String, Long> calibratedDurationsMs = new HashMap<>();
    private final Map<String, Long> knownCooldownsMs = new HashMap<>();
    private ActiveState active;
    private String lastAbilityName;
    private boolean ready;
    private boolean hasTabCooldown;
    private long lastObservedTabCooldownMs = -1L;
    private long cooldownAnchorRemainingMs;
    private long cooldownAnchorAtMs;
    private long totalCooldownMs;
    private String lastCastAbilityKey;
    private long lastCastAtMs;
    private boolean lastCastFromLore;

    public static long defaultDurationMs(String abilityName) {
        if (abilityName == null || abilityName.isBlank()) return 0L;
        return DEFAULT_DURATIONS_MS.getOrDefault(abilityName.strip().toLowerCase(Locale.ROOT), 0L);
    }

    public static long defaultCooldownMs(String abilityName) {
        if (abilityName == null || abilityName.isBlank()) return FALLBACK_COOLDOWN_MS;
        return DEFAULT_COOLDOWNS_MS.getOrDefault(
                abilityName.strip().toLowerCase(Locale.ROOT), FALLBACK_COOLDOWN_MS);
    }

    public static String parseUsedAbilityName(String cleanMessage) {
        if (cleanMessage == null || cleanMessage.isBlank()) return null;
        Matcher used = USED_PATTERN.matcher(cleanMessage.strip());
        return used.matches() ? used.group(1).strip() : null;
    }

    private static List<String> findAbilitySection(List<String> loreLines, String abilityName) {
        if (loreLines == null || loreLines.isEmpty()) return List.of();
        String target =
                abilityName == null ? "" : abilityName.strip().toLowerCase(Locale.ROOT);
        int i = 0;
        while (i < loreLines.size()) {
            String raw = loreLines.get(i);
            if (raw == null) {
                i++;
                continue;
            }
            String trimmed = raw.strip();
            if (!ABILITY_HEADER.matcher(trimmed).find()) {
                i++;
                continue;
            }
            String headerLower = trimmed.toLowerCase(Locale.ROOT);
            int start = i;
            i++;
            while (i < loreLines.size()) {
                String nextRaw = loreLines.get(i);
                if (nextRaw == null) break;
                String next = nextRaw.strip();
                if (next.isEmpty() || ABILITY_HEADER.matcher(next).find()) break;
                i++;
            }
            boolean match;
            if (!target.isEmpty()) {
                match = headerLower.contains(target) || headerLower.contains("pickaxe ability");
            } else {
                match = true;
            }
            if (match) {
                return loreLines.subList(start, i);
            }
        }
        return List.of();
    }

    public static boolean hasPickaxeAbilityLore(List<String> loreLines, String abilityName) {
        return !findAbilitySection(loreLines, abilityName).isEmpty();
    }

    public static boolean hasAnyPickaxeAbilityLore(List<String> loreLines) {
        if (loreLines == null || loreLines.isEmpty()) return false;
        for (String line : loreLines) {
            if (line == null) continue;
            String trimmed = line.strip();
            if (!ABILITY_HEADER.matcher(trimmed).find()) continue;
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.contains("pickaxe ability")) return true;
            for (String known : DEFAULT_DURATIONS_MS.keySet()) {
                if (lower.contains(known)) return true;
            }
        }
        return false;
    }

    public static long parseDurationFromLore(List<String> loreLines) {
        return parseDurationFromLore(loreLines, null);
    }

    public static long parseDurationFromLore(List<String> loreLines, String abilityName) {
        List<String> section = findAbilitySection(loreLines, abilityName);
        if (section.isEmpty()) return 0L;
        var joined = new StringBuilder();
        for (String line : section) {
            if (line == null) continue;
            String trimmed = line.strip();
            if (trimmed.isEmpty()) continue;
            if (trimmed.toLowerCase(Locale.ROOT).contains("cooldown")) continue;
            if (joined.length() > 0) joined.append(' ');
            joined.append(trimmed);
        }
        Matcher m = DURATION_PATTERN.matcher(joined.toString());
        if (m.find()) {
            try {
                double sec = Double.parseDouble(m.group(1));
                if (Double.isFinite(sec) && sec > 0.0 && sec <= 300.0) {
                    return Math.round(sec * 1000.0);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return 0L;
    }

    public static long parseCooldownFromLore(List<String> loreLines) {
        return parseCooldownFromLore(loreLines, null);
    }

    public static long parseCooldownFromLore(List<String> loreLines, String abilityName) {
        if (loreLines == null || loreLines.isEmpty()) return 0L;
        List<String> section = findAbilitySection(loreLines, abilityName);
        for (String line : section) {
            if (line == null) continue;
            Matcher m = COOLDOWN_PATTERN.matcher(line.strip());
            if (m.find()) {
                try {
                    double sec = Double.parseDouble(m.group(1));
                    if (Double.isFinite(sec) && sec >= 1.0 && sec <= 600.0) {
                        return Math.round(sec * 1000.0);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (abilityName != null && !abilityName.isBlank()) return 0L;
        for (String line : loreLines) {
            if (line == null) continue;
            Matcher m = COOLDOWN_PATTERN.matcher(line.strip());
            if (m.find()) {
                try {
                    double sec = Double.parseDouble(m.group(1));
                    if (Double.isFinite(sec) && sec >= 1.0 && sec <= 600.0) {
                        return Math.round(sec * 1000.0);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return 0L;
    }

    public static long parseCooldownDurationMs(String raw) {
        if (raw == null) return -1L;
        String s = raw.strip();
        if (s.isEmpty()) return -1L;
        Matcher m = DURATION_TOKEN.matcher(s);
        int pos = 0;
        double totalSeconds = 0.0;
        int tokens = 0;
        while (m.find()) {
            String between = s.substring(pos, m.start());
            if (!between.isBlank()) return -1L;
            double value;
            try {
                value = Double.parseDouble(m.group(1));
            } catch (NumberFormatException e) {
                return -1L;
            }
            if (!Double.isFinite(value) || value < 0.0) return -1L;
            String unit = m.group(2).toLowerCase(Locale.ROOT);
            totalSeconds +=
                    switch (unit) {
                        case "h" -> value * 3600.0;
                        case "m" -> value * 60.0;
                        default -> value;
                    };
            pos = m.end();
            tokens++;
        }
        if (tokens == 0 || !s.substring(pos).isBlank()) return -1L;
        long ms = Math.round(totalSeconds * 1000.0);
        return ms > 0L ? ms : -1L;
    }

    private static TabObservation parseStatus(String abilityName, String statusRaw) {
        if (statusRaw == null) return null;
        String status = statusRaw.strip();
        if (status.isEmpty()) return null;
        String lower = status.toLowerCase(Locale.ROOT);
        if (lower.equals("available") || lower.equals("ready")) {
            return new TabObservation(abilityName, true, 0L);
        }
        if (lower.equals("none") || lower.equals("locked") || lower.equals("n/a")) {
            return null;
        }
        long ms = parseCooldownDurationMs(status);
        if (ms > 0L) {
            return new TabObservation(abilityName, false, ms);
        }
        return null;
    }

    public static TabObservation parseTablist(List<String> rawLines) {
        if (rawLines == null || rawLines.isEmpty()) return null;
        String[] lines = new String[rawLines.size()];
        for (int i = 0; i < rawLines.size(); i++) {
            String raw = rawLines.get(i);
            lines[i] = raw == null ? "" : SkyblockContext.stripFormatting(raw).strip();
        }

        // Pass 1: explicit "Pickaxe Ability" header (inline or followed by child line).
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isEmpty()) continue;
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith("pickaxe ability:")) {
                String rest = line.substring("pickaxe ability:".length()).strip();
                if (rest.isEmpty()) {
                    TabObservation nextObs = parseNextChildLine(lines, i + 1);
                    if (nextObs != null) return nextObs;
                    continue;
                }
                int colon = rest.indexOf(':');
                if (colon >= 0) {
                    String name = rest.substring(0, colon).strip();
                    String status = rest.substring(colon + 1).strip();
                    return parseStatus(name, status);
                }
                return parseStatus("", rest);
            }
            if (lower.equals("pickaxe ability")) {
                TabObservation nextObs = parseNextChildLine(lines, i + 1);
                if (nextObs != null) return nextObs;
            }
        }

        // Pass 2: fallback standalone known HOTM ability line.
        for (String line : lines) {
            if (line.isEmpty()) continue;
            Matcher m = NAME_STATUS_PATTERN.matcher(line);
            if (!m.matches()) continue;
            String name = m.group(1).strip();
            String status = m.group(2).strip();
            if (!DEFAULT_DURATIONS_MS.containsKey(name.toLowerCase(Locale.ROOT))) continue;
            TabObservation obs = parseStatus(name, status);
            if (obs != null) return obs;
        }
        return null;
    }

    private static TabObservation parseNextChildLine(String[] lines, int startIndex) {
        for (int j = startIndex; j < lines.length; j++) {
            String next = lines[j];
            if (next.isEmpty()) continue;
            Matcher m = NAME_STATUS_PATTERN.matcher(next);
            if (!m.matches()) return null;
            return parseStatus(m.group(1).strip(), m.group(2).strip());
        }
        return null;
    }

    public void observeTablist(List<String> rawLines, long nowMs) {
        TabObservation obs = parseTablist(rawLines);
        if (obs == null) return;
        String name =
                !obs.abilityName().isBlank()
                        ? obs.abilityName()
                        : (lastAbilityName != null ? lastAbilityName : "Pickaxe Ability");
        String key = name.toLowerCase(Locale.ROOT);

        if (obs.ready()) {
            lastAbilityName = name;
            ready = true;
            hasTabCooldown = true;
            lastObservedTabCooldownMs = 0L;
            cooldownAnchorRemainingMs = 0L;
            cooldownAnchorAtMs = nowMs;
            return;
        }

        if (obs.cooldownMs() > 0L) {
            boolean abilityChanged =
                    lastAbilityName == null || !lastAbilityName.equalsIgnoreCase(name);
            lastAbilityName = name;
            ready = false;
            long base = knownCooldownsMs.getOrDefault(key, defaultCooldownMs(name));
            if (abilityChanged) {
                totalCooldownMs = Math.max(base, obs.cooldownMs());
            } else {
                totalCooldownMs = Math.max(Math.max(totalCooldownMs, base), obs.cooldownMs());
            }
            if (!hasTabCooldown || abilityChanged || obs.cooldownMs() != lastObservedTabCooldownMs) {
                hasTabCooldown = true;
                lastObservedTabCooldownMs = obs.cooldownMs();
                cooldownAnchorRemainingMs = obs.cooldownMs();
                cooldownAnchorAtMs = nowMs;
            }
        }
    }

    public void onChat(String cleanMessage, List<String> heldToolLore, long nowMs) {
        if (cleanMessage == null || cleanMessage.isBlank()) return;
        String msg = cleanMessage.strip();

        Matcher used = USED_PATTERN.matcher(msg);
        if (used.matches()) {
            String abilityName = used.group(1).strip();
            String key = abilityName.toLowerCase(Locale.ROOT);
            lastAbilityName = abilityName;
            long loreDuration = parseDurationFromLore(heldToolLore, abilityName);
            long duration = loreDuration;
            if (duration <= 0L) {
                duration = calibratedDurationsMs.getOrDefault(key, 0L);
            }
            if (duration <= 0L) {
                duration = defaultDurationMs(abilityName);
            }
            lastCastAbilityKey = key;
            lastCastAtMs = nowMs;
            lastCastFromLore = loreDuration > 0L;
            if (duration > 0L) {
                active = new ActiveState(abilityName, nowMs, duration);
            } else {
                active = null;
            }

            long loreCd = parseCooldownFromLore(heldToolLore, abilityName);
            if (loreCd > 0L) {
                knownCooldownsMs.put(key, loreCd);
            }
            long cd = loreCd > 0L ? loreCd : knownCooldownsMs.getOrDefault(key, defaultCooldownMs(abilityName));
            ready = false;
            totalCooldownMs = cd;
            cooldownAnchorRemainingMs = cd;
            cooldownAnchorAtMs = nowMs;
            hasTabCooldown = false;
            lastObservedTabCooldownMs = -1L;
            return;
        }

        Matcher expired = EXPIRED_PATTERN.matcher(msg);
        if (expired.matches()) {
            String expiredName = expired.group(1).strip().toLowerCase(Locale.ROOT);
            if (active != null && active.abilityName().toLowerCase(Locale.ROOT).equals(expiredName)) {
                active = null;
            }
            if (expiredName.equals(lastCastAbilityKey)) {
                long elapsed = nowMs - lastCastAtMs;
                if (!lastCastFromLore && elapsed >= 3_000L && elapsed <= 120_000L) {
                    calibratedDurationsMs.put(
                            expiredName, Math.round(elapsed / 1000.0) * 1000L);
                }
                lastCastAbilityKey = null;
            }
            return;
        }

        Matcher available = AVAILABLE_PATTERN.matcher(msg);
        if (available.matches()) {
            String abilityName = available.group(1).strip();
            lastAbilityName = abilityName;
            // A delayed "is now available!" shortly after activation must not cancel the active bar.
            if (active != null && nowMs - active.startedAtMs() >= 3_000L) {
                active = null;
            }
            ready = true;
            hasTabCooldown = true;
            lastObservedTabCooldownMs = 0L;
            cooldownAnchorRemainingMs = 0L;
            cooldownAnchorAtMs = nowMs;
            return;
        }

        Matcher onCd = ON_COOLDOWN_PATTERN.matcher(msg);
        if (onCd.matches() && lastAbilityName != null) {
            long ms = parseCooldownDurationMs(onCd.group(1));
            if (ms > 0L) {
                ready = false;
                totalCooldownMs = Math.max(totalCooldownMs, ms);
                cooldownAnchorRemainingMs = ms;
                cooldownAnchorAtMs = nowMs;
                hasTabCooldown = true;
                lastObservedTabCooldownMs = ms;
            }
        }
    }

    public ActiveState active(long nowMs) {
        if (active == null) return null;
        if (nowMs >= active.startedAtMs() + active.durationMs()) {
            active = null;
            return null;
        }
        return active;
    }

    public DisplayState displayState(long nowMs) {
        ActiveState cur = active(nowMs);
        if (cur != null) {
            return new DisplayState(
                    Mode.ACTIVE, cur.abilityName(), cur.remainingMs(nowMs), cur.durationMs());
        }
        if (lastAbilityName == null) return null;
        long rem =
                cooldownAnchorRemainingMs > 0L
                        ? Math.max(0L, cooldownAnchorRemainingMs - Math.max(0L, nowMs - cooldownAnchorAtMs))
                        : 0L;
        if (!ready && cooldownAnchorRemainingMs > 0L && rem > 0L) {
            return new DisplayState(
                    Mode.COOLDOWN,
                    lastAbilityName,
                    rem,
                    Math.max(totalCooldownMs, Math.max(cooldownAnchorRemainingMs, 1000L)));
        }
        if (ready || cooldownAnchorRemainingMs > 0L) {
            return new DisplayState(Mode.READY, lastAbilityName, 0L, 1L);
        }
        return null;
    }

    public void clearActive() {
        active = null;
    }

    public void worldChanged() {
        active = null;
        lastAbilityName = null;
        ready = false;
        hasTabCooldown = false;
        lastObservedTabCooldownMs = -1L;
        cooldownAnchorRemainingMs = 0L;
        cooldownAnchorAtMs = 0L;
        totalCooldownMs = 0L;
        lastCastAbilityKey = null;
        lastCastAtMs = 0L;
        lastCastFromLore = false;
    }

    public void resetAll() {
        worldChanged();
        calibratedDurationsMs.clear();
        knownCooldownsMs.clear();
    }
}

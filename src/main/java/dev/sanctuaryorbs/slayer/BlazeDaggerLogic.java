package dev.sanctuaryorbs.slayer;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure Blaze Slayer dagger family, Hellion Shield reading (including hits remaining), nearest
 * target selection, 1-hit prediction, Demonsplit/reform memory, post-kill reset, and per-dagger
 * bounded-pending state machine. Zero Minecraft dependencies.
 */
public final class BlazeDaggerLogic {
    private static final Pattern FORMATTING_CODES = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern SHIELD_TOKEN =
            Pattern.compile("(?i)\\b(ASHEN|AURIC|SPIRIT|CRYSTAL)\\b");
    private static final Pattern TIMER_TOKEN = Pattern.compile("\\b\\d{1,2}:\\d{2}\\b");
    private static final Pattern SINGLE_HIT_DIGIT = Pattern.compile("(?<!\\d)([1-9])(?!\\d)");

    public enum HellionShield {
        ASHEN("Ashen", 0xff9ca3af),
        AURIC("Auric", 0xfffacc15),
        SPIRIT("Spirit", 0xfff8fafc),
        CRYSTAL("Crystal", 0xff38bdf8);

        private final String displayName;
        private final int argbColor;

        HellionShield(String displayName, int argbColor) {
            this.displayName = displayName;
            this.argbColor = argbColor;
        }

        public String displayName() {
            return displayName;
        }

        public int argbColor() {
            return argbColor;
        }

        public HellionShield other() {
            return switch (this) {
                case ASHEN -> AURIC;
                case AURIC -> ASHEN;
                case SPIRIT -> CRYSTAL;
                case CRYSTAL -> SPIRIT;
            };
        }

        /** Main Inferno Demonlord fixed Hellion Shield rotation. */
        public HellionShield nextInCycle() {
            return switch (this) {
                case ASHEN -> SPIRIT;
                case SPIRIT -> AURIC;
                case AURIC -> CRYSTAL;
                case CRYSTAL -> ASHEN;
            };
        }

        public DaggerFamily dagger() {
            return switch (this) {
                case ASHEN, AURIC -> DaggerFamily.FIREDUST;
                case SPIRIT, CRYSTAL -> DaggerFamily.TWILIGHT;
            };
        }

        public static HellionShield parseText(String rawText) {
            if (rawText == null || rawText.isEmpty()) return null;
            String clean = stripFormatting(rawText);
            var m = SHIELD_TOKEN.matcher(clean);
            if (!m.find()) return null;
            return switch (m.group(1).toUpperCase(Locale.ROOT)) {
                case "ASHEN" -> ASHEN;
                case "AURIC" -> AURIC;
                case "SPIRIT" -> SPIRIT;
                case "CRYSTAL" -> CRYSTAL;
                default -> null;
            };
        }
    }

    public record ShieldReading(HellionShield shield, int hitsLeft) {}

    public static ShieldReading parseShieldReading(String rawText) {
        if (rawText == null || rawText.isEmpty()) return null;
        String clean = stripFormatting(rawText);
        var m = SHIELD_TOKEN.matcher(clean);
        if (!m.find()) return null;
        HellionShield shield =
                switch (m.group(1).toUpperCase(Locale.ROOT)) {
                    case "ASHEN" -> HellionShield.ASHEN;
                    case "AURIC" -> HellionShield.AURIC;
                    case "SPIRIT" -> HellionShield.SPIRIT;
                    case "CRYSTAL" -> HellionShield.CRYSTAL;
                    default -> null;
                };
        if (shield == null) return null;
        String after = clean.substring(m.end());
        String withoutTimer = TIMER_TOKEN.matcher(after).replaceAll(" ");
        var dm = SINGLE_HIT_DIGIT.matcher(withoutTimer);
        int hits = dm.find() ? Integer.parseInt(dm.group(1)) : -1;
        return new ShieldReading(shield, hits);
    }

    public enum DaggerFamily {
        TWILIGHT(
                "Twilight",
                Set.of(
                        "STARRED_HEARTMAW_DAGGER",
                        "HEARTMAW_DAGGER",
                        "BURSTMAW_DAGGER",
                        "MAWDUST_DAGGER"),
                HellionShield.SPIRIT,
                HellionShield.CRYSTAL),
        FIREDUST(
                "Firedust",
                Set.of(
                        "STARRED_HEARTFIRE_DAGGER",
                        "HEARTFIRE_DAGGER",
                        "BURSTFIRE_DAGGER",
                        "FIREDUST_DAGGER"),
                HellionShield.ASHEN,
                HellionShield.AURIC);

        private final String displayName;
        private final Set<String> skyblockIds;
        private final HellionShield defaultShield;
        private final HellionShield secondShield;

        DaggerFamily(
                String displayName,
                Set<String> skyblockIds,
                HellionShield defaultShield,
                HellionShield secondShield) {
            this.displayName = displayName;
            this.skyblockIds = skyblockIds;
            this.defaultShield = defaultShield;
            this.secondShield = secondShield;
        }

        public String displayName() {
            return displayName;
        }

        public HellionShield defaultShield() {
            return defaultShield;
        }

        public HellionShield secondShield() {
            return secondShield;
        }

        public boolean contains(HellionShield shield) {
            return shield == defaultShield || shield == secondShield;
        }

        public DaggerFamily other() {
            return this == TWILIGHT ? FIREDUST : TWILIGHT;
        }

        public static DaggerFamily fromSkyblockId(String skyblockId) {
            if (skyblockId == null || skyblockId.isEmpty()) return null;
            for (var family : values()) {
                if (family.skyblockIds.contains(skyblockId)) return family;
            }
            return null;
        }
    }

    public record ShieldCandidate(
            HellionShield shield,
            int hitsLeft,
            boolean isDemonMinion,
            double x,
            double y,
            double z) {
        public ShieldCandidate(HellionShield shield, double x, double y, double z) {
            this(shield, -1, false, x, y, z);
        }
    }

    public record HotbarSnapshot(
            int selectedSlot,
            DaggerFamily heldFamily,
            int twilightSlot,
            HellionShield twilightLore,
            int firedustSlot,
            HellionShield firedustLore) {
        public int slotOf(DaggerFamily family) {
            return family == DaggerFamily.TWILIGHT ? twilightSlot : firedustSlot;
        }

        public HellionShield loreOf(DaggerFamily family) {
            return family == DaggerFamily.TWILIGHT ? twilightLore : firedustLore;
        }
    }

    public enum ActionKind {
        NONE,
        SWAP_SLOT_ONLY,
        SWAP_SLOT_AND_ATTUNE,
        ATTUNE_ONLY
    }

    public record Decision(
            ActionKind kind, int targetSlot, DaggerFamily targetDagger, HellionShield targetShield) {
        public static final Decision NONE = new Decision(ActionKind.NONE, -1, null, null);
    }

    private static final class DaggerState {
        HellionShield confirmed;
        HellionShield pendingTarget;
        long pendingSinceMs;
        long lastAttuneClickMs;

        void reset() {
            confirmed = null;
            pendingTarget = null;
            pendingSinceMs = 0L;
            lastAttuneClickMs = 0L;
        }
    }

    /**
     * Tracks each dagger family independently so pending confirmation on one dagger never blocks
     * switching to the other, and pending states always expire cleanly after retryTimeoutMs.
     * Also hosts Module 1 (1-hit prediction), Module 2 (Demonsplit & reform memory), and Module 3
     * (post-kill opening reset).
     */
    public static final class Tracker {
        private final EnumMap<DaggerFamily, DaggerState> states =
                new EnumMap<>(DaggerFamily.class);
        private long lastHotbarSwapMs = 0L;

        // Module 1: 1-hit last-strike prediction
        private HellionShield predictedFrom;
        private HellionShield predictedNext;
        private long predictTriggerAtMs;
        private long predictExpiresAtMs;

        // Module 2: Demonsplit & boss-reform memory
        private HellionShield rememberedBossShield;
        private long bossLastSeenMs;
        private boolean inDemonSplit;
        private HellionShield reformPreAttuneShield;
        private long reformPreAttuneUntilMs;

        // Module 3: Post-kill opening reset (Firedust=ASHEN, Twilight=SPIRIT)
        private boolean postKillResetActive;
        private long postKillResetStartedMs;
        private long postKillResetExpiresMs;
        private int postKillReturnSlot = -1;

        public Tracker() {
            for (var f : DaggerFamily.values()) states.put(f, new DaggerState());
        }

        public void reset() {
            for (var s : states.values()) s.reset();
            lastHotbarSwapMs = 0L;
            clearPrediction();
            rememberedBossShield = null;
            bossLastSeenMs = 0L;
            inDemonSplit = false;
            reformPreAttuneShield = null;
            reformPreAttuneUntilMs = 0L;
            postKillResetActive = false;
            postKillResetStartedMs = 0L;
            postKillResetExpiresMs = 0L;
            postKillReturnSlot = -1;
        }

        private void clearPrediction() {
            predictedFrom = null;
            predictedNext = null;
            predictTriggerAtMs = 0L;
            predictExpiresAtMs = 0L;
        }

        public void reconcileHotbar(HotbarSnapshot hotbar, long nowMs, int retryTimeoutMs) {
            if (hotbar == null) return;
            for (var family : DaggerFamily.values()) {
                reconcileFamily(family, hotbar.loreOf(family), nowMs, retryTimeoutMs);
            }
        }

        private void reconcileFamily(
                DaggerFamily family, HellionShield loreShield, long nowMs, int retryTimeoutMs) {
            var st = states.get(family);
            if (loreShield != null && family.contains(loreShield)) {
                if (st.pendingTarget != null) {
                    if (loreShield == st.pendingTarget) {
                        st.pendingTarget = null;
                        st.confirmed = loreShield;
                    } else if (nowMs - st.pendingSinceMs >= retryTimeoutMs) {
                        st.pendingTarget = null;
                        st.confirmed = loreShield;
                    }
                } else {
                    st.confirmed = loreShield;
                }
            } else if (st.pendingTarget != null && nowMs - st.pendingSinceMs >= retryTimeoutMs) {
                st.pendingTarget = null;
            }
        }

        public void onSubtitleConfirmed(HellionShield shield, long nowMs) {
            if (shield == null) return;
            var st = states.get(shield.dagger());
            st.confirmed = shield;
            if (st.pendingTarget == shield) {
                st.pendingTarget = null;
            }
        }

        public HellionShield effectiveShield(
                DaggerFamily family, HellionShield loreShield, long nowMs, int retryTimeoutMs) {
            reconcileFamily(family, loreShield, nowMs, retryTimeoutMs);
            var st = states.get(family);
            if (st.pendingTarget != null && nowMs - st.pendingSinceMs < retryTimeoutMs) {
                return st.pendingTarget;
            }
            if (loreShield != null && family.contains(loreShield)) {
                return loreShield;
            }
            if (st.confirmed != null) {
                return st.confirmed;
            }
            return family.defaultShield();
        }

        public boolean isPendingOn(DaggerFamily family, long nowMs, int retryTimeoutMs) {
            var st = states.get(family);
            return st.pendingTarget != null && nowMs - st.pendingSinceMs < retryTimeoutMs;
        }

        public void markHotbarSwapped(long nowMs) {
            lastHotbarSwapMs = nowMs;
        }

        public void markAttuneTriggered(
                DaggerFamily family, HellionShield targetShield, long nowMs) {
            if (family == null || targetShield == null) return;
            var st = states.get(family);
            st.pendingTarget = targetShield;
            st.pendingSinceMs = nowMs;
            st.lastAttuneClickMs = nowMs;
        }

        // --- Module 1: 1-hit last-strike prediction ---

        public boolean armLastHitPrediction(
                ShieldCandidate target,
                HotbarSnapshot hotbar,
                BlazeDaggerConfig cfg,
                long nowMs) {
            if (cfg == null || !cfg.predictLastHit || target == null || hotbar == null) {
                return false;
            }
            if (target.isDemonMinion() || target.hitsLeft() != 1) return false;
            DaggerFamily needed = target.shield().dagger();
            if (hotbar.heldFamily() != needed) return false;
            HellionShield current =
                    effectiveShield(needed, hotbar.loreOf(needed), nowMs, cfg.attuneRetryTimeoutMs);
            if (current != target.shield()) return false;
            if (predictedNext != null
                    && predictedFrom == target.shield()
                    && nowMs < predictExpiresAtMs) {
                return false;
            }
            predictedFrom = target.shield();
            predictedNext = target.shield().nextInCycle();
            predictTriggerAtMs = nowMs + cfg.predictDelayMs;
            predictExpiresAtMs = predictTriggerAtMs + cfg.predictRollbackMs;
            return true;
        }

        public HellionShield resolveTargetShield(ShieldCandidate observed, long nowMs) {
            if (predictedNext != null) {
                if (observed != null && observed.shield() == predictedNext) {
                    clearPrediction();
                    return observed.shield();
                }
                if (nowMs >= predictExpiresAtMs) {
                    clearPrediction();
                    return observed != null ? observed.shield() : null;
                }
                if (nowMs >= predictTriggerAtMs) {
                    return predictedNext;
                }
                return observed != null ? observed.shield() : predictedFrom;
            }
            return observed != null ? observed.shield() : null;
        }

        public boolean isPredictionFiring(long nowMs) {
            return predictedNext != null && nowMs >= predictTriggerAtMs && nowMs < predictExpiresAtMs;
        }

        public HellionShield predictedNextShield() {
            return predictedNext;
        }

        // --- Module 2: Demonsplit & boss-reform memory ---

        public void observeScene(
                boolean mainBossPresent,
                HellionShield mainBossShield,
                boolean demonPresent,
                long nowMs) {
            if (mainBossPresent) {
                if (mainBossShield != null) {
                    rememberedBossShield = mainBossShield;
                    bossLastSeenMs = nowMs;
                }
                inDemonSplit = false;
                reformPreAttuneShield = null;
                reformPreAttuneUntilMs = 0L;
            } else if (demonPresent) {
                if (rememberedBossShield != null && nowMs - bossLastSeenMs <= 20_000L) {
                    inDemonSplit = true;
                }
            } else if (inDemonSplit && rememberedBossShield != null) {
                inDemonSplit = false;
                reformPreAttuneShield = rememberedBossShield;
                reformPreAttuneUntilMs = nowMs + 4_500L;
            }
        }

        public HellionShield activeReformPreAttune(long nowMs) {
            if (reformPreAttuneShield != null && nowMs < reformPreAttuneUntilMs) {
                return reformPreAttuneShield;
            }
            reformPreAttuneShield = null;
            reformPreAttuneUntilMs = 0L;
            return null;
        }

        public boolean isInDemonSplit() {
            return inDemonSplit;
        }

        public HellionShield rememberedBossShield() {
            return rememberedBossShield;
        }

        public Decision decidePreAttune(
                HotbarSnapshot hotbar,
                HellionShield desiredShield,
                BlazeDaggerConfig cfg,
                long nowMs) {
            if (hotbar == null || desiredShield == null || cfg == null || !cfg.preAttuneDowntime) {
                return Decision.NONE;
            }
            if (hotbar.heldFamily() == null) return Decision.NONE;
            DaggerFamily needed = desiredShield.dagger();
            int targetSlot = hotbar.slotOf(needed);
            if (targetSlot < 0) return Decision.NONE;

            reconcileHotbar(hotbar, nowMs, cfg.attuneRetryTimeoutMs);
            HellionShield current =
                    effectiveShield(needed, hotbar.loreOf(needed), nowMs, cfg.attuneRetryTimeoutMs);
            if (current == desiredShield) return Decision.NONE;

            int pace = Math.max(50, cfg.swapDelayMs);
            if (nowMs - lastHotbarSwapMs < pace) return Decision.NONE;
            if (hotbar.selectedSlot() != targetSlot) {
                return new Decision(ActionKind.SWAP_SLOT_ONLY, targetSlot, needed, desiredShield);
            }
            if (isPendingOn(needed, nowMs, cfg.attuneRetryTimeoutMs)) return Decision.NONE;
            return new Decision(ActionKind.ATTUNE_ONLY, targetSlot, needed, desiredShield);
        }

        // --- Module 3: Post-kill opening reset ---

        public void startPostKillReset(int currentSlot, boolean relevant, long nowMs) {
            if (!relevant && !(rememberedBossShield != null && nowMs - bossLastSeenMs <= 60_000L)) {
                return;
            }
            clearPrediction();
            inDemonSplit = false;
            reformPreAttuneShield = null;
            reformPreAttuneUntilMs = 0L;
            rememberedBossShield = null;
            bossLastSeenMs = 0L;
            postKillResetActive = true;
            postKillResetStartedMs = nowMs + 150L;
            postKillResetExpiresMs = nowMs + 4_000L;
            postKillReturnSlot = currentSlot;
        }

        public void cancelPostKillReset() {
            postKillResetActive = false;
        }

        public boolean isPostKillResetActive(long nowMs) {
            if (postKillResetActive && nowMs >= postKillResetExpiresMs) {
                postKillResetActive = false;
            }
            return postKillResetActive;
        }

        public Decision decidePostKillReset(
                HotbarSnapshot hotbar, BlazeDaggerConfig cfg, long nowMs) {
            if (!postKillResetActive || cfg == null || hotbar == null) return Decision.NONE;
            if (!cfg.postKillReset || nowMs >= postKillResetExpiresMs) {
                postKillResetActive = false;
                return Decision.NONE;
            }
            if (nowMs < postKillResetStartedMs) return Decision.NONE;

            reconcileHotbar(hotbar, nowMs, cfg.attuneRetryTimeoutMs);
            int pace = Math.max(80, cfg.swapDelayMs);
            if (nowMs - lastHotbarSwapMs < pace) return Decision.NONE;

            if (hotbar.firedustSlot() >= 0) {
                HellionShield fd =
                        effectiveShield(
                                DaggerFamily.FIREDUST,
                                hotbar.firedustLore(),
                                nowMs,
                                cfg.attuneRetryTimeoutMs);
                if (fd != HellionShield.ASHEN) {
                    if (hotbar.selectedSlot() != hotbar.firedustSlot()) {
                        return new Decision(
                                ActionKind.SWAP_SLOT_ONLY,
                                hotbar.firedustSlot(),
                                DaggerFamily.FIREDUST,
                                HellionShield.ASHEN);
                    }
                    if (isPendingOn(DaggerFamily.FIREDUST, nowMs, cfg.attuneRetryTimeoutMs)) {
                        return Decision.NONE;
                    }
                    return new Decision(
                            ActionKind.ATTUNE_ONLY,
                            hotbar.firedustSlot(),
                            DaggerFamily.FIREDUST,
                            HellionShield.ASHEN);
                }
            }

            if (hotbar.twilightSlot() >= 0) {
                HellionShield tw =
                        effectiveShield(
                                DaggerFamily.TWILIGHT,
                                hotbar.twilightLore(),
                                nowMs,
                                cfg.attuneRetryTimeoutMs);
                if (tw != HellionShield.SPIRIT) {
                    if (hotbar.selectedSlot() != hotbar.twilightSlot()) {
                        return new Decision(
                                ActionKind.SWAP_SLOT_ONLY,
                                hotbar.twilightSlot(),
                                DaggerFamily.TWILIGHT,
                                HellionShield.SPIRIT);
                    }
                    if (isPendingOn(DaggerFamily.TWILIGHT, nowMs, cfg.attuneRetryTimeoutMs)) {
                        return Decision.NONE;
                    }
                    return new Decision(
                            ActionKind.ATTUNE_ONLY,
                            hotbar.twilightSlot(),
                            DaggerFamily.TWILIGHT,
                            HellionShield.SPIRIT);
                }
            }

            postKillResetActive = false;
            if (postKillReturnSlot >= 0
                    && postKillReturnSlot < 9
                    && hotbar.selectedSlot() != postKillReturnSlot) {
                return new Decision(ActionKind.SWAP_SLOT_ONLY, postKillReturnSlot, null, null);
            }
            return Decision.NONE;
        }

        // --- Core Auto / Semi-Manual decisions ---

        public Decision decideAuto(
                HotbarSnapshot hotbar,
                HellionShield targetShield,
                BlazeDaggerConfig cfg,
                long nowMs) {
            if (hotbar == null || targetShield == null || cfg == null) return Decision.NONE;
            if (hotbar.heldFamily() == null) return Decision.NONE;
            DaggerFamily needed = targetShield.dagger();
            int targetSlot = hotbar.slotOf(needed);
            if (targetSlot < 0) return Decision.NONE;

            reconcileHotbar(hotbar, nowMs, cfg.attuneRetryTimeoutMs);
            HellionShield currentOnNeeded =
                    effectiveShield(needed, hotbar.loreOf(needed), nowMs, cfg.attuneRetryTimeoutMs);
            boolean needSlotSwap = hotbar.selectedSlot() != targetSlot;
            boolean needAttune = currentOnNeeded != targetShield;
            boolean pendingOnNeeded = isPendingOn(needed, nowMs, cfg.attuneRetryTimeoutMs);
            boolean swapReady = cfg.swapDelayMs <= 0 || nowMs - lastHotbarSwapMs >= cfg.swapDelayMs;

            if (needSlotSwap) {
                if (!swapReady) return Decision.NONE;
                if (needAttune && cfg.swapDelayMs == 0 && !pendingOnNeeded) {
                    return new Decision(
                            ActionKind.SWAP_SLOT_AND_ATTUNE, targetSlot, needed, targetShield);
                }
                return new Decision(ActionKind.SWAP_SLOT_ONLY, targetSlot, needed, targetShield);
            }
            if (!needAttune || pendingOnNeeded || !swapReady) return Decision.NONE;
            return new Decision(ActionKind.ATTUNE_ONLY, targetSlot, needed, targetShield);
        }

        public Decision decideSemiManual(
                HotbarSnapshot hotbar,
                HellionShield targetShield,
                BlazeDaggerConfig cfg,
                long nowMs) {
            if (hotbar == null || targetShield == null || cfg == null) return Decision.NONE;
            if (hotbar.heldFamily() == null) return Decision.NONE;
            DaggerFamily needed = targetShield.dagger();
            int targetSlot = hotbar.slotOf(needed);
            if (targetSlot < 0) return Decision.NONE;

            reconcileHotbar(hotbar, nowMs, cfg.attuneRetryTimeoutMs);
            HellionShield currentOnNeeded =
                    effectiveShield(needed, hotbar.loreOf(needed), nowMs, cfg.attuneRetryTimeoutMs);
            boolean needSlotSwap = hotbar.selectedSlot() != targetSlot;
            boolean needAttune = currentOnNeeded != targetShield;

            if (needSlotSwap) {
                if (needAttune) {
                    return new Decision(
                            ActionKind.SWAP_SLOT_AND_ATTUNE, targetSlot, needed, targetShield);
                }
                return new Decision(ActionKind.SWAP_SLOT_ONLY, targetSlot, needed, targetShield);
            }
            if (needAttune) {
                return new Decision(ActionKind.ATTUNE_ONLY, targetSlot, needed, targetShield);
            }
            return Decision.NONE;
        }
    }

    public static boolean isSlayerBossSlainMessage(String rawMessage) {
        if (rawMessage == null || rawMessage.isEmpty()) return false;
        String upper = stripFormatting(rawMessage).toUpperCase(Locale.ROOT);
        return upper.contains("SLAYER BOSS SLAIN") || upper.contains("SLAYER QUEST COMPLETE");
    }

    public static HellionShield parseAttunementFromLore(
            DaggerFamily family, List<String> loreLines) {
        if (family == null || loreLines == null || loreLines.isEmpty()) return null;
        for (String raw : loreLines) {
            if (raw == null || raw.isEmpty()) continue;
            String clean = stripFormatting(raw);
            if (clean.toLowerCase(Locale.ROOT).contains("attuned:")) {
                HellionShield shield = HellionShield.parseText(clean);
                if (shield != null && family.contains(shield)) return shield;
            }
        }
        return null;
    }

    public static HellionShield selectShieldForEntity(
            double ex, double ey, double ez, List<ShieldCandidate> candidates) {
        var c = selectCandidateForEntity(ex, ey, ez, candidates);
        return c == null ? null : c.shield();
    }

    public static ShieldCandidate selectCandidateForEntity(
            double ex, double ey, double ez, List<ShieldCandidate> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;

        // Pass 1: tight vertical column directly above the hit entity
        ShieldCandidate best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (var c : candidates) {
            double dx = c.x() - ex;
            double dz = c.z() - ez;
            double dy = c.y() - ey;
            double hSq = dx * dx + dz * dz;
            if (hSq <= 9.0 && dy >= -1.0 && dy <= 5.5) {
                double score = hSq + 0.25 * dy * dy;
                if (score < bestScore) {
                    bestScore = score;
                    best = c;
                }
            }
        }
        if (best != null) return best;

        // Pass 2: closest candidate within 6 blocks 3D
        for (var c : candidates) {
            double dx = c.x() - ex;
            double dy = c.y() - ey;
            double dz = c.z() - ez;
            double dSq = dx * dx + dy * dy + dz * dz;
            if (dSq <= 36.0) {
                double score = dx * dx + dz * dz + 0.25 * dy * dy;
                if (score < bestScore) {
                    bestScore = score;
                    best = c;
                }
            }
        }
        return best;
    }

    public static HellionShield selectFallbackInCone(
            double eyeX,
            double eyeY,
            double eyeZ,
            double lookX,
            double lookY,
            double lookZ,
            double maxRange,
            List<ShieldCandidate> candidates) {
        var c =
                selectFallbackCandidateInCone(
                        eyeX, eyeY, eyeZ, lookX, lookY, lookZ, maxRange, candidates);
        return c == null ? null : c.shield();
    }

    public static ShieldCandidate selectFallbackCandidateInCone(
            double eyeX,
            double eyeY,
            double eyeZ,
            double lookX,
            double lookY,
            double lookZ,
            double maxRange,
            List<ShieldCandidate> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;
        double lookLen = Math.sqrt(lookX * lookX + lookY * lookY + lookZ * lookZ);
        if (lookLen < 1e-6) return null;
        double lx = lookX / lookLen;
        double ly = lookY / lookLen;
        double lz = lookZ / lookLen;
        double limit = maxRange + 2.0;

        ShieldCandidate best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (var c : candidates) {
            double dx = c.x() - eyeX;
            double dy = c.y() - eyeY;
            double dz = c.z() - eyeZ;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist <= 0.01 || dist > limit) continue;
            double dot = (dx * lx + dy * ly + dz * lz) / dist;
            if (dot < 0.85) continue;
            double score = dist * (2.0 - dot);
            if (score < bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    public static HellionShield selectDowntimeDemonShield(
            double px, double py, double pz, List<ShieldCandidate> candidates, double maxRange) {
        if (candidates == null || candidates.isEmpty()) return null;
        double maxSq = maxRange * maxRange;
        HellionShield best = null;
        double bestSq = Double.POSITIVE_INFINITY;
        for (var c : candidates) {
            if (!c.isDemonMinion()) continue;
            double dx = c.x() - px;
            double dy = c.y() - py;
            double dz = c.z() - pz;
            double dSq = dx * dx + dy * dy + dz * dz;
            if (dSq <= maxSq && dSq < bestSq) {
                bestSq = dSq;
                best = c.shield();
            }
        }
        return best;
    }

    public static String stripFormatting(String s) {
        return s == null ? "" : FORMATTING_CODES.matcher(s).replaceAll("");
    }

    private BlazeDaggerLogic() {}
}

package dev.sanctuaryorbs.damage;

import java.util.Collection;
import java.util.List;

/**
 * Pure target-matching, merging, punch-animation, and float/fade lifecycle logic for Better Damage
 * Number. Contains zero Minecraft client/rendering references so JUnit 5 can exercise it directly.
 */
public final class DamageMergeLogic {
    public static final double MIN_SEARCH_RADIUS = 2.5;
    public static final double HORIZONTAL_CENTER_PRIORITY_SQ = 0.5625; // 0.75^2
    public static final double FALLBACK_MERGE_DIST_SQ = 6.25; // 2.5^2
    public static final long MAX_TOTAL_DAMAGE = Long.MAX_VALUE / 2;

    public static final long PUNCH_DURATION_MS = 300L;
    public static final long PUNCH_COOLDOWN_MS = 220L;
    public static final long DEAD_GRACE_MS = 350L;
    public static final long FLOAT_DURATION_MS = 1100L;
    public static final double FLOAT_RISE_BLOCKS = 0.75;

    public record TargetCandidate(
            int entityId,
            boolean realPlayer,
            int hurtTime,
            double x,
            double y,
            double z,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ) {
        public double width() {
            return Math.max(0.0, Math.max(maxX - minX, maxZ - minZ));
        }

        public double height() {
            return Math.max(0.0, maxY - minY);
        }

        public boolean containsHorizontal(double px, double pz) {
            return px >= minX && px <= maxX && pz >= minZ && pz <= maxZ;
        }
    }

    public static final class MergedDamageEntry {
        public final String key;
        public final int boundEntityId;
        public long totalDamage;
        public boolean hasCrit;
        public boolean hasOverload;
        public int lastColorRgb;
        public long lastHitTimeMs;
        public boolean floating;
        public long floatStartTimeMs;
        public boolean targetDetached;
        public long targetDetachedAtMs;
        public double anchorX;
        public double anchorY;
        public double anchorZ;
        public double entityHeight;
        public long punchStartTimeMs = -1L;
        public long lastPunchTimeMs = -1L;

        public MergedDamageEntry(
                String key,
                int boundEntityId,
                long initialDamage,
                boolean crit,
                boolean overload,
                int colorRgb,
                double anchorX,
                double anchorY,
                double anchorZ,
                double entityHeight,
                long nowMs) {
            this.key = key;
            this.boundEntityId = boundEntityId;
            this.totalDamage = Math.min(Math.max(0L, initialDamage), MAX_TOTAL_DAMAGE);
            this.hasCrit = crit;
            this.hasOverload = overload;
            this.lastColorRgb = colorRgb & 0x00FFFFFF;
            this.anchorX = anchorX;
            this.anchorY = anchorY;
            this.anchorZ = anchorZ;
            this.entityHeight = Math.max(0.6, entityHeight);
            this.lastHitTimeMs = nowMs;
            this.punchStartTimeMs = nowMs;
            this.lastPunchTimeMs = nowMs;
        }

        public void mergeHit(
                long damage, boolean crit, boolean overload, int colorRgb, long nowMs) {
            if (damage > 0L) {
                long room = MAX_TOTAL_DAMAGE - totalDamage;
                totalDamage = damage >= room ? MAX_TOTAL_DAMAGE : totalDamage + damage;
            }
            if (crit) hasCrit = true;
            if (overload) hasOverload = true;
            lastColorRgb = colorRgb & 0x00FFFFFF;
            lastHitTimeMs = nowMs;
            if (lastPunchTimeMs < 0L || nowMs - lastPunchTimeMs >= PUNCH_COOLDOWN_MS) {
                punchStartTimeMs = nowMs;
                lastPunchTimeMs = nowMs;
            }
        }

        /** Reference mod 3-segment elastic punch curve (1.0 -> 1.15 -> 0.96 -> 1.0 over 300ms). */
        public float punchScale(long nowMs, boolean enabled) {
            return punchScale(nowMs, enabled, 1.0f);
        }

        public float punchScale(long nowMs, boolean enabled, float strength) {
            if (!enabled || punchStartTimeMs < 0L || strength <= 0f) return 1.0f;
            long elapsed = nowMs - punchStartTimeMs;
            if (elapsed < 0L || elapsed >= PUNCH_DURATION_MS) return 1.0f;
            float t = (float) elapsed / (float) PUNCH_DURATION_MS;
            float delta;
            if (t < 1f / 3f) {
                delta = (t * 3f) * 0.15f;
            } else if (t < 2f / 3f) {
                delta = 0.15f - ((t - 1f / 3f) * 3f) * 0.19f;
            } else {
                delta = -0.04f + ((t - 2f / 3f) * 3f) * 0.04f;
            }
            return Math.max(0.5f, 1.0f + delta * strength);
        }

        /** Subtle upward hop when damage value updates (220ms sine arch). */
        public double punchRiseY(long nowMs, boolean enabled, float strength) {
            if (!enabled || punchStartTimeMs < 0L || strength <= 0f) return 0.0;
            long elapsed = nowMs - punchStartTimeMs;
            long hopMs = 220L;
            if (elapsed <= 0L || elapsed >= hopMs) return 0.0;
            double t = (double) elapsed / (double) hopMs;
            return 0.07 * strength * Math.sin(Math.PI * t);
        }

        /**
         * Updates anchor following, dead-grace transition, and floating fade timer.
         *
         * @return {@code true} when the entry has fully expired and should be removed.
         */
        public boolean updateLifecycle(
                long nowMs,
                long holdDurationMs,
                boolean targetAlive,
                double targetX,
                double targetY,
                double targetZ,
                double targetHeight) {
            if (!floating) {
                if (boundEntityId >= 0) {
                    if (targetAlive) {
                        anchorX = targetX;
                        anchorY = targetY;
                        anchorZ = targetZ;
                        entityHeight = Math.max(0.6, targetHeight);
                        targetDetached = false;
                    } else if (!targetDetached) {
                        targetDetached = true;
                        targetDetachedAtMs = nowMs;
                    }
                }
                boolean holdExpired = nowMs - lastHitTimeMs >= holdDurationMs;
                boolean deadExpired =
                        boundEntityId >= 0
                                && targetDetached
                                && nowMs - Math.max(lastHitTimeMs, targetDetachedAtMs)
                                        >= DEAD_GRACE_MS;
                if (holdExpired || deadExpired) {
                    floating = true;
                    floatStartTimeMs = nowMs;
                }
                return false;
            }
            return nowMs - floatStartTimeMs >= FLOAT_DURATION_MS;
        }

        public float fadeProgress(long nowMs) {
            if (!floating) return 0f;
            long elapsed = nowMs - floatStartTimeMs;
            if (elapsed <= 0L) return 0f;
            if (elapsed >= FLOAT_DURATION_MS) return 1f;
            return (float) elapsed / (float) FLOAT_DURATION_MS;
        }

        public float fadeAlpha(long nowMs) {
            float t = fadeProgress(nowMs);
            return Math.max(0f, 1f - t * t);
        }

        public float fadeScale(long nowMs) {
            float t = fadeProgress(nowMs);
            return Math.max(0.1f, 1f - 0.3f * t * t);
        }

        public double floatRiseY(long nowMs) {
            return FLOAT_RISE_BLOCKS * fadeProgress(nowMs);
        }
    }

    private DamageMergeLogic() {}

    public static double distanceSqToAabb(TargetCandidate c, double px, double py, double pz) {
        double dx =
                px < c.minX() ? c.minX() - px : (px > c.maxX() ? px - c.maxX() : 0.0);
        double dy =
                py < c.minY() ? c.minY() - py : (py > c.maxY() ? py - c.maxY() : 0.0);
        double dz =
                pz < c.minZ() ? c.minZ() - pz : (pz > c.maxZ() ? pz - c.maxZ() : 0.0);
        return dx * dx + dy * dy + dz * dz;
    }

    public static double horizontalCenterDistSq(TargetCandidate c, double px, double pz) {
        double dx = c.x() - px;
        double dz = c.z() - pz;
        return dx * dx + dz * dz;
    }

    public static TargetCandidate selectBestTarget(
            double hitX, double hitY, double hitZ, List<TargetCandidate> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;

        TargetCandidate best = null;
        boolean bestIsMob = false;
        boolean bestCentered = false;
        double bestDistSq = Double.POSITIVE_INFINITY;
        boolean bestHurt = false;

        for (TargetCandidate c : candidates) {
            double maxRadius = Math.max(MIN_SEARCH_RADIUS, Math.max(c.width(), c.height()) * 0.75);
            double distSq = distanceSqToAabb(c, hitX, hitY, hitZ);
            if (distSq > maxRadius * maxRadius) continue;

            boolean isMob = !c.realPlayer();
            boolean centered =
                    horizontalCenterDistSq(c, hitX, hitZ) <= HORIZONTAL_CENTER_PRIORITY_SQ
                            || c.containsHorizontal(hitX, hitZ);
            boolean hurt = c.hurtTime() > 0;

            if (best == null || isBetter(isMob, centered, distSq, hurt, bestIsMob, bestCentered, bestDistSq, bestHurt)) {
                best = c;
                bestIsMob = isMob;
                bestCentered = centered;
                bestDistSq = distSq;
                bestHurt = hurt;
            }
        }
        return best;
    }

    private static boolean isBetter(
            boolean isMob,
            boolean centered,
            double distSq,
            boolean hurt,
            boolean bestIsMob,
            boolean bestCentered,
            double bestDistSq,
            boolean bestHurt) {
        if (isMob != bestIsMob) return isMob;
        if (centered != bestCentered) return centered;
        double diff = distSq - bestDistSq;
        if (Math.abs(diff) > 1e-4) return diff < 0.0;
        if (hurt != bestHurt) return hurt;
        return false;
    }

    /** Fallback merge when a target vanished on the killing tick; merges within 2.5 blocks. */
    public static MergedDamageEntry findNearbyFallbackEntry(
            double hitX, double hitY, double hitZ, Collection<MergedDamageEntry> entries) {
        if (entries == null || entries.isEmpty()) return null;
        MergedDamageEntry best = null;
        double bestDistSq = FALLBACK_MERGE_DIST_SQ;
        for (MergedDamageEntry entry : entries) {
            if (entry.floating) continue;
            double centerY = entry.anchorY + entry.entityHeight * 0.5;
            double dx = entry.anchorX - hitX;
            double dy = centerY - hitY;
            double dz = entry.anchorZ - hitZ;
            double dSq = dx * dx + dy * dy + dz * dz;
            if (dSq <= bestDistSq) {
                bestDistSq = dSq;
                best = entry;
            }
        }
        return best;
    }

    public static String entityKey(int entityId) {
        return "e" + entityId;
    }

    public static String coordinateKey(double x, double y, double z) {
        return "c" + Math.round(x) + "," + Math.round(y) + "," + Math.round(z);
    }
}

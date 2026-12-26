// Adapted from SkyPocket (FriedLoop/Skypocket-for-hypixel-skyblock),
// commit e58cae9993181a285aebe2c91b1e122d0eab499f, Copyright (C) 2026 bitveil,
// licensed under GNU LGPL v3 or later (licenses/SkyPocket-LGPL-3.0.txt).
// Distributed as part of Lunaciia's Useless Stuffs under GNU GPL v3 (LICENSE).
package dev.sanctuaryorbs.slayer;

import net.minecraft.world.phys.AABB;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure rules and math for Wolf Slayer tracking, T5 summon riding detection, and radar display. */
public final class WolfSlayerLogic {
    public static final double SLAYER_SCALE = 1.1;
    public static final double RIDING_ENTER = 0.40;
    public static final double RIDING_EXIT = 0.35;
    public static final long RIDING_GRACE_MS = 1_500L;
    public static final long OWNERSHIP_HOLD_MS = 2_000L;
    public static final long T5_LABEL_GRACE_MS = 10_000L;
    public static final double OWNER_SEPARATION_MARGIN = 0.5;
    public static final double TRIANGLE_HALF_HEIGHT_FACTOR = 0.375;
    public static final double ELEVATION_THRESHOLD = 1.8;
    public static final long SERVER_POS_TTL_MS = 400L;
    public static final long TELEPORT_TRAIL_MS = 1_200L;
    public static final double TELEPORT_TRAIL_MIN_DIST = 2.0;
    public static final double GLIDE_MIN_HSPEED = 0.04;
    public static final double GLIDE_COS_THRESHOLD = 0.85;
    public static final double GLIDE_COS_MARGIN = 0.08;
    public static final double GLIDE_MAX_PERP_MISS = 2.4;
    public static final double GLIDE_MIN_SUMMON_DIST = 0.35;
    public static final double GLIDE_MAX_SUMMON_DIST = 20.0;
    public static final double GLIDE_VERTICAL_DROP_VY = -0.06;
    public static final double GLIDE_VERTICAL_DROP_RADIUS = 1.6;
    public static final long GLIDE_HOLD_MS = 350L;

    public record SummonPoint(int id, double x, double y, double z) {}

    public record GroundLanding(double x, double y, double z, double etaTicks) {}

    public record ScreenProjection(
            boolean onScreen,
            double angleFromCrosshairDeg,
            double edgeX,
            double edgeY,
            double edgeAngleRad,
            String elevation) {}

    public static final String SVEN_NAME = "Sven Packmaster";
    public static final String PACKMASTER_SOUL_NAME = "Packmaster Soul";

    private static final String[] WOLF_BOSS_NAMES = {SVEN_NAME, PACKMASTER_SOUL_NAME};
    private static final Pattern OWNER =
            Pattern.compile(
                    "^(?<owner>.+?)(?:['\u2018\u2019]s|(?<=s)['\u2018\u2019])\\s+SLAYER\\s+BOSS$",
                    Pattern.CASE_INSENSITIVE);

    public enum Role {
        BOSS(PACKMASTER_SOUL_NAME, "minecraft:snowy"),
        WARRIOR("Warrior Wolf", "minecraft:striped"),
        RANGER("Ranger Wolf", "minecraft:rusty"),
        HOWLING("Howling Wolf", "minecraft:spotted"),
        EXPLOSIVE("Explosive Wolf", "minecraft:black");

        public final String label;
        public final String variant;

        Role(String label, String variant) {
            this.label = label;
            this.variant = variant;
        }
    }

    public enum RidingDecision {
        KEEP,
        LOCK,
        GRACE,
        RELEASE
    }

    private static final Map<String, Role> BY_VARIANT =
            Map.of(
                    Role.BOSS.variant, Role.BOSS,
                    Role.WARRIOR.variant, Role.WARRIOR,
                    Role.RANGER.variant, Role.RANGER,
                    Role.HOWLING.variant, Role.HOWLING,
                    Role.EXPLOSIVE.variant, Role.EXPLOSIVE);

    private WolfSlayerLogic() {}

    /** Matches only live T1-T4 Sven Packmaster or T5 Packmaster Soul health/hit label lines. */
    public static String wolfBossName(String strippedText) {
        if (strippedText == null) return null;
        String line = strippedText.trim();
        if (!line.endsWith("\u2764")
                && !line.endsWith("\u2764 \uE01A")
                && !line.endsWith(" Hits")) {
            return null;
        }
        String best = null;
        for (String candidate : WOLF_BOSS_NAMES) {
            if (line.contains(candidate) && (best == null || candidate.length() > best.length())) {
                best = candidate;
            }
        }
        return best;
    }

    public static boolean isWolfBossBody(
            String bossName, boolean baby, double scale, String variant) {
        if (baby || scale < SLAYER_SCALE) return false;
        return (SVEN_NAME.equals(bossName) && "minecraft:pale".equals(variant))
                || (PACKMASTER_SOUL_NAME.equals(bossName) && "minecraft:snowy".equals(variant));
    }

    public static Role roleOfText(String strippedText) {
        if (strippedText == null) return null;
        for (Role role : Role.values()) {
            if (strippedText.contains(role.label)) return role;
        }
        return null;
    }

    public static Role roleOfVariant(String variant) {
        return variant == null ? null : BY_VARIANT.get(variant);
    }

    public static String ownerInLine(String strippedText) {
        if (strippedText == null) return null;
        Matcher matcher = OWNER.matcher(strippedText.trim());
        return matcher.matches() ? matcher.group("owner") : null;
    }

    public static boolean isOwnedBy(String owner, String localPlayerName) {
        return owner != null && localPlayerName != null && owner.equalsIgnoreCase(localPlayerName);
    }

    /** True for known Wolf Slayer zones (Hub Ruins, Park/Howling Cave) or when mode is unknown. */
    public static boolean isWolfSlayerArea(String mode) {
        return mode == null
                || mode.isBlank()
                || mode.equalsIgnoreCase("hub")
                || mode.equalsIgnoreCase("foraging_1");
    }

    public static boolean clearlyCloser(double nearestSq, double otherSq) {
        return Math.sqrt(otherSq) - Math.sqrt(nearestSq) >= OWNER_SEPARATION_MARGIN;
    }

    public static double overlaps(AABB a, AABB b) {
        return overlaps(
                a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ, b.minX, b.minY, b.minZ, b.maxX,
                b.maxY, b.maxZ);
    }

    public static double overlaps(
            double minAx,
            double minAy,
            double minAz,
            double maxAx,
            double maxAy,
            double maxAz,
            double minBx,
            double minBy,
            double minBz,
            double maxBx,
            double maxBy,
            double maxBz) {
        double x = Math.min(maxAx, maxBx) - Math.max(minAx, minBx);
        double y = Math.min(maxAy, maxBy) - Math.max(minAy, minBy);
        double z = Math.min(maxAz, maxBz) - Math.max(minAz, minBz);
        if (x <= 0.0 || y <= 0.0 || z <= 0.0) return 0.0;
        double volA = (maxAx - minAx) * (maxAy - minAy) * (maxAz - minAz);
        double volB = (maxBx - minBx) * (maxBy - minBy) * (maxBz - minBz);
        double smaller = Math.min(volA, volB);
        return smaller <= 0.0 ? 0.0 : (x * y * z) / smaller;
    }

    public static RidingDecision ridingDecision(
            double currentShare, double bestShare, long elapsedMs) {
        if (currentShare >= RIDING_EXIT) return RidingDecision.KEEP;
        if (bestShare >= RIDING_ENTER) return RidingDecision.LOCK;
        return elapsedMs <= RIDING_GRACE_MS ? RidingDecision.GRACE : RidingDecision.RELEASE;
    }

    /**
     * World delta (target - player) to HUD-relative angle in radians; player facing is up (-PI/2).
     */
    public static double relativeBearing(double dx, double dz, float playerYawDegrees) {
        double rad = Math.toRadians(playerYawDegrees);
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);
        double screenX = -dx * cos - dz * sin;
        double screenY = dx * sin - dz * cos;
        return Math.atan2(screenY, screenX);
    }

    /** Linear ARGB interpolation across near -> mid -> far distance stops. */
    public static int distanceColor(
            double distance,
            double nearDistance,
            double midDistance,
            double farDistance,
            int nearColor,
            int midColor,
            int farColor) {
        if (!(distance > nearDistance)) return nearColor;
        if (distance >= farDistance) return farColor;
        if (distance <= midDistance) {
            double span = midDistance - nearDistance;
            return lerpColor(
                    nearColor, midColor, span <= 0.0 ? 1.0 : (distance - nearDistance) / span);
        }
        double span = farDistance - midDistance;
        return lerpColor(midColor, farColor, span <= 0.0 ? 1.0 : (distance - midDistance) / span);
    }

    /**
     * Projects a 3D world point relative to Minecraft's camera orientation onto the GUI viewport,
     * computing whether it is inside the screen frustum, its angle from the crosshair, an inset
     * screen-edge indicator position/angle when off-screen, and an elevation arrow relative to
     * playerY.
     */
    public static ScreenProjection projectTarget(
            double camX,
            double camY,
            double camZ,
            float yawDeg,
            float pitchDeg,
            double fovDeg,
            double targetX,
            double targetY,
            double targetZ,
            double playerY,
            int screenWidth,
            int screenHeight,
            double margin) {
        double yaw = Math.toRadians(yawDeg);
        double pitch = Math.toRadians(pitchDeg);
        double sinY = Math.sin(yaw);
        double cosY = Math.cos(yaw);
        double sinP = Math.sin(pitch);
        double cosP = Math.cos(pitch);

        // Camera forward (F), screen-right (R), and screen-up (U) basis vectors in Minecraft
        // coords.
        double fx = -sinY * cosP;
        double fy = -sinP;
        double fz = cosY * cosP;
        double rx = -cosY;
        double rz = -sinY;
        double ux = -sinY * sinP;
        double uy = cosP;
        double uz = cosY * sinP;

        double dx = targetX - camX;
        double dy = targetY - camY;
        double dz = targetZ - camZ;

        double localX = dx * rx + dz * rz;
        double localY = dx * ux + dy * uy + dz * uz;
        double localZ = dx * fx + dy * fy + dz * fz;

        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double angleDeg =
                len < 1e-6 ? 0.0 : Math.toDegrees(Math.acos(Math.clamp(localZ / len, -1.0, 1.0)));

        double fov = Math.clamp(fovDeg, 30.0, 130.0);
        double tanHalf = Math.tan(Math.toRadians(fov) / 2.0);
        double aspect = Math.max(1, screenWidth) / (double) Math.max(1, screenHeight);
        boolean onScreen =
                localZ > 1e-4
                        && Math.abs(localX / (localZ * tanHalf * aspect)) <= 1.0
                        && Math.abs(localY / (localZ * tanHalf)) <= 1.0;

        // Screen-space direction (x right, y down).
        double dirX = localX;
        double dirY = -localY;
        double dirLen = Math.hypot(dirX, dirY);
        if (dirLen < 1e-6) {
            dirX = 0.0;
            dirY = 1.0;
            dirLen = 1.0;
        }
        double cosA = dirX / dirLen;
        double sinA = dirY / dirLen;
        double edgeAngle = Math.atan2(sinA, cosA);

        double cx = screenWidth / 2.0;
        double cy = screenHeight / 2.0;
        double m = Math.clamp(margin, 8.0, Math.max(8.0, Math.min(cx, cy) - 4.0));
        double halfW = Math.max(1.0, cx - m);
        double halfH = Math.max(1.0, cy - m);
        double tx = Math.abs(cosA) < 1e-6 ? Double.POSITIVE_INFINITY : halfW / Math.abs(cosA);
        double ty = Math.abs(sinA) < 1e-6 ? Double.POSITIVE_INFINITY : halfH / Math.abs(sinA);
        double t = Math.min(tx, ty);
        double edgeX = cx + cosA * t;
        double edgeY = cy + sinA * t;

        double elevDelta = targetY - playerY;
        String elevation =
                elevDelta >= ELEVATION_THRESHOLD
                        ? "\u2191"
                        : elevDelta <= -ELEVATION_THRESHOLD ? "\u2193" : "";
        return new ScreenProjection(onScreen, angleDeg, edgeX, edgeY, edgeAngle, elevation);
    }

    public static boolean shouldShowTracer(
            boolean enabled,
            boolean offscreenOnly,
            double minAngleDeg,
            boolean onScreen,
            double angleFromCrosshairDeg) {
        return enabled && (!offscreenOnly || !onScreen || angleFromCrosshairDeg >= minAngleDeg);
    }

    public static AABB boxAt(double x, double y, double z, double width, double height) {
        double half = width / 2.0;
        return new AABB(x - half, y, z - half, x + half, y + height, z + half);
    }

    public static double trailAlpha(long elapsedMs, long durationMs) {
        if (durationMs <= 0 || elapsedMs < 0) return 0.0;
        return Math.clamp(1.0 - elapsedMs / (double) durationMs, 0.0, 1.0);
    }

    /**
     * Predicts which summon a gliding T5 boss is heading toward, using a tight forward cone and
     * requiring an unambiguous angular margin over the second-closest candidate.
     */
    public static int predictSummonTarget(
            double bossX,
            double bossZ,
            double vx,
            double vz,
            java.util.List<SummonPoint> candidates) {
        double hSpeed = Math.hypot(vx, vz);
        if (hSpeed < GLIDE_MIN_HSPEED || candidates == null || candidates.isEmpty()) return -1;
        double hx = vx / hSpeed;
        double hz = vz / hSpeed;
        int bestId = -1;
        double bestCos = -2.0;
        double secondCos = -2.0;
        double bestPerp = Double.POSITIVE_INFINITY;
        for (SummonPoint c : candidates) {
            double dx = c.x() - bossX;
            double dz = c.z() - bossZ;
            double hDist = Math.hypot(dx, dz);
            if (hDist < GLIDE_MIN_SUMMON_DIST || hDist > GLIDE_MAX_SUMMON_DIST) continue;
            double cos = (dx * hx + dz * hz) / hDist;
            double perp = Math.abs(dx * (-hz) + dz * hx);
            if (cos > bestCos) {
                secondCos = bestCos;
                bestCos = cos;
                bestPerp = perp;
                bestId = c.id();
            } else if (cos > secondCos) {
                secondCos = cos;
            }
        }
        if (bestId < 0 || bestCos < GLIDE_COS_THRESHOLD || bestPerp > GLIDE_MAX_PERP_MISS)
            return -1;
        if (secondCos > -1.5 && bestCos - secondCos < GLIDE_COS_MARGIN) return -1;
        return bestId;
    }

    /**
     * Predicts which summon a gliding or diving T5 boss is heading toward, falling back to a
     * vertical-drop check when the boss hovers nearly directly above one unambiguous summon.
     */
    public static int predictSummonTarget(
            double bossX,
            double bossY,
            double bossZ,
            double vx,
            double vy,
            double vz,
            java.util.List<SummonPoint> candidates) {
        int coneHit = predictSummonTarget(bossX, bossZ, vx, vz, candidates);
        if (coneHit >= 0) return coneHit;
        if (vy > GLIDE_VERTICAL_DROP_VY || candidates == null || candidates.isEmpty()) return -1;

        int bestId = -1;
        double bestDist = Double.POSITIVE_INFINITY;
        double secondDist = Double.POSITIVE_INFINITY;
        for (SummonPoint c : candidates) {
            if (bossY - c.y() < 0.5) continue;
            double hDist = Math.hypot(c.x() - bossX, c.z() - bossZ);
            if (hDist < bestDist) {
                secondDist = bestDist;
                bestDist = hDist;
                bestId = c.id();
            } else if (hDist < secondDist) {
                secondDist = hDist;
            }
        }
        if (bestId < 0 || bestDist > GLIDE_VERTICAL_DROP_RADIUS) return -1;
        if (secondDist <= GLIDE_VERTICAL_DROP_RADIUS * 2.0 && secondDist - bestDist < 0.8)
            return -1;
        return bestId;
    }

    /** Projects a descending mid-air boss velocity onto groundY. */
    public static GroundLanding predictGroundLanding(
            double bossX,
            double bossY,
            double bossZ,
            double vx,
            double vy,
            double vz,
            double groundY) {
        if (bossY - groundY < 0.6 || vy > -0.05 || Math.hypot(vx, vz) < 0.10) return null;
        double eta = (groundY - bossY) / vy;
        if (!Double.isFinite(eta) || eta <= 0.0 || eta > 30.0) return null;
        return new GroundLanding(bossX + vx * eta, groundY, bossZ + vz * eta, eta);
    }

    private static int lerpColor(int from, int to, double t) {
        double k = Math.clamp(t, 0.0, 1.0);
        int a =
                (int)
                        Math.round(
                                ((from >>> 24) & 0xFF)
                                        + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * k);
        int r =
                (int)
                        Math.round(
                                ((from >>> 16) & 0xFF)
                                        + (((to >>> 16) & 0xFF) - ((from >>> 16) & 0xFF)) * k);
        int g =
                (int)
                        Math.round(
                                ((from >>> 8) & 0xFF)
                                        + (((to >>> 8) & 0xFF) - ((from >>> 8) & 0xFF)) * k);
        int b = (int) Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * k);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}

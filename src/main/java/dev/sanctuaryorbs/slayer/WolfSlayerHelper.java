// Adapted from SkyPocket (FriedLoop/Skypocket-for-hypixel-skyblock),
// commit e58cae9993181a285aebe2c91b1e122d0eab499f, Copyright (C) 2026 bitveil,
// licensed under GNU LGPL v3 or later (licenses/SkyPocket-LGPL-3.0.txt).
// Distributed as part of Lunaciia's Useless Stuffs under GNU GPL v3 (LICENSE).
package dev.sanctuaryorbs.slayer;

import dev.sanctuaryorbs.mixin.TextDisplayAccessor;
import dev.sanctuaryorbs.mixin.WolfVariantAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.ui.UiText;

/**
 * Tracks T1-T5 Wolf Slayer bosses for the local radar and manages T5 (Packmaster Soul) summon
 * hiding and world marker targets.
 */
public final class WolfSlayerHelper {
    public record RadarTarget(int entityId, double x, double y, double z, boolean possessed) {}

    public record CombatTarget(
            Entity entity, Wolf boss, boolean possessed, boolean own, boolean t5) {}

    public record TeleportTrail(
            Vec3 from, Vec3 to, boolean possessed, boolean own, boolean t5, long startedMs) {
        static TeleportTrail from(EntityMotionTracker.Trail t) {
            return new TeleportTrail(
                    t.from(), t.to(), t.highlighted(), t.own(), t.major(), t.startedMs());
        }
    }

    public record GlidePrediction(
            Wolf boss, Entity predictedSummon, Vec3 from, Vec3 landing, boolean own) {}

    private record VelocityTrack(
            Vec3 lastPos,
            Vec3 anchorPos,
            Vec3 vel,
            int stableTicks,
            long lastMoveMs,
            int lastPredictedId,
            double lastPredictedDist,
            long lastPredictedAtMs) {}

    private record Boss(Entity boss, Entity stand, String name, String text, String owner) {
        boolean local(String playerName) {
            return WolfSlayerLogic.isOwnedBy(owner, playerName);
        }
    }

    private record Labels(Entity name, Entity owner) {
        Labels withOwner(Entity found) {
            return new Labels(name, found);
        }
    }

    private static final double SCAN_RANGE = 32.0;
    private static final double SUMMON_REACH = 16.0;
    private static final double SUMMON_CANDIDATE_RANGE = 20.0;
    private static final double BIND_REACH = 2.0;
    private static final double BOX_REACH = 1.0;
    private static final double OWNER_REACH_SIDE = 1.0;
    private static final double OWNER_REACH_UP = 1.5;

    private static final Map<Entity, Boss> BY_BODY = new IdentityHashMap<>();
    private static final Map<Entity, Boss> BY_STAND = new IdentityHashMap<>();
    private static final Map<Wolf, Long> T5_LAST_SEEN = new IdentityHashMap<>();
    private static final Map<Wolf, String> T5_OWNERS = new IdentityHashMap<>();
    private static final List<Wolf> T5_BOSSES = new ArrayList<>(2);

    private static final Map<Entity, Entity> RIDDEN_BY = new HashMap<>(4);
    private static final Map<Entity, Long> RIDDEN_SEEN_AT = new HashMap<>(4);
    private static final Map<Entity, Entity> OWNERSHIP = new HashMap<>(8);
    private static final Map<Entity, Long> OWNERSHIP_AT = new HashMap<>(8);
    private static final Map<Entity, Labels> WOLF_TO_STANDS = new HashMap<>(8);
    private static final Map<Entity, Entity> STAND_TO_WOLF = new HashMap<>(16);
    private static final List<Entity> SUMMONS = new ArrayList<>(8);
    private static final Map<Wolf, WolfSlayerLogic.Role> ROLE_CACHE = new IdentityHashMap<>();
    private static final EntityMotionTracker<Entity> MOTION = new EntityMotionTracker<>();
    private static final Map<Entity, VelocityTrack> VELOCITY = new IdentityHashMap<>();
    private static final Map<Entity, GlidePrediction> GLIDE_BY_BOSS = new IdentityHashMap<>();
    private static final int MAX_TRAILS = 12;

    private static volatile List<RadarTarget> radarTargets = List.of();
    private static volatile List<Wolf> markedBossList = List.of();
    private static volatile List<CombatTarget> combatTargetList = List.of();
    private static volatile List<TeleportTrail> activeTrails = List.of();
    private static volatile List<GlidePrediction> glidePredictions = List.of();
    private static int idleScanTicks;

    private WolfSlayerHelper() {}

    public static boolean isActive() {
        return OrbHudClient.config != null && OrbHudClient.config.wolfSlayer.enabled;
    }

    /**
     * Handles authoritative server position updates on the client main thread before vanilla's
     * 3-tick interpolation completes, enabling instant T5 possession lock and teleport trails.
     */
    public static void onEntityPositionPacket(int entityId, double newX, double newY, double newZ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null || OrbHudClient.config == null)
            return;
        WolfSlayerConfig cfg = OrbHudClient.config.wolfSlayer;
        if (!cfg.enabled || !cfg.instantTeleportLock) return;
        Entity entity = mc.level.getEntity(entityId);
        if (!(entity instanceof Wolf wolf) || gone(wolf)) return;

        long now = System.currentTimeMillis();
        Vec3 oldPos = authoritativePos(wolf, now, cfg);
        Vec3 newPos = new Vec3(newX, newY, newZ);
        MOTION.recordPosition(wolf, newPos, now);

        boolean t5 = T5_LAST_SEEN.containsKey(wolf);
        Boss bound = BY_BODY.get(wolf);
        if (!t5 && bound == null) return;

        String localName = mc.player.getName().getString();
        boolean own =
                t5
                        ? WolfSlayerLogic.isOwnedBy(T5_OWNERS.get(wolf), localName)
                        : bound.local(localName);

        if (t5) {
            AABB bossBox = authoritativeBox(wolf, now, cfg);
            Entity best = null;
            double bestShare = 0.0;
            for (Entity summon : SUMMONS) {
                if (gone(summon)) continue;
                Entity ownerBoss = OWNERSHIP.get(summon);
                if (ownerBoss != null && ownerBoss != wolf) continue;
                if (ownerBoss == null
                        && authoritativePos(summon, now, cfg).distanceToSqr(newPos)
                                > SUMMON_REACH * SUMMON_REACH) {
                    continue;
                }
                double share =
                        WolfSlayerLogic.overlaps(bossBox, authoritativeBox(summon, now, cfg));
                if (share > bestShare) {
                    bestShare = share;
                    best = summon;
                }
            }
            if (best != null && bestShare >= WolfSlayerLogic.RIDING_ENTER) {
                OWNERSHIP.put(best, wolf);
                OWNERSHIP_AT.put(best, now);
                RIDDEN_BY.put(wolf, best);
                RIDDEN_SEEN_AT.put(wolf, now);
            }
        }

        if (oldPos.distanceTo(newPos) >= WolfSlayerLogic.TELEPORT_TRAIL_MIN_DIST) {
            double halfH = wolf.getBbHeight() * 0.5;
            MOTION.addTrail(
                    new EntityMotionTracker.Trail(
                            oldPos.add(0.0, halfH, 0.0),
                            newPos.add(0.0, halfH, 0.0),
                            t5 && RIDDEN_BY.get(wolf) != null,
                            own,
                            t5,
                            now),
                    MAX_TRAILS);
        }

        MOTION.pruneTrails(now, WolfSlayerLogic.TELEPORT_TRAIL_MS);
        activeTrails = toTeleportTrails(MOTION.trails());
        publishTargets(localName, cfg);
    }

    /**
     * Updates P1 glide predictions immediately upon receiving a relative entity move packet,
     * bypassing both client tick latency and vanilla's 3-tick interpolation delay.
     */
    public static void onEntityMovePacket(Wolf wolf, Vec3 newPos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null || OrbHudClient.config == null)
            return;
        WolfSlayerConfig cfg = OrbHudClient.config.wolfSlayer;
        if (!cfg.enabled || gone(wolf) || !T5_LAST_SEEN.containsKey(wolf)) return;

        long now = System.currentTimeMillis();
        String localName = mc.player.getName().getString();
        if (cfg.instantTeleportLock && !RIDDEN_BY.containsKey(wolf)) {
            AABB bossBox =
                    WolfSlayerLogic.boxAt(
                            newPos.x, newPos.y, newPos.z, wolf.getBbWidth(), wolf.getBbHeight());
            Entity best = null;
            double bestShare = 0.0;
            for (Wolf summon :
                    mc.level.getEntitiesOfClass(Wolf.class, bossBox.inflate(SUMMON_REACH))) {
                if (gone(summon)) continue;
                WolfSlayerLogic.Role role = roleOf(mc.level, summon);
                if (role == null || role == WolfSlayerLogic.Role.BOSS) continue;
                Entity ownerBoss = OWNERSHIP.get(summon);
                if (ownerBoss != null && ownerBoss != wolf) continue;
                Vec3 sp = latestServerPos(summon, now, cfg);
                if (ownerBoss == null && sp.distanceToSqr(newPos) > SUMMON_REACH * SUMMON_REACH)
                    continue;
                AABB summonBox =
                        WolfSlayerLogic.boxAt(
                                sp.x, sp.y, sp.z, summon.getBbWidth(), summon.getBbHeight());
                double share = WolfSlayerLogic.overlaps(bossBox, summonBox);
                if (share > bestShare) {
                    bestShare = share;
                    best = summon;
                }
            }
            if (best != null && bestShare >= WolfSlayerLogic.RIDING_ENTER) {
                OWNERSHIP.put(best, wolf);
                OWNERSHIP_AT.put(best, now);
                RIDDEN_BY.put(wolf, best);
                RIDDEN_SEEN_AT.put(wolf, now);
                GLIDE_BY_BOSS.remove(wolf);
                publishTargets(localName, cfg);
            }
        }

        if (cfg.glideLandingPrediction) {
            updateBossGlide(wolf, newPos, now, localName, cfg);
            glidePredictions =
                    GLIDE_BY_BOSS.isEmpty() ? List.of() : List.copyOf(GLIDE_BY_BOSS.values());
        }
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc == null
                || mc.level == null
                || mc.player == null
                || OrbHudClient.config == null
                || !OrbHudClient.config.wolfSlayer.enabled
                || !OrbHudClient.onSkyblock()) {
            reset();
            return;
        }
        ClientLevel level = mc.level;
        WolfSlayerConfig cfg = OrbHudClient.config.wolfSlayer;
        long now = System.currentTimeMillis();
        String localName = mc.player.getName().getString();

        // Drop gone boss bindings before admitting replacements.
        BY_STAND.values().removeIf(b -> b.stand.isRemoved() || gone(b.boss));
        BY_BODY.clear();
        for (Boss bound : BY_STAND.values()) {
            BY_BODY.put(bound.boss, bound);
        }

        // Throttle discovery scans when no boss is currently bound (especially outside Hub/Park).
        if (BY_STAND.isEmpty() && T5_LAST_SEEN.isEmpty()) {
            int interval = WolfSlayerLogic.isWolfSlayerArea(AdventureLocation.mode()) ? 4 : 40;
            if (idleScanTicks++ % interval != 0) {
                return;
            }
        } else {
            idleScanTicks = 0;
        }

        // Discover new wolf boss labels near the player.
        List<Entity> labels =
                level.getEntities(
                        mc.player,
                        mc.player.getBoundingBox().inflate(SCAN_RANGE),
                        e -> e instanceof ArmorStand || e instanceof Display.TextDisplay);
        for (Entity stand : labels) {
            if (BY_STAND.containsKey(stand)) continue;
            String text = labelText(stand);
            String name = WolfSlayerLogic.wolfBossName(text);
            if (name == null) continue;
            Entity body = resolveBossBody(level, stand, name);
            if (body == null || BY_BODY.containsKey(body)) continue;
            Boss bound = new Boss(body, stand, name, text, null);
            BY_STAND.put(stand, bound);
            BY_BODY.put(body, bound);
        }

        // Refresh live boss text and owner resolution.
        var bindings = BY_STAND.entrySet().iterator();
        while (bindings.hasNext()) {
            var entry = bindings.next();
            Boss bound = entry.getValue();
            String text = labelText(bound.stand);
            String name = WolfSlayerLogic.wolfBossName(text);
            if (name == null
                    || (!name.equals(bound.name) && !matchesBossBody(level, bound.boss, name))) {
                bindings.remove();
                BY_BODY.remove(bound.boss);
                continue;
            }
            String owner = bound.owner;
            if (owner == null) {
                owner = ownerNear(level, bound.stand, BY_STAND.keySet());
            }
            if (!Objects.equals(text, bound.text) || !Objects.equals(owner, bound.owner)) {
                bound = new Boss(bound.boss, bound.stand, name, text, owner);
                entry.setValue(bound);
                BY_BODY.put(bound.boss, bound);
            }
            if (WolfSlayerLogic.PACKMASTER_SOUL_NAME.equals(name)
                    && bound.boss instanceof Wolf wolf) {
                T5_LAST_SEEN.put(wolf, now);
                if (owner != null) {
                    T5_OWNERS.put(wolf, owner);
                }
            }
        }

        T5_LAST_SEEN
                .entrySet()
                .removeIf(e ->
                        gone(e.getKey()) || now - e.getValue() > WolfSlayerLogic.T5_LABEL_GRACE_MS);
        T5_OWNERS.keySet().removeIf(w -> !T5_LAST_SEEN.containsKey(w));

        dropRemoved();
        T5_BOSSES.clear();
        T5_BOSSES.addAll(T5_LAST_SEEN.keySet());

        for (Boss bound : BY_BODY.values()) {
            if (!(bound.boss instanceof Wolf wolf)) continue;
            if (WolfSlayerLogic.PACKMASTER_SOUL_NAME.equals(bound.name)
                    && !STAND_TO_WOLF.containsKey(bound.stand)) {
                bind(bound.stand, wolf);
            }
        }

        if (!T5_BOSSES.isEmpty()) {
            List<Wolf> nextMarked = new ArrayList<>(T5_BOSSES.size());
            for (Wolf wolf : T5_BOSSES) {
                if (!cfg.markerOwnOnly
                        || WolfSlayerLogic.isOwnedBy(T5_OWNERS.get(wolf), localName)) {
                    nextMarked.add(wolf);
                }
            }
            markedBossList = List.copyOf(nextMarked);

            bindLabels(level);
            attachOwnerLines(level);
            rebuildSummons(level);
            updateOwnership(now);
            updateRiding(now, cfg);
        } else {
            markedBossList = List.of();
        }

        MOTION.prune(
                now,
                WolfSlayerLogic.SERVER_POS_TTL_MS,
                WolfSlayerLogic.TELEPORT_TRAIL_MS,
                WolfSlayerHelper::gone);
        activeTrails = toTeleportTrails(MOTION.trails());

        updateGlidePredictions(now, localName, cfg);
        publishTargets(localName, cfg);
    }

    private static void publishTargets(String localName, WolfSlayerConfig cfg) {
        List<CombatTarget> nextCombat = new ArrayList<>();
        for (Wolf boss : T5_BOSSES) {
            boolean own = WolfSlayerLogic.isOwnedBy(T5_OWNERS.get(boss), localName);
            Entity ridden = RIDDEN_BY.get(boss);
            if (ridden != null && gone(ridden)) ridden = null;
            nextCombat.add(
                    new CombatTarget(
                            ridden != null ? ridden : boss, boss, ridden != null, own, true));
        }
        for (Boss bound : BY_BODY.values()) {
            if (!(bound.boss instanceof Wolf wolf)) continue;
            if (T5_LAST_SEEN.containsKey(wolf)) continue;
            if (bound.local(localName)) {
                nextCombat.add(new CombatTarget(wolf, wolf, false, true, false));
            }
        }
        combatTargetList = List.copyOf(nextCombat);

        if (cfg.radarEnabled || cfg.offscreenIndicatorEnabled) {
            long now = System.currentTimeMillis();
            List<RadarTarget> nextRadar = new ArrayList<>();
            for (CombatTarget ct : nextCombat) {
                if (!ct.own()) continue;
                Entity target = ct.entity();
                Vec3 pos = authoritativePos(target, now, cfg);
                nextRadar.add(
                        new RadarTarget(
                                target.getId(),
                                pos.x,
                                pos.y + target.getBbHeight() * 0.5,
                                pos.z,
                                ct.possessed()));
            }
            nextRadar.sort(Comparator.comparingInt(RadarTarget::entityId));
            radarTargets = List.copyOf(nextRadar);
        } else {
            radarTargets = List.of();
        }
    }

    private static void updateGlidePredictions(long now, String localName, WolfSlayerConfig cfg) {
        VELOCITY.keySet().removeIf(e -> !(e instanceof Wolf w) || !T5_LAST_SEEN.containsKey(w));
        GLIDE_BY_BOSS
                .keySet()
                .removeIf(e -> !(e instanceof Wolf w) || !T5_LAST_SEEN.containsKey(w));
        for (Wolf boss : T5_BOSSES) {
            updateBossGlide(boss, latestServerPos(boss, now, cfg), now, localName, cfg);
        }
        glidePredictions =
                GLIDE_BY_BOSS.isEmpty() ? List.of() : List.copyOf(GLIDE_BY_BOSS.values());
    }

    private static void updateBossGlide(
            Wolf boss, Vec3 curr, long now, String localName, WolfSlayerConfig cfg) {
        var mc = Minecraft.getInstance();
        VelocityTrack prev = VELOCITY.get(boss);
        VelocityTrack updated;
        if (prev == null) {
            updated = new VelocityTrack(curr, curr, Vec3.ZERO, 0, now, -1, 0.0, 0L);
        } else {
            Vec3 dv = curr.subtract(prev.lastPos);
            if (dv.length() > 3.5) {
                updated = new VelocityTrack(curr, curr, Vec3.ZERO, 0, now, -1, 0.0, 0L);
            } else if (dv.lengthSqr() < 1e-6) {
                if (now - prev.lastMoveMs > 160L) {
                    updated =
                            new VelocityTrack(
                                    curr,
                                    curr,
                                    Vec3.ZERO,
                                    0,
                                    now,
                                    prev.lastPredictedId,
                                    prev.lastPredictedDist,
                                    prev.lastPredictedAtMs);
                } else {
                    updated = prev;
                }
            } else {
                double stepH = Math.hypot(dv.x, dv.z);
                if (stepH < 0.02 && Math.abs(dv.y) < 0.03) {
                    updated =
                            new VelocityTrack(
                                    curr,
                                    curr,
                                    Vec3.ZERO,
                                    0,
                                    now,
                                    prev.lastPredictedId,
                                    prev.lastPredictedDist,
                                    prev.lastPredictedAtMs);
                } else {
                    Vec3 prevAnchorVec = prev.lastPos.subtract(prev.anchorPos);
                    Vec3 anchor =
                            (Math.hypot(prevAnchorVec.x, prevAnchorVec.z) >= 0.15
                                            && (prevAnchorVec.x * dv.x + prevAnchorVec.z * dv.z)
                                                    < 0.0)
                                    ? prev.lastPos
                                    : prev.anchorPos;
                    Vec3 vel =
                            prev.stableTicks == 0 ? dv : prev.vel.scale(0.25).add(dv.scale(0.75));
                    int stable = prev.stableTicks + 1;
                    updated =
                            new VelocityTrack(
                                    curr,
                                    anchor,
                                    vel,
                                    stable,
                                    now,
                                    prev.lastPredictedId,
                                    prev.lastPredictedDist,
                                    prev.lastPredictedAtMs);
                }
            }
        }
        VELOCITY.put(boss, updated);

        if (!cfg.glideLandingPrediction || RIDDEN_BY.containsKey(boss)) {
            if (updated.lastPredictedId >= 0) {
                VELOCITY.put(
                        boss,
                        new VelocityTrack(
                                updated.lastPos,
                                updated.anchorPos,
                                updated.vel,
                                updated.stableTicks,
                                updated.lastMoveMs,
                                -1,
                                0.0,
                                0L));
            }
            GLIDE_BY_BOSS.remove(boss);
            return;
        }

        boolean own = WolfSlayerLogic.isOwnedBy(T5_OWNERS.get(boss), localName);
        List<WolfSlayerLogic.SummonPoint> candidates = new ArrayList<>(4);
        double sumY = 0.0;
        int countY = 0;
        for (Wolf summon :
                mc.level.getEntitiesOfClass(
                        Wolf.class, boss.getBoundingBox().inflate(SUMMON_CANDIDATE_RANGE))) {
            if (gone(summon)) continue;
            WolfSlayerLogic.Role role = roleOf(mc.level, summon);
            if (role == null || role == WolfSlayerLogic.Role.BOSS) continue;
            Entity ownerBoss = OWNERSHIP.get(summon);
            if (ownerBoss != null && ownerBoss != boss) continue;
            Vec3 sp = latestServerPos(summon, now, cfg);
            candidates.add(new WolfSlayerLogic.SummonPoint(summon.getId(), sp.x, sp.y, sp.z));
            sumY += sp.y;
            countY++;
        }

        if (updated.stableTicks >= 1) {
            Vec3 fromAnchor = curr.subtract(updated.anchorPos);
            boolean useAnchor =
                    Math.hypot(fromAnchor.x, fromAnchor.z) >= WolfSlayerLogic.GLIDE_MIN_HSPEED;
            double effVx = useAnchor ? fromAnchor.x : updated.vel.x;
            double effVz = useAnchor ? fromAnchor.z : updated.vel.z;
            double effVy = Math.min(updated.vel.y, fromAnchor.y);
            int predictedId =
                    WolfSlayerLogic.predictSummonTarget(
                            curr.x, curr.y, curr.z, effVx, effVy, effVz, candidates);
            if (predictedId >= 0) {
                Entity targetSummon = mc.level.getEntity(predictedId);
                if (targetSummon != null && !gone(targetSummon)) {
                    Vec3 targetPos = latestServerPos(targetSummon, now, cfg);
                    boolean airborne =
                            !boss.onGround() || curr.y > targetPos.y + 0.30 || effVy < -0.02;
                    if (airborne) {
                        double dist = curr.distanceTo(targetPos);
                        VELOCITY.put(
                                boss,
                                new VelocityTrack(
                                        updated.lastPos,
                                        updated.anchorPos,
                                        updated.vel,
                                        updated.stableTicks,
                                        updated.lastMoveMs,
                                        predictedId,
                                        dist,
                                        now));
                        GLIDE_BY_BOSS.put(
                                boss,
                                new GlidePrediction(
                                        boss,
                                        targetSummon,
                                        curr.add(0.0, boss.getBbHeight() * 0.5, 0.0),
                                        targetPos,
                                        own));
                        return;
                    }
                }
            }
        }

        if (updated.lastPredictedId >= 0
                && now - updated.lastPredictedAtMs <= WolfSlayerLogic.GLIDE_HOLD_MS) {
            Entity held = mc.level.getEntity(updated.lastPredictedId);
            if (held != null && !gone(held)) {
                Vec3 heldPos = latestServerPos(held, now, cfg);
                if (heldPos.distanceTo(curr) <= updated.lastPredictedDist + 0.6) {
                    GLIDE_BY_BOSS.put(
                            boss,
                            new GlidePrediction(
                                    boss,
                                    held,
                                    curr.add(0.0, boss.getBbHeight() * 0.5, 0.0),
                                    heldPos,
                                    own));
                    return;
                }
            }
        }

        if (updated.stableTicks >= 1) {
            double groundY = countY > 0 ? sumY / countY : mc.player.getY();
            var landing =
                    WolfSlayerLogic.predictGroundLanding(
                            curr.x,
                            curr.y,
                            curr.z,
                            updated.vel.x,
                            updated.vel.y,
                            updated.vel.z,
                            groundY);
            if (landing != null) {
                GLIDE_BY_BOSS.put(
                        boss,
                        new GlidePrediction(
                                boss,
                                null,
                                curr.add(0.0, boss.getBbHeight() * 0.5, 0.0),
                                new Vec3(landing.x(), landing.y(), landing.z()),
                                own));
                return;
            }
        }
        GLIDE_BY_BOSS.remove(boss);
    }

    private static Vec3 latestServerPos(Entity entity, long now, WolfSlayerConfig cfg) {
        if (cfg.instantTeleportLock) {
            var sp = MOTION.latestPosition(entity, now, WolfSlayerLogic.SERVER_POS_TTL_MS);
            if (sp != null) return sp.pos();
        }
        var interp = entity.getInterpolation();
        if (interp != null && interp.hasActiveInterpolation()) {
            var target = interp.target();
            if (target != null) return target.position();
        }
        return entity.position();
    }

    private static Vec3 authoritativePos(Entity entity, long now, WolfSlayerConfig cfg) {
        if (cfg.instantTeleportLock) {
            var sp = MOTION.latestPosition(entity, now, WolfSlayerLogic.SERVER_POS_TTL_MS);
            if (sp != null) return sp.pos();
        }
        return entity.position();
    }

    private static AABB authoritativeBox(Entity entity, long now, WolfSlayerConfig cfg) {
        if (cfg.instantTeleportLock) {
            var sp = MOTION.latestPosition(entity, now, WolfSlayerLogic.SERVER_POS_TTL_MS);
            if (sp != null) {
                return WolfSlayerLogic.boxAt(
                        sp.pos().x,
                        sp.pos().y,
                        sp.pos().z,
                        entity.getBbWidth(),
                        entity.getBbHeight());
            }
        }
        return entity.getBoundingBox();
    }

    public static Vec3 renderTargetPos(Entity entity, float partialTick) {
        if (OrbHudClient.config != null && OrbHudClient.config.wolfSlayer.instantTeleportLock) {
            var sp =
                    MOTION.latestPosition(
                            entity, System.currentTimeMillis(), WolfSlayerLogic.SERVER_POS_TTL_MS);
            if (sp != null) return sp.pos();
        }
        return entity.getPosition(partialTick);
    }

    private static List<TeleportTrail> toTeleportTrails(List<EntityMotionTracker.Trail> list) {
        if (list.isEmpty()) return List.of();
        var out = new ArrayList<TeleportTrail>(list.size());
        for (var t : list) out.add(TeleportTrail.from(t));
        return List.copyOf(out);
    }

    public static boolean shouldRevealBoss(Entity entity) {
        return entity instanceof Wolf wolf
                && OrbHudClient.config != null
                && OrbHudClient.config.wolfSlayer.enabled
                && OrbHudClient.config.wolfSlayer.revealInvisibleBoss
                && T5_LAST_SEEN.containsKey(wolf);
    }

    private static void dropRemoved() {
        RIDDEN_BY.keySet().removeIf(WolfSlayerHelper::gone);
        RIDDEN_SEEN_AT.keySet().removeIf(WolfSlayerHelper::gone);
        WOLF_TO_STANDS.entrySet().removeIf(e -> gone(e.getKey()) || e.getValue().name.isRemoved());
        STAND_TO_WOLF
                .entrySet()
                .removeIf(e -> e.getKey().isRemoved() || !WOLF_TO_STANDS.containsKey(e.getValue()));
        OWNERSHIP.keySet().removeIf(WolfSlayerHelper::gone);
        OWNERSHIP_AT.keySet().removeIf(WolfSlayerHelper::gone);
        ROLE_CACHE.keySet().removeIf(WolfSlayerHelper::gone);
    }

    private static Entity resolveBossBody(ClientLevel level, Entity stand, String name) {
        Entity adjacent = level.getEntity(stand.getId() - 1);
        if (adjacent != null && !adjacent.isRemoved() && matchesBossBody(level, adjacent, name)) {
            return adjacent;
        }
        AABB narrow = stand.getBoundingBox().inflate(0.0, BOX_REACH, 0.0);
        List<Entity> candidates =
                level.getEntities(
                        stand, narrow, e -> !e.isRemoved() && matchesBossBody(level, e, name));
        if (candidates.size() == 1) {
            return candidates.getFirst();
        }
        if (WolfSlayerLogic.PACKMASTER_SOUL_NAME.equals(name)) {
            // T5's fast-moving body can outrun the narrow name-line box.
            AABB wide = stand.getBoundingBox().inflate(2.0, 3.0, 2.0);
            List<Entity> nearby =
                    level.getEntities(
                            stand, wide, e -> !e.isRemoved() && matchesBossBody(level, e, name));
            if (nearby.size() == 1) {
                return nearby.getFirst();
            }
        }
        return null;
    }

    private static boolean matchesBossBody(ClientLevel level, Entity entity, String name) {
        if (!(entity instanceof Wolf wolf) || gone(wolf)) return false;
        double scale = wolf.getAttributeValue(Attributes.SCALE);
        String variant = variantOf(level, wolf);
        // An invisible T5 riding a summon is still the boss, so do not reject isInvisible().
        return WolfSlayerLogic.isWolfBossBody(name, wolf.isBaby(), scale, variant);
    }

    private static String ownerNear(ClientLevel level, Entity stand, Iterable<Entity> bossStands) {
        Entity nearest = null;
        double nearestSq = Double.POSITIVE_INFINITY;
        double secondSq = Double.POSITIVE_INFINITY;
        for (Entity line : ownerLinesNear(level, stand)) {
            double distSq = line.distanceToSqr(stand);
            if (distSq < nearestSq) {
                secondSq = nearestSq;
                nearest = line;
                nearestSq = distSq;
            } else if (distSq < secondSq) {
                secondSq = distSq;
            }
        }
        if (nearest == null || !WolfSlayerLogic.clearlyCloser(nearestSq, secondSq)) return null;
        for (Entity other : bossStands) {
            if (other != stand
                    && !WolfSlayerLogic.clearlyCloser(nearestSq, nearest.distanceToSqr(other))) {
                return null;
            }
        }
        return WolfSlayerLogic.ownerInLine(labelText(nearest));
    }

    private static List<Entity> ownerLinesNear(ClientLevel level, Entity stand) {
        List<Entity> lines = new ArrayList<>();
        if (WolfSlayerLogic.ownerInLine(labelText(stand)) != null) {
            lines.add(stand);
        }
        AABB box =
                stand.getBoundingBox().inflate(OWNER_REACH_SIDE, OWNER_REACH_UP, OWNER_REACH_SIDE);
        for (Entity near :
                level.getEntities(
                        stand,
                        box,
                        e -> e instanceof ArmorStand || e instanceof Display.TextDisplay)) {
            if (near != stand && WolfSlayerLogic.ownerInLine(labelText(near)) != null) {
                lines.add(near);
            }
        }
        return lines;
    }

    private static void bindLabels(ClientLevel level) {
        for (Wolf boss : T5_BOSSES) {
            AABB area = boss.getBoundingBox().inflate(SUMMON_REACH);
            for (Entity stand : level.getEntities(boss, area, WolfSlayerHelper::isCombatLabel)) {
                if (STAND_TO_WOLF.containsKey(stand)) continue;
                WolfSlayerLogic.Role expected = WolfSlayerLogic.roleOfText(labelText(stand));
                if (expected == null || expected == WolfSlayerLogic.Role.BOSS) continue;
                Wolf body = resolveSummonBody(level, stand, expected);
                if (body == null) continue;
                bind(stand, body);
            }
        }
    }

    /**
     * Resolves a summon's body by adjacent ID first, then by a strictly unique coat match. Multiple
     * unbound candidates of the same coat return null rather than guessing the nearest.
     */
    private static Wolf resolveSummonBody(
            ClientLevel level, Entity stand, WolfSlayerLogic.Role expected) {
        Entity adjacent = level.getEntity(stand.getId() - 1);
        if (adjacent instanceof Wolf wolf
                && roleOf(level, wolf) == expected
                && !WOLF_TO_STANDS.containsKey(wolf)) {
            return wolf;
        }
        AABB box = stand.getBoundingBox().inflate(BIND_REACH, BIND_REACH, BIND_REACH);
        List<Wolf> matches = new ArrayList<>(2);
        for (Entity candidate : level.getEntities(stand, box, entity -> entity instanceof Wolf)) {
            Wolf wolf = (Wolf) candidate;
            if (roleOf(level, wolf) != expected || WOLF_TO_STANDS.containsKey(wolf)) continue;
            matches.add(wolf);
            if (matches.size() > 1) return null;
        }
        return matches.size() == 1 ? matches.getFirst() : null;
    }

    private static void bind(Entity stand, Wolf body) {
        STAND_TO_WOLF.put(stand, body);
        Labels previous = WOLF_TO_STANDS.put(body, new Labels(stand, null));
        if (previous != null) {
            STAND_TO_WOLF.remove(previous.name);
            if (previous.owner != null) {
                STAND_TO_WOLF.remove(previous.owner);
            }
        }
    }

    private static void attachOwnerLines(ClientLevel level) {
        for (Map.Entry<Entity, Labels> entry : new ArrayList<>(WOLF_TO_STANDS.entrySet())) {
            Labels labels = entry.getValue();
            if (labels.owner != null && !labels.owner.isRemoved()) continue;
            AABB name = labels.name.getBoundingBox();
            AABB window =
                    new AABB(
                            name.minX - OWNER_REACH_SIDE,
                            name.minY,
                            name.minZ - OWNER_REACH_SIDE,
                            name.maxX + OWNER_REACH_SIDE,
                            name.maxY + OWNER_REACH_UP,
                            name.maxZ + OWNER_REACH_SIDE);
            List<Entity> candidates = new ArrayList<>(2);
            for (Entity near :
                    level.getEntities(labels.name, window, WolfSlayerHelper::isOwnerLine)) {
                if (!STAND_TO_WOLF.containsKey(near)) {
                    candidates.add(near);
                    if (candidates.size() > 1) break;
                }
            }
            if (candidates.size() == 1) {
                Entity owner = candidates.getFirst();
                STAND_TO_WOLF.put(owner, entry.getKey());
                WOLF_TO_STANDS.put(entry.getKey(), labels.withOwner(owner));
            }
        }
    }

    private static void rebuildSummons(ClientLevel level) {
        SUMMONS.clear();
        for (Entity wolf : WOLF_TO_STANDS.keySet()) {
            WolfSlayerLogic.Role role = roleOf(level, wolf);
            if (role != null && role != WolfSlayerLogic.Role.BOSS) {
                SUMMONS.add(wolf);
            }
        }
    }

    private static void updateOwnership(long now) {
        for (Entity summon : SUMMONS) {
            Entity held = OWNERSHIP.get(summon);
            Long decidedAt = OWNERSHIP_AT.get(summon);
            if (held != null
                    && !gone(held)
                    && decidedAt != null
                    && now - decidedAt < WolfSlayerLogic.OWNERSHIP_HOLD_MS) {
                continue;
            }
            Wolf best = nearestBoss(summon);
            if (best == null) {
                OWNERSHIP.remove(summon);
                OWNERSHIP_AT.remove(summon);
                continue;
            }
            if (held != best) {
                OWNERSHIP.put(summon, best);
                OWNERSHIP_AT.put(summon, now);
            }
        }
    }

    private static void updateRiding(long now, WolfSlayerConfig cfg) {
        for (Wolf boss : T5_BOSSES) {
            Entity current = RIDDEN_BY.get(boss);
            if (current != null && gone(current)) current = null;
            AABB bossBox = authoritativeBox(boss, now, cfg);
            double currentShare =
                    current == null
                            ? 0.0
                            : WolfSlayerLogic.overlaps(
                                    bossBox, authoritativeBox(current, now, cfg));
            Entity best = null;
            double bestShare = 0.0;
            if (currentShare < WolfSlayerLogic.RIDING_EXIT) {
                for (Entity summon : SUMMONS) {
                    if (summon == current || OWNERSHIP.get(summon) != boss) continue;
                    double share =
                            WolfSlayerLogic.overlaps(bossBox, authoritativeBox(summon, now, cfg));
                    if (share > bestShare) {
                        bestShare = share;
                        best = summon;
                    }
                }
            }
            Long seen = current == null ? null : RIDDEN_SEEN_AT.get(boss);
            switch (WolfSlayerLogic.ridingDecision(
                    currentShare, bestShare, seen == null ? Long.MAX_VALUE : now - seen)) {
                case KEEP -> RIDDEN_SEEN_AT.put(boss, now);
                case LOCK -> {
                    RIDDEN_BY.put(boss, best);
                    RIDDEN_SEEN_AT.put(boss, now);
                }
                case GRACE -> {
                    /* Retain lock without refreshing timestamp. */
                }
                case RELEASE -> {
                    RIDDEN_BY.remove(boss);
                    RIDDEN_SEEN_AT.remove(boss);
                }
            }
        }
    }

    private static Wolf nearestBoss(Entity summon) {
        Wolf best = null;
        double bestDist = Double.MAX_VALUE;
        for (Wolf boss : T5_BOSSES) {
            double dist = boss.distanceToSqr(summon);
            if (dist < bestDist) {
                bestDist = dist;
                best = boss;
            }
        }
        return best;
    }

    public static boolean shouldHide(Entity entity) {
        if (entity == null || OrbHudClient.config == null || OWNERSHIP.isEmpty()) return false;
        WolfSlayerConfig cfg = OrbHudClient.config.wolfSlayer;
        if (!cfg.enabled || !cfg.hideSummons) return false;
        if (!OWNERSHIP.containsKey(entity)) return false;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return false;
        WolfSlayerLogic.Role role = roleOf(level, entity);
        if (role == null || role == WolfSlayerLogic.Role.BOSS) return false;
        return !RIDDEN_BY.containsValue(entity);
    }

    public static boolean shouldHideLabel(Entity entity) {
        if (entity == null || OrbHudClient.config == null || T5_BOSSES.isEmpty()) return false;
        WolfSlayerConfig cfg = OrbHudClient.config.wolfSlayer;
        if (!cfg.enabled || !cfg.hideSummons) return false;
        Entity bound = STAND_TO_WOLF.get(entity);
        if (bound != null) {
            return shouldHide(bound);
        }
        if (!isOwnerLine(entity)) return false;
        WolfSlayerLogic.Role below = WolfSlayerLogic.roleOfText(nameLineBelow(entity));
        return below != null && below != WolfSlayerLogic.Role.BOSS;
    }

    private static String nameLineBelow(Entity owner) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        AABB box = owner.getBoundingBox();
        AABB window =
                new AABB(
                        box.minX - OWNER_REACH_SIDE,
                        box.minY - OWNER_REACH_UP,
                        box.minZ - OWNER_REACH_SIDE,
                        box.maxX + OWNER_REACH_SIDE,
                        box.maxY,
                        box.maxZ + OWNER_REACH_SIDE);
        for (Entity near : level.getEntities(owner, window, WolfSlayerHelper::isCombatLabel)) {
            if (near != owner) {
                String text = labelText(near);
                if (WolfSlayerLogic.roleOfText(text) != null) return text;
            }
        }
        return null;
    }

    public static List<Wolf> markedBosses() {
        return markedBossList;
    }

    public static List<CombatTarget> combatTargets() {
        return combatTargetList;
    }

    public static List<RadarTarget> radarTargets() {
        return radarTargets;
    }

    public static List<TeleportTrail> teleportTrails() {
        return activeTrails;
    }

    public static List<GlidePrediction> glidePredictions() {
        return glidePredictions;
    }

    public static String status() {
        if (OrbHudClient.config == null || !OrbHudClient.config.wolfSlayer.enabled) {
            return UiText.of("adventure.disabled").getString();
        }
        return UiText.of(
                        "wolfslayer.status_value",
                        radarTargets.size(),
                        T5_BOSSES.size(),
                        SUMMONS.size())
                .getString();
    }

    public static void reset() {
        BY_BODY.clear();
        BY_STAND.clear();
        T5_LAST_SEEN.clear();
        T5_OWNERS.clear();
        T5_BOSSES.clear();
        RIDDEN_BY.clear();
        RIDDEN_SEEN_AT.clear();
        OWNERSHIP.clear();
        OWNERSHIP_AT.clear();
        WOLF_TO_STANDS.clear();
        STAND_TO_WOLF.clear();
        SUMMONS.clear();
        ROLE_CACHE.clear();
        MOTION.clear();
        VELOCITY.clear();
        GLIDE_BY_BOSS.clear();
        radarTargets = List.of();
        markedBossList = List.of();
        combatTargetList = List.of();
        activeTrails = List.of();
        glidePredictions = List.of();
        idleScanTicks = 0;
    }

    private static boolean isCombatLabel(Entity entity) {
        return WolfSlayerLogic.roleOfText(labelText(entity)) != null || isOwnerLine(entity);
    }

    private static boolean isOwnerLine(Entity entity) {
        return WolfSlayerLogic.ownerInLine(labelText(entity)) != null;
    }

    static String labelText(Entity entity) {
        if (entity == null) return null;
        Component name;
        if (entity instanceof ArmorStand stand) {
            if (!stand.hasCustomName()) return null;
            name = stand.getCustomName();
        } else if (entity instanceof Display.TextDisplay display) {
            name = ((TextDisplayAccessor) display).lus$getText();
        } else {
            return null;
        }
        return name == null ? null : SkyblockContext.stripFormatting(name.getString());
    }

    private static WolfSlayerLogic.Role roleOf(ClientLevel level, Entity entity) {
        if (!(entity instanceof Wolf wolf)) return null;
        WolfSlayerLogic.Role cached = ROLE_CACHE.get(wolf);
        if (cached != null) return cached;
        WolfSlayerLogic.Role resolved = WolfSlayerLogic.roleOfVariant(variantOf(level, wolf));
        if (resolved != null) ROLE_CACHE.put(wolf, resolved);
        return resolved;
    }

    private static String variantOf(ClientLevel level, Wolf wolf) {
        try {
            Holder<WolfVariant> holder = ((WolfVariantAccessor) wolf).lus$getVariant();
            if (holder == null || level == null) return null;
            Identifier key =
                    level.registryAccess()
                            .lookupOrThrow(Registries.WOLF_VARIANT)
                            .getKey(holder.value());
            return key == null ? null : key.toString();
        } catch (Exception e) {
            return null;
        }
    }

    static boolean gone(Entity entity) {
        return entity.isRemoved()
                || !entity.isAlive()
                || (entity instanceof LivingEntity living && living.getHealth() <= 0f);
    }
}

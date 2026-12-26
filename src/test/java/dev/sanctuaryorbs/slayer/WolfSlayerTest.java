package dev.sanctuaryorbs.slayer;

import com.google.gson.JsonParser;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static dev.sanctuaryorbs.slayer.WolfSlayerLogic.RidingDecision.*;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.NotificationConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;

class WolfSlayerTest {
    @TempDir Path temp;

    @Test
    void recognizesOnlyWolfBossHealthLines() {
        for (String tier : List.of("I", "II", "III", "IV")) {
            assertEquals(
                    "Sven Packmaster",
                    WolfSlayerLogic.wolfBossName("[Lv100] Sven Packmaster " + tier + " 10k\u2764"));
        }
        assertEquals(
                "Packmaster Soul",
                WolfSlayerLogic.wolfBossName("[Lv512] Packmaster Soul 19.8M/60M\u2764"));
        assertEquals(
                "Packmaster Soul",
                WolfSlayerLogic.wolfBossName("[Lv512] Packmaster Soul 19.8M/60M\u2764 \uE01A"));
        assertEquals(
                "Sven Packmaster",
                WolfSlayerLogic.wolfBossName("[Lv200] Sven Packmaster IV 10 Hits"));
        for (String other :
                List.of(
                        "Sven Alpha",
                        "Sven Follower",
                        "Primal Soul",
                        "Warrior Wolf",
                        "Ranger Wolf",
                        "Howling Wolf",
                        "Explosive Wolf",
                        "Voidgloom Seraph")) {
            assertNull(WolfSlayerLogic.wolfBossName("[Lv200] " + other + " 8M\u2764"));
        }
        assertNull(WolfSlayerLogic.wolfBossName("Sven Packmaster"));
        assertNull(WolfSlayerLogic.wolfBossName(null));
    }

    @Test
    void validatesWolfBossBodiesByCoatScaleAndAge() {
        assertTrue(WolfSlayerLogic.isWolfBossBody("Sven Packmaster", false, 1.1, "minecraft:pale"));
        assertTrue(
                WolfSlayerLogic.isWolfBossBody("Packmaster Soul", false, 1.2, "minecraft:snowy"));
        assertFalse(
                WolfSlayerLogic.isWolfBossBody("Sven Packmaster", false, 1.0, "minecraft:pale"));
        assertFalse(WolfSlayerLogic.isWolfBossBody("Sven Packmaster", true, 1.2, "minecraft:pale"));
        assertFalse(
                WolfSlayerLogic.isWolfBossBody("Packmaster Soul", false, 1.2, "minecraft:pale"));
        for (String boss : List.of("Sven Packmaster", "Packmaster Soul")) {
            for (String coat : List.of("striped", "rusty", "spotted", "black")) {
                assertFalse(WolfSlayerLogic.isWolfBossBody(boss, false, 1.2, "minecraft:" + coat));
            }
            assertFalse(WolfSlayerLogic.isWolfBossBody(boss, false, 1.2, null));
        }
    }

    @Test
    void mapsSummonRolesAndOwnerLines() {
        assertEquals(
                WolfSlayerLogic.Role.WARRIOR,
                WolfSlayerLogic.roleOfText("[Lv200] Warrior Wolf 5M/8M\u2764"));
        assertEquals(WolfSlayerLogic.Role.RANGER, WolfSlayerLogic.roleOfVariant("minecraft:rusty"));
        assertEquals(
                WolfSlayerLogic.Role.HOWLING, WolfSlayerLogic.roleOfVariant("minecraft:spotted"));
        assertEquals(
                WolfSlayerLogic.Role.EXPLOSIVE, WolfSlayerLogic.roleOfVariant("minecraft:black"));
        assertNull(WolfSlayerLogic.roleOfVariant("minecraft:ashen"));

        assertEquals("Alex", WolfSlayerLogic.ownerInLine("Alex's SLAYER BOSS"));
        assertEquals("James", WolfSlayerLogic.ownerInLine("James' SLAYER BOSS"));
        assertEquals("Steve", WolfSlayerLogic.ownerInLine("Steve\u2019s SLAYER BOSS"));
        assertNull(WolfSlayerLogic.ownerInLine("Not an owner line"));
        assertTrue(WolfSlayerLogic.isOwnedBy("Alex", "alex"));
        assertFalse(WolfSlayerLogic.isOwnedBy(null, "alex"));
        assertTrue(WolfSlayerLogic.clearlyCloser(1.0, 2.25)); // 1.5 - 1.0 == 0.5
        assertFalse(WolfSlayerLogic.clearlyCloser(1.0, 1.96)); // 1.4 - 1.0 == 0.4
    }

    @Test
    void computesOverlapAndRidingHysteresis() {
        AABB unit = new AABB(0, 0, 0, 1, 1, 1);
        assertEquals(1.0, WolfSlayerLogic.overlaps(unit, unit), 1e-9);
        assertEquals(0.0, WolfSlayerLogic.overlaps(unit, new AABB(1.2, 0, 0, 2.2, 1, 1)), 1e-9);
        assertEquals(
                1.0,
                WolfSlayerLogic.overlaps(
                        new AABB(0, 0, 0, 2, 2, 2), new AABB(0.5, 0.5, 0.5, 1.5, 1.5, 1.5)),
                1e-9);

        assertEquals(LOCK, WolfSlayerLogic.ridingDecision(0.0, 0.40, Long.MAX_VALUE));
        assertEquals(RELEASE, WolfSlayerLogic.ridingDecision(0.0, 0.399, Long.MAX_VALUE));
        assertEquals(KEEP, WolfSlayerLogic.ridingDecision(0.35, 1.0, 50));
        assertEquals(LOCK, WolfSlayerLogic.ridingDecision(0.349, 0.40, 50));
        assertEquals(GRACE, WolfSlayerLogic.ridingDecision(0.34, 0.39, 1500));
        assertEquals(RELEASE, WolfSlayerLogic.ridingDecision(0.34, 0.39, 1501));
    }

    @Test
    void computesRelativeBearingAndDistanceColors() {
        // Looking south (yaw 0, +Z): target directly ahead should be top (-PI/2).
        assertEquals(-Math.PI / 2.0, WolfSlayerLogic.relativeBearing(0, 10, 0f), 1e-9);
        assertEquals(0.0, WolfSlayerLogic.relativeBearing(-10, 0, 0f), 1e-9);
        assertEquals(
                0xFF4ADE80,
                WolfSlayerLogic.distanceColor(
                        1.0, 2.0, 4.0, 8.0, 0xFF4ADE80, 0xFFFFD23F, 0xFFFF5A5F));
        assertEquals(
                0xFFFFD23F,
                WolfSlayerLogic.distanceColor(
                        4.0, 2.0, 4.0, 8.0, 0xFF4ADE80, 0xFFFFD23F, 0xFFFF5A5F));
        assertEquals(
                0xFFFF5A5F,
                WolfSlayerLogic.distanceColor(
                        12.0, 2.0, 4.0, 8.0, 0xFF4ADE80, 0xFFFFD23F, 0xFFFF5A5F));
    }

    @Test
    void projectsTargetsAndEvaluatesSmartTracer() {
        // Looking south (yaw 0, pitch 0, +Z forward) with 70 deg vertical FOV on 854x480.
        var ahead =
                WolfSlayerLogic.projectTarget(0, 1.6, 0, 0f, 0f, 70.0, 0, 1.6, 10, 0, 854, 480, 32);
        assertTrue(ahead.onScreen());
        assertEquals(0.0, ahead.angleFromCrosshairDeg(), 1e-6);
        assertEquals("", ahead.elevation());

        // Directly behind player (+Z is forward, so -Z is behind).
        var behind =
                WolfSlayerLogic.projectTarget(
                        0, 1.6, 0, 0f, 0f, 70.0, 0, 1.6, -10, 0, 854, 480, 32);
        assertFalse(behind.onScreen());
        assertEquals(180.0, behind.angleFromCrosshairDeg(), 1e-6);

        // To the right (-X when looking south) and higher than player.
        var rightUp =
                WolfSlayerLogic.projectTarget(
                        0, 1.6, 0, 0f, 0f, 70.0, -10, 5.0, 0, 0, 854, 480, 32);
        assertFalse(rightUp.onScreen());
        assertEquals(854 - 32, rightUp.edgeX(), 1.0);
        assertEquals("\u2191", rightUp.elevation());

        // Below player.
        var lower =
                WolfSlayerLogic.projectTarget(
                        0, 1.6, 0, 0f, 0f, 70.0, 0, -2.5, 10, 0, 854, 480, 32);
        assertEquals("\u2193", lower.elevation());

        assertFalse(WolfSlayerLogic.shouldShowTracer(false, false, 0, false, 180));
        assertTrue(WolfSlayerLogic.shouldShowTracer(true, false, 22, true, 0));
        assertFalse(WolfSlayerLogic.shouldShowTracer(true, true, 22, true, 15));
        assertTrue(WolfSlayerLogic.shouldShowTracer(true, true, 22, true, 22));
        assertTrue(WolfSlayerLogic.shouldShowTracer(true, true, 22, false, 5));
    }

    @Test
    void configDefaultsClampRoundTripAndHudLayoutWork() throws Exception {
        var cfg = new OrbConfig();
        assertFalse(cfg.wolfSlayer.enabled);
        assertTrue(cfg.wolfSlayer.instantTeleportLock);
        assertTrue(cfg.wolfSlayer.glideLandingPrediction);
        assertTrue(cfg.wolfSlayer.revealInvisibleBoss);
        assertTrue(cfg.wolfSlayer.hitboxEnabled);
        assertTrue(cfg.wolfSlayer.groundRingEnabled);
        assertTrue(cfg.wolfSlayer.tracerEnabled);
        assertTrue(cfg.wolfSlayer.tracerOffscreenOnly);
        assertTrue(cfg.wolfSlayer.offscreenIndicatorEnabled);
        assertFalse(cfg.wolfSlayer.radarEnabled);
        assertTrue(
                cfg.wolfSlayer.radarSide() <= 315.0,
                "default radar side must fit 854x480 with margin: " + cfg.wolfSlayer.radarSide());
        assertFalse(HudLayout.resolve(cfg, 854, 480).enabled(HudComponent.WOLF_RADAR));

        cfg.wolfSlayer.markerScale = Double.NaN;
        cfg.wolfSlayer.boxLineWidth = 99.0;
        cfg.wolfSlayer.ringRadius = 0.01;
        cfg.wolfSlayer.tracerMinAngle = 120.0;
        cfg.wolfSlayer.tracerLineWidth = Double.NaN;
        cfg.wolfSlayer.offscreenMargin = 200;
        cfg.wolfSlayer.offscreenArrowSize = 2;
        cfg.wolfSlayer.radarRadius = 999.0;
        cfg.wolfSlayer.radarNearDistance = 10.0;
        cfg.wolfSlayer.radarMidDistance = 5.0;
        cfg.wolfSlayer.radarFarDistance = 6.0;
        cfg.wolfSlayer.normalize();
        assertEquals(1.0, cfg.wolfSlayer.markerScale);
        assertEquals(6.0, cfg.wolfSlayer.boxLineWidth);
        assertEquals(0.4, cfg.wolfSlayer.ringRadius);
        assertEquals(90.0, cfg.wolfSlayer.tracerMinAngle);
        assertEquals(2.0, cfg.wolfSlayer.tracerLineWidth);
        assertEquals(120, cfg.wolfSlayer.offscreenMargin);
        assertEquals(8, cfg.wolfSlayer.offscreenArrowSize);
        assertEquals(200.0, cfg.wolfSlayer.radarRadius);
        assertEquals(10.0, cfg.wolfSlayer.radarNearDistance);
        assertEquals(10.5, cfg.wolfSlayer.radarMidDistance);
        assertEquals(11.0, cfg.wolfSlayer.radarFarDistance);

        cfg.wolfSlayer.enabled = true;
        cfg.wolfSlayer.instantTeleportLock = false;
        cfg.wolfSlayer.glideLandingPrediction = false;
        cfg.wolfSlayer.revealInvisibleBoss = false;
        cfg.wolfSlayer.radarEnabled = true;
        cfg.wolfSlayer.markerOwnOnly = true;
        cfg.wolfSlayer.tracerOffscreenOnly = false;
        cfg.wolfSlayer.tracerMinAngle = 30.0;
        cfg.wolfSlayer.radarRadius = 110.0;
        var before = HudLayout.resolve(cfg, 854, 480);
        assertTrue(before.enabled(HudComponent.WOLF_RADAR));
        cfg.wolfSlayer.radarRadius = 140.0;
        var after = HudLayout.resolve(cfg, 854, 480);
        assertTrue(
                after.bounds(HudComponent.WOLF_RADAR).width()
                        > before.bounds(HudComponent.WOLF_RADAR).width());

        Path file = temp.resolve("lus.json");
        cfg.save(file);
        var loaded = OrbConfig.load(file);
        assertTrue(loaded.wolfSlayer.enabled);
        assertFalse(loaded.wolfSlayer.instantTeleportLock);
        assertFalse(loaded.wolfSlayer.glideLandingPrediction);
        assertFalse(loaded.wolfSlayer.revealInvisibleBoss);
        assertTrue(loaded.wolfSlayer.radarEnabled);
        assertTrue(loaded.wolfSlayer.markerOwnOnly);
        assertFalse(loaded.wolfSlayer.tracerOffscreenOnly);
        assertEquals(30.0, loaded.wolfSlayer.tracerMinAngle);
        assertEquals(140.0, loaded.wolfSlayer.radarRadius);
        assertTrue(
                JsonParser.parseString(java.nio.file.Files.readString(file))
                        .getAsJsonObject()
                        .has("wolfSlayer"));
    }

    @Test
    void searchFindsWolfSlayerAndRespectsLegitConstraints() {
        var cfg = new OrbConfig();
        for (String q : List.of("狼猎手", "Sven", "Packmaster", "wolf slayer", "tracer", "离屏", "光环")) {
            assertTrue(
                    SettingsSearch.find(cfg, q).stream()
                            .anyMatch(e -> e.section().equals("wolfslayer")),
                    q);
        }
        assertTrue(NotificationConfig.MODULES.contains("wolfslayer"));
    }

    @Test
    void captureJsonEscapeJumpThresholdAndFileRoundTrip() throws Exception {
        assertEquals("a\\\"b\\\\c\\nd", WolfSlayerCapture.jsonEscape("a\"b\\c\nd"));
        assertFalse(WolfSlayerCapture.shouldRecordJump(2.49));
        assertTrue(WolfSlayerCapture.shouldRecordJump(2.5));

        Path file = temp.resolve("wolf-test.jsonl");
        var cap = WolfSlayerCapture.startAt(file);
        assertTrue(WolfSlayerCapture.active());
        cap.writeEvent("mark", "\"note\":\"test\\\"1\"");
        String summary = WolfSlayerCapture.stop("unit_test");
        assertFalse(WolfSlayerCapture.active());
        assertTrue(summary.contains("unit_test"));

        var lines = java.nio.file.Files.readAllLines(file);
        assertEquals(3, lines.size());
        assertEquals(
                "start",
                JsonParser.parseString(lines.get(0)).getAsJsonObject().get("type").getAsString());
        assertEquals(
                "mark",
                JsonParser.parseString(lines.get(1)).getAsJsonObject().get("type").getAsString());
        assertEquals(
                "stop",
                JsonParser.parseString(lines.get(2)).getAsJsonObject().get("type").getAsString());
    }

    @Test
    void predictsTeleportBoxTrailAlphaAndGlideLandings() {
        AABB box = WolfSlayerLogic.boxAt(10.0, 77.0, -20.0, 0.6, 0.85);
        assertEquals(9.7, box.minX, 1e-9);
        assertEquals(10.3, box.maxX, 1e-9);
        assertEquals(77.85, box.maxY, 1e-9);

        assertEquals(1.0, WolfSlayerLogic.trailAlpha(0, 1200), 1e-9);
        assertEquals(0.5, WolfSlayerLogic.trailAlpha(600, 1200), 1e-9);
        assertEquals(0.0, WolfSlayerLogic.trailAlpha(1500, 1200), 1e-9);

        var summons =
                List.of(
                        new WolfSlayerLogic.SummonPoint(1, 8, 77, 0),
                        new WolfSlayerLogic.SummonPoint(2, -8, 77, 0),
                        new WolfSlayerLogic.SummonPoint(3, 0, 77, 8),
                        new WolfSlayerLogic.SummonPoint(4, 0, 77, -8));
        // Gliding straight south toward id=3.
        assertEquals(3, WolfSlayerLogic.predictSummonTarget(0, 0, 0.05, 0.50, summons));
        // First-packet low-speed P1 glide toward id=3.
        assertEquals(3, WolfSlayerLogic.predictSummonTarget(0, 0, 0.01, 0.06, summons));
        // Too slow -> no prediction.
        assertEquals(-1, WolfSlayerLogic.predictSummonTarget(0, 0, 0.01, 0.02, summons));
        // Aimed halfway between id=1 and id=3 (45 deg) -> ambiguous/off-cone.
        assertEquals(-1, WolfSlayerLogic.predictSummonTarget(0, 0, 0.4, 0.4, summons));

        // Real Fight 1 capture coordinates: boss at (-704.00, 80.00, -15.26), first step toward
        // striped.
        var fight1Summons =
                List.of(
                        new WolfSlayerLogic.SummonPoint(1434973, -703.49, 77.00, -18.47),
                        new WolfSlayerLogic.SummonPoint(1434975, -711.50, 77.00, -10.50),
                        new WolfSlayerLogic.SummonPoint(1434977, -719.50, 76.00, -18.50),
                        new WolfSlayerLogic.SummonPoint(1434979, -711.49, 77.00, -22.47));
        assertEquals(
                1434973,
                WolfSlayerLogic.predictSummonTarget(
                        -704.00, 80.00, -15.26, 0.01, -0.07, -0.08, fight1Summons));

        // Nearly straight-down vertical dive onto a single unambiguous summon below.
        var diveSummons =
                List.of(
                        new WolfSlayerLogic.SummonPoint(10, 0.4, 77.0, 0.3),
                        new WolfSlayerLogic.SummonPoint(11, 5.0, 77.0, 0.0));
        assertEquals(
                10,
                WolfSlayerLogic.predictSummonTarget(
                        0.0, 80.0, 0.0, 0.01, -0.15, 0.01, diveSummons));

        // Ground landing projection for descending glide.
        var landing = WolfSlayerLogic.predictGroundLanding(0, 80, 0, 0.25, -0.5, -0.5, 77);
        assertNotNull(landing);
        assertEquals(6.0, landing.etaTicks(), 1e-9);
        assertEquals(1.5, landing.x(), 1e-9);
        assertEquals(77.0, landing.y(), 1e-9);
        assertEquals(-3.0, landing.z(), 1e-9);
        // Ascending -> null.
        assertNull(WolfSlayerLogic.predictGroundLanding(0, 80, 0, 0.25, 0.2, -0.5, 77));
    }
}

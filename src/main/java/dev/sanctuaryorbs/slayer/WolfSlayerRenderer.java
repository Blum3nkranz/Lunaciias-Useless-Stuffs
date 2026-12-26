// Adapted from SkyPocket (FriedLoop/Skypocket-for-hypixel-skyblock),
// commit e58cae9993181a285aebe2c91b1e122d0eab499f, Copyright (C) 2026 bitveil,
// licensed under GNU LGPL v3 or later (licenses/SkyPocket-LGPL-3.0.txt).
// Procedural textures, 3D hitbox/ring/smart-tracer batch, and off-screen edge indicator are
// original LUS code.
package dev.sanctuaryorbs.slayer;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.esp.EspGeometry;
import dev.sanctuaryorbs.esp.EspMatcher;
import dev.sanctuaryorbs.esp.EspRenderer;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudEditorScreen;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;

/**
 * Renders Wolf Slayer 3D hitbox/ring/smart-tracer, T5 floating chevron, off-screen indicator, and
 * optional radar.
 */
public final class WolfSlayerRenderer {
    private static final Identifier MARKER_ID = OrbHudClient.id("dynamic/wolf_marker");
    private static final Identifier ARC_ID = OrbHudClient.id("dynamic/wolf_radar_arc");
    private static final Identifier TRI_ID = OrbHudClient.id("dynamic/wolf_radar_tri");
    private static final Identifier ICON_ID = OrbHudClient.id("dynamic/wolf_radar_icon");

    private static final float MARKER_BASE_SIZE = 0.6f;
    private static final double BOB_PERIOD_MS = 1800.0;
    private static final float HALF_PI = (float) (Math.PI / 2.0);
    private static final double ARC_COS = Math.cos(Math.PI / 5.0);
    private static final double ARC_SIN = Math.sin(Math.PI / 5.0);

    private static RenderType lineType;
    private static boolean staticTexturesReady;
    private static ArcCache arcCache;

    private record ArcCache(
            double radius, double thickness, double density, int left, int width, int height) {}

    private record LineEntry(
            AABB box,
            double centerX,
            double centerY,
            double centerZ,
            double minY,
            double ringRadius,
            int color,
            boolean drawBox,
            boolean drawRing,
            boolean drawTracer) {}

    private WolfSlayerRenderer() {}

    public static void init() {
        lineType = EspRenderer.type("wolf_slayer_lines", false);
        LevelRenderEvents.COLLECT_SUBMITS.register(WolfSlayerRenderer::renderWorld);
    }

    /** Lazily generates and caches procedural textures on the client thread. */
    public static void prepareTextures() {
        var mc = Minecraft.getInstance();
        if (mc == null || OrbHudClient.config == null) return;
        WolfSlayerConfig cfg = OrbHudClient.config.wolfSlayer;
        if (!cfg.enabled
                || (!cfg.radarEnabled && !cfg.markerEnabled && !cfg.offscreenIndicatorEnabled))
            return;
        ensureStaticTextures();
        if (cfg.radarEnabled && mc.getWindow() != null) {
            ensureArcTexture(cfg);
        }
    }

    private static void ensureStaticTextures() {
        var mc = Minecraft.getInstance();
        if (staticTexturesReady) return;
        mc.getTextureManager()
                .register(
                        MARKER_ID,
                        WorldOverlayPrimitives.createChevronTexture("LUS Wolf Boss Marker"));
        mc.getTextureManager()
                .register(
                        TRI_ID,
                        WorldOverlayPrimitives.createTriangleTexture("LUS Wolf Radar Triangle"));
        mc.getTextureManager().register(ICON_ID, createWolfIconTexture());
        staticTexturesReady = true;
    }

    private static void ensureArcTexture(WolfSlayerConfig cfg) {
        var mc = Minecraft.getInstance();
        double guiScale = mc.getWindow() == null ? 1.0 : mc.getWindow().getGuiScale();
        double density = Math.clamp(guiScale * cfg.radarScale, 0.5, 6.0);
        if (arcCache != null
                && arcCache.radius == cfg.radarRadius
                && arcCache.thickness == cfg.radarArcWidth
                && arcCache.density == density) {
            return;
        }
        double radius = cfg.radarRadius * density;
        double half = cfg.radarArcWidth * density / 2.0;
        int left = (int) Math.floor((radius - half) * ARC_COS) - 2;
        int width = (int) Math.ceil(radius + half) + 2 - left;
        int height = 2 * ((int) Math.ceil((radius + half) * ARC_SIN) + 2);
        NativeImage image = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double px = left + x + 0.5;
                double py = y + 0.5 - height / 2.0;
                double edge = Math.abs(Math.sqrt(px * px + py * py) - radius) - half;
                double cap = Math.abs(py) * ARC_COS - px * ARC_SIN;
                int alpha =
                        (int)
                                Math.round(
                                        255.0
                                                * Math.clamp(
                                                        0.5 - Math.max(edge, cap),
                                                        0.0,
                                                        Math.min(1.0, 2.0 * half)));
                image.setPixel(x, y, WorldOverlayPrimitives.argbToAbgr(alpha, 255, 255, 255));
            }
        }
        DynamicTexture tex =
                WorldOverlayPrimitives.createDynamicTexture("LUS Wolf Radar Arc", image, true);
        mc.getTextureManager().register(ARC_ID, tex);
        arcCache = new ArcCache(cfg.radarRadius, cfg.radarArcWidth, density, left, width, height);
    }

    /** Crisp 16x16 original pale-wolf face pixel art (transparent background). */
    private static DynamicTexture createWolfIconTexture() {
        String[] art = {
            "................",
            "..KK......KK....",
            ".KWWK....KWWK...",
            ".KWPWK..KWPWK...",
            ".KWWWKKKKWWWK...",
            "..KWWWWWWWWK....",
            "..KWWGWWGWWK....",
            ".KWKWWWWWWKWK...",
            ".KWWWWWWWWWWK...",
            ".KWWLLKKLLWWK...",
            ".KWWLLLLLLWWK...",
            "..KWWLKKLWWK....",
            "..KWWLLLLWWK....",
            "...KWWWWWWK.....",
            "....KKKKKK......",
            "................"
        };
        NativeImage image = new NativeImage(16, 16, false);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int argb =
                        switch (art[y].charAt(x)) {
                            case 'K' -> 0xFF202228;
                            case 'W' -> 0xFFEAECEF;
                            case 'L' -> 0xFFC7CCD4;
                            case 'G' -> 0xFF3E4552;
                            case 'P' -> 0xFFD9B2B8;
                            default -> 0x00000000;
                        };
                image.setPixel(
                        x,
                        y,
                        WorldOverlayPrimitives.argbToAbgr(
                                (argb >>> 24) & 0xFF,
                                (argb >>> 16) & 0xFF,
                                (argb >>> 8) & 0xFF,
                                argb & 0xFF));
            }
        }
        return WorldOverlayPrimitives.createDynamicTexture("LUS Wolf Radar Icon", image, false);
    }

    private static void renderWorld(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null
                || mc.level == null
                || mc.player == null
                || mc.gui.hud.isHidden()
                || OrbHudClient.config == null) return;
        WolfSlayerConfig cfg = OrbHudClient.config.wolfSlayer;
        if (!cfg.enabled || !OrbHudClient.onSkyblock()) return;

        var camState = ctx.levelState().cameraRenderState;
        if (!camState.initialized) return;
        Vec3 camera = camState.pos;
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        long now = System.currentTimeMillis();
        if (lineType != null
                && (cfg.hitboxEnabled
                        || cfg.groundRingEnabled
                        || cfg.tracerEnabled
                        || cfg.instantTeleportLock
                        || cfg.glideLandingPrediction)) {
            List<WolfSlayerHelper.CombatTarget> targets = WolfSlayerHelper.combatTargets();
            List<WolfSlayerHelper.TeleportTrail> trails =
                    cfg.instantTeleportLock ? WolfSlayerHelper.teleportTrails() : List.of();
            List<WolfSlayerHelper.GlidePrediction> predictions =
                    cfg.glideLandingPrediction ? WolfSlayerHelper.glidePredictions() : List.of();

            if (!targets.isEmpty() || !trails.isEmpty() || !predictions.isEmpty()) {
                int guiW = mc.getWindow() != null ? mc.getWindow().getGuiScaledWidth() : 854;
                int guiH = mc.getWindow() != null ? mc.getWindow().getGuiScaledHeight() : 480;
                double fov = mc.options.fov().get();
                double playerY = mc.player.getY();
                Vec3 tracerStart = Vec3.directionFromRotation(camState.xRot, camState.yRot);

                List<LineEntry> entries = new ArrayList<>(targets.size());
                for (WolfSlayerHelper.CombatTarget ct : targets) {
                    Entity entity = ct.entity();
                    if (entity == null || entity.isRemoved() || !entity.isAlive()) continue;
                    boolean allowed = !ct.t5() || !cfg.markerOwnOnly || ct.own();
                    boolean drawBox = cfg.hitboxEnabled && allowed;
                    boolean drawRing = cfg.groundRingEnabled && allowed;
                    Vec3 interpOffset =
                            WolfSlayerHelper.renderTargetPos(entity, partialTick)
                                    .subtract(entity.position());
                    AABB worldBox = entity.getBoundingBox().move(interpOffset);
                    Vec3 worldCenter = worldBox.getCenter();
                    boolean drawTracer = false;
                    if (cfg.tracerEnabled && ct.own()) {
                        var proj =
                                WolfSlayerLogic.projectTarget(
                                        camera.x,
                                        camera.y,
                                        camera.z,
                                        camState.yRot,
                                        camState.xRot,
                                        fov,
                                        worldCenter.x,
                                        worldCenter.y,
                                        worldCenter.z,
                                        playerY,
                                        guiW,
                                        guiH,
                                        cfg.offscreenMargin);
                        drawTracer =
                                WolfSlayerLogic.shouldShowTracer(
                                        true,
                                        cfg.tracerOffscreenOnly,
                                        cfg.tracerMinAngle,
                                        proj.onScreen(),
                                        proj.angleFromCrosshairDeg());
                    }
                    if (!drawBox && !drawRing && !drawTracer) continue;
                    AABB relBox = worldBox.inflate(0.05).move(-camera.x, -camera.y, -camera.z);
                    double radius = Math.max(cfg.ringRadius, entity.getBbWidth() * 0.75);
                    int color = (ct.possessed() ? cfg.possessedColor : cfg.bossColor) | 0xFF000000;
                    entries.add(
                            new LineEntry(
                                    relBox,
                                    worldCenter.x - camera.x,
                                    worldCenter.y - camera.y,
                                    worldCenter.z - camera.z,
                                    worldBox.minY - camera.y + 0.04,
                                    radius,
                                    color,
                                    drawBox,
                                    drawRing,
                                    drawTracer));
                }

                // Collect anticipatory hitbox outlines for P1 predicted summons.
                double pulse = 0.5 + 0.5 * Math.sin((now % 600L) / 600.0 * Math.PI * 2.0);
                List<LineEntry> predBoxes = new ArrayList<>();
                for (WolfSlayerHelper.GlidePrediction gp : predictions) {
                    if (cfg.markerOwnOnly && !gp.own()) continue;
                    Entity summon = gp.predictedSummon();
                    if (summon == null || summon.isRemoved() || !summon.isAlive()) continue;
                    Vec3 off =
                            WolfSlayerHelper.renderTargetPos(summon, partialTick)
                                    .subtract(summon.position());
                    AABB relBox =
                            summon.getBoundingBox()
                                    .move(off)
                                    .inflate(0.08)
                                    .move(-camera.x, -camera.y, -camera.z);
                    predBoxes.add(
                            new LineEntry(
                                    relBox,
                                    0,
                                    0,
                                    0,
                                    0,
                                    0,
                                    cfg.possessedColor | 0xFF000000,
                                    true,
                                    false,
                                    false));
                }

                if (!entries.isEmpty() || !trails.isEmpty() || !predictions.isEmpty()) {
                    float boxWidth = (float) cfg.boxLineWidth;
                    float tracerWidth = (float) cfg.tracerLineWidth;
                    ctx.submitNodeCollector()
                            .submitCustomGeometry(
                                    ctx.poseStack(),
                                    lineType,
                                    (pose, vertices) -> {
                                        for (LineEntry e : entries) {
                                            EspMatcher.Style boxStyle =
                                                    e.drawBox() || e.drawRing()
                                                            ? new EspMatcher.Style(
                                                                    e.color(), boxWidth, false)
                                                            : null;
                                            if (boxStyle != null) {
                                                EspGeometry.Lines lines =
                                                        (x0, y0, z0, x1, y1, z1) ->
                                                                EspRenderer.line(
                                                                        vertices, pose, x0, y0, z0,
                                                                        x1, y1, z1, boxStyle);
                                                if (e.drawBox()) {
                                                    WorldOverlayPrimitives.drawBox(lines, e.box());
                                                }
                                                if (e.drawRing()) {
                                                    WorldOverlayPrimitives.drawRing(
                                                            lines,
                                                            e.centerX(),
                                                            e.minY(),
                                                            e.centerZ(),
                                                            e.ringRadius());
                                                }
                                            }
                                            if (e.drawTracer()) {
                                                EspMatcher.Style tracerStyle =
                                                        new EspMatcher.Style(
                                                                e.color(), tracerWidth, false);
                                                EspRenderer.line(
                                                        vertices,
                                                        pose,
                                                        tracerStart.x,
                                                        tracerStart.y,
                                                        tracerStart.z,
                                                        e.centerX(),
                                                        e.centerY(),
                                                        e.centerZ(),
                                                        tracerStyle);
                                            }
                                        }
                                        for (WolfSlayerHelper.TeleportTrail tr : trails) {
                                            if (tr.t5() && cfg.markerOwnOnly && !tr.own()) continue;
                                            double alpha =
                                                    WolfSlayerLogic.trailAlpha(
                                                            now - tr.startedMs(),
                                                            WolfSlayerLogic.TELEPORT_TRAIL_MS);
                                            if (alpha <= 0.01) continue;
                                            int baseRgb =
                                                    (tr.possessed()
                                                                    ? cfg.possessedColor
                                                                    : cfg.bossColor)
                                                            & 0x00FFFFFF;
                                            int argb =
                                                    ((int) Math.round(255.0 * alpha) << 24)
                                                            | baseRgb;
                                            EspMatcher.Style style =
                                                    new EspMatcher.Style(argb, tracerWidth, false);
                                            EspGeometry.Lines lines =
                                                    (x0, y0, z0, x1, y1, z1) ->
                                                            EspRenderer.line(
                                                                    vertices, pose, x0, y0, z0, x1,
                                                                    y1, z1, style);
                                            lines.line(
                                                    tr.from().x - camera.x,
                                                    tr.from().y - camera.y,
                                                    tr.from().z - camera.z,
                                                    tr.to().x - camera.x,
                                                    tr.to().y - camera.y,
                                                    tr.to().z - camera.z);
                                            WorldOverlayPrimitives.drawRing(
                                                    lines,
                                                    tr.to().x - camera.x,
                                                    tr.to().y - 0.4 - camera.y,
                                                    tr.to().z - camera.z,
                                                    cfg.ringRadius * (0.6 + 0.4 * (1.0 - alpha)));
                                        }
                                        for (WolfSlayerHelper.GlidePrediction gp : predictions) {
                                            if (cfg.markerOwnOnly && !gp.own()) continue;
                                            int argb =
                                                    (gp.predictedSummon() != null
                                                                    ? cfg.possessedColor
                                                                    : cfg.bossColor)
                                                            | 0xFF000000;
                                            EspMatcher.Style style =
                                                    new EspMatcher.Style(argb, tracerWidth, false);
                                            EspGeometry.Lines lines =
                                                    (x0, y0, z0, x1, y1, z1) ->
                                                            EspRenderer.line(
                                                                    vertices, pose, x0, y0, z0, x1,
                                                                    y1, z1, style);
                                            lines.line(
                                                    gp.from().x - camera.x,
                                                    gp.from().y - camera.y,
                                                    gp.from().z - camera.z,
                                                    gp.landing().x - camera.x,
                                                    gp.landing().y + 0.4 - camera.y,
                                                    gp.landing().z - camera.z);
                                            double ringY = gp.landing().y + 0.05 - camera.y;
                                            WorldOverlayPrimitives.drawRing(
                                                    lines,
                                                    gp.landing().x - camera.x,
                                                    ringY,
                                                    gp.landing().z - camera.z,
                                                    cfg.ringRadius);
                                            WorldOverlayPrimitives.drawRing(
                                                    lines,
                                                    gp.landing().x - camera.x,
                                                    ringY,
                                                    gp.landing().z - camera.z,
                                                    cfg.ringRadius * (0.45 + 0.35 * pulse));
                                        }
                                        for (LineEntry e : predBoxes) {
                                            EspMatcher.Style style =
                                                    new EspMatcher.Style(
                                                            e.color(), boxWidth, false);
                                            EspGeometry.Lines lines =
                                                    (x0, y0, z0, x1, y1, z1) ->
                                                            EspRenderer.line(
                                                                    vertices, pose, x0, y0, z0, x1,
                                                                    y1, z1, style);
                                            WorldOverlayPrimitives.drawBox(lines, e.box());
                                        }
                                    });
                }
            }
        }

        if (!cfg.markerEnabled) return;
        List<Wolf> bosses = WolfSlayerHelper.markedBosses();
        if (bosses.isEmpty()) return;
        ensureStaticTextures();

        Quaternionf rotation = camState.orientation;
        PoseStack poseStack = ctx.poseStack();
        RenderType type = RenderTypes.textSeeThrough(MARKER_ID);
        double phase = (now % (long) BOB_PERIOD_MS) / BOB_PERIOD_MS;
        float bob = (float) (cfg.markerBob * Math.sin(phase * Math.PI * 2.0));
        float size = (float) (MARKER_BASE_SIZE * cfg.markerScale);
        int argb = cfg.markerColor;

        for (Wolf boss : bosses) {
            if (boss.isRemoved()) continue;
            Vec3 anchor =
                    WolfSlayerHelper.renderTargetPos(boss, partialTick)
                            .add(0, boss.getBbHeight() + cfg.markerHeightOffset + bob, 0);
            poseStack.pushPose();
            poseStack.translate(anchor.x - camera.x, anchor.y - camera.y, anchor.z - camera.z);
            poseStack.rotate(rotation);
            ctx.submitNodeCollector()
                    .submitCustomGeometry(
                            poseStack,
                            type,
                            (pose, vc) ->
                                    WorldOverlayPrimitives.drawBillboardQuad(vc, pose, size, argb));
            poseStack.popPose();
        }
    }

    public static void renderHud(GuiGraphicsExtractor g, boolean preview) {
        if (OrbHudClient.config == null) return;
        WolfSlayerConfig cfg = OrbHudClient.config.wolfSlayer;
        if (!cfg.enabled) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        Player player = mc.player;
        boolean inGameplay =
                !preview
                        && OrbHudClient.onSkyblock()
                        && player != null
                        && !player.isSpectator()
                        && !(mc.gui.screen() instanceof HudEditorScreen);
        List<WolfSlayerHelper.RadarTarget> targets =
                inGameplay ? WolfSlayerHelper.radarTargets() : List.of();

        if (inGameplay && cfg.offscreenIndicatorEnabled && !targets.isEmpty()) {
            ensureStaticTextures();
            renderOffscreenIndicators(g, player, cfg, targets);
        }

        if (!cfg.radarEnabled) return;
        if (!preview && (!inGameplay || targets.isEmpty())) return;

        ensureStaticTextures();
        ensureArcTexture(cfg);
        if (arcCache == null) return;

        HudLayout layout =
                InventoryHudRenderer.layout(OrbHudClient.config, g.guiWidth(), g.guiHeight());
        HudLayout.Rect rect = layout.bounds(HudComponent.WOLF_RADAR);
        double extent = cfg.radarOuterExtent();

        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) rect.x(), (float) rect.y());
        pose.scale((float) cfg.radarScale, (float) cfg.radarScale);
        try {
            if (preview) {
                int color =
                        WolfSlayerLogic.distanceColor(
                                cfg.radarMidDistance,
                                cfg.radarNearDistance,
                                cfg.radarMidDistance,
                                cfg.radarFarDistance,
                                cfg.radarNearColor,
                                cfg.radarMidColor,
                                cfg.radarFarColor);
                drawMarker(g, cfg, extent, -Math.PI / 4.0, color);
            } else {
                for (WolfSlayerHelper.RadarTarget target : targets) {
                    double dx = target.x() - player.getX();
                    double dz = target.z() - player.getZ();
                    double angle = WolfSlayerLogic.relativeBearing(dx, dz, player.getYRot());
                    double dist = Math.hypot(dx, dz);
                    int color =
                            target.possessed()
                                    ? (cfg.possessedColor | 0xFF000000)
                                    : WolfSlayerLogic.distanceColor(
                                            dist,
                                            cfg.radarNearDistance,
                                            cfg.radarMidDistance,
                                            cfg.radarFarDistance,
                                            cfg.radarNearColor,
                                            cfg.radarMidColor,
                                            cfg.radarFarColor);
                    drawMarker(g, cfg, extent, angle, color);
                }
            }
        } finally {
            pose.popMatrix();
        }
    }

    private static void renderOffscreenIndicators(
            GuiGraphicsExtractor g,
            Player player,
            WolfSlayerConfig cfg,
            List<WolfSlayerHelper.RadarTarget> targets) {
        var mc = Minecraft.getInstance();
        var cam = mc.gameRenderer.mainCamera();
        Vec3 camPos = cam.isInitialized() ? cam.position() : player.getEyePosition();
        float camYaw = cam.isInitialized() ? cam.yRot() : player.getYRot();
        float camPitch = cam.isInitialized() ? cam.xRot() : player.getXRot();
        double fov = mc.options.fov().get();
        int guiW = g.guiWidth();
        int guiH = g.guiHeight();
        int arrowSize = cfg.offscreenArrowSize;

        for (WolfSlayerHelper.RadarTarget target : targets) {
            var proj =
                    WolfSlayerLogic.projectTarget(
                            camPos.x,
                            camPos.y,
                            camPos.z,
                            camYaw,
                            camPitch,
                            fov,
                            target.x(),
                            target.y(),
                            target.z(),
                            player.getY(),
                            guiW,
                            guiH,
                            cfg.offscreenMargin);
            if (proj.onScreen()) continue;

            double dx = target.x() - camPos.x;
            double dy = target.y() - camPos.y;
            double dz = target.z() - camPos.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            int color =
                    (target.possessed()
                                    ? cfg.possessedColor
                                    : WolfSlayerLogic.distanceColor(
                                            dist,
                                            cfg.radarNearDistance,
                                            cfg.radarMidDistance,
                                            cfg.radarFarDistance,
                                            cfg.radarNearColor,
                                            cfg.radarMidColor,
                                            cfg.radarFarColor))
                            | 0xFF000000;

            String label =
                    Math.round(dist)
                            + "m"
                            + (proj.elevation().isEmpty() ? "" : " " + proj.elevation());
            WorldOverlayPrimitives.renderOffscreenArrow(
                    g,
                    mc.font,
                    TRI_ID,
                    proj.edgeX(),
                    proj.edgeY(),
                    proj.edgeAngleRad(),
                    arrowSize,
                    color,
                    label);
        }
    }

    private static void drawMarker(
            GuiGraphicsExtractor g, WolfSlayerConfig cfg, double center, double angle, int color) {
        Matrix3x2fStack pose = g.pose();
        double arcOuter = cfg.radarRadius + cfg.radarArcWidth / 2.0;
        double triCenterRadius =
                arcOuter
                        + 5.0
                        + cfg.radarTriangleSize * WolfSlayerLogic.TRIANGLE_HALF_HEIGHT_FACTOR;

        pose.pushMatrix();
        pose.translate((float) center, (float) center);
        pose.rotate((float) angle);
        pose.pushMatrix();
        float invDensity = (float) (1.0 / arcCache.density);
        pose.scale(invDensity, invDensity);
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                ARC_ID,
                arcCache.left,
                -arcCache.height / 2,
                0f,
                0f,
                arcCache.width,
                arcCache.height,
                arcCache.width,
                arcCache.height,
                arcCache.width,
                arcCache.height,
                color);
        pose.popMatrix();
        pose.pushMatrix();
        pose.translate((float) triCenterRadius, 0f);
        pose.rotate(HALF_PI);
        int side = Math.max(1, (int) Math.round(cfg.radarTriangleSize));
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                TRI_ID,
                -(side / 2),
                -(side / 2),
                0f,
                0f,
                side,
                side,
                64,
                64,
                64,
                64,
                color);
        pose.popMatrix();
        pose.popMatrix();

        int headSize = Math.max(1, cfg.radarHeadSize);
        double apexRadius =
                arcOuter
                        + 5.0
                        + cfg.radarTriangleSize
                                * (2.0 * WolfSlayerLogic.TRIANGLE_HALF_HEIGHT_FACTOR);
        double headRadius = apexRadius + 8.0 + headSize / 2.0;
        int hx = (int) Math.round(center + Math.cos(angle) * headRadius - headSize / 2.0);
        int hy = (int) Math.round(center + Math.sin(angle) * headRadius - headSize / 2.0);
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                ICON_ID,
                hx,
                hy,
                0f,
                0f,
                headSize,
                headSize,
                16,
                16,
                16,
                16,
                0xFFFFFFFF);
    }
}

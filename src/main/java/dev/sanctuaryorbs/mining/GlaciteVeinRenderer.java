package dev.sanctuaryorbs.mining;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.esp.EspGeometry;
import dev.sanctuaryorbs.esp.EspMatcher;
import dev.sanctuaryorbs.esp.EspRenderer;
import java.util.ArrayList;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Batched exposed-face fill & outline renderer for Glacite Umber & Tungsten veins. */
public final class GlaciteVeinRenderer {
    private static final float EPS = 0.003f;
    private static final Direction[] DIRECTIONS = Direction.values();

    private static RenderType fillDepth;
    private static RenderType fillXray;
    private static RenderType linesDepth;
    private static RenderType linesXray;

    private record Entry(BlockPos pos, int mask, GlaciteVeinLogic.VisualStyle style) {}

    private GlaciteVeinRenderer() {}

    public static void init() {
        fillDepth = fillType("glacite_vein_fill_depth", true);
        fillXray = fillType("glacite_vein_fill_xray", false);
        linesDepth = EspRenderer.type("glacite_vein_lines_depth", true);
        linesXray = EspRenderer.type("glacite_vein_lines_xray", false);
        LevelRenderEvents.COLLECT_SUBMITS.register(GlaciteVeinRenderer::render);
    }

    private static RenderType fillType(String name, boolean depth) {
        var pipeline =
                RenderPipelines.register(
                        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                                .withLocation(OrbHudClient.id("pipeline/" + name))
                                .withColorTargetState(
                                        new ColorTargetState(BlendFunction.TRANSLUCENT))
                                .withDepthStencilState(
                                        depth
                                                ? Optional.of(
                                                        new DepthStencilState(
                                                                CompareOp.GREATER_THAN_OR_EQUAL,
                                                                false))
                                                : Optional.empty())
                                .withCull(false)
                                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                                .build());
        return RenderType.create(name, RenderSetup.builder(pipeline).createRenderSetup());
    }

    private static void render(LevelRenderContext ctx) {
        var mc = Minecraft.getInstance();
        if (mc.level == null
                || mc.player == null
                || mc.gui.hud.isHidden()
                || OrbHudClient.config == null) {
            return;
        }
        var cfg = OrbHudClient.config.glaciteVein;
        if (!cfg.enabled) return;
        var blocks = GlaciteVeinFeature.blocks();
        if (blocks.isEmpty()) return;
        var camera = ctx.levelState().cameraRenderState;
        if (!camera.initialized) return;

        boolean inShaft = GlaciteVeinFeature.inMineshaft(cfg);
        boolean msbActive =
                PickaxeAbilityFeature.isMiningSpeedBoostActive(System.currentTimeMillis());

        var entries = new ArrayList<Entry>(blocks.size());
        for (var b : blocks) {
            var style = GlaciteVeinLogic.resolveStyle(b.tier(), inShaft, msbActive, cfg);
            if (style != null) {
                entries.add(new Entry(b.pos(), b.exposedFaceMask(), style));
            }
        }
        if (entries.isEmpty()) return;

        double camX = camera.pos.x;
        double camY = camera.pos.y;
        double camZ = camera.pos.z;
        boolean exposedOnly = cfg.exposedFacesOnly;

        if (cfg.style != GlaciteVeinConfig.RenderStyle.OUTLINE_ONLY) {
            var fType = cfg.depthCheck ? fillDepth : fillXray;
            ctx.submitNodeCollector()
                    .submitCustomGeometry(
                            ctx.poseStack(),
                            fType,
                            (pose, vertices) -> {
                                for (var entry : entries) {
                                    float x0 = (float) (entry.pos.getX() - camX);
                                    float y0 = (float) (entry.pos.getY() - camY);
                                    float z0 = (float) (entry.pos.getZ() - camZ);
                                    int mask = entry.mask;
                                    int color = entry.style.fillArgb();
                                    for (var dir : DIRECTIONS) {
                                        if (exposedOnly && (mask & (1 << dir.ordinal())) == 0) {
                                            continue;
                                        }
                                        emitFaceQuad(vertices, pose, x0, y0, z0, dir, color);
                                    }
                                }
                            });
        }

        if (cfg.style != GlaciteVeinConfig.RenderStyle.FILL_ONLY) {
            var lType = cfg.depthCheck ? linesDepth : linesXray;
            ctx.submitNodeCollector()
                    .submitCustomGeometry(
                            ctx.poseStack(),
                            lType,
                            (pose, vertices) -> {
                                for (var entry : entries) {
                                    double x0 = entry.pos.getX() - camX;
                                    double y0 = entry.pos.getY() - camY;
                                    double z0 = entry.pos.getZ() - camZ;
                                    var lineStyle =
                                            new EspMatcher.Style(
                                                    entry.style.outlineArgb(),
                                                    entry.style.lineWidth(),
                                                    false);
                                    if (exposedOnly) {
                                        int mask = entry.mask;
                                        for (var dir : DIRECTIONS) {
                                            if ((mask & (1 << dir.ordinal())) == 0) continue;
                                            emitFaceOutline(
                                                    vertices, pose, x0, y0, z0, dir, lineStyle);
                                        }
                                    } else {
                                        EspGeometry.Lines draw =
                                                (ax, ay, az, bx, by, bz) ->
                                                        EspRenderer.line(
                                                                vertices, pose, ax, ay, az, bx, by,
                                                                bz, lineStyle);
                                        EspGeometry.box(
                                                draw,
                                                x0 - EPS,
                                                y0 - EPS,
                                                z0 - EPS,
                                                x0 + 1.0 + EPS,
                                                y0 + 1.0 + EPS,
                                                z0 + 1.0 + EPS);
                                    }
                                }
                            });
        }
    }

    private static void emitFaceQuad(
            VertexConsumer v,
            PoseStack.Pose pose,
            float x,
            float y,
            float z,
            Direction dir,
            int color) {
        float x1 = x + 1.0f;
        float y1 = y + 1.0f;
        float z1 = z + 1.0f;
        switch (dir) {
            case DOWN -> {
                float fy = y - EPS;
                quad(v, pose, x, fy, z, x1, fy, z, x1, fy, z1, x, fy, z1, color);
            }
            case UP -> {
                float fy = y1 + EPS;
                quad(v, pose, x, fy, z1, x1, fy, z1, x1, fy, z, x, fy, z, color);
            }
            case NORTH -> {
                float fz = z - EPS;
                quad(v, pose, x1, y, fz, x, y, fz, x, y1, fz, x1, y1, fz, color);
            }
            case SOUTH -> {
                float fz = z1 + EPS;
                quad(v, pose, x, y, fz, x1, y, fz, x1, y1, fz, x, y1, fz, color);
            }
            case WEST -> {
                float fx = x - EPS;
                quad(v, pose, fx, y, z, fx, y, z1, fx, y1, z1, fx, y1, z, color);
            }
            case EAST -> {
                float fx = x1 + EPS;
                quad(v, pose, fx, y, z1, fx, y, z, fx, y1, z, fx, y1, z1, color);
            }
        }
    }

    private static void quad(
            VertexConsumer v,
            PoseStack.Pose pose,
            float ax,
            float ay,
            float az,
            float bx,
            float by,
            float bz,
            float cx,
            float cy,
            float cz,
            float dx,
            float dy,
            float dz,
            int color) {
        v.addVertex(pose, ax, ay, az).setColor(color);
        v.addVertex(pose, bx, by, bz).setColor(color);
        v.addVertex(pose, cx, cy, cz).setColor(color);
        v.addVertex(pose, dx, dy, dz).setColor(color);
    }

    private static void emitFaceOutline(
            VertexConsumer v,
            PoseStack.Pose pose,
            double x,
            double y,
            double z,
            Direction dir,
            EspMatcher.Style style) {
        double x1 = x + 1.0;
        double y1 = y + 1.0;
        double z1 = z + 1.0;
        switch (dir) {
            case DOWN -> {
                double fy = y - EPS;
                loop(v, pose, x, fy, z, x1, fy, z, x1, fy, z1, x, fy, z1, style);
            }
            case UP -> {
                double fy = y1 + EPS;
                loop(v, pose, x, fy, z1, x1, fy, z1, x1, fy, z, x, fy, z, style);
            }
            case NORTH -> {
                double fz = z - EPS;
                loop(v, pose, x1, y, fz, x, y, fz, x, y1, fz, x1, y1, fz, style);
            }
            case SOUTH -> {
                double fz = z1 + EPS;
                loop(v, pose, x, y, fz, x1, y, fz, x1, y1, fz, x, y1, fz, style);
            }
            case WEST -> {
                double fx = x - EPS;
                loop(v, pose, fx, y, z, fx, y, z1, fx, y1, z1, fx, y1, z, style);
            }
            case EAST -> {
                double fx = x1 + EPS;
                loop(v, pose, fx, y, z1, fx, y, z, fx, y1, z, fx, y1, z1, style);
            }
        }
    }

    private static void loop(
            VertexConsumer v,
            PoseStack.Pose pose,
            double ax,
            double ay,
            double az,
            double bx,
            double by,
            double bz,
            double cx,
            double cy,
            double cz,
            double dx,
            double dy,
            double dz,
            EspMatcher.Style style) {
        EspRenderer.line(v, pose, ax, ay, az, bx, by, bz, style);
        EspRenderer.line(v, pose, bx, by, bz, cx, cy, cz, style);
        EspRenderer.line(v, pose, cx, cy, cz, dx, dy, dz, style);
        EspRenderer.line(v, pose, dx, dy, dz, ax, ay, az, style);
    }
}

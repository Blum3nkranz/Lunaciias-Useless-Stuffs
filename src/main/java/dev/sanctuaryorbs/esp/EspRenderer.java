package dev.sanctuaryorbs.esp;

import java.util.ArrayList;
import java.util.Optional;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.safari.SafariEsp;

/** Noamm-style line boxes and camera-origin tracers, batched with native 26.2 pipelines. */
public final class EspRenderer {
    private static RenderType occluded, throughWalls;

    private record Entry(AABB box, EspMatcher.Style style) {}

    public static void init() {
        occluded = type("esp_depth", true);
        // #if CHEAT
        throughWalls = type("esp_through_walls", false);
        // #endif

        LevelRenderEvents.COLLECT_SUBMITS.register(EspRenderer::render);
    }

    public static RenderType type(String name, boolean depth) {
        var pipeline =
                RenderPipelines.register(
                        RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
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
                                .build());
        return RenderType.create(name, RenderSetup.builder(pipeline).createRenderSetup());
    }

    private static void render(LevelRenderContext ctx) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.gui.hud.isHidden()) return;
        boolean hasEsp = OrbHudClient.config.esp.enabled && !CustomEsp.targets().isEmpty();
        boolean hasSafari = OrbHudClient.config.safari.enabled && !SafariEsp.targets().isEmpty();
        if (!hasEsp && !hasSafari) return;
        var camera = ctx.levelState().cameraRenderState;
        if (!camera.initialized) return;
        boolean globalDepth = BuildEdition.espDepth(OrbHudClient.config.esp.depthCheck);
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 tracerStart = Vec3.directionFromRotation(camera.xRot, camera.yRot);
        var depthEntries = new ArrayList<Entry>();
        var xrayEntries = new ArrayList<Entry>();
        if (hasEsp) {
            for (var target : CustomEsp.targets()) {
                boolean useDepth =
                        (globalDepth && !target.style().throughWalls()) || throughWalls == null;
                collectTarget(target, mc, partial, camera.pos, useDepth, depthEntries, xrayEntries);
            }
        }
        if (hasSafari) {
            for (var target : SafariEsp.targets()) {
                boolean useDepth = !target.style().throughWalls() || throughWalls == null;
                collectTarget(target, mc, partial, camera.pos, useDepth, depthEntries, xrayEntries);
            }
        }
        if (!depthEntries.isEmpty()) submitBatch(ctx, occluded, depthEntries, tracerStart);
        if (!xrayEntries.isEmpty()) submitBatch(ctx, throughWalls, xrayEntries, tracerStart);
    }

    private static void collectTarget(
            CustomEsp.Target target,
            Minecraft mc,
            float partial,
            Vec3 cameraPos,
            boolean useDepth,
            ArrayList<Entry> depthEntries,
            ArrayList<Entry> xrayEntries) {
        var entity = target.entity();
        if (!entity.isAlive() || entity.level() != mc.level) return;
        var interpolated = entity.getPosition(partial);
        var rawBox = entity.getBoundingBox();
        AABB box;
        if (entity instanceof Display.ItemDisplay
                && rawBox.getXsize() < 0.2
                && rawBox.getYsize() < 0.2
                && rawBox.getZsize() < 0.2) {
            var center = interpolated.subtract(cameraPos);
            box =
                    new AABB(
                            center.x - 0.45,
                            center.y - 0.45,
                            center.z - 0.45,
                            center.x + 0.45,
                            center.y + 0.45,
                            center.z + 0.45);
        } else {
            var offset = interpolated.subtract(entity.position()).subtract(cameraPos);
            box = rawBox.inflate(.05).move(offset);
        }
        var entry = new Entry(box, target.style());
        if (useDepth) depthEntries.add(entry);
        else xrayEntries.add(entry);
    }

    private static void submitBatch(
            LevelRenderContext ctx,
            RenderType type,
            ArrayList<Entry> entries,
            Vec3 tracerStart) {
        // All rules sharing this depth mode share a single submitted custom geometry batch.
        ctx.submitNodeCollector()
                .submitCustomGeometry(
                        ctx.poseStack(),
                        type,
                        (pose, vertices) -> {
                            for (var entry : entries) {
                                var box = entry.box();
                                var style = entry.style();
                                EspGeometry.Lines lines =
                                        (x0, y0, z0, x1, y1, z1) ->
                                                line(vertices, pose, x0, y0, z0, x1, y1, z1, style);
                                EspGeometry.box(
                                        lines, box.minX, box.minY, box.minZ, box.maxX, box.maxY,
                                        box.maxZ);
                                if (style.tracer()) {
                                    var end = box.getCenter();
                                    lines.line(
                                            tracerStart.x,
                                            tracerStart.y,
                                            tracerStart.z,
                                            end.x,
                                            end.y,
                                            end.z);
                                }
                            }
                        });
    }

    public static void line(
            VertexConsumer vertices,
            PoseStack.Pose pose,
            double x0,
            double y0,
            double z0,
            double x1,
            double y1,
            double z1,
            EspMatcher.Style style) {
        double dx = x1 - x0,
                dy = y1 - y0,
                dz = z1 - z0,
                length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-6) return;
        float nx = (float) (dx / length), ny = (float) (dy / length), nz = (float) (dz / length);
        vertices.addVertex(pose, (float) x0, (float) y0, (float) z0)
                .setColor(style.color())
                .setNormal(pose, nx, ny, nz)
                .setLineWidth(style.width());
        vertices.addVertex(pose, (float) x1, (float) y1, (float) z1)
                .setColor(style.color())
                .setNormal(pose, nx, ny, nz)
                .setLineWidth(style.width());
    }
}

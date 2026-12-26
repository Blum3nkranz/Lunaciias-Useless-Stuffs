package dev.sanctuaryorbs.adventure;

import java.util.ArrayList;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.esp.EspGeometry;
import dev.sanctuaryorbs.esp.EspMatcher;
import dev.sanctuaryorbs.esp.EspRenderer;
import dev.sanctuaryorbs.fishing.FishingHelper;
import dev.sanctuaryorbs.mining.MineshaftCorpses;
import dev.sanctuaryorbs.ui.FontSizing;
// #if CHEAT
import dev.sanctuaryorbs.mining.HollowsScanner;

// #endif

/** Uses the existing native line pipeline and one batch for all independent helper waypoints. */
public final class WaypointRenderer {
    private static RenderType lines;

    public static void init() {
        lines = EspRenderer.type("helper_waypoints", false);
        LevelRenderEvents.COLLECT_SUBMITS.register(WaypointRenderer::render);
    }

    private static void render(LevelRenderContext ctx) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.gui.hud.isHidden()) return;
        var camera = ctx.levelState().cameraRenderState;
        if (!camera.initialized) return;
        var marks = new ArrayList<LocalWaypoint>();
        // #if CHEAT
        marks.addAll(HollowsScanner.waypoints());
        var route = MineshaftCorpses.routePolyline(mc.player.position());
        // #endif
        marks.addAll(MineshaftCorpses.waypoints());
        marks.addAll(FishingHelper.waypoints());
        marks.addAll(HoppityEggs.waypoints());
        boolean hasRoute = false;
        // #if CHEAT
        hasRoute = route.size() >= 2;
        // #endif
        if (marks.isEmpty() && !hasRoute) return;
        var start = Vec3.directionFromRotation(camera.xRot, camera.yRot);
        var cameraPos = camera.pos;
        ctx.submitNodeCollector()
                .submitCustomGeometry(
                        ctx.poseStack(),
                        lines,
                        (pose, vertices) -> {
                            for (var mark : marks) {
                                var b = mark.box().move(cameraPos.scale(-1));
                                var style = new EspMatcher.Style(mark.color(), 1.5f, mark.tracer());
                                EspGeometry.Lines draw =
                                        (x, y, z, xx, yy, zz) ->
                                                EspRenderer.line(
                                                        vertices, pose, x, y, z, xx, yy, zz, style);
                                EspGeometry.box(
                                        draw, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
                                if (mark.tracer()) {
                                    var end = b.getCenter();
                                    draw.line(start.x, start.y, start.z, end.x, end.y, end.z);
                                }
                            }
                            // #if CHEAT
                            if (route.size() >= 2) {
                                var routeStyle =
                                        new EspMatcher.Style(
                                                OrbHudClient.config.corpses.routeColor | 0xff000000,
                                                2.5f,
                                                false);
                                for (int i = 0; i < route.size() - 1; i++) {
                                    var a = route.get(i).subtract(cameraPos);
                                    var b = route.get(i + 1).subtract(cameraPos);
                                    EspRenderer.line(
                                            vertices,
                                            pose,
                                            a.x,
                                            a.y,
                                            a.z,
                                            b.x,
                                            b.y,
                                            b.z,
                                            routeStyle);
                                }
                            }
                            // #endif
                        });
        for (var mark : marks) {
            double distance = mc.player.position().distanceTo(mark.position());
            String[] parts = mark.label().split(" · ", 2);
            String label = parts[0] + (mark.distance() ? " · " + Math.round(distance) + "m" : "");
            var textLines = new ArrayList<String>();
            textLines.add(label);
            if (parts.length > 1) textLines.add(parts[1]);
            if (mark.coordinates())
                textLines.add(
                        "["
                                + (int) Math.floor(mark.position().x)
                                + ", "
                                + (int) Math.floor(mark.position().y)
                                + ", "
                                + (int) Math.floor(mark.position().z)
                                + "]");
            var delta = mark.position().add(0, 1.5, 0).subtract(camera.pos);
            // Clamp physical label distance so far-off loaded landmarks remain readable.
            if (delta.length() > 64) delta = delta.normalize().scale(64);
            var stack = ctx.poseStack();
            stack.pushPose();
            stack.translate(delta.x, delta.y, delta.z);
            stack.rotate(mc.gameRenderer.mainCamera().rotation());
            float labelScale = .02f * (float) Math.max(1, delta.length() / 8);
            stack.scale(labelScale, -labelScale, labelScale);
            int row = 0;
            for (String text : textLines)
                for (var wrapped :
                        mc.font.split(net.minecraft.network.chat.Component.literal(text), 160)) {
                    ctx.submitNodeCollector()
                            .submitText(
                                    stack,
                                    -mc.font.width(wrapped) / 2f,
                                    row * FontSizing.height(10),
                                    wrapped,
                                    true,
                                    Font.DisplayMode.SEE_THROUGH,
                                    0xF000F0,
                                    mark.color(),
                                    mark.backgroundColor(),
                                    0);
                    row++;
                }
            stack.popPose();
        }
    }
}

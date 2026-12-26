package dev.sanctuaryorbs.slayer;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import dev.sanctuaryorbs.esp.EspGeometry;

/**
 * Reusable 3D geometry, procedural texture, and 2D off-screen indicator primitives extracted from
 * Wolf Slayer rendering for reuse across future Slayer/Boss helpers.
 */
public final class WorldOverlayPrimitives {
    public static final int FULL_BRIGHT = 0xF000F0;
    private static final float HALF_PI = (float) (Math.PI / 2.0);
    private static final int RING_SEGMENTS = 32;
    private static final double[] RING_COS = new double[RING_SEGMENTS + 1];
    private static final double[] RING_SIN = new double[RING_SEGMENTS + 1];

    static {
        double step = Math.PI * 2.0 / RING_SEGMENTS;
        for (int i = 0; i <= RING_SEGMENTS; i++) {
            double angle = i * step;
            RING_COS[i] = Math.cos(angle);
            RING_SIN[i] = Math.sin(angle);
        }
    }

    private WorldOverlayPrimitives() {}

    public static void drawRing(
            EspGeometry.Lines lines, double cx, double y, double cz, double radius) {
        double prevX = cx + RING_COS[0] * radius;
        double prevZ = cz + RING_SIN[0] * radius;
        for (int i = 1; i <= RING_SEGMENTS; i++) {
            double nx = cx + RING_COS[i] * radius;
            double nz = cz + RING_SIN[i] * radius;
            lines.line(prevX, y, prevZ, nx, y, nz);
            prevX = nx;
            prevZ = nz;
        }
    }

    public static void drawBox(EspGeometry.Lines lines, AABB box) {
        EspGeometry.box(lines, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    public static void drawSegment(EspGeometry.Lines lines, Vec3 from, Vec3 to) {
        lines.line(from.x, from.y, from.z, to.x, to.y, to.z);
    }

    public static void drawBillboardQuad(
            VertexConsumer vc, PoseStack.Pose pose, float size, int argb) {
        float h = size / 2f;
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        vertex(vc, pose, -h, -h, 0f, 0f, 1f, r, g, b, a);
        vertex(vc, pose, h, -h, 0f, 1f, 1f, r, g, b, a);
        vertex(vc, pose, h, h, 0f, 1f, 0f, r, g, b, a);
        vertex(vc, pose, -h, h, 0f, 0f, 0f, r, g, b, a);
    }

    private static void vertex(
            VertexConsumer vc,
            PoseStack.Pose pose,
            float x,
            float y,
            float z,
            float u,
            float v,
            int r,
            int g,
            int b,
            int a) {
        vc.addVertex(pose, x, y, z).setColor(r, g, b, a).setUv(u, v).setLight(FULL_BRIGHT);
    }

    public static DynamicTexture createDynamicTexture(
            String label, NativeImage image, boolean linear) {
        var mode = linear ? FilterMode.LINEAR : FilterMode.NEAREST;
        DynamicTexture tex =
                new DynamicTexture(() -> label, image) {
                    {
                        this.sampler = RenderSystem.getSamplerCache().getClampToEdge(mode);
                    }
                };
        tex.upload();
        return tex;
    }

    public static DynamicTexture createChevronTexture(String label) {
        int size = 96;
        NativeImage image = new NativeImage(size, size, false);
        double stroke = 10.0;
        double ax = 20.0, ay = 34.0;
        double bx = 48.0, by = 66.0;
        double cx = 76.0, cy = 34.0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double px = x + 0.5;
                double py = y + 0.5;
                double d =
                        Math.min(
                                segmentDistance(px, py, ax, ay, bx, by),
                                segmentDistance(px, py, bx, by, cx, cy));
                double cov = Math.clamp(stroke / 2.0 + 0.75 - d, 0.0, 1.0);
                double rim = Math.clamp(stroke / 2.0 + 3.0 - d, 0.0, 1.0);
                if (cov > 0.0) {
                    int a = (int) Math.round(255.0 * Math.max(cov, rim));
                    int lum = (int) Math.round(255.0 * (cov / Math.max(cov, rim)));
                    image.setPixel(x, y, argbToAbgr(a, lum, lum, lum));
                } else if (rim > 0.0) {
                    int a = (int) Math.round(180.0 * rim);
                    image.setPixel(x, y, argbToAbgr(a, 18, 18, 22));
                } else {
                    image.setPixel(x, y, 0);
                }
            }
        }
        return createDynamicTexture(label, image, true);
    }

    public static DynamicTexture createTriangleTexture(String label) {
        int size = 64;
        NativeImage image = new NativeImage(size, size, false);
        double ax = 32.0, ay = 8.0;
        double bx = 6.0, by = 56.0;
        double cx = 58.0, cy = 56.0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double px = x + 0.5;
                double py = y + 0.5;
                double sd = signedTriangleDistance(px, py, ax, ay, bx, by, cx, cy);
                int alpha = (int) Math.round(255.0 * Math.clamp(0.75 - sd, 0.0, 1.0));
                image.setPixel(x, y, argbToAbgr(alpha, 255, 255, 255));
            }
        }
        return createDynamicTexture(label, image, true);
    }

    public static void renderOffscreenArrow(
            GuiGraphicsExtractor g,
            Font font,
            Identifier triangleTex,
            double edgeX,
            double edgeY,
            double edgeAngleRad,
            int arrowSize,
            int color,
            String label) {
        int guiW = g.guiWidth();
        int guiH = g.guiHeight();
        double cx = guiW / 2.0;
        double cy = guiH / 2.0;
        double inwardDist = arrowSize * 0.9 + 10.0;

        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) edgeX, (float) edgeY);
        pose.rotate((float) (edgeAngleRad + HALF_PI));
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                triangleTex,
                -(arrowSize / 2),
                -(arrowSize / 2),
                0f,
                0f,
                arrowSize,
                arrowSize,
                64,
                64,
                64,
                64,
                color);
        pose.popMatrix();

        if (label != null && !label.isEmpty()) {
            int textW = font.width(label);
            double toCenterX = cx - edgeX;
            double toCenterY = cy - edgeY;
            double len = Math.hypot(toCenterX, toCenterY);
            double lx = len < 1e-6 ? edgeX : edgeX + (toCenterX / len) * inwardDist;
            double ly = len < 1e-6 ? edgeY : edgeY + (toCenterY / len) * inwardDist;
            int tx =
                    (int)
                            Math.clamp(
                                    Math.round(lx - textW / 2.0), 4, Math.max(4, guiW - textW - 4));
            int ty = (int) Math.clamp(Math.round(ly - 4), 4, Math.max(4, guiH - 10));
            g.text(font, label, tx, ty, color, true);
        }
    }

    public static int argbToAbgr(int a, int r, int g, int b) {
        return (a << 24) | (b << 16) | (g << 8) | r;
    }

    public static double segmentDistance(
            double px, double py, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double lenSq = dx * dx + dy * dy;
        double t =
                lenSq <= 1e-9
                        ? 0.0
                        : Math.clamp(((px - x1) * dx + (py - y1) * dy) / lenSq, 0.0, 1.0);
        return Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }

    public static double signedTriangleDistance(
            double px,
            double py,
            double ax,
            double ay,
            double bx,
            double by,
            double cx,
            double cy) {
        double d1 = edgeSign(px, py, ax, ay, bx, by);
        double d2 = edgeSign(px, py, bx, by, cx, cy);
        double d3 = edgeSign(px, py, cx, cy, ax, ay);
        boolean inside = (d1 <= 0 && d2 <= 0 && d3 <= 0) || (d1 >= 0 && d2 >= 0 && d3 >= 0);
        double dist =
                Math.min(
                        segmentDistance(px, py, ax, ay, bx, by),
                        Math.min(
                                segmentDistance(px, py, bx, by, cx, cy),
                                segmentDistance(px, py, cx, cy, ax, ay)));
        return inside ? -dist : dist;
    }

    private static double edgeSign(
            double px, double py, double x1, double y1, double x2, double y2) {
        return (px - x2) * (y1 - y2) - (x1 - x2) * (py - y2);
    }
}

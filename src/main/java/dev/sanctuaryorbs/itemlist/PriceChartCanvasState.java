package dev.sanctuaryorbs.itemlist;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.List;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * Batched MC 26.3 GUI geometry render state for smooth price trend lines, translucent area fills,
 * min/max bands, and volume histogram bars. Works natively on both OpenGL and Vulkan.
 */
final class PriceChartCanvasState implements GuiElementRenderState {
    record BarRect(float x0, float y0, float x1, float y1, int color) {}

    record AreaQuad(
            float x0,
            float y0Top,
            float x1,
            float y1Top,
            float yBottom,
            int topColor,
            int bottomColor) {}

    record BandQuad(
            float x0, float y0Top, float y0Bot, float x1, float y1Top, float y1Bot, int color) {}

    record LineSeg(float x0, float y0, float x1, float y1, float halfWidth, int color) {}

    private final Matrix3x2fc pose;
    private final ScreenRectangle scissorArea;
    private final ScreenRectangle bounds;
    private final List<BarRect> bars;
    private final List<BandQuad> bands;
    private final List<AreaQuad> areas;
    private final List<LineSeg> lines;

    PriceChartCanvasState(
            Matrix3x2fc pose,
            int x0,
            int y0,
            int x1,
            int y1,
            ScreenRectangle scissorArea,
            List<BarRect> bars,
            List<BandQuad> bands,
            List<AreaQuad> areas,
            List<LineSeg> lines) {
        this.pose = new Matrix3x2f(pose);
        this.scissorArea = scissorArea;
        var rect =
                new ScreenRectangle(x0, y0, Math.max(0, x1 - x0), Math.max(0, y1 - y0))
                        .transformMaxBounds(this.pose);
        this.bounds = scissorArea != null ? scissorArea.intersection(rect) : rect;
        this.bars = List.copyOf(bars);
        this.bands = List.copyOf(bands);
        this.areas = List.copyOf(areas);
        this.lines = List.copyOf(lines);
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    public ScreenRectangle scissorArea() {
        return scissorArea;
    }

    @Override
    public ScreenRectangle bounds() {
        return bounds;
    }

    @Override
    public void buildVertices(VertexConsumer vc) {
        // Same screen-space vertex winding as ColoredRectangleRenderState: TL -> BL -> BR -> TR
        for (var b : bars) {
            vc.addVertexWith2DPose(pose, b.x0, b.y0).setColor(b.color);
            vc.addVertexWith2DPose(pose, b.x0, b.y1).setColor(b.color);
            vc.addVertexWith2DPose(pose, b.x1, b.y1).setColor(b.color);
            vc.addVertexWith2DPose(pose, b.x1, b.y0).setColor(b.color);
        }
        for (var q : bands) {
            vc.addVertexWith2DPose(pose, q.x0, q.y0Top).setColor(q.color);
            vc.addVertexWith2DPose(pose, q.x0, q.y0Bot).setColor(q.color);
            vc.addVertexWith2DPose(pose, q.x1, q.y1Bot).setColor(q.color);
            vc.addVertexWith2DPose(pose, q.x1, q.y1Top).setColor(q.color);
        }
        for (var a : areas) {
            vc.addVertexWith2DPose(pose, a.x0, a.y0Top).setColor(a.topColor);
            vc.addVertexWith2DPose(pose, a.x0, a.yBottom).setColor(a.bottomColor);
            vc.addVertexWith2DPose(pose, a.x1, a.yBottom).setColor(a.bottomColor);
            vc.addVertexWith2DPose(pose, a.x1, a.y1Top).setColor(a.topColor);
        }
        for (var s : lines) {
            float dx = s.x1 - s.x0;
            float dy = s.y1 - s.y0;
            float len = (float) Math.hypot(dx, dy);
            if (len < 1e-4f) continue;
            float nx = -dy / len * s.halfWidth;
            float ny = dx / len * s.halfWidth;
            vc.addVertexWith2DPose(pose, s.x0 - nx, s.y0 - ny).setColor(s.color);
            vc.addVertexWith2DPose(pose, s.x0 + nx, s.y0 + ny).setColor(s.color);
            vc.addVertexWith2DPose(pose, s.x1 + nx, s.y1 + ny).setColor(s.color);
            vc.addVertexWith2DPose(pose, s.x1 - nx, s.y1 - ny).setColor(s.color);
        }
    }
}

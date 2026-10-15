package dev.sanctuaryorbs;

import java.util.Optional;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;

/** Noamm-style line boxes and camera-origin tracers, batched with native 26.1.2 pipelines. */
public final class EspRenderer {
    private static RenderType occluded,throughWalls;
    public static void init() {
        occluded=type("esp_depth",true);
// #if CHEAT
throughWalls=type("esp_through_walls",false);
// #endif

        LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN.register(EspRenderer::render);
    }
    static RenderType type(String name,boolean depth) {
        var pipeline=RenderPipelines.register(RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
            .withLocation(OrbHudClient.id("pipeline/"+name))
            .withDepthStencilState(depth?Optional.of(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL,false)):Optional.empty()).build());
        return RenderType.create(name,RenderSetup.builder(pipeline).createRenderSetup());
    }
    private static void render(LevelRenderContext ctx) {
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||mc.options.hideGui||!OrbHudClient.config.esp.enabled||CustomEsp.targets().isEmpty())return;
        var camera=ctx.levelState().cameraRenderState;
        if(!camera.initialized)return;
        var type=BuildEdition.espDepth(OrbHudClient.config.esp.depthCheck)?occluded:throughWalls;
        var vertices=ctx.bufferSource().getBuffer(type);
        var pose=ctx.poseStack().last();
        float partial=mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 tracerStart=Vec3.directionFromRotation(camera.xRot,camera.yRot);
        for(var target:CustomEsp.targets()) {
            var entity=target.entity();
            if(!entity.isAlive()||entity.level()!=mc.level)continue;
            var offset=entity.getPosition(partial).subtract(entity.position()).subtract(camera.pos);
            var box=entity.getBoundingBox().inflate(.05).move(offset);
            var style=target.style();
            EspGeometry.Lines lines=(x0,y0,z0,x1,y1,z1)->line(vertices,pose,x0,y0,z0,x1,y1,z1,style);
            EspGeometry.box(lines,box.minX,box.minY,box.minZ,box.maxX,box.maxY,box.maxZ);
            if(style.tracer()) {
                var end=box.getCenter();
                lines.line(tracerStart.x,tracerStart.y,tracerStart.z,end.x,end.y,end.z);
            }
        }
        // Flush only our own type; all rules share a batch even with different widths/colors.
        ctx.bufferSource().endBatch(type);
    }
    static void line(VertexConsumer vertices,PoseStack.Pose pose,double x0,double y0,double z0,
                             double x1,double y1,double z1,EspMatcher.Style style) {
        double dx=x1-x0,dy=y1-y0,dz=z1-z0,length=Math.sqrt(dx*dx+dy*dy+dz*dz);
        if(length<1e-6)return;
        float nx=(float)(dx/length),ny=(float)(dy/length),nz=(float)(dz/length);
        vertices.addVertex(pose,(float)x0,(float)y0,(float)z0).setColor(style.color()).setNormal(pose,nx,ny,nz).setLineWidth(style.width());
        vertices.addVertex(pose,(float)x1,(float)y1,(float)z1).setColor(style.color()).setNormal(pose,nx,ny,nz).setLineWidth(style.width());
    }
}

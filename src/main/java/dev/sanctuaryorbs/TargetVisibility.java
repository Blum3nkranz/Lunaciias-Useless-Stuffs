package dev.sanctuaryorbs;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Legit discovery requires an on-screen, unobstructed sample of the target. */
final class TargetVisibility {
    static boolean visible(Minecraft mc,Entity stand){
        if(mc.level==null||mc.player==null||mc.gui.screen()!=null||mc.gui.overlay()!=null||stand.level()!=mc.level||!stand.isAlive())return false;
        var camera=mc.gameRenderer.mainCamera();
        if(!camera.isInitialized()||camera.entity()==null||camera.entity().level()!=mc.level)return false;
        var frustum=camera.getCullFrustum();
        var box=stand.getBoundingBox();
        if(frustum==null||!frustum.isVisible(box))return false;
        var center=box.getCenter();
        // Head and torso centers. Test the same point against both the actual camera
        // frustum and block shapes: an in-view point behind a wall is not a discovery.
        for(double height:new double[]{.85,.6,.35}){
            var sample=new Vec3(center.x,box.minY+box.getYsize()*height,center.z);
            if(frustum.pointInFrustum(sample.x,sample.y,sample.z)&&
                mc.level.clip(new ClipContext(camera.position(),sample,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,mc.player)).getType()==HitResult.Type.MISS)return true;
        }
        return false;
    }
    static boolean visiblePos(Minecraft mc,Vec3 sample){
        if(mc.level==null||mc.player==null||mc.gui.screen()!=null||mc.gui.overlay()!=null)return false;
        var camera=mc.gameRenderer.mainCamera();
        if(!camera.isInitialized()||camera.entity()==null||camera.entity().level()!=mc.level)return false;
        var frustum=camera.getCullFrustum();
        if(frustum==null||!frustum.pointInFrustum(sample.x,sample.y,sample.z))return false;
        return mc.level.clip(new ClipContext(camera.position(),sample,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,mc.player)).getType()==HitResult.Type.MISS;
    }
    private TargetVisibility(){}
}

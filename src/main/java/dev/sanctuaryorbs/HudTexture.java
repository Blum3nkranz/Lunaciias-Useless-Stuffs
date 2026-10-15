package dev.sanctuaryorbs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

/** One cached atlas, three independently placed crops; movement and opacity never rebake pixels. */
public final class HudTexture {
    private static final Identifier ID=OrbHudClient.id("dynamic/hud");
    private final HudFrameCache cache=new HudFrameCache();
    private DynamicTexture texture;
    public void render(GuiGraphicsExtractor g,long now,double scale,boolean numbers,boolean animate,double xp,HudPainter.Fills fills,HudStyle style,HudOptions options){
        prepare(now,scale,numbers,animate,xp,fills,style,options);
        g.blit(RenderPipelines.GUI_TEXTURED,ID,g.guiWidth()/2-HudFrameCache.WIDTH/2,g.guiHeight()-HudFrameCache.HEIGHT,
            0,0,HudFrameCache.WIDTH,HudFrameCache.HEIGHT,
            HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT,HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT);
    }
    public void render(GuiGraphicsExtractor g,long now,boolean numbers,boolean animate,double xp,HudPainter.Fills fills,HudStyle style,HudOptions options,HudLayout layout,double opacity){
        double scale=layout.orbScale();
        var visible=opacity<=0?new HudOptions(false,false,options.overflow(),options.vitality(),options.experience(),options.experienceColor(),options.colors(),options.frame(),options.layout()):options;
        if(!visible.life()&&!visible.mana()&&!visible.experience())return;
        prepare(now,scale,numbers,animate,xp,fills,style,visible);
        double offset=HudPainter.orbOffset(scale,options),sourceCy=HudFrameCache.HEIGHT-HudPainter.bottomInset(style)*scale;
        for(var component:new HudComponent[]{HudComponent.HEALTH,HudComponent.MANA})if(layout.enabled(component)){
            double cx=HudFrameCache.WIDTH/2d+(component==HudComponent.HEALTH?-offset:offset);
            int x=(int)Math.floor(cx-42*scale),y=(int)Math.floor(sourceCy-42*scale);
            int w=(int)Math.ceil(cx+42*scale)-x,h=HudFrameCache.HEIGHT-y;
            var r=layout.bounds(component);double pad=component==HudComponent.HEALTH?layout.defensePadding():0;
            crop(g,x,y,w,h,r.x()+42*scale-cx,r.y()+pad+42*scale-sourceCy,(int)Math.round(Math.clamp(opacity,0,1)*255)<<24|0xffffff);
        }
        if(layout.enabled(HudComponent.EXPERIENCE)){
            int x=HudFrameCache.WIDTH/2-94,y=HudFrameCache.HEIGHT-32;var r=layout.bounds(HudComponent.EXPERIENCE);
            crop(g,x,y,188,11,r.x()-x,r.y()-y,0xffffffff);
        }
    }
    private static void crop(GuiGraphicsExtractor g,int x,int y,int width,int height,double dx,double dy,int color){
        if((color>>>24)==0)return;
        g.pose().pushMatrix();g.pose().translate((float)dx,(float)dy);
        g.blit(RenderPipelines.GUI_TEXTURED,ID,x,y,(float)x,(float)y,width,height,HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT,color);
        g.pose().popMatrix();
    }
    private void prepare(long now,double scale,boolean numbers,boolean animate,double xp,HudPainter.Fills fills,HudStyle style,HudOptions options){
        if(texture==null){
            texture=new DynamicTexture("Lunaciia's Useless Stuffs HUD",HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT,true);
            Minecraft.getInstance().getTextureManager().register(ID,texture);
            cache.invalidate();
        }
        if(cache.update(now,scale,numbers,animate,xp,fills,style,options)){
            // One bulk copy, no per-pixel native calls and no per-frame NativeImage allocation.
            int[] pixels=cache.raster.pixelsABGR();
            MemoryUtil.memIntBuffer(texture.getPixels().getPointer(),pixels.length).put(pixels);
            texture.upload();
        }
    }
    public void close(){
        if(texture!=null){Minecraft.getInstance().getTextureManager().release(ID);texture=null;}
        cache.invalidate();
    }
}

package dev.sanctuaryorbs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

/** The entire HUD artwork is a single textured quad; numeric text stays native and crisp. */
public final class HudTexture {
    private static final Identifier ID=OrbHudClient.id("dynamic/hud");
    private final HudFrameCache cache=new HudFrameCache();
    private DynamicTexture texture;
    public void render(GuiGraphicsExtractor g,long now,double scale,boolean numbers,boolean animate,double xp,HudPainter.Fills fills,HudStyle style,HudOptions options){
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
        g.blit(RenderPipelines.GUI_TEXTURED,ID,g.guiWidth()/2-HudFrameCache.WIDTH/2,g.guiHeight()-HudFrameCache.HEIGHT,
            0,0,HudFrameCache.WIDTH,HudFrameCache.HEIGHT,
            HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT,HudFrameCache.TEXTURE_WIDTH,HudFrameCache.TEXTURE_HEIGHT);
    }
    public void close(){
        if(texture!=null){Minecraft.getInstance().getTextureManager().release(ID);texture=null;}
        cache.invalidate();
    }
}

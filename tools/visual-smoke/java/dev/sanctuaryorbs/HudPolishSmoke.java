package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.hud.OrbRenderer;
import dev.sanctuaryorbs.ui.GuiItemOpacity;
import dev.sanctuaryorbs.ui.UiOpacity;

/** Tests actual native model compositing, including alpha after extraction scopes have ended. */
final class HudPolishSmoke {
    private final VisualSmoke s;
    private final Map<Double,int[]> samples=new HashMap<>();
    private final Map<Double,int[]> oversizedSamples=new HashMap<>();
    private net.minecraft.client.renderer.item.TrackingItemStackRenderState oversized;
    private int[] rimBefore;
    private HudPolishSmoke(VisualSmoke smoke){s=smoke;}
    static void enqueue(VisualSmoke s){new HudPolishSmoke(s).enqueue();}
    private void enqueue(){
        s.steps.add(()->{
            var c=OrbHudClient.config;c.inventoryHud.enabled=c.inventoryHud.equipment=c.inventoryHud.replaceHotbar=true;
            c.inventoryHud.inventoryOverallOpacity=.5;var state=extractInventory();int[] half={0},opaque={0};
            state.forEachItem(item->{int tint=((GuiItemOpacity)(Object)item).lus$itemTint();if(tint==0x80808080)half[0]++;else if(tint==-1)opaque[0]++;});
            s.check(half[0]>=31&&opaque[0]==9,"overall opacity captured per inventory/armor item; hotbar unaffected");
            c.inventoryHud.inventoryOverallOpacity=0;int[] hidden={0};extractInventory().forEachItem(item->hidden[0]++);
            s.check(hidden[0]==9,"zero overall opacity skips inventory and gear models only");
            s.check(UiOpacity.itemTint()==-1,"opacity scope restored before unrelated HUDs");
            c.inventoryHud.equipment=c.inventoryHud.replaceHotbar=false;c.inventoryHud.inventoryOpacity=0;c.inventoryHud.inventoryScale=1;
            c.hudPositions.resetAll();prepareOversized();s.mc.gui.setScreen(new OpacityScreen());
        });
        for(double alpha:new double[]{1,.5,0}){
            s.steps.add(()->OrbHudClient.config.inventoryHud.inventoryOverallOpacity=alpha);
            s.steps.add(()->capture(alpha));
            s.waitUntil(()->samples.containsKey(alpha));
        }
        s.steps.add(()->{
            checkBlend(samples,"native item atlas");checkBlend(oversizedSamples,"oversized model PIP");
            var c=OrbHudClient.config;c.inventoryHud.inventoryOpacity=.6;c.inventoryHud.inventoryOverallOpacity=1;c.inventoryHud.equipment=true;c.inventoryHud.replaceHotbar=true;
            c.animate=false;c.orbBorderWidth=5;s.mc.gui.setScreen(new ThemeScreen());
        });
        s.steps.add(()->{rimBefore=texturePixels();s.shot("hud-themed-xp-flow-before");});
        s.steps.add(()->{
            var after=texturePixels();int rim=0,liquid=0;
            for(int y=45;y<128;y++)for(int x=103;x<187;x++){
                double r2=Math.pow(x+.5-145,2)+Math.pow(y+.5-87,2);
                if(rimBefore[y*640+x]!=after[y*640+x]){if(r2>=37*37&&r2<42*42)rim++;else if(r2<37*37)liquid++;}
            }
            s.check(rim>40&&liquid==0,"native uploaded texture flows along rim with liquid animation disabled");
            s.shot("hud-themed-xp-flow-after");s.mc.gui.setScreen(null);
        });
    }
    private void checkBlend(Map<Double,int[]> data,String label){
            var full=data.get(1d);var half=data.get(.5);var empty=data.get(0d);int visible=0,matched=0;
            for(int i=0;i<full.length;i++){
                int difference=0,error=0;
                for(int shift=0;shift<24;shift+=8){int a=full[i]>>>shift&255,b=empty[i]>>>shift&255,h=half[i]>>>shift&255;difference+=Math.abs(a-b);error+=Math.abs(h-(a+b)/2);}
                if(difference>90){visible++;if(error<=9)matched++;}
            }
            s.check(visible>50&&matched>visible*.9,"GPU "+label+" pixels actually blend at 50 percent ("+matched+"/"+visible+")");
    }
    private void prepareOversized()throws Exception{
        var state=new GuiRenderState();var g=new GuiGraphicsExtractor(s.mc,state,0,0);
        g.item(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND),200,80);
        state.forEachItem(item->oversized=item.itemStackRenderState());
        // Test-only enlarged native model follows the same PIP path as an oversized resource-pack model.
        var type=net.minecraft.client.renderer.item.ItemStackRenderState.class;
        var layers=type.getDeclaredField("layers");layers.setAccessible(true);
        for(var layer:(net.minecraft.client.renderer.item.ItemStackRenderState.LayerRenderState[])layers.get(oversized))layer.setLocalTransform(new org.joml.Matrix4f().scaling(2));
        var bounds=type.getDeclaredField("cachedModelBoundingBox");bounds.setAccessible(true);bounds.set(oversized,null);
        oversized.setOversizedInGui(true);oversized.appendModelIdentityElement("LUS oversized opacity fixture");
        var item=new net.minecraft.client.renderer.state.gui.GuiItemRenderState(new org.joml.Matrix3x2f(),oversized,200,80,null);
        s.check(item.oversizedItemBounds()!=null,"native enlarged model routes through oversized renderer");
    }
    private GuiRenderState extractInventory(){var state=new GuiRenderState();InventoryHudRenderer.render(new GuiGraphicsExtractor(s.mc,state,0,0),true);return state;}
    private void capture(double alpha){
        Screenshot.takeScreenshot(s.mc.gameRenderer.mainRenderTarget(),image->{try(image){
            var r=HudLayout.resolve(OrbHudClient.config,s.mc.getWindow().getGuiScaledWidth(),s.mc.getWindow().getGuiScaledHeight()).bounds(HudComponent.INVENTORY);
            double scale=(double)image.getWidth()/s.mc.getWindow().getGuiScaledWidth();
            int x=(int)Math.round((r.x()+3)*scale),y=(int)Math.round((r.y()+3)*scale),size=(int)Math.round(16*scale);int[] pixels=new int[size*size];
            for(int row=0;row<size;row++)for(int col=0;col<size;col++)pixels[row*size+col]=image.getPixel(x+col,y+row);
            int large=(int)Math.round(48*scale);int[] oversizedPixels=new int[large*large];
            for(int row=0;row<large;row++)for(int col=0;col<large;col++)oversizedPixels[row*large+col]=image.getPixel((int)Math.round(184*scale)+col,(int)Math.round(64*scale)+row);
            image.writeToFile(s.out.resolve("hud-overall-opacity-"+alpha+".png"));oversizedSamples.put(alpha,oversizedPixels);samples.put(alpha,pixels);
        }catch(Exception e){throw new RuntimeException(e);}});
    }
    private int[] texturePixels()throws Exception{
        var atlas=VisualSmoke.staticField(OrbRenderer.class,"TEXTURE");var texture=(DynamicTexture)VisualSmoke.field(atlas,"texture");var image=texture.getPixels();
        int[] pixels=new int[640*128];for(int y=0;y<128;y++)for(int x=0;x<640;x++)pixels[y*640+x]=image.getPixel(x,y);return pixels;
    }
    private final class OpacityScreen extends Screen {
        OpacityScreen(){super(Component.literal("HUD alpha GPU fixture"));}
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
            g.fill(0,0,g.guiWidth(),g.guiHeight(),0xff182230);InventoryHudRenderer.render(g,true);
            double opacity=OrbHudClient.config.inventoryHud.inventoryOverallOpacity;
            if(opacity>0){double old=UiOpacity.multiply(opacity);try{
                g.guiRenderState.addItem(new net.minecraft.client.renderer.state.gui.GuiItemRenderState(new org.joml.Matrix3x2f(g.pose()),oversized,200,80,null));
            }finally{UiOpacity.restore(old);}}
        }
    }
    private static final class ThemeScreen extends Screen {
        ThemeScreen(){super(Component.literal("HUD theme GPU fixture"));}
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){g.fill(0,0,g.guiWidth(),g.guiHeight(),0xff182230);OrbRenderer.render(g,true);InventoryHudRenderer.render(g,true);}
    }
}

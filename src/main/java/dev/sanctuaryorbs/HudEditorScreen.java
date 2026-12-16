package dev.sanctuaryorbs;

import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** In-world placement editor. Interaction inspired by NoammAddons; multi-selection is LUS-owned. */
public final class HudEditorScreen extends Screen {
    private final Screen parent;
    private final HudSelection selection=new HudSelection();
    private HudLayout dragStart;
    private double pressX,pressY,mouseX,mouseY;
    private boolean dragging,marquee,append;
    private Set<HudComponent> original=Set.of();
    public HudEditorScreen(Screen parent){super(UiText.of("hud.editor.title"));this.parent=parent;}
    @Override protected void init(){
        UiTheme.apply();
        int y=30+FontSizing.extraHeight(),x=Math.max(4,(width-276)/2);
        button("hud.editor.reset",x,y,102,()->{for(var c:selection.selected())OrbHudClient.config.hudPositions.reset(c);});
        button("hud.editor.reset_all",x+106,y,102,()->OrbHudClient.config.hudPositions.resetAll());
        button("hud.editor.done",x+212,y,62,this::onClose);
    }
    private UiTheme.FlatButton button(String key,int x,int y,int w,Runnable action){var b=new UiTheme.FlatButton(UiText.of(key),action);b.setRectangle(w,20,x,y);return addRenderableWidget(b);}
    private HudLayout layout(){return InventoryHudRenderer.layout(OrbHudClient.config,width,height);}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
        mouseX=mx;mouseY=my;UiTheme.apply();
        g.fill(0,0,width,height,0x5510151d);
        OrbRenderer.render(g,true);InventoryHudRenderer.render(g,true);NotificationHud.renderEditor(g);InventorySearch.renderEditor(g);
        var layout=layout();
        for(var component:HudComponent.values())if(layout.enabled(component)){
            var r=layout.hitBounds(component);boolean selected=selection.selected().contains(component),hover=r.contains(mx,my);
            int color=selected?UiTheme.ACCENT:hover?UiTheme.TEXT:0x889ba4b4;
            outline(g,r,color);
            if(selected||hover){
                String label=UiText.of(component.key()).getString()+" ("+(int)Math.round(r.x())+", "+(int)Math.round(r.y())+")";
                int labelX=(int)Math.clamp(r.x()+3,2,Math.max(2,width-font.width(label)-2));
                int labelY=(int)(r.y()<64?r.bottom()+2:r.y()-FontSizing.height(10));
                g.text(font,label,labelX,Math.min(height-FontSizing.height(10),labelY),color,true);
            }
        }
        if(marquee){var r=HudLayout.Rect.between(pressX,pressY,mx,my);g.fill((int)r.x(),(int)r.y(),(int)r.right(),(int)r.bottom(),0x303d9de5);outline(g,r,UiTheme.ACCENT);}
        g.text(font,getTitle(),Math.max(4,(width-font.width(getTitle()))/2),4,UiTheme.TEXT,true);
        var hint=UiText.of("hud.editor.hint");double fit=Math.min(1,(width-8d)/Math.max(1,font.width(hint)));
        g.pose().pushMatrix();g.pose().translate((float)(width-font.width(hint)*fit)/2,16);g.pose().scale((float)fit);g.text(font,hint,0,0,UiTheme.TEXT,true);g.pose().popMatrix();
        super.extractRenderState(g,mx,my,delta);
        InventoryHudRenderer.renderEditorTooltip(g,mx,my);
    }
    private static void outline(GuiGraphicsExtractor g,HudLayout.Rect r,int color){int x=(int)Math.floor(r.x()),y=(int)Math.floor(r.y()),right=(int)Math.ceil(r.right()),bottom=(int)Math.ceil(r.bottom());g.fill(x,y,right,y+1,color);g.fill(x,bottom-1,right,bottom,color);g.fill(x,y,x+1,bottom,color);g.fill(right-1,y,right,bottom,color);}
    private HudComponent hit(HudLayout layout,double x,double y){var values=HudComponent.values();for(int i=values.length-1;i>=0;i--){var c=values[i];if(layout.enabled(c)&&layout.hitBounds(c).contains(x,y))return c;}return null;}
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){
        if(super.mouseClicked(e,doubleClick))return true;
        if(e.button()!=com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT)return false;
        dragStart=layout();pressX=mouseX=e.x();pressY=mouseY=e.y();append=e.hasControlDown();original=Set.copyOf(selection.selected());
        var component=hit(dragStart,e.x(),e.y());
        selection.click(component,append);marquee=component==null;dragging=component!=null&&selection.selected().contains(component);
        setFocused(null);return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
        if(e.button()!=com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT||dragStart==null)return super.mouseDragged(e,dx,dy);
        mouseX=e.x();mouseY=e.y();
        if(dragging)selection.move(OrbHudClient.config.hudPositions,dragStart,e.x()-pressX,e.y()-pressY,width,height);
        else if(marquee)selection.marquee(dragStart,HudLayout.Rect.between(pressX,pressY,e.x(),e.y()),append,original);
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e){boolean active=dragStart!=null;dragging=marquee=false;dragStart=null;return super.mouseReleased(e)||active;}
    @Override public boolean keyPressed(KeyEvent e){
        if(e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE){onClose();return true;}
        int dx=e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_LEFT?-1:e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT?1:0,dy=e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_UP?-1:e.key()==com.mojang.blaze3d.platform.InputConstants.KEY_DOWN?1:0;
        if(dx!=0||dy!=0){int step=e.hasShiftDown()?10:1;selection.move(OrbHudClient.config.hudPositions,layout(),dx*step,dy*step,width,height);return true;}
        return super.keyPressed(e);
    }
    @Override public void onClose(){OrbHudClient.config.save();minecraft.gui.setScreen(parent);}
    @Override public void removed(){OrbHudClient.config.save();}
    @Override public boolean isPauseScreen(){return false;}
}

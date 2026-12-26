package dev.sanctuaryorbs;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector2f;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.hud.OrbRenderer;

/** Calls the real vanilla label extractors with the shipped mixin enabled. */
final class HudMessagesSmoke {
    private final VisualSmoke s;
    private Method item,action;
    private ItemStack tool;
    private static final String ITEM="LUS Item Name",ACTION="LUS Actionbar";
    private HudMessagesSmoke(VisualSmoke s){this.s=s;}
    static void enqueue(VisualSmoke s){new HudMessagesSmoke(s).enqueue();}
    private void enqueue(){
        s.steps.add(()->{
            tool=new ItemStack(Items.DIAMOND_SWORD);tool.set(DataComponents.CUSTOM_NAME,Component.literal(ITEM).withStyle(ChatFormatting.AQUA));
            item=Hud.class.getDeclaredMethod("extractSelectedItemName",GuiGraphicsExtractor.class);item.setAccessible(true);
            action=Hud.class.getDeclaredMethod("extractOverlayMessage",GuiGraphicsExtractor.class,DeltaTracker.class);action.setAccessible(true);
            OrbHudClient.config=new OrbConfig();OrbHudClient.config.experienceBar=false;OrbHudClient.preview=true;s.mc.options.guiScale().set(2);s.mc.resizeGui();
            s.mc.gui.setScreen(new Preview());
            var original=extract();
            s.check(original.get(ITEM)==nativeItemY()&&original.get(ACTION)==height()-72,"native item and actionbar baseline unchanged without center rows: "+original);
        });
        for(double scale:new double[]{.5,1,2}){
            s.steps.add(()->{
                var c=OrbHudClient.config;c.experienceBar=true;c.inventoryHud.enabled=c.inventoryHud.equipment=c.inventoryHud.replaceHotbar=true;
                c.inventoryHud.inventoryScale=c.inventoryHud.hotbarScale=scale;
                var positions=extract();var layout=HudLayout.resolve(c,width(),height());
                s.check(positions.get(ITEM)+15<=layout.bounds(HudComponent.EXPERIENCE).y(),"native item text clears top XP row at size "+scale);
                s.check(positions.get(ACTION)+13<=positions.get(ITEM),"native actionbar clears item text at size "+scale);
            });
            s.steps.add(()->s.shot("hud-native-messages-scale-"+scale));
        }
        s.steps.add(()->{
            var c=OrbHudClient.config;c.inventoryHud.inventoryScale=c.inventoryHud.hotbarScale=1;
            c.hudPositions.place(HudComponent.EXPERIENCE,new HudLayout.Rect(width()/2d-94,120,188,11),width(),height());
            var p=extract();s.check(p.get(ITEM)==105&&p.get(ACTION)==92,"native messages track independently moved centered XP row");
            c.hudPositions.resetAll();c.enabled=false;p=extract();
            s.check(p.get(ITEM)==nativeItemY()&&p.get(ACTION)==height()-72,"disabling Better Health Bar restores both vanilla label positions");
            c.enabled=true;OrbHudClient.preview=false;p=extract();
            s.check(p.get(ITEM)==nativeItemY()&&p.get(ACTION)==height()-72,"inactive HUD does not move labels in other game environments");
            c.inventoryHud.enabled=c.inventoryHud.equipment=c.inventoryHud.replaceHotbar=true;OrbHudClient.preview=true;s.mc.gui.setScreen(new Preview());
        });
        s.steps.add(()->{s.shot("hud-native-messages-final");OrbHudClient.preview=false;s.mc.gui.setScreen(null);});
    }
    private void seed()throws Exception{
        set("lastToolHighlight",tool);set("toolHighlightTimer",100);
        set("overlayMessageString",Component.literal(ACTION).withStyle(ChatFormatting.GREEN));set("overlayMessageTime",100);
    }
    private void set(String name,Object value)throws Exception{var f=Hud.class.getDeclaredField(name);f.setAccessible(true);f.set(s.mc.gui.hud,value);}
    private void draw(GuiGraphicsExtractor g)throws Exception{seed();item.invoke(s.mc.gui.hud,g);action.invoke(s.mc.gui.hud,g,s.mc.getDeltaTracker());}
    private Map<String,Integer> extract()throws Exception{
        var state=new GuiRenderState();var g=new GuiGraphicsExtractor(s.mc,state,0,0);draw(g);var result=new HashMap<String,Integer>();
        state.forEachText(t->{try{var text=new StringBuilder();VisualSmoke.visitText((net.minecraft.util.FormattedCharSequence)VisualSmoke.field(t,"text"),(index,style,cp)->{text.appendCodePoint(cp);return true;});
            Vector2f position=t.pose.transformPosition((int)VisualSmoke.field(t,"x"),(int)VisualSmoke.field(t,"y"),new Vector2f());result.put(text.toString(),Math.round(position.y));}catch(Exception e){throw new RuntimeException(e);}});
        s.check(result.containsKey(ITEM)&&result.containsKey(ACTION),"both vanilla text payloads survive layout adjustment");return result;
    }
    private int width(){return s.mc.getWindow().getGuiScaledWidth();}
    private int height(){return s.mc.getWindow().getGuiScaledHeight();}
    private int nativeItemY(){return height()-59+(s.mc.gameMode.canHurtPlayer()?0:14);}
    private final class Preview extends Screen{
        Preview(){super(Component.literal("HUD message layout fixture"));}
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
            g.fill(0,0,g.guiWidth(),g.guiHeight(),0xff182230);
            if(OrbHudClient.config.enabled){OrbRenderer.render(g,true);InventoryHudRenderer.render(g,true);}
            try{draw(g);}catch(Exception e){throw new RuntimeException(e);}
        }
    }
}

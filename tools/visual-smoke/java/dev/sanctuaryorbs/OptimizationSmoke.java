package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.fishing.FishingHelper;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.ui.ClickGuiConfig;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.UiLanguage;

final class OptimizationSmoke {
    static void enqueue(VisualSmoke s){
        s.steps.add(()->{
            s.check(s.mc.hasSingleplayerServer(),"optimization fixtures stay offline");
            var c=OrbHudClient.config;c.fishing.enabled=c.fishing.hotspots=true;FishingHelper.reset();
            var p=s.mc.player.position();
            var hot=new ArmorStand(s.mc.level,p.x+3,p.y,p.z);hot.setId(-29701);hot.setCustomName(Component.literal("§dHOTSPOT"));s.mc.level.addEntity(hot);
            var mob=new ArmorStand(s.mc.level,p.x+4,p.y,p.z);mob.setId(-29702);mob.setCustomName(Component.literal("[Lv100] Jumper 1/2M❤"));s.mc.level.addEntity(mob);
            FishingHelper.tick();s.check(FishingHelper.waypoints().size()==1&&FishingHelper.waypoints().getFirst().label().equals("HOTSPOT"),"fishing renders only HOTSPOT, not creature labels");
            for(int i=0;i<20;i++)FishingHelper.tick();
            s.check(FishingHelper.waypoints().size()==1,"HOTSPOT scans do not duplicate markers");
            s.mc.level.removeEntity(-29701,Entity.RemovalReason.DISCARDED);for(int i=0;i<5;i++)FishingHelper.tick();
            s.check(FishingHelper.waypoints().isEmpty(),"removed HOTSPOT disappears on next scan");
            s.mc.level.removeEntity(-29702,Entity.RemovalReason.DISCARDED);c.fishing.enabled=false;FishingHelper.reset();
        });
        for(var style:ClickGuiConfig.Style.values()){
            for(String key:List.of("hud.opacity","clickgui.opacity","scoreboard.enabled")){
                String section=key.startsWith("hud")?"hud":key.startsWith("scoreboard")?"scoreboard":"clickgui";
                s.steps.add(()->{OrbHudClient.config.clickGui.style=style;s.mc.gui.setScreen(new LusScreen(section,null,false,key));});
                s.steps.add(()->{
                    var cfg=OrbHudClient.config.esp;cfg.enabled=true;if(cfg.rules.isEmpty()){var r=new EspConfig.Rule();r.nameContains="Fixture";cfg.rules.add(r);}
                    CustomEsp.invalidate();CustomEsp.tick();var matcher=VisualSmoke.staticField(CustomEsp.class,"matcher");
                    var widget=widget(s,key);change(widget);
                    s.check(VisualSmoke.staticField(CustomEsp.class,"matcher")==matcher,"unrelated "+key+" retains ESP matcher in "+style);
                });
            }
            s.steps.add(()->s.mc.gui.setScreen(new LusScreen("esp",OrbHudClient.config.esp.rules.getFirst(),false,"esp.width")));
            s.steps.add(()->{CustomEsp.tick();change(widget(s,"esp.width"));s.check(VisualSmoke.staticField(CustomEsp.class,"matcher")==null,"ESP thickness invalidates its own cached style in "+style);});
            for(var language:List.of(UiLanguage.ZH_CN,UiLanguage.EN_US)){
                s.steps.add(()->{OrbHudClient.config.language=language;s.mc.gui.setScreen(new LusScreen("fishing",null,false,""));});
                s.steps.add(()->{
                    var keys=new HashSet<String>();for(Object row:rows(s).children())keys.add((String)VisualSmoke.field(row,"key"));
                    s.check(keys.contains("fishing.hotspots")&&keys.contains("fishing.hotspot_color")&&keys.contains("fishing.auto")==BuildEdition.CHEAT&&!keys.contains("fishing.big_alerts"),"HOTSPOT-only controls "+style+" "+language);
                    s.shot("hotspot-only-"+style+"-"+language);
                });
            }
        }
        s.steps.add(()->{
            OrbHudClient.config.esp.enabled=false;CustomEsp.reset();NotificationHud.clear();NotificationHud.message("A stable notification with several words to wrap across multiple lines.");
            long now=System.nanoTime()+200_000_000L;
            var cache=VisualSmoke.staticField(NotificationHud.class,"layouts");
            render(s,now);var entries=(Map<?,?>)VisualSmoke.field(cache,"entries");Object first=entries.values().iterator().next();
            for(int i=1;i<60;i++)render(s,now+i*1_000_000L);
            s.check(first==entries.values().iterator().next(),"native notification retains measured text during animation");
            FontSizing.invalidate();render(s,now+70_000_000L);
            s.check(first!=entries.values().iterator().next(),"font reload invalidates native notification layout");
            NotificationHud.clear();s.mc.gui.setScreen(null);
        });
    }
    static void render(VisualSmoke s,long now){NotificationHud.render(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),now);}
    static AbstractSelectionList<?> rows(VisualSmoke s)throws Exception{
        Object rows=VisualSmoke.field(s.mc.gui.screen(),"rows");
        if((boolean)VisualSmoke.field(s.mc.gui.screen(),"dropdownLayout"))rows=VisualSmoke.field(((List<?>)VisualSmoke.field(s.mc.gui.screen(),"windows")).getFirst(),"list");
        return (AbstractSelectionList<?>)rows;
    }
    static AbstractWidget widget(VisualSmoke s,String key)throws Exception{
        for(Object row:rows(s).children())if(key.equals(VisualSmoke.field(row,"key")))return (AbstractWidget)((List<?>)VisualSmoke.field(row,"widgets")).getFirst();
        throw new AssertionError("Missing control "+key);
    }
    static void change(AbstractWidget widget)throws Exception{
        if(widget instanceof AbstractSliderButton slider){var method=AbstractSliderButton.class.getDeclaredMethod("setValue",double.class);method.setAccessible(true);method.invoke(slider,.12);method.invoke(slider,.31);}
        else widget.onClick(new net.minecraft.client.input.MouseButtonEvent(widget.getX()+2,widget.getY()+2,new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0)),false);
    }
}

package dev.sanctuaryorbs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class OrbRenderer {
    private static HudPainter.Fills previous;
    private static long last;
    private static HudOptions lastOptions;
    private static final HudTexture TEXTURE=new HudTexture();
    public static void reset() { last=0;previous=null;lastOptions=null;TEXTURE.close(); }
    public static void render(GuiGraphicsExtractor g,boolean demo) {
        var mc=Minecraft.getInstance();var cfg=OrbHudClient.config;var state=OrbHudClient.STATE;
        if(!demo&&(state.health==null||state.mana==null))return;
        var health=demo?new ResourceMath.Health(new ActionBarParser.Resource(5647,5647),1200):
            (state.resolvedHealth!=null?state.resolvedHealth:ResourceMath.health(state.health,mc.player.getHealth(),mc.player.getMaxHealth()));
        var d=new HudPainter.Data(health.life(),health.shield(),demo?new ActionBarParser.Resource(781,781):state.mana,
            demo?600:state.overflow,demo?new ActionBarParser.Resource(124,124):state.freshVitality(System.currentTimeMillis()),
            demo?1047:state.defense,demo?398:mc.player.experienceLevel,demo?.67:mc.player.experienceProgress);
        var options=HudOptions.of(cfg);var target=HudPainter.Fills.of(d,options);long now=System.nanoTime();
        double dt=last==0?1:Math.clamp((now-last)/1e9,0,1);last=now;
        double k=cfg.animate?1-Math.exp(-dt*12):1;
        if(previous==null||!options.equals(lastOptions))previous=target;lastOptions=options;
        var f=new HudPainter.Fills(lerp(previous.life(),target.life(),k),lerp(previous.lifeTotal(),target.lifeTotal(),k),
            lerp(previous.mana(),target.mana(),k),lerp(previous.manaTotal(),target.manaTotal(),k),lerp(previous.vitality(),target.vitality(),k));
        previous=f;
        TEXTURE.render(g,now,HudPainter.scale(g.guiWidth(),cfg.orbScale,options),cfg.showNumbers,cfg.animate,d.xp(),f,cfg.style,options);
        HudPainter.paintText(new HudPainter.Text(){
            @Override public void draw(String str,double x,double y,double scale,double maxWidth,int color){text(g,str,x,y,scale,maxWidth,color);}
            @Override public double width(String str){return mc.font.width(str);}
            @Override public double height(){return 9*FontSizing.scale('0');}
            @Override public double centerOffset(){return FontSizing.baseline()-2.5*FontSizing.scale('0');}
        },g.guiWidth(),g.guiHeight(),cfg.orbScale,cfg.showNumbers,d,cfg.style,options,cfg.hudText);
        if(demo)text(g,UiText.of("orbhud.preview_label").getString(),g.guiWidth()/2d,g.guiHeight()-93,.7,250,0xffe7bc78);
    }
    private static double lerp(double a,double b,double k){return a+(b-a)*k;}
    private static void text(GuiGraphicsExtractor g,String str,double x,double y,double size,double maxWidth,int color){
        var font=Minecraft.getInstance().font;
        float scale=(float)Math.min(size,maxWidth/Math.max(1,font.width(str)));
        g.pose().pushMatrix();g.pose().translate((float)x,(float)y);g.pose().scale(scale);
        g.text(font,str,-font.width(str)/2,0,color,true);g.pose().popMatrix();
    }
}

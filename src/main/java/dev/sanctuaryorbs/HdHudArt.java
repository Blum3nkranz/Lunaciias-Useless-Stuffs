package dev.sanctuaryorbs;

/** Native-pixel matte geometry using the same palette as ClickGUI; no connector artwork. */
public final class HdHudArt {
    private record Skin(int background,int panel,int border,int accent){}
    private static Skin skin(HudOptions.FrameTheme t){
        int bg=alpha(t.background(),t.opacity()),panel=alpha(t.panel(),t.opacity());
        return new Skin(bg,panel,mix(mix(panel,t.text()|0xff000000,.17),t.accent()|0xff000000,.22),t.accent()|0xff000000);
    }
    public static void paint(PixelArt.Canvas c,int width,int height,int density,double requested,double phase,double xp,HudPainter.Fills fills,HudStyle style){
        paint(c,width,height,density,requested,phase,xp,fills,style,HudOptions.DEFAULT);
    }
    public static void paint(PixelArt.Canvas c,int width,int height,int density,double requested,double phase,double xp,HudPainter.Fills fills,HudStyle style,HudOptions options){
        Skin p=skin(options.frame());double s=HudPainter.scale(width,requested,options),offset=HudPainter.orbOffset(s,options),cy=-HudPainter.bottomInset(style)*s;
        if(options.life())orb(c,width,height,density,-offset,cy,s,false,false,fills.life(),fills.lifeTotal(),0,phase,p,options.colors(),style,options.layout());
        if(options.mana())orb(c,width,height,density,offset,cy,s,true,options.vitality(),fills.mana(),fills.manaTotal(),fills.vitality(),phase,p,options.colors(),style,options.layout());
        rail(c,width/2,height,density,xp,p,options);
    }
    private static void orb(PixelArt.Canvas c,int width,int height,int d,double cx,double cy,double scale,boolean mana,boolean split,double base,double total,double vitality,double phase,Skin p,HudOptions.Palette palette,HudStyle style,HudOptions.Layout layout){
        int[] colors=palette.atlasColors();
        double radius=42-layout.borderWidth();
        // Smooth, independently seeded drift instead of fresh random values each frame.
        // Calculate the moving arc centres once per cached frame, not once per pixel.
        double seed=style.ordinal()*1.79+(mana?4.13:.71);
        double flowA=phase*.24+Math.sin(phase*.11+seed)*.7+seed;
        double flowB=-phase*.15+Math.sin(phase*.08+seed+2)*.8+seed+2.4;
        double flowC=phase*.10+Math.sin(phase*.17+seed+4)*.5+seed+4.7;
        double track=Math.max(radius,40);
        int x1=Math.max(0,(int)Math.floor(width/2+cx-42*scale)),x2=Math.min(width,(int)Math.ceil(width/2+cx+42*scale));
        int y1=Math.max(0,(int)Math.floor(height+cy-42*scale)),y2=Math.min(height,(int)Math.ceil(height+cy+42*scale));
        for(int y=y1;y<y2;y++)for(int x=x1;x<x2;x++){
            // One sample per logical GUI pixel; the existing cache caps uploads at 20 Hz.
            double lx=Math.floor((x+.5-width/2-cx)/scale)+.5,ly=Math.floor((y+.5-height-cy)/scale)+.5;
            double r2=lx*lx+ly*ly;
            if(r2>=42*42)continue;
            int color;
            if(r2>=radius*radius){
                color=r2>=41*41?p.border:p.panel;
                boolean accent=switch(style){
                    case GOTHIC -> ly<-27;                       // Top accent, like a window header.
                    case VANILLA -> Math.abs(ly)>31;             // Paired upper/lower arcs.
                    case PINK -> Math.abs(ly)>31||Math.abs(lx)>36;// Four short accent arcs.
                    case SILVER_LACE -> ly>22;                   // Subtle lower rim.
                };
                if(r2<41*41&&r2>=40*40&&accent)color=p.accent;
                if(layout.borderColor()!=0)color=layout.borderColor()|0xff000000;
                if(r2>=track*track&&(r2<41*41||layout.borderWidth()<2)){
                    double angle=Math.atan2(ly,lx);
                    double glow=Math.max(arc(angle,flowA,.52),Math.max(.8*arc(angle,flowB,.36),.6*arc(angle,flowC,.24)));
                    int tint=layout.borderColor()==0?p.accent:layout.borderColor()|0xff000000;
                    color=mix(color,mix(tint,0xffffffff,.22*glow),glow*.88);
                }
            }else{
                boolean right=split&&lx>=0;double bottom=right?vitality:base,top=right?vitality:total;
                double wave=Math.round(Math.sin(lx*.13+phase)*.7),line=radius-top*radius*2+wave;
                boolean occupied=top>0&&(top>=.9999||ly>=line);
                boolean extra=!right&&total>base+.00001&&ly<radius-bottom*radius*2+wave;
                int kind=right?4:mana?(extra?2:1):(extra?3:0);
                color=occupied?liquid(colors[kind],kind,lx*39/radius,ly*39/radius,phase):p.background;
                if(occupied){
                    if(top<.9999&&ly<line+1)color=mix(colors[kind],0xffffffff,.22);
                }
                if(split&&lx>=-.5&&lx<.5)color=p.panel;
            }
            rect(c,d,x,y,1,1,color);
        }
    }
    private static double arc(double angle,double center,double width){
        double distance=Math.abs(Math.IEEEremainder(angle-center,Math.PI*2));
        double t=Math.max(0,1-distance/width);return t*t*(3-2*t);
    }
    private static int liquid(int color,int kind,double x,double y,double phase){
        // Reuse the original liquid's veining, broad currents and spherical shading,
        // on a larger native pixel grid and with the user's own resource colors.
        double u=x*27/39,v=y*27/39;
        double veins=Math.sin(u*.59+Math.sin(v*.33)*2+phase*.2)*Math.sin(v*.63-u*.19);
        double current=Math.sin(u*.17+v*.24+phase*.13);
        double volume=Math.max(0,1-(x*x+y*y)/(39*39));
        double light=Math.clamp(.32+.60*volume+.10*veins+.07*current+.06*(-u-v)/27,.22,1.1);
        light=Math.round(light*16)/16d;
        if(kind==3)light=.84+.16*Math.min(1,light); // Keep Shield visibly white.
        else if(kind==2||kind==4)light=.5+.5*light;
        int shaded=shade(color,light);
        if(x>=-23&&x<-19&&y>=-25&&y<-22)return mix(shaded,0xffffffff,.28);
        if(x>=-27&&x<-25&&y>=-20&&y<-15)return mix(shaded,0xffffffff,.14);
        return shaded;
    }
    private static int alpha(int c,double v){return ((int)Math.round(255*v)<<24)|(c&0xffffff);}
    private static int mix(int a,int b,double t){int c=0;for(int shift=0;shift<=24;shift+=8)c|=(int)Math.round((a>>>shift&255)*(1-t)+(b>>>shift&255)*t)<<shift;return c;}
    private static int shade(int c,double v){return c&0xff000000|Math.min(255,(int)((c>>16&255)*v))<<16|Math.min(255,(int)((c>>8&255)*v))<<8|Math.min(255,(int)((c&255)*v));}
    private static void rail(PixelArt.Canvas c,int center,int bottom,int d,double xp,Skin p,HudOptions options){
        if(!options.experience())return;
        int y=bottom-30;
        rect(c,d,center-94,y,188,7,p.background);
        rect(c,d,center-68,y+1,160,1,p.border);
        rect(c,d,center-68,y+2,160,4,p.panel);
        int fill=(int)Math.round(160*Math.clamp(xp,0,1));
        rect(c,d,center-68,y+2,fill,4,options.experienceColor()==0?p.accent:options.experienceColor()|0xff000000);
        // Restore the original nine segments over both filled and empty portions.
        for(int i=1;i<9;i++)rect(c,d,center-68+i*160/9,y+2,1,4,p.background);
        rect(c,d,center-94,y-2,24,11,p.background);
        rect(c,d,center-93,y-1,22,1,p.border);
    }
    private static void rect(PixelArt.Canvas c,int d,int x,int y,int w,int h,int color){c.rect(x*d,y*d,w*d,h*d,color);}
}

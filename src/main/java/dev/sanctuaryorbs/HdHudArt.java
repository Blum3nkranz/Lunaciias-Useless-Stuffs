package dev.sanctuaryorbs;

/** Native-pixel matte geometry using the same palette as ClickGUI; no connector artwork. */
public final class HdHudArt {
    /** Geometry is immutable until size/frame width changes. Native cache paints only dirty layers. */
    static final class Layers {
        private final HudOptions options;
        private final HudStyle style;
        private final Skin skin;
        private final Samples[] liquids=new Samples[2],rims=new Samples[2];
        private final double radius;
        Layers(double requested,HudStyle style,HudOptions options){
            this.options=options;this.style=style;skin=skin(options.frame());radius=42-options.layout().borderWidth();
            double s=HudPainter.scale(HudFrameCache.WIDTH,requested,options),offset=HudPainter.orbOffset(s,options);
            double cy=-HudPainter.bottomInset(style)*s;
            for(int side=0;side<2;side++){
                var inner=new java.util.ArrayList<Sample>();var rim=new java.util.ArrayList<Sample>();
                if(side==0?options.life():options.mana()){
                    double cx=side==0?-offset:offset;
                    int x1=Math.max(0,(int)Math.floor(HudFrameCache.WIDTH/2+cx-42*s)),x2=Math.min(HudFrameCache.WIDTH,(int)Math.ceil(HudFrameCache.WIDTH/2+cx+42*s));
                    int y1=Math.max(0,(int)Math.floor(HudFrameCache.HEIGHT+cy-42*s)),y2=Math.min(HudFrameCache.HEIGHT,(int)Math.ceil(HudFrameCache.HEIGHT+cy+42*s));
                    for(int y=y1;y<y2;y++)for(int x=x1;x<x2;x++){
                        double lx=Math.floor((x+.5-HudFrameCache.WIDTH/2-cx)/s)+.5,ly=Math.floor((y+.5-HudFrameCache.HEIGHT-cy)/s)+.5,r2=lx*lx+ly*ly;
                        if(r2>=42*42)continue;
                        var sample=new Sample(y*HudFrameCache.WIDTH+x,lx,ly,r2,r2>=radius*radius?Math.atan2(ly,lx):0);
                        (r2>=radius*radius?rim:inner).add(sample);
                    }
                }
                liquids[side]=new Samples(inner);rims[side]=new Samples(rim);
            }
        }
        void liquid(HudRaster raster,HudPainter.Fills fills,double phase){
            int[] colors=options.colors().atlasColors(),pixels=raster.pixelsABGR();
            for(int side=0;side<2;side++)for(var sample:liquids[side].values){
                boolean mana=side==1;
                int color=liquidColor(sample.x,sample.y,radius,mana,mana&&options.vitality(),mana?fills.mana():fills.life(),mana?fills.manaTotal():fills.lifeTotal(),fills.vitality(),phase,skin,colors);
                pixels[sample.index]=color>>>24==0?0:HudRaster.swapRedBlue(color);
            }
        }
        void rim(HudRaster raster,double phase){
            int[] pixels=raster.pixelsABGR();
            for(int side=0;side<2;side++){
                double seed=style.ordinal()*1.79+(side==1?4.13:.71);
                double a=phase*.55+Math.sin(phase*.21+seed)*.7+seed;
                double b=-phase*.37+Math.sin(phase*.16+seed+2)*.8+seed+2.4;
                double c=phase*.28+Math.sin(phase*.27+seed+4)*.5+seed+4.7;
                for(var sample:rims[side].values)pixels[sample.index]=HudRaster.swapRedBlue(rimColor(sample.x,sample.y,sample.r2,sample.angle,a,b,c,skin,style,options.layout()));
            }
        }
        void experience(HudRaster raster,double xp){
            for(int y=HudFrameCache.HEIGHT-32;y<HudFrameCache.HEIGHT-21;y++)java.util.Arrays.fill(raster.pixelsABGR(),y*HudFrameCache.WIDTH+HudFrameCache.WIDTH/2-94,y*HudFrameCache.WIDTH+HudFrameCache.WIDTH/2+94,0);
            rail(raster,HudFrameCache.WIDTH/2,HudFrameCache.HEIGHT,1,xp,skin,options);
        }
        private record Sample(int index,double x,double y,double r2,double angle){}
        private record Samples(Sample[] values){Samples(java.util.List<Sample> source){this(source.toArray(Sample[]::new));}}
    }
    private record Skin(int background,int panel,int border,int accent){}
    private static Skin skin(HudOptions.FrameTheme t){
        int bg=alpha(t.background(),t.opacity()),panel=alpha(t.panel(),t.opacity());
        return new Skin(bg,panel,mix(mix(panel,t.text()|0xff000000,.17),t.accent()|0xff000000,.22),t.accent()|0xff000000);
    }
    public static void paint(PixelArt.Canvas c,int width,int height,int density,double requested,double phase,double xp,HudPainter.Fills fills,HudStyle style){
        paint(c,width,height,density,requested,phase,xp,fills,style,HudOptions.DEFAULT);
    }
    public static void paint(PixelArt.Canvas c,int width,int height,int density,double requested,double phase,double xp,HudPainter.Fills fills,HudStyle style,HudOptions options){
        paint(c,width,height,density,requested,phase,phase,xp,fills,style,options);
    }
    public static void paint(PixelArt.Canvas c,int width,int height,int density,double requested,double liquidPhase,double rimPhase,double xp,HudPainter.Fills fills,HudStyle style,HudOptions options){
        Skin p=skin(options.frame());double s=HudPainter.scale(width,requested,options),offset=HudPainter.orbOffset(s,options),cy=-HudPainter.bottomInset(style)*s;
        if(options.life())orb(c,width,height,density,-offset,cy,s,false,false,fills.life(),fills.lifeTotal(),0,liquidPhase,rimPhase,p,options.colors(),style,options.layout());
        if(options.mana())orb(c,width,height,density,offset,cy,s,true,options.vitality(),fills.mana(),fills.manaTotal(),fills.vitality(),liquidPhase,rimPhase,p,options.colors(),style,options.layout());
        rail(c,width/2,height,density,xp,p,options);
    }
    private static void orb(PixelArt.Canvas c,int width,int height,int d,double cx,double cy,double scale,boolean mana,boolean split,double base,double total,double vitality,double phase,double rimPhase,Skin p,HudOptions.Palette palette,HudStyle style,HudOptions.Layout layout){
        int[] colors=palette.atlasColors();
        double radius=42-layout.borderWidth();
        // Smooth, independently seeded drift instead of fresh random values each frame.
        // Calculate the moving arc centres once per cached frame, not once per pixel.
        double seed=style.ordinal()*1.79+(mana?4.13:.71);
        double flowA=rimPhase*.55+Math.sin(rimPhase*.21+seed)*.7+seed;
        double flowB=-rimPhase*.37+Math.sin(rimPhase*.16+seed+2)*.8+seed+2.4;
        double flowC=rimPhase*.28+Math.sin(rimPhase*.27+seed+4)*.5+seed+4.7;
        int x1=Math.max(0,(int)Math.floor(width/2+cx-42*scale)),x2=Math.min(width,(int)Math.ceil(width/2+cx+42*scale));
        int y1=Math.max(0,(int)Math.floor(height+cy-42*scale)),y2=Math.min(height,(int)Math.ceil(height+cy+42*scale));
        for(int y=y1;y<y2;y++)for(int x=x1;x<x2;x++){
            // One sample per logical GUI pixel; the existing cache caps uploads at 20 Hz.
            double lx=Math.floor((x+.5-width/2-cx)/scale)+.5,ly=Math.floor((y+.5-height-cy)/scale)+.5;
            double r2=lx*lx+ly*ly;
            if(r2>=42*42)continue;
            int color=r2>=radius*radius
                ?rimColor(lx,ly,r2,Math.atan2(ly,lx),flowA,flowB,flowC,p,style,layout)
                :liquidColor(lx,ly,radius,mana,split,base,total,vitality,phase,p,colors);
            rect(c,d,x,y,1,1,color);
        }
    }
    private static int rimColor(double lx,double ly,double r2,double angle,double flowA,double flowB,double flowC,Skin p,HudStyle style,HudOptions.Layout layout){
        int color=r2>=41*41?p.border:p.panel;
        boolean accent=switch(style){case GOTHIC->ly<-27;case VANILLA->Math.abs(ly)>31;case PINK->Math.abs(ly)>31||Math.abs(lx)>36;case SILVER_LACE->ly>22;};
        if(r2<41*41&&r2>=40*40&&accent)color=p.accent;
        if(layout.borderColor()!=0)color=layout.borderColor()|0xff000000;
        double glow=Math.max(arc(angle,flowA,.65),Math.max(.85*arc(angle,flowB,.46),.7*arc(angle,flowC,.32)));
        int tint=layout.borderColor()==0?p.accent:layout.borderColor()|0xff000000;
        return mix(color,mix(tint,0xffffffff,.65*glow),glow);
    }
    private static int liquidColor(double lx,double ly,double radius,boolean mana,boolean split,double base,double total,double vitality,double phase,Skin p,int[] colors){
        boolean right=split&&lx>=0;double bottom=right?vitality:base,top=right?vitality:total;
        double wave=Math.round(Math.sin(lx*.13+phase)*.7),line=radius-top*radius*2+wave;
        boolean occupied=top>0&&(top>=.9999||ly>=line);
        boolean extra=!right&&total>base+.00001&&ly<radius-bottom*radius*2+wave;
        int kind=right?4:mana?(extra?2:1):(extra?3:0);
        int color=occupied?liquid(colors[kind],kind,lx*39/radius,ly*39/radius,phase):p.background;
        if(occupied&&top<.9999&&ly<line+1)color=mix(colors[kind],0xffffffff,.22);
        return split&&lx>=-.5&&lx<.5?p.panel:color;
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
        int y=bottom-32,accent=options.experienceColor()==0?p.accent:options.experienceColor()|0xff000000;
        // A compact theme card for Level and a separate inset progress track.
        // Keep the existing 188 x 11 component bounds and nine segment divisions.
        rounded(c,d,center-94,y,25,11,2,p.border);
        rounded(c,d,center-93,y+1,23,9,1,p.background);
        rect(c,d,center-91,y,19,1,p.accent);
        rounded(c,d,center-68,y+2,162,7,2,p.border);
        rounded(c,d,center-67,y+3,160,5,1,p.background);
        rect(c,d,center-66,y+4,158,3,p.panel);
        int fill=(int)Math.round(158*Math.clamp(xp,0,1));
        rect(c,d,center-66,y+4,fill,3,accent);
        if(fill>0)rect(c,d,center-66,y+4,fill,1,mix(accent,0xffffffff,.22));
        for(int i=1;i<9;i++)rect(c,d,center-66+i*158/9,y+4,1,3,p.background|0xff000000);
    }
    private static void rounded(PixelArt.Canvas c,int d,int x,int y,int w,int h,int radius,int color){
        // Non-overlapping scanlines preserve theme opacity at the pixel corners.
        for(int row=0;row<h;row++){
            int inset=radius==2?(row==0||row==h-1?2:row==1||row==h-2?1:0):(row==0||row==h-1?1:0);
            rect(c,d,x+inset,y+row,w-inset*2,1,color);
        }
    }
    private static void rect(PixelArt.Canvas c,int d,int x,int y,int w,int h,int color){c.rect(x*d,y*d,w*d,h*d,color);}
}

package dev.sanctuaryorbs;

/** Fixed-size cache independent of screen resolution. At most 20 animation uploads/second. */
public final class HudFrameCache {
    public static final int WIDTH=640,HEIGHT=128,DENSITY=1;
    public static final int TEXTURE_WIDTH=WIDTH*DENSITY,TEXTURE_HEIGHT=HEIGHT*DENSITY;
    public static final long FRAME_NANOS=50_000_000L;
    public final HudRaster raster=new HudRaster(TEXTURE_WIDTH,TEXTURE_HEIGHT);
    private long last;
    private Key key;
    private HdHudArt.Layers layers;
    int liquidPaints,rimPaints,experiencePaints;
    private record Key(double scale,boolean numbers,boolean animate,double xp,HudPainter.Fills fills,HudStyle style,HudOptions options){}
    public boolean update(long now,double scale,boolean numbers,boolean animate,double xp,HudPainter.Fills fills){
        return update(now,scale,numbers,animate,xp,fills,HudStyle.GOTHIC);
    }
    public boolean update(long now,double scale,boolean numbers,boolean animate,double xp,HudPainter.Fills fills,HudStyle style){
        return update(now,scale,numbers,animate,xp,fills,style,HudOptions.DEFAULT);
    }
    public boolean update(long now,double scale,boolean numbers,boolean animate,double xp,HudPainter.Fills fills,HudStyle style,HudOptions options){
        Key next=new Key(scale,numbers,animate,xp,fills,style,options);
        boolean layout=key==null||scale!=key.scale||style!=key.style||!options.equals(key.options);
        boolean orbs=options.life()||options.mana(),flowingRim=orbs&&options.layout().borderWidth()>0;
        boolean liquid=orbs&&(layout||animate||key.animate!=animate||!fills.equals(key.fills));
        boolean rail=options.experience()&&(layout||xp!=key.xp);
        if(!layout&&now-last<FRAME_NANOS)return false;
        if(!layout&&!liquid&&!flowingRim&&!rail){key=next;return false;}
        if(layout){raster.clear();layers=new HdHudArt.Layers(scale,style,options);}
        double phase=now/1e9*1.5;
        if(liquid){layers.liquid(raster,fills,animate?phase:0);liquidPaints++;}
        if(flowingRim){layers.rim(raster,phase);rimPaints++;}
        if(rail){layers.experience(raster,xp);experiencePaints++;}
        key=next;last=now;return true;
    }
    public void invalidate(){key=null;}
}


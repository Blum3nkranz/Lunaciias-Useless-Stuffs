package dev.sanctuaryorbs;

/** Two original pixel skins sharing the resource geometry and cached texture pipeline. */
public final class ThemedArt {
    private record Skin(int ink,int dark,int rim,int light,int accent,int empty,int xp) {}
    private static final Skin VANILLA=new Skin(0xff181818,0xff454545,0xff909090,0xffe2e2e2,0xffb9b9b9,0xff171b20,0xff80cc26);
    private static final Skin PINK=new Skin(0xff4a263e,0xff874566,0xffd680a4,0xffffd5e7,0xffffeef5,0xff291b2e,0xffee96ba);
    private static final int[] LIQUID={0xffde3448,0xff427ce1,0xff29e2e0,0xfff4f8ff,0xff7a1022};
    private static Skin skin(HudStyle style) { return style==HudStyle.PINK?PINK:VANILLA; }

    public static void orb(PixelArt.Canvas c,HudStyle style,boolean split,double base,double total,double vitality,double phase) {
        Skin p=skin(style);boolean pink=style==HudStyle.PINK;
        if(pink)ribbon(c,split,p);else stoneSupport(c,split,p);
        for(int y=-33;y<=33;y++) {
            int extent=(int)Math.sqrt(33*33-y*y),start=-extent,previous=0;
            for(int x=-extent;x<=extent;x++) {
                double d=Math.sqrt(x*x+y*y);int color;
                if(d>32)color=p.ink;
                else if(d>30.5)color=x+y<0?p.light:p.dark;
                else if(d>28.5)color=pink?(((x-y)&3)==0?p.light:p.rim):(((x/3+y/3)&1)==0?p.rim:p.accent);
                else if(d>27)color=p.ink;
                else {
                    boolean right=split&&x>0;
                    double fill=right?vitality:base,top=right?vitality:total;
                    int wave=(int)Math.round(Math.sin(x*.22+phase)*.5);
                    double line=27-top*55;
                    boolean occupied=top>0&&(top>=.9999||y>=line+wave);
                    boolean extra=!right&&total>base+.00001&&y<27-fill*55+wave;
                    int kind=right?4:split?(extra?2:1):(extra?3:0);
                    color=occupied?liquid(kind,x,y,pink):p.empty;
                    if(occupied&&top<.9999&&y<line+wave+1.1)color=bright(LIQUID[kind],1.22);
                }
                if(x==-extent)previous=color;
                else if(previous!=color){c.rect(start,y,x-start,1,previous);start=x;previous=color;}
            }
            c.rect(start,y,extent-start+1,1,previous);
        }
        if(pink) {
            // Pearl clasps and a cut-glass top gem; no gothic wing or skull motif.
            for(int sx:new int[]{-1,1})for(int sy:new int[]{-1,1})pearl(c,sx*22,sy*22,p);
            diamond(c,0,-30,4,p);diamond(c,0,30,3,p);
            c.rect(-18,-18,6,2,0x80fff0f7);c.rect(-20,-15,3,5,0x60ffffff);
            c.rect(16,-19,3,2,0x55fff1f8);
        } else {
            // Blocky iron rivets and square glass highlights, matching vanilla's bevels.
            for(int sx:new int[]{-1,1})for(int sy:new int[]{-1,1}) {
                int x=sx*22,y=sy*22;c.rect(x-2,y-2,5,5,p.ink);c.rect(x-1,y-1,3,3,p.dark);c.rect(x-1,y-1,2,2,p.light);
            }
            c.rect(-4,-34,9,5,p.ink);c.rect(-3,-33,7,3,p.rim);c.rect(-3,-33,7,1,p.light);
            c.rect(-4,30,9,4,p.ink);c.rect(-3,31,7,2,p.rim);
            c.rect(-18,-18,7,3,0x90ffffff);c.rect(-21,-14,3,7,0x70ffffff);
        }
        if(split) {
            c.rect(-1,-27,3,55,p.ink);c.rect(0,-26,1,53,p.rim);
            for(int y=-20;y<=20;y+=10){c.rect(-2,y,5,1,p.dark);c.rect(0,y,1,1,p.light);}
        }
    }
    private static int liquid(int kind,int x,int y,boolean pink) {
        double shade;
        if(pink) {
            double volume=Math.max(0,1-(x*x+y*y)/(27d*27));
            shade=.40+Math.floor(volume*5)*.105;
            if(((x/5+y/5)&3)==0)shade+=.04;
        } else {
            shade=y<-12?.90:y<0?.78:y<12?.66:.54;
            if(Math.abs(x)>21)shade-=.10;
            if(((Math.floorDiv(x,4)*3+Math.floorDiv(y,4)*5)&7)==0)shade+=.10;
        }
        if(kind==3)shade=.88+.12*shade;
        return bright(LIQUID[kind],shade);
    }
    private static int bright(int color,double shade) {
        return 0xff000000|Math.min(255,(int)((color>>16&255)*shade))<<16|
            Math.min(255,(int)((color>>8&255)*shade))<<8|Math.min(255,(int)((color&255)*shade));
    }
    private static void stoneSupport(PixelArt.Canvas raw,boolean mirror,Skin p) {
        PixelArt.Canvas c=(x,y,w,h,color)->raw.rect(mirror?-x-w+1:x,y,w,h,color);
        c.rect(26,12,15,22,p.ink);c.rect(28,14,11,18,p.dark);
        c.rect(28,14,11,2,p.light);c.rect(28,16,2,14,p.rim);
        c.rect(30,19,9,1,p.ink);c.rect(30,26,9,1,p.ink);c.rect(34,20,1,6,p.ink);
        c.rect(32,13,4,5,0xff315725);c.rect(33,13,2,3,0xff8ebd50);
    }
    private static void ribbon(PixelArt.Canvas raw,boolean mirror,Skin p) {
        PixelArt.Canvas c=(x,y,w,h,color)->raw.rect(mirror?-x-w+1:x,y,w,h,color);
        for(int i=0;i<11;i++) {
            int x=28+i,y=14+i/2;
            c.rect(x,y,1,10-i/2,p.ink);c.rect(x,y+1,1,7-i/2,p.rim);
            c.rect(x,y+1,1,1,p.light);
        }
        c.rect(29,24,5,9,p.ink);c.rect(30,23,3,9,p.rim);c.rect(30,23,1,7,p.light);
        diamond(c,30,18,3,p);
    }
    private static void pearl(PixelArt.Canvas c,int x,int y,Skin p) {
        c.rect(x-2,y-1,5,3,p.ink);c.rect(x-1,y-2,3,5,p.ink);
        c.rect(x-1,y-1,3,3,p.rim);c.rect(x-1,y-1,2,2,p.accent);
    }
    private static void diamond(PixelArt.Canvas c,int x,int y,int r,Skin p) {
        for(int dy=-r;dy<=r;dy++) {int e=r-Math.abs(dy);c.rect(x-e,y+dy,2*e+1,1,p.ink);
            if(e>0)c.rect(x-e+1,y+dy,2*e-1,1,dy<0?p.light:p.rim);}
    }
    public static void rail(PixelArt.Canvas c,HudStyle style,int center,int bottom,double xp) {
        Skin p=skin(style);int left=center-68,right=center+91,y=bottom-28;
        c.rect(center-95,y-4,190,10,p.ink);
        c.rect(left,y-2,right-left,1,p.light);c.rect(left,y+4,right-left,1,p.dark);
        c.rect(left,y,right-left,3,p.empty);
        int fill=(int)((right-left)*Math.clamp(xp,0,1));
        c.rect(left,y,fill,3,p.xp);c.rect(left,y,fill,1,style==HudStyle.PINK?0xffffd9eb:0xffc7f38b);
        for(int i=1;i<9;i++)c.rect(left+i*(right-left)/9,y,1,3,p.ink);
        for(int dy=-9;dy<=9;dy++) {
            int e=11-Math.abs(dy);c.rect(center-81-e,y+1+dy,2*e+1,1,p.ink);
            if(e>2)c.rect(center-81-e+1,y+1+dy,2*e-1,1,p.light);
            if(e>3)c.rect(center-81-e+2,y+1+dy,2*e-3,1,p.dark);
        }
        c.rect(center-95,bottom-22,3,22,p.ink);c.rect(center+92,bottom-22,3,22,p.ink);
        c.rect(center-94,bottom-21,1,20,p.rim);c.rect(center+93,bottom-21,1,20,p.rim);
        c.rect(center-92,bottom-1,184,1,p.rim);
    }
}

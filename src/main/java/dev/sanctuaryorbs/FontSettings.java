package dev.sanctuaryorbs;

/** Empty values use the embedded engine defaults. Names or local TTF/OTF/TTC paths are accepted. */
public final class FontSettings {
    public static final double MIN_SCALE=.5,MAX_SCALE=2;
    public String chinese="",latin="";
    public double chineseScale=1,latinScale=1;
    public void normalize(){if(chinese==null)chinese="";if(latin==null)latin="";chinese=chinese.strip();latin=latin.strip();chineseScale=normalizeScale(chineseScale);latinScale=normalizeScale(latinScale);}
    public static double normalizeScale(double value){return Double.isFinite(value)?Math.round(Math.clamp(value,MIN_SCALE,MAX_SCALE)*100)/100d:1;}
    public static int script(int cp){
        if(Character.UnicodeScript.of(cp)==Character.UnicodeScript.HAN||
           cp>=0x3000&&cp<=0x303f||cp>=0x3100&&cp<=0x312f||cp>=0x31a0&&cp<=0x31bf||
           cp>=0xff01&&cp<=0xff60||cp>=0xffe0&&cp<=0xffee)return 1;
        if(cp>=0x20&&cp<=0x7e||Character.UnicodeScript.of(cp)==Character.UnicodeScript.LATIN)return 2;
        return 0;
    }
}

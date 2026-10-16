package dev.sanctuaryorbs;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Shared logical sizes for shaping, the vanilla glyph bridge, and the layouts we own. */
public final class FontSizing {
    private static final Pattern GRAPHEME=Pattern.compile("\\X");
    private static volatile float chinese=1,latin=1;
    private static volatile long revision;
    public static long revision(){return revision;}
    public static void invalidate(){revision++;}
    public record Run(int start,int limit,float scale){}
    public static void activate(double han,double roman){chinese=(float)FontSettings.normalizeScale(han);latin=(float)FontSettings.normalizeScale(roman);revision++;}
    public static float scale(int cp){return scale(cp,chinese,latin);}
    public static float scale(int cp,float han,float roman){return switch(FontSettings.script(cp)){case 1->han;case 2->roman;default->1;};}
    public static float layoutScale(){return Math.max(1,Math.max(chinese,latin));}
    public static boolean isDefault(){return chinese==1&&latin==1;}
    public static int extraHeight(){return (int)Math.ceil(9*(layoutScale()-1));}
    public static int height(int original){return original+extraHeight();}
    public static float baseline(){return 7*layoutScale();}
    public static int centeredY(int y,int height){return y+(height-FontSizing.height(8))/2;}
    public static int deviceSize(int base,float scale){return Math.clamp(Math.round(base*scale),1,96);}
    public static float rasterCorrection(int base,float scale){return base*scale/deviceSize(base,scale);}

    /** Keep combining marks and variation sequences together; icon/emoji clusters keep their native size. */
    public static List<Run> runs(char[] text,int start,int limit){return runs(text,start,limit,chinese,latin);}
    static List<Run> runs(char[] text,int start,int limit,float han,float roman){
        var result=new ArrayList<Run>();var matcher=GRAPHEME.matcher(new String(text,start,limit-start));
        int runStart=start,runLimit=start;float last=1;
        while(matcher.find()){
            int a=start+matcher.start(),b=start+matcher.end();float size=scale(Character.codePointAt(text,a,b),han,roman);
            for(int i=a;i<b;){int cp=Character.codePointAt(text,i,b);if(cp==0xfe0f||cp==0x20e3||cp==0x200d){size=1;break;}i+=Character.charCount(cp);}
            if(a>runStart&&size!=last){result.add(new Run(runStart,a,last));runStart=a;}
            last=size;runLimit=b;
        }
        if(runLimit>runStart)result.add(new Run(runStart,runLimit,last));return result;
    }
}

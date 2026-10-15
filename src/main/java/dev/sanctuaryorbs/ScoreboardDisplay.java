package dev.sanctuaryorbs;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.*;

/** Display-only transformations. Server scores/teams remain intact for other modules. */
public final class ScoreboardDisplay {
    private static final Pattern FORMATTING=Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern HEADER=Pattern.compile("(?<![A-Za-z0-9/])(\\d{1,2}/\\d{1,2}/\\d{2,4})(?:\\s*((?:mini|mega|m)\\d+[A-Za-z0-9-]*))?(?![A-Za-z0-9/])",Pattern.CASE_INSENSITIVE);
    private static final Pattern USER_CODES=Pattern.compile("(?i)&([0-9a-fk-or])");
    private static final Pattern GRADIENT=Pattern.compile("<gradient:((?:#[0-9a-f]{6}:)+#[0-9a-f]{6})>(.*?)</gradient>",Pattern.CASE_INSENSITIVE|Pattern.DOTALL);
    private static final Pattern GRAPHEME=Pattern.compile("\\X");
    public record Row(Component name,Component score){}
    // Compare the visible protocol text, tolerating invisible scoreboard entry identifiers.
    // Keep the original Component (including styles) for every untouched row.
    static String matchingText(Component original){
        String text=FORMATTING.matcher(original.getString()).replaceAll("");
        var result=new StringBuilder();
        text.codePoints().forEach(cp->{
            if(Character.isWhitespace(cp)||Character.isSpaceChar(cp))result.append(' ');
            else if(!Character.isISOControl(cp)&&Character.getType(cp)!=Character.FORMAT&&Character.getType(cp)!=Character.PRIVATE_USE)result.appendCodePoint(cp);
        });
        return result.toString().strip();
    }
    static Component transform(Component original,boolean first,boolean last,ScoreboardConfig c){
        if(last&&c.replaceIp)return c.serverIp.isEmpty()?null:formatted(c.serverIp,ChatFormatting.YELLOW);
        String text=matchingText(original);
        var header=HEADER.matcher(text);
        if(header.find()&&(c.hideDate||c.hideServerId)){
            String date=c.hideDate?"":header.group(1),server=c.hideServerId||header.group(2)==null?"":header.group(2);
            String result=(date+" "+server).strip();
            return result.isEmpty()?null:Component.literal(result).withStyle(ChatFormatting.GRAY);
        }
        return original;
    }
    private record Glyph(int cp,Style style){}
    private record CachedText(String source,Component rendered){}
    private static final Map<ChatFormatting,CachedText> TEXT_CACHE=new EnumMap<>(ChatFormatting.class);
    /** Gradient tags affect visible characters only; existing legacy formatting stays supported. */
    static Component formatted(String text,ChatFormatting defaultColor){
        var cached=TEXT_CACHE.get(defaultColor);if(cached!=null&&cached.source.equals(text))return cached.rendered;
        var result=Component.empty();var base=Style.EMPTY.applyFormat(defaultColor);var current=new Style[]{base};
        var matcher=GRADIENT.matcher(text);int end=0;
        while(matcher.find()){
            appendText(result,text.substring(end,matcher.start()),base,current,null);
            int[] colors=Arrays.stream(matcher.group(1).split(":")).mapToInt(c->Integer.parseInt(c.substring(1),16)).toArray();
            appendText(result,matcher.group(2),base,current,colors);end=matcher.end();
        }
        appendText(result,text.substring(end),base,current,null);TEXT_CACHE.put(defaultColor,new CachedText(text,result));return result;
    }
    private static void appendText(net.minecraft.network.chat.MutableComponent result,String text,Style base,Style[] current,int[] colors){
        var glyphs=new ArrayList<Glyph>();var visible=new StringBuilder();
        String source=USER_CODES.matcher(text).replaceAll("§$1");
        // A discarded final sentinel captures trailing format codes even in an empty span.
        StringDecomposer.iterateFormatted(source+"\0",0,current[0],base,(index,style,cp)->{
            current[0]=style;if(index==source.length())return true;
            glyphs.add(new Glyph(cp,style));visible.appendCodePoint(cp);current[0]=style;return true;
        });
        var ends=new ArrayList<Integer>();
        if(colors!=null){var matcher=GRAPHEME.matcher(visible);while(matcher.find())ends.add(matcher.end());}
        var run=new StringBuilder();Style runStyle=null;int offset=0,cluster=0;
        for(var glyph:glyphs){
            var style=glyph.style;
            if(colors!=null){
                while(cluster+1<ends.size()&&offset>=ends.get(cluster))cluster++;
                double position=ends.size()<2?0:cluster*(colors.length-1d)/(ends.size()-1);
                int stop=Math.min(colors.length-2,(int)position);
                style=style.withColor(blend(colors[stop],colors[stop+1],position-stop));
            }
            if(runStyle!=null&&!runStyle.equals(style)){result.append(Component.literal(run.toString()).setStyle(runStyle));run.setLength(0);}
            runStyle=style;run.appendCodePoint(glyph.cp);offset+=Character.charCount(glyph.cp);
        }
        if(!run.isEmpty())result.append(Component.literal(run.toString()).setStyle(runStyle));
    }
    private static int blend(int a,int b,double t){
        int color=0;for(int shift:new int[]{16,8,0}){int first=(a>>shift)&255,last=(b>>shift)&255;color|=(int)Math.round(first+(last-first)*t)<<shift;}return color;
    }
    static Component title(Component original,ScoreboardConfig c){
        return c.replaceTitle?formatted(c.customTitle,ChatFormatting.WHITE):original;
    }
    static List<Row> transformRows(List<Row> original,ScoreboardConfig config){
        if(!config.enabled)return original;
        int footer=-1;
        for(int i=original.size()-1;i>=0;i--){
            var row=original.get(i);
            if(!matchingText(row.name).isEmpty()||!matchingText(row.score).isEmpty()){footer=i;break;}
        }
        var result=new ArrayList<Row>(original.size());
        for(int i=0;i<original.size();i++){
            var row=original.get(i);boolean replaceFooter=config.replaceIp&&i==footer;
            Component name=transform(row.name,i==0,replaceFooter,config);
            // Some protocols put footer text in the score column. Replace the whole row.
            if(name!=null)result.add(new Row(name,replaceFooter?Component.empty():row.score));
        }
        return result;
    }
    public static List<Row> rows(Objective objective,ScoreboardConfig config){
        var board=objective.getScoreboard();var format=objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        var original=board.listPlayerScores(objective).stream().filter(s->!s.isHidden())
            .sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner,String.CASE_INSENSITIVE_ORDER)).limit(15)
            .map(s->new Row(PlayerTeam.formatNameForTeam(board.getPlayersTeam(s.owner()),s.ownerName()),s.formatValue(format))).toList();
        return transformRows(original,config);
    }
    public static boolean render(GuiGraphicsExtractor g,Objective objective){
        var mc=Minecraft.getInstance();var config=OrbHudClient.config.scoreboard;
        if(!config.enabled||!SkyblockContext.hasSkyblockSidebar(true,objective.getDisplayName().getString()))return false;
        var rows=rows(objective,config);var font=mc.font;var title=title(objective.getDisplayName(),config);
        int w=font.width(title),separator=font.width(": ");
        for(var row:rows)w=Math.max(w,font.width(row.name)+(font.width(row.score)>0?separator+font.width(row.score):0));
        int line=9,bottom=g.guiHeight()/2+rows.size()*line/3,left=g.guiWidth()-w-3,right=g.guiWidth()-1;
        int top=bottom-rows.size()*line;int background=mc.options.getBackgroundColor(.3f),header=mc.options.getBackgroundColor(.4f);
        g.fill(left-2,top-line-1,right,top-1,header);g.fill(left-2,top-1,right,bottom,background);
        g.text(font,title,left+(w-font.width(title))/2,top-line,0xffffffff,false);
        for(int i=0;i<rows.size();i++){var row=rows.get(i);int y=top+i*line;
            g.text(font,row.name,left,y,0xffffffff,false);g.text(font,row.score,right-font.width(row.score),y,0xffffffff,false);
        }
        return true;
    }
    private ScoreboardDisplay(){}
}

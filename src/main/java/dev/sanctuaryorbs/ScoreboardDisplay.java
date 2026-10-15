package dev.sanctuaryorbs;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.*;

/** Display-only transformations. Server scores/teams remain intact for other modules. */
public final class ScoreboardDisplay {
    private static final Pattern HEADER=Pattern.compile("^(\\d{1,2}/\\d{1,2}/\\d{2,4})(?:\\s+((?:mini|mega|m)\\d+[A-Za-z0-9-]*))?$",Pattern.CASE_INSENSITIVE);
    public record Row(Component name,Component score){}
    static Component transform(Component original,boolean first,boolean last,ScoreboardConfig c){
        String text=ChatFormatting.stripFormatting(original.getString()).strip();
        var header=HEADER.matcher(text);
        if(first&&header.matches()&&(c.hideDate||c.hideServerId)){
            String date=c.hideDate?"":header.group(1),server=c.hideServerId||header.group(2)==null?"":header.group(2);
            String result=(date+" "+server).strip();
            return result.isEmpty()?null:Component.literal(result).withStyle(ChatFormatting.GRAY);
        }
        if(last&&c.replaceIp&&(text.equalsIgnoreCase("www.hypixel.net")||text.equalsIgnoreCase("mc.hypixel.net")||text.equalsIgnoreCase("hypixel.net")))
            return c.serverIp.isEmpty()?null:Component.literal(c.serverIp).withStyle(ChatFormatting.YELLOW);
        return original;
    }
    public static List<Row> rows(Objective objective,ScoreboardConfig config){
        var board=objective.getScoreboard();var format=objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        var scores=board.listPlayerScores(objective).stream().filter(s->!s.isHidden())
            .sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner,String.CASE_INSENSITIVE_ORDER)).limit(15).toList();
        var result=new ArrayList<Row>();
        for(int i=0;i<scores.size();i++){
            var s=scores.get(i);Component name=PlayerTeam.formatNameForTeam(board.getPlayersTeam(s.owner()),s.ownerName());
            if(config.enabled)name=transform(name,i==0,i==scores.size()-1,config);
            if(name!=null)result.add(new Row(name,s.formatValue(format)));
        }
        return result;
    }
    public static boolean render(GuiGraphicsExtractor g,Objective objective){
        var mc=Minecraft.getInstance();var config=OrbHudClient.config.scoreboard;
        if(!config.enabled||!SkyblockContext.hasSkyblockSidebar(true,objective.getDisplayName().getString()))return false;
        var rows=rows(objective,config);var font=mc.font;var title=objective.getDisplayName();
        int w=font.width(title),separator=font.width(": ");
        for(var row:rows)w=Math.max(w,font.width(row.name)+(font.width(row.score)>0?separator+font.width(row.score):0));
        int line=FontSizing.height(9),bottom=g.guiHeight()/2+rows.size()*line/3,left=g.guiWidth()-w-3,right=g.guiWidth()-1;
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

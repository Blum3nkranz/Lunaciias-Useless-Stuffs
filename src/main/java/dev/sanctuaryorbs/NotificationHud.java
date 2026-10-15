package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Native cards, wrapped text and a reserved bottom ESP card. No framebuffer rebuild. */
public final class NotificationHud {
    private static final NotificationStack STACK=new NotificationStack();
    private static final Map<Long,Offset> positions=new HashMap<>();
    private static final class Offset {
        double from,target;long moved;
        double at(long now){double t=Math.clamp((now-moved)/260_000_000d,0,1);return from+(target-from)*(1-Math.pow(1-t,3));}
        void move(double y,long now){if(y!=target){from=at(now);target=y;moved=now;}}
    }
    private static void configure(long now){STACK.setLimit(OrbHudClient.config.notifications.maxVisible,now);}
    public static void showEsp(boolean enabled){show("esp.title",enabled);}
    public static void show(String key,boolean enabled){showNamed(UiText.of(key).getString(),enabled);}
    public static void showNamed(String title,boolean enabled){long now=System.nanoTime();configure(now);STACK.push(title,enabled,now);}
    public static void clear(){STACK.clear();positions.clear();}
    public static void message(String text){message("clickgui",text);}
    public static void message(String module,String text){long now=System.nanoTime();configure(now);STACK.message(text,OrbHudClient.config.notifications.duration(module)*1_000_000_000L,now);}
    public static void esp(String body,boolean enabled){long now=System.nanoTime();configure(now);STACK.esp(UiText.of("esp.title").getString(),body,enabled,now);}
    public static void render(GuiGraphicsExtractor g){render(g,System.nanoTime());}
    private record Card(NotificationStack.Frame frame,List<FormattedCharSequence> title,List<FormattedCharSequence> body,int width,int height){}
    static int cardWidth(int textWidth,int viewport){return Math.max(1,Math.min(Math.min(220,Math.max(154,textWidth+30)),viewport-24));}
    public static void render(GuiGraphicsExtractor g,long now){
        configure(now);var frames=STACK.frames(now);if(frames.isEmpty()){positions.clear();return;}
        var font=Minecraft.getInstance().font;UiTheme.apply();int line=FontSizing.height(11);
        var cards=new ArrayList<Card>();int total=0;
        for(var frame:frames){
            var bodyText=frame.pinned()?(frame.body().isEmpty()?UiText.of("esp.toast.empty"):Component.literal(frame.body())):UiText.of(frame.info()?"adventure.notice":frame.enabled()?"esp.toast.on":"esp.toast.off");
            int measured=font.width(frame.title());for(String text:bodyText.getString().split("\n"))measured=Math.max(measured,font.width(text));
            int width=cardWidth(measured,g.guiWidth());
            var title=font.split(Component.literal(frame.title()),width-26);
            var body=font.split(bodyText,width-26);
            int height=(title.size()+body.size())*line+14;total+=height+6;
            cards.add(new Card(frame,title,body,width,height));
        }
        double fit=Math.max(.05,Math.min(1,(g.guiHeight()-48d)/total));
        var ids=new HashSet<Long>();double below=0;
        for(int i=cards.size()-1;i>=0;i--){
            var card=cards.get(i);int width=card.width();var frame=card.frame();ids.add(frame.id());
            var offset=positions.get(frame.id());
            if(offset==null){offset=new Offset();offset.moved=now;offset.from=offset.target=below;positions.put(frame.id(),offset);}
            offset.move(below,now);below+=card.height()+6;
            if(frame.opacity()<.015)continue;
            float scale=(float)(fit*frame.scale());
            float x=g.guiWidth()-12-width*scale;
            float y=(float)(g.guiHeight()-32-card.height()*scale-offset.at(now)*fit+frame.rise());
            int accent=frame.enabled()?UiTheme.ACCENT:UiTheme.MUTED;
            g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(scale);
            NativeUi.panel(g,0,0,width,card.height(),false,frame.opacity(),false);
            NativeUi.rounded(g,7,7,3,card.height()-14,1,alpha(accent,frame.opacity()),false);
            int textY=7;
            for(var text:card.title()){g.text(font,text,17,textY,alpha(UiTheme.TEXT,frame.opacity()),false);textY+=line;}
            for(var text:card.body()){g.text(font,text,17,textY,alpha(accent,frame.opacity()),false);textY+=line;}
            g.pose().popMatrix();
        }
        positions.keySet().retainAll(ids);
    }
    private static int alpha(int color,double opacity){return (int)Math.round((color>>>24)*opacity)<<24|color&0xffffff;}
}

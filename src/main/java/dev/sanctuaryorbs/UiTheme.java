package dev.sanctuaryorbs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class UiTheme {
    public static class RoundedEditBox extends net.minecraft.client.gui.components.EditBox {
        public RoundedEditBox(net.minecraft.client.gui.Font font,int x,int y,int w,int h,Component label){super(font,x,y,w,h,label);}
        public RoundedEditBox(net.minecraft.client.gui.Font font,int w,int h,Component label){super(font,w,h,label);}
    }
    public static int BG=0xff15171d,SIDE=0xff101217,CARD=0xff20232b,BORDER=0xff343945,
        ACCENT=0xffc4b5fd,TEXT=0xffeeedf4,MUTED=0xff9a9eac;
    public static float rounding=5;
    public static void apply(){
        if(OrbHudClient.config==null)return;
        var c=OrbHudClient.config.clickGui;
        int alpha=(int)Math.round(c.opacity*255)<<24;
        BG=(c.background&0xffffff)|alpha;CARD=(c.panel&0xffffff)|alpha;
        SIDE=mix(BG,0xff000000,.18f);BORDER=mix(CARD,c.text,.17f);
        ACCENT=c.accent|0xff000000;TEXT=c.text|0xff000000;MUTED=mix(TEXT,CARD,.4f);rounding=(float)c.rounding;
    }
    public static class FlatButton extends Button {
        public boolean selected;
        public boolean hierarchyHeader;
        public String searchTerms="";
        public int swatch=0;
        private float hoverAmount;
        private long frameAt;
        public FlatButton(Component label,Runnable action) { super(0,0,100,22,label,b->action.run(),DEFAULT_NARRATION); }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float delta) {
            boolean hover=isHoveredOrFocused();
            long now=System.nanoTime();float step=frameAt==0?1:Math.min(1,(now-frameAt)/150_000_000f);frameAt=now;
            hoverAmount=approach(hoverAmount,hover?1:0,step);
            int base=hierarchyHeader?mix(SIDE,TEXT,.11f):CARD;
            int fill=mix(selected?mix(base,ACCENT,.32f):base,mix(base,ACCENT,.38f),hoverAmount);
            NvgUi.rect(g,getX(),getY(),getRight(),getBottom(),fill);
            if(hierarchyHeader||selected)border(g,getX(),getY(),getWidth(),getHeight(),selected?ACCENT:BORDER);
            if(selected)NvgUi.rounded(g,getX()+2,getY()+4,3,getHeight()-8,1,ACCENT);
            if(isFocused())border(g,getX(),getY(),getWidth(),getHeight(),ACCENT);
            var font=Minecraft.getInstance().font;
            String value=getMessage().getString();int limit=getWidth()-(swatch!=0?24:10);
            if(font.width(value)>limit)value=font.plainSubstrByWidth(value,Math.max(0,limit-8))+"…";
            if(swatch!=0)NvgUi.rect(g,getX()+6,getY()+6,getX()+16,getBottom()-6,swatch);
            int tx=getX()+(getWidth()-font.width(value))/2+(swatch!=0?7:0),ty=FontSizing.centeredY(getY(),getHeight());
            g.text(font,hierarchyHeader?Component.literal(value).withStyle(net.minecraft.ChatFormatting.BOLD):Component.literal(value),tx,ty,active?TEXT:0xff666a77,false);
            if(!searchTerms.isBlank())for(String term:searchTerms.toLowerCase(java.util.Locale.ROOT).split("\\s+")){
                String lower=value.toLowerCase(java.util.Locale.ROOT);int from=0,at;
                while(!term.isEmpty()&&(at=lower.indexOf(term,from))>=0){g.text(font,value.substring(at,at+term.length()),tx+font.width(value.substring(0,at)),ty,ACCENT,false);from=at+term.length();}
            }
        }
    }
    public static final class ToggleButton extends Button {
        private final java.util.function.BooleanSupplier value;
        private float position;private long frameAt;
        public ToggleButton(java.util.function.BooleanSupplier value,Runnable action){super(0,0,100,22,UiText.of(value.getAsBoolean()?"lus.on":"lus.off"),b->action.run(),DEFAULT_NARRATION);this.value=value;position=value.getAsBoolean()?1:0;}
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float delta){
            boolean on=value.getAsBoolean();setMessage(UiText.of(on?"lus.on":"lus.off"));
            long now=System.nanoTime();float step=frameAt==0?1:Math.min(1,(now-frameAt)/140_000_000f);frameAt=now;position=approach(position,on?1:0,step);
            int x=getRight()-34,y=getY()+(getHeight()-14)/2;
            if(isHoveredOrFocused())NvgUi.rounded(g,x-3,y-3,34,20,10,0xff303440);
            NvgUi.rounded(g,x,y,28,14,7,mix(0xff424956,ACCENT,position));
            NvgUi.rounded(g,x+2+14*position,y+2,10,10,5,on?0xff25232e:0xffd0d3db);
            if(isFocused())border(g,x-3,y-3,34,20,ACCENT);
            var font=Minecraft.getInstance().font;
            if(getWidth()>70)g.text(font,getMessage(),x-6-font.width(getMessage()),FontSizing.centeredY(getY(),getHeight()),MUTED,false);
        }
    }
    private static float approach(float value,float target,float step){return value<target?Math.min(target,value+step):Math.max(target,value-step);}
    public static int mix(int a,int b,float t){int result=0;for(int shift=0;shift<=24;shift+=8)result|=Math.round(((a>>>shift)&255)*(1-t)+((b>>>shift)&255)*t)<<shift;return result;}
    public static void border(GuiGraphicsExtractor g,int x,int y,int w,int h,int color) {
        NvgUi.border(g,x,y,w,h,color);
    }
}

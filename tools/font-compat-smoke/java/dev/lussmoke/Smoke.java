package dev.lussmoke;

import dev.sanctuaryorbs.*;
import dev.sanctuaryorbs.fontengine.text.*;
import dev.sanctuaryorbs.fontengine.text.mixin.AccessFontManager;
import icyllis.modernui.graphics.text.FontCollection;
import icyllis.modernui.graphics.text.FontFamily;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.font.glyphs.*;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import java.nio.file.*;
import java.util.*;

/** Checks actual baked glyphs, not only saved configuration or font itemization. */
public final class Smoke implements ClientModInitializer {
    int tick, waits;
    boolean applied;
    String error;
    String originalGlyph;
    final Path out=Path.of(System.getProperty("lus.fontSmoke.output","../screenshots-v081")).toAbsolutePath().normalize();
    public void onInitializeClient(){ClientTickEvents.END_CLIENT_TICK.register(mc->{
        if(mc.getOverlay()!=null)return;
        try{
            tick++;
            if(tick==20){
                Files.createDirectories(out);mc.options.guiScale().set(3);mc.resizeGui();
                OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;
                mc.setScreen(new LusScreen("fonts",null,false,""));
                apply("宋体","华文楷体");
            }
            if(tick==45){
                if(!applied){if(++waits>200)throw new AssertionError("apply timeout");tick--;return;}
                check(error.isEmpty(),"localized font names apply: "+error);
                checkRouting(mc,"宋体","华文楷体");
                originalGlyph=signature(defaultSet().getGlyph('中'));
                mc.setScreen(new LusScreen("fonts",null,false,""));
            }
            if(tick==50){shot(mc,"01-simsun-kaiti.png");checkFallback();}
            if(tick==60)apply("华文楷体","Consolas");
            if(tick==80){
                if(!applied){if(++waits>200)throw new AssertionError("apply timeout");tick--;return;}
                check(error.isEmpty(),"second fonts apply");checkRouting(mc,"华文楷体","Consolas");
                check(!originalGlyph.equals(signature(defaultSet().getGlyph('中'))),"changing Chinese replaces cached glyph");
                mc.setScreen(new SampleScreen());
            }
            if(tick==90){shot(mc,"02-kaiti-consolas-tooltip.png");OrbHudClient.config=OrbConfig.load();GlobalFonts.reload();}
            if(tick==100){checkRouting(mc,"华文楷体","Consolas");mc.options.forceUnicodeFont().set(true);GlobalFonts.reload();}
            if(tick==110){checkRouting(mc,"华文楷体","Consolas");mc.reloadResourcePacks();}
            if(tick==130){checkRouting(mc,"华文楷体","Consolas");checkFallback();apply("","");}
            if(tick==150){
                if(!applied){tick--;return;}
                check(error.isEmpty(),"clearing font override applies");
                check(!(TextLayoutEngine.getInstance().getFontCollection(Minecraft.DEFAULT_FONT) instanceof ModernFontBridge.SplitCollection),"default routing restored");
                var cached=defaultSet().getGlyph('中');for(int i=0;i<1000;i++)if(cached!=defaultSet().getGlyph('中'))throw new AssertionError("glyph cache miss");
                System.out.println("LUS_FONT_COMPAT_COMPLETE: actual glyphs, switch, saved reload, resource reload, Unicode, fallback, 1000 cache hits");mc.stop();
            }
        }catch(Throwable e){System.err.println("LUS_FONT_COMPAT_FAILED tick="+tick);e.printStackTrace();mc.stop();}
    });}
    void apply(String han,String latin){applied=false;error=null;GlobalFonts.apply(han,latin,message->{error=message;applied=true;});}
    static void checkRouting(Minecraft mc,String han,String latin)throws Exception{
        var engine=TextLayoutEngine.getInstance();
        var fonts=engine.lookupVanillaLayout("中W").getFontVector();
        var chinese=FontFamily.getSystemFontWithAlias(han);var english=FontFamily.getSystemFontWithAlias(latin);
        check(Arrays.stream(fonts).anyMatch(f->f.getFamilyName().equals(chinese.getFamilyName())),"shaped Chinese uses "+chinese.getFamilyName());
        check(Arrays.stream(fonts).anyMatch(f->f.getFamilyName().equals(english.getFamilyName())),"shaped Latin uses "+english.getFamilyName());
        var manager=(AccessFontManager)field(engine,"mVanillaFontManager");
        for(var id:List.of(Minecraft.DEFAULT_FONT,Minecraft.UNIFORM_FONT)){
            var actual=(StandardFontSet)manager.getFontSets().get(id);
            for(var entry:Map.of((int)'中',chinese,(int)'W',english,(int)'8',english).entrySet()){
                var expected=new StandardFontSet(mc.getTextureManager(),Identifier.fromNamespaceAndPath("lus_ui_smoke","expected"));
                expected.reload(new FontCollection(new FontFamily[]{entry.getValue()}),engine.getResLevel());
                var a=actual.getGlyph(entry.getKey());var b=expected.getGlyph(entry.getKey());
                if(!sameGlyph(a,b))throw new AssertionError(id+" glyph "+Character.toString(entry.getKey())+" expected "+entry.getValue().getFamilyName()+" actual="+signature(a)+" expected="+signature(b));
                check(true,id+" actual glyph "+Character.toString(entry.getKey())+" uses "+entry.getValue().getFamilyName());
            }
        }
    }
    static StandardFontSet defaultSet()throws Exception{return (StandardFontSet)((AccessFontManager)field(TextLayoutEngine.getInstance(),"mVanillaFontManager")).getFontSets().get(Minecraft.DEFAULT_FONT);}
    static void checkFallback()throws Exception{
        var engine=TextLayoutEngine.getInstance();var mc=Minecraft.getInstance();
        var raw=engine.getRawDefaultFontCollection();var reference=new StandardFontSet(mc.getTextureManager(),Identifier.fromNamespaceAndPath("lus_ui_smoke","fallback"));
        reference.reload(raw,engine.getResLevel());
        check(sameGlyph(defaultSet().getGlyph('♥'),reference.getGlyph('♥')),"resource-pack symbol keeps its glyph");
    }
    static final class SampleScreen extends net.minecraft.client.gui.screens.Screen {
        SampleScreen(){super(Component.literal("Font compatibility"));}
        @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float delta){
            g.fill(0,0,width,height,0xff15171d);var font=Minecraft.getInstance().font;
            g.text(font,"华文楷体 / Consolas · 字体实际渲染验证",18,18,0xffeeeeee,false);
            g.text(font,"中文：天地玄黄，宇宙洪荒。",18,40,0xffeeeeee,false);
            g.text(font,"Latin: ABCDE abcde 0123456789",18,58,0xffeeeeee,false);
            g.text(font,Component.literal("聊天样式：生命 5,647 ♥ 魔力 781 ✎").withStyle(net.minecraft.ChatFormatting.AQUA),18,80,0xffffffff,true);
            g.setTooltipForNextFrame(font,List.of(Component.literal("提示框 Tooltip 123"),Component.literal("中文与英文应使用所选字体")),Optional.empty(),40,110);
        }
    }
    static boolean sameGlyph(BakedGlyph a,BakedGlyph b)throws Exception{return signature(a).equals(signature(b));}
    static String signature(BakedGlyph g)throws Exception{
        if(!(g instanceof BakedSheetGlyph))return g.getClass().getName()+":"+g.info().getAdvance();
        var s=new StringBuilder();for(String n:List.of("textureView","u0","u1","v0","v1","left","right","up","down"))s.append(field(g,n)).append('|');
        return s.append(g.info().getAdvance()).toString();
    }
    static Object field(Object o,String name)throws Exception{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);System.out.println("LUS_FONT_CHECK "+msg);}
    void shot(Minecraft mc,String file){Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{try(image){image.writeToFile(out.resolve(file));}catch(Exception e){throw new RuntimeException(e);}});}
}

package dev.sanctuaryorbs;

import icyllis.modernui.graphics.text.FontCollection;
import icyllis.modernui.graphics.text.FontFamily;
import dev.sanctuaryorbs.fontengine.text.TextLayoutEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Configures the embedded Modern UI-derived text engine and its shared layout caches. */
public final class ModernFontBridge {
    private record Selection(String chinese,String latin,double chineseScale,double latinScale,List<FontFamily> han,List<FontFamily> roman){}
    private static volatile Selection selection=new Selection("","",1,1,List.of(),List.of());
    private static boolean initialized;
    public static boolean enabled(){return dev.sanctuaryorbs.fontengine.FontRuntime.isTextEngineEnabled();}
    public static void reload(){TextLayoutEngine.getInstance().reload();var mc=Minecraft.getInstance();if(mc.gui!=null)mc.gui.hud.getChat().rescaleChat();}
    private static Path resolve(String value){return Minecraft.getInstance().gameDirectory.toPath().resolve(value).normalize();}
    private static FontFamily load(String value)throws Exception{
        if(value.isBlank())return null;
        Path path=resolve(value);
        if(Files.isRegularFile(path))return FontFamily.createFamily(path.toFile(),false);
        var font=FontFamily.getSystemFontWithAlias(value);
        if(font==null)for(var e:FontFamily.getSystemFontMap().entrySet())if(e.getKey().equalsIgnoreCase(value)){font=e.getValue();break;}
        if(font==null)throw new IllegalArgumentException(UiText.of("ui.fonts.not_found",value).getString());
        return font;
    }
    private static List<FontFamily> one(FontFamily f){return f==null?List.of():List.of(f);}
    private static Selection prepare(String chinese,String latin,double chineseScale,double latinScale)throws Exception{return new Selection(chinese.strip(),latin.strip(),FontSettings.normalizeScale(chineseScale),FontSettings.normalizeScale(latinScale),one(load(chinese.strip())),one(load(latin.strip())));}
    public static void apply(String chinese,String latin,Consumer<String> result){
        var c=OrbHudClient.config.fonts;apply(chinese,latin,c.chineseScale,c.latinScale,result);
    }
    public static void apply(String chinese,String latin,double chineseScale,double latinScale,Consumer<String> result){
        CompletableFuture.supplyAsync(()->{
            try{return prepare(chinese,latin,chineseScale,latinScale);}catch(Exception e){throw new java.util.concurrent.CompletionException(e);}
        }).whenComplete((next,error)->Minecraft.getInstance().execute(()->{
            if(error!=null){result.accept(error.getCause()==null?error.getMessage():error.getCause().getMessage());return;}
            selection=next;initialized=true;var c=OrbHudClient.config.fonts;c.chinese=next.chinese;c.latin=next.latin;c.chineseScale=next.chineseScale;c.latinScale=next.latinScale;OrbHudClient.config.save();
            reload();result.accept("");
        }));
    }
    public static void install(Map<Identifier,FontCollection> fonts){
        if(OrbHudClient.config==null)return;
        var settings=OrbHudClient.config.fonts;
        if(!initialized||!settings.chinese.equals(selection.chinese)||!settings.latin.equals(selection.latin)||settings.chineseScale!=selection.chineseScale||settings.latinScale!=selection.latinScale){
            initialized=true;
            try{var c=OrbHudClient.config.fonts;selection=prepare(c.chinese,c.latin,c.chineseScale,c.latinScale);}
            catch(Exception e){selection=new Selection(settings.chinese,settings.latin,settings.chineseScale,settings.latinScale,List.of(),List.of());org.slf4j.LoggerFactory.getLogger("sanctuary_orbs").warn("Cannot load selected LUS fonts; retaining default fonts",e);}
        }
        FontSizing.activate(selection.chineseScale,selection.latinScale);
        dev.sanctuaryorbs.fontengine.text.TextLayout.sBaselineOffset=FontSizing.baseline();
        var uniform=net.minecraft.resources.Identifier.withDefaultNamespace("uniform");
        for(var id:List.of(Minecraft.DEFAULT_FONT,uniform)){
            FontCollection current=id.equals(uniform)?dev.sanctuaryorbs.fontengine.FontRuntime.getSelectedTypeface():fonts.get(id);
            if(current==null)continue;
            while(current instanceof SplitCollection split)current=split.fallback;
            fonts.put(id,route(current));
        }
    }
    public static FontCollection route(FontCollection current){
        if(current instanceof SplitCollection)return current;
        return selection.han.isEmpty()&&selection.roman.isEmpty()&&selection.chineseScale==1&&selection.latinScale==1?current:new SplitCollection(current,selection);
    }
    public static List<String> choices(boolean chinese){
        var result=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for(var e:FontFamily.getSystemFontMap().entrySet())if(e.getValue().hasGlyph(chinese?'中':'A'))result.add(e.getKey());
        for(var folder:List.of(resolve("config/ModernUI/fonts"),resolve("config/lus/fonts"))){
            if(Files.isDirectory(folder))try(var paths=Files.list(folder)){paths.filter(Files::isRegularFile).filter(p->p.toString().toLowerCase(Locale.ROOT).matches(".*\\.(ttf|otf|ttc)$")).forEach(p->result.add(Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().relativize(p.toAbsolutePath()).toString()));}catch(java.io.IOException ignored){}
        }
        return List.copyOf(result);
    }
    public static final class SplitCollection extends FontCollection {
        final FontCollection fallback;private final Selection selected;
        SplitCollection(FontCollection fallback,Selection selected){super(families(fallback,selected));this.fallback=fallback;this.selected=selected;}
        @Override public boolean equals(Object other){return this==other||other instanceof SplitCollection s&&fallback.equals(s.fallback)&&selected.equals(s.selected);}
        @Override public int hashCode(){return 31*fallback.hashCode()+selected.hashCode();}
        private static FontFamily[] families(FontCollection f,Selection s){var families=new LinkedHashSet<>(f.getFamilies());families.addAll(s.han);families.addAll(s.roman);return families.toArray(FontFamily[]::new);}
        public float scale(int cp){return FontSizing.scale(cp,(float)selected.chineseScale,(float)selected.latinScale);}
        public List<FontFamily> preferred(int cp,int variation){
            if(variation==0xfe0f)return null;
            var family=switch(FontSettings.script(cp)){case 1->selected.han;case 2->selected.roman;default->List.<FontFamily>of();};
            return !family.isEmpty()&&family.getFirst().hasGlyph(cp,variation)?family:null;
        }
    }
}

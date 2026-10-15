package dev.sanctuaryorbs;

import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;

/** Global font controls for the embedded text engine. */
public final class GlobalFonts {
    public static boolean available(){return ModernFontBridge.enabled();}
    public static List<String> choices(boolean chinese){return available()?ModernFontBridge.choices(chinese):List.of();}
    public static void reload(){if(available())ModernFontBridge.reload();}
    public static void apply(String chinese,String latin,Consumer<String> result){
        var settings=OrbHudClient.config.fonts;
        apply(chinese,latin,settings.chineseScale,settings.latinScale,result);
    }
    public static void apply(String chinese,String latin,double chineseScale,double latinScale,Consumer<String> result){
        if(!available()){result.accept(UiText.of("ui.fonts.missing").getString());return;}
        ModernFontBridge.apply(chinese,latin,chineseScale,latinScale,result);
    }
}

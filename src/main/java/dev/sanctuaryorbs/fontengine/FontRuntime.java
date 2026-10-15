package dev.sanctuaryorbs.fontengine;

import dev.sanctuaryorbs.fontengine.text.*;
import icyllis.modernui.graphics.text.FontFamily;
import icyllis.modernui.text.Typeface;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.apache.logging.log4j.*;
import java.nio.file.*;
import java.util.*;

/** LUS lifecycle/configuration for the embedded text engine; no Modern UI mod bootstrap. */
public final class FontRuntime {
    public static final String ID="sanctuary_orbs";
    public static final Logger LOGGER=LogManager.getLogger("LUS Text Engine");
    public static final Marker MARKER=MarkerManager.getMarker("LusText");
    private static final FontRuntime INSTANCE=new FontRuntime();
    private static volatile Typeface fallback;
    private static int previousGuiScale=-1;
    public static FontRuntime getInstance(){return INSTANCE;}
    public static Identifier location(String path){return Identifier.fromNamespaceAndPath(ID,path);}
    public static boolean isTextEngineEnabled(){return true;}
    public static boolean areShadersEnabled(){return FabricLoader.getInstance().isModLoaded("iris");}
    public static Locale getSelectedLocale(){
        var mc=Minecraft.getInstance();
        return mc!=null&&mc.getLanguageManager()!=null?Locale.forLanguageTag(mc.getLanguageManager().getSelected().replace('_','-')):Locale.getDefault();
    }
    public static Typeface getSelectedTypeface(){
        if(fallback==null)INSTANCE.loadTypeface();
        return fallback;
    }
    public synchronized void loadTypeface(){
        if(fallback!=null)return;
        var families=new LinkedHashSet<FontFamily>();
        var root=FabricLoader.getInstance().getGameDir();
        for(String file:List.of("config/lus/fonts/HarmonyOS_Sans_SC_Regular.ttf","config/ModernUI/fonts/HarmonyOS_Sans_SC_Regular.ttf")){
            Path p=root.resolve(file);
            if(Files.isRegularFile(p))try{families.add(FontFamily.createFamily(p.toFile(),false));break;}
            catch(Exception e){LOGGER.warn("Cannot load fallback font {}",p,e);}
        }
        families.addAll(Typeface.SANS_SERIF.getFamilies());
        fallback=Typeface.createTypeface(families.toArray(FontFamily[]::new));
    }
    public void reloadTypeface(){loadTypeface();}
    public static void init(){
        FontResourceManager.getInstance();
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(mc.getWindow()==null)return;
            var engine=TextLayoutEngine.getInstance();
            int scale=(int)mc.getWindow().getGuiScale();
            engine.onWindowResize(mc.getWindow().getWidth(),mc.getWindow().getHeight(),scale,previousGuiScale);
            previousGuiScale=scale;
            engine.onEndClientTick();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc->FontResourceManager.getInstance().close());
        LOGGER.info("Initialized embedded LUS text engine (Modern UI-derived)");
    }
}

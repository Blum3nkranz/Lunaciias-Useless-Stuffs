package dev.sanctuaryorbs.itemlist;

import java.lang.reflect.*;
import me.shedaniel.rei.api.client.REIRuntime;
import me.shedaniel.rei.api.common.plugins.PluginManager;
import me.shedaniel.rei.api.common.registry.ReloadStage;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** Version-limited optional REI glue; only this class uses the non-public reload coordinator. */
public final class ReiBridge {
    private static final java.util.concurrent.atomic.AtomicBoolean requested=new java.util.concurrent.atomic.AtomicBoolean();
    private static boolean inFlight;
    private static Method reloadMethod,runningTasks;
    private static Object interruption;
    private static boolean resolved;
    private static Method mutableGenerators;
    private static boolean generatorsResolved;
    /** REI 26.1.819 keeps global generators after categories are cleared. Skyblocker 6.10.4
     * leaves its two generators behind when disabled, causing missing-category crashes.
     * Only at provider registration, remove those inactive instances; never edit its settings. */
    static void removeInactiveUpstreamGenerators(me.shedaniel.rei.api.client.registry.display.DisplayRegistry registry){
        var stale=registry.getGlobalDisplayGenerators().stream().anyMatch(g->upstreamGenerator(g.getClass().getName()));
        if(!stale)return;
        try{
            if(!generatorsResolved){generatorsResolved=true;mutableGenerators=registry.getClass().getMethod("globalDisplayGenerators");}
            if(mutableGenerators!=null)((java.util.List<?>)mutableGenerators.invoke(registry)).removeIf(g->upstreamGenerator(g.getClass().getName()));
        }catch(ReflectiveOperationException|RuntimeException e){ItemListFeature.LOG.warn("REI inactive Skyblocker generator cleanup unavailable",e);}
    }
    private static boolean upstreamGenerator(String name){return name.equals("de.hysky.skyblocker.compatibility.rei.recipe.SkyblockRecipeDisplayGenerator")||name.equals("de.hysky.skyblocker.compatibility.rei.info.SkyblockInfoDisplayGenerator");}
    public static void requestReload(){requested.set(true);}
    public static void tick(){
        if(!requested.get()&&!inFlight)return;
        if(!resolved){resolved=true;try{var type=Class.forName("me.shedaniel.rei.impl.common.plugins.ReloadInterruptionContext");interruption=type.getMethod("ofNever").invoke(null);var manager=Class.forName("me.shedaniel.rei.impl.common.plugins.ReloadManagerImpl");reloadMethod=manager.getMethod("reloadPlugins",ReloadStage.class,type);runningTasks=manager.getMethod("countRunningReloadTasks");}catch(ReflectiveOperationException e){ItemListFeature.LOG.warn("REI reload API changed; reconnect to refresh catalogue",e);}}
        if(reloadMethod==null||runningTasks==null){requested.set(false);inFlight=false;return;}
        try{
        // areAnyReloading alone misses queued jobs and gaps between stages at startup.
        if(PluginManager.areAnyReloading()||((Number)runningTasks.invoke(null)).intValue()>0)return;
        if(inFlight){
            inFlight=false;
            // Registry reload removes the active renderer provider. REI binds it on Screen INIT_POST.
            // Reinitialize container geometry after END without replacing/closing its server menu.
            if(Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen)screen.resize(screen.width,screen.height);
            REIRuntime.getInstance().getOverlay().ifPresent(o->o.queueReloadOverlay());
        }
        // A null stage is REI's full reload: START and END run in one queued job.
        // New requests during that job remain pending rather than resetting its phase.
        if(requested.getAndSet(false)){ItemListFeature.freezeProvider();reloadMethod.invoke(null,null,interruption);inFlight=true;}
        }catch(ReflectiveOperationException e){requested.set(false);inFlight=false;ItemListFeature.LOG.warn("REI reload failed",e);}
    }
}

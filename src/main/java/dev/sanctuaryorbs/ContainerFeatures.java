package dev.sanctuaryorbs;

import java.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Small adapter on LUS's existing lifecycle; no second module framework or input event bus. */
public final class ContainerFeatures {
    private static final Map<String,KeyMapping> keys=new LinkedHashMap<>();
    private static Object screen,level;
    private static boolean changed;
    public static boolean key(net.minecraft.client.input.KeyEvent event,int action){
        var mc=Minecraft.getInstance();if(!(mc.screen instanceof AbstractContainerScreen<?>)||InventorySearch.focused())return false;
        for(var e:keys.entrySet())if(e.getValue().matches(event)){if(action==org.lwjgl.glfw.GLFW.GLFW_PRESS)shortcut(e.getKey());return action!=org.lwjgl.glfw.GLFW.GLFW_RELEASE;}return false;
    }
    public static boolean mouse(net.minecraft.client.input.MouseButtonEvent event,int action){
        var mc=Minecraft.getInstance();if(!(mc.screen instanceof AbstractContainerScreen<?>)||InventorySearch.focused()||action!=org.lwjgl.glfw.GLFW.GLFW_PRESS)return false;
        for(var e:keys.entrySet())if(e.getValue().matchesMouse(event)){shortcut(e.getKey());return true;}return false;
    }
    private static void shortcut(String id){
// #if CHEAT
        if(id.equals("experiments_start")){AutoExperiments.startOrPause();return;}
// #endif
        toggle(id);
    }
    public static void init(KeyMapping.Category category){for(String id:List.of("storage","search","leftclicker","rightclicker","experiments","experiments_start"))if(BuildEdition.feature(id.equals("experiments_start")?"experiments":id))keys.put(id,KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sanctuary_orbs."+id,InputConstants.UNKNOWN.getValue(),category)));}
    public static boolean enabled(String id){var c=OrbHudClient.config;return switch(id){case "storage"->c.storage.enabled;case "search"->c.inventorySearch.enabled;
// #if CHEAT
        case "leftclicker"->c.leftClicker.enabled;case "rightclicker"->c.rightClicker.enabled;case "experiments"->c.experiments.enabled;
// #endif
        default->false;};}
    public static boolean owns(String id){return Set.of("storage","search","leftclicker","rightclicker","experiments").contains(id);}
    public static void toggle(String id){var c=OrbHudClient.config;switch(id){case "storage"->c.storage.enabled=!c.storage.enabled;case "search"->{c.inventorySearch.enabled=!c.inventorySearch.enabled;InventorySearch.reset();}
// #if CHEAT
        case "leftclicker"->c.leftClicker.enabled=!c.leftClicker.enabled;case "rightclicker"->c.rightClicker.enabled=!c.rightClicker.enabled;case "experiments"->{c.experiments.enabled=!c.experiments.enabled;AutoExperiments.reset();}
// #endif
        default->{return;}}
        c.save();NotificationHud.show(id+".title",enabled(id));
    }
    public static void message(String text){StorageOverlay.message(text);
// #if CHEAT
        AutoClicker.message(text);
// #endif
    }
    public static void updated(int container){updated(container,true);}
    public static void updated(int container,boolean complete){var mc=Minecraft.getInstance();if(mc.screen instanceof AbstractContainerScreen<?> s&&s.getMenu().containerId==container){changed=true;if(complete)StorageOverlay.received(s.getMenu());
// #if CHEAT
        AutoExperiments.updated();
// #endif
    }}
    public static void tick(Minecraft mc){
        if(level!=mc.level){level=mc.level;StorageOverlay.worldChanged();
// #if CHEAT
            AutoFishing.reset();AutoClicker.reset();AutoExperiments.reset();
// #endif
        }
        if(screen!=mc.screen){StorageOverlay.screenClosed();screen=mc.screen;changed=true;InventorySearch.reset();
// #if CHEAT
            AutoClicker.reset();AutoExperiments.screenChanged();if(mc.screen!=null)AutoFishing.pause();
// #endif
        }
        for(var e:keys.entrySet())while(e.getValue().consumeClick()){
// #if CHEAT
            if(e.getKey().equals("experiments_start")){AutoExperiments.startOrPause();continue;}
// #endif
            if(!(mc.screen instanceof LusScreen)&&!InventorySearch.focused())toggle(e.getKey());
        }
        StorageOverlay.tick();if(changed){changed=false;StorageOverlay.updated();}
// #if CHEAT
        AutoFishing.tick(mc);AutoExperiments.tick(mc);AutoClicker.tick(mc);
// #endif
    }
    public static void manualClick(){
// #if CHEAT
        AutoExperiments.manual();
// #endif
    }
    public static void reset(){StorageOverlay.reset();InventorySearch.reset();screen=level=null;changed=false;
// #if CHEAT
        AutoFishing.reset();AutoClicker.reset();AutoExperiments.reset();
// #endif
    }
}

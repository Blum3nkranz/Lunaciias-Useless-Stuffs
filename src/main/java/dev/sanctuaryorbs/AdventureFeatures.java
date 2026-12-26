package dev.sanctuaryorbs;

import java.util.LinkedHashMap;
import java.util.Map;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** The three adapters share existing LUS events, not another module/event framework. */
public final class AdventureFeatures {
    private static Object level;
    private static long generation=-1;
    private static final Map<String,KeyMapping> keys=new LinkedHashMap<>();
    public static void init(KeyMapping.Category category){
        AdventureLocation.init();WaypointRenderer.init();
// #if CHEAT
HollowsScanner.init();
// #endif

        for(String id:new String[]{"fishing","hollows","corpses","hoppity","wolfslayer"})if(BuildEdition.feature(id))keys.put(id,KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sanctuary_orbs."+id,InputConstants.UNKNOWN.getValue(),category)));
    }
    public static boolean enabled(String id){return switch(id){case "fishing"->OrbHudClient.config.fishing.enabled;
// #if CHEAT
case "hollows"->OrbHudClient.config.hollows.enabled;
// #endif
case "corpses"->OrbHudClient.config.corpses.enabled;case "hoppity"->OrbHudClient.config.hoppity.enabled;case "wolfslayer"->OrbHudClient.config.wolfSlayer.enabled;default->false;};}
    public static void toggle(String id){
        switch(id){case "fishing"->OrbHudClient.config.fishing.enabled=!OrbHudClient.config.fishing.enabled;
// #if CHEAT
case "hollows"->OrbHudClient.config.hollows.enabled=!OrbHudClient.config.hollows.enabled;
// #endif
case "corpses"->OrbHudClient.config.corpses.enabled=!OrbHudClient.config.corpses.enabled;case "hoppity"->OrbHudClient.config.hoppity.enabled=!OrbHudClient.config.hoppity.enabled;case "wolfslayer"->OrbHudClient.config.wolfSlayer.enabled=!OrbHudClient.config.wolfSlayer.enabled;default->{return;}}
        if(id.equals("fishing"))FishingHelper.reset();
// #if CHEAT
        if(id.equals("hollows"))HollowsScanner.reset();
// #endif
        if(id.equals("corpses"))MineshaftCorpses.reset();
        if(id.equals("hoppity"))HoppityEggs.reset();
        if(id.equals("wolfslayer"))WolfSlayerHelper.reset();
        OrbHudClient.config.save();NotificationHud.show(id+".title",enabled(id));
    }
    public static void tick(Minecraft mc){
        if(level!=mc.level||generation!=AdventureLocation.generation()){
            // Location events can precede the new ClientLevel by several ticks. Retain the
            // authoritative packet across level replacement, but discard every observation.
            // A new location event invalidates again; disconnect clears the packet itself.
            cancel();level=mc.level;generation=AdventureLocation.generation();
        }
        for(var entry:keys.entrySet())while(entry.getValue().consumeClick())if(mc.gui.screen()==null&&mc.player!=null)toggle(entry.getKey());
        FishingHelper.tick(mc);
// #if CHEAT
HollowsScanner.tick(mc);
// #endif
MineshaftCorpses.tick(mc);
HoppityEggs.tick(mc);
WolfSlayerHelper.tick(mc);
WolfSlayerCapture.tick(mc);
WolfSlayerRenderer.prepareTextures(mc);
    }
    public static void cancel(){FishingHelper.reset();
// #if CHEAT
HollowsScanner.reset();
// #endif
MineshaftCorpses.reset();
HoppityEggs.reset();
WolfSlayerHelper.reset();
WolfSlayerCapture.stop("level_change");}
    public static void disconnect(){cancel();AdventureLocation.clear();level=null;generation=-1;}
    public static String itemId(ItemStack item){return item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getStringOr("id","");}
    public static String clean(String text){return SkyblockContext.stripFormatting(text);}
    public static void message(String key,Object... args){NotificationHud.message(key.substring(0,key.indexOf('.')),UiText.of(key,args).getString());}
}

package dev.sanctuaryorbs;

import dev.sanctuaryorbs.itemlist.ItemListFeature;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/** Shares the rendered HUD/Storage geometry with the optional REI integration. */
final class ItemListHudBridge {
    static void init(){
        ItemListFeature.setHoverProvider(ItemListHudBridge::hovered);
        ItemListFeature.setExclusionProvider(ItemListHudBridge::exclusions);
    }
    static ItemStack hovered(Screen screen,double x,double y){
        var mc=Minecraft.getInstance();
        if(mc.player==null||screen==null||InventorySearch.focused())return ItemStack.EMPTY;
        if(StorageOverlay.owns(screen)&&screen instanceof AbstractContainerScreen<?> container){
            if(StorageOverlay.equipmentAt(x,y))return hudItem(screen,x,y);
            var slot=StorageOverlay.hovered(container,x,y);
            return slot!=null?slot.getItem():StorageOverlay.previewItem(container,x,y);
        }
        if(!OrbHudClient.active())return ItemStack.EMPTY;
        if(screen instanceof AbstractContainerScreen<?> container){
            var a=(dev.sanctuaryorbs.mixin.ContainerAccess)container;
            if(x>=a.lus$left()&&x<a.lus$left()+a.lus$imageWidth()&&y>=a.lus$top()&&y<a.lus$top()+a.lus$imageHeight())return ItemStack.EMPTY;
        }else if(!(screen instanceof ChatScreen))return ItemStack.EMPTY;
        return hudItem(screen,x,y);
    }
    private static ItemStack hudItem(Screen screen,double x,double y){
        var item=InventoryHudRenderer.hovered(screen.width,screen.height,x,y);
        return item==null?ItemStack.EMPTY:item.item();
    }
    static List<ItemListFeature.Area> exclusions(Screen screen){
        if(screen==null||Minecraft.getInstance().player==null||OrbHudClient.config==null
            ||!(screen instanceof AbstractContainerScreen<?>||screen instanceof ChatScreen))return List.of();
        var result=new ArrayList<ItemListFeature.Area>();
        var config=OrbHudClient.config;
        var layout=InventoryHudRenderer.layout(config,screen.width,screen.height);
        // Search belongs to containers, independently of Better Health Bar and SkyBlock detection.
        if(screen instanceof AbstractContainerScreen<?> &&config.inventorySearch.enabled)add(result,layout.bounds(HudComponent.SEARCH));
        boolean hud=OrbHudClient.active();
        if(hud&&(OrbHudClient.preview||OrbHudClient.STATE.health!=null&&OrbHudClient.STATE.mana!=null))
            for(var component:new HudComponent[]{HudComponent.HEALTH,HudComponent.MANA,HudComponent.EXPERIENCE})
                if(layout.enabled(component))add(result,layout.bounds(component));
        if(StorageOverlay.owns(screen)&&screen instanceof AbstractContainerScreen<?> container){
            for(var r:StorageOverlay.exclusionBounds(container))add(result,r);
            return result;
        }
        if(!hud)return result;
        if(config.inventoryHud.inventoryOverallOpacity>0){
            for(var component:new HudComponent[]{HudComponent.INVENTORY,HudComponent.EQUIPMENT})
                if(layout.enabled(component))add(result,layout.bounds(component));
            add(result,layout.petProgressBounds());
        }
        if(layout.enabled(HudComponent.HOTBAR))add(result,layout.bounds(HudComponent.HOTBAR));
        // Notifications are intentionally hidden while a screen is open; their editor placeholder
        // must not reserve a permanent empty rectangle in REI's container/chat overlay.
        return result;
    }
    private static void add(List<ItemListFeature.Area> areas,HudLayout.Rect r){
        if(r!=null)areas.add(new ItemListFeature.Area((int)Math.floor(r.x()),(int)Math.floor(r.y()),(int)Math.ceil(r.width()),(int)Math.ceil(r.height())));
    }
    private ItemListHudBridge(){}
}

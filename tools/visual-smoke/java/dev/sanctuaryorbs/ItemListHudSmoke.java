package dev.sanctuaryorbs;

import dev.sanctuaryorbs.itemlist.ItemListFeature;
import java.util.List;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import dev.sanctuaryorbs.core.ItemListHudBridge;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.EquipmentPetCache;
import dev.sanctuaryorbs.hud.EquipmentPetData;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.storage.StorageOverlay;

/** Native optional-REI geometry checks; no REI API or network connection is required. */
final class ItemListHudSmoke {
    private ItemListHudSmoke(){}
    static void run(VisualSmoke s)throws Exception {
        var savedConfig=OrbHudClient.config;boolean savedPreview=OrbHudClient.preview;
        var savedScreen=s.mc.gui.screen();var savedMenu=s.mc.player.containerMenu;
        var data=EquipmentPetCache.class.getDeclaredField("DATA");data.setAccessible(true);var savedData=data.get(null);
        var server=net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl.class.getDeclaredField("serverData");server.setAccessible(true);var savedServer=server.get(s.mc.getConnection());
        try {
            data.set(null,new EquipmentPetData<ItemStack>(ItemStack::matches));
            var c=new OrbConfig();OrbHudClient.config=c;OrbHudClient.preview=true;
            c.lifeOrb=c.manaOrb=c.experienceBar=false;
            s.mc.gui.setScreen(new ChatScreen("",false));
            s.check(ItemListHudBridge.exclusions(s.mc.gui.screen()).isEmpty(),"invisible notification placeholder does not reserve a REI area");
            c.inventorySearch.enabled=true;
            s.check(ItemListHudBridge.exclusions(s.mc.gui.screen()).isEmpty(),"container-only search does not reserve an area in chat");
            c.enabled=false;s.mc.player.containerMenu=s.mc.player.inventoryMenu;s.mc.gui.setScreen(new InventoryScreen(s.mc.player));
            var layout=InventoryHudRenderer.layout(c,s.mc.gui.screen().width,s.mc.gui.screen().height);
            s.check(ItemListHudBridge.exclusions(s.mc.gui.screen()).equals(List.of(area(layout.bounds(HudComponent.SEARCH)))),"inventory search reserves its visible area even with Better Health Bar disabled");
            c.enabled=true;c.inventoryHud.enabled=c.inventoryHud.equipment=c.inventoryHud.petProgress=true;
            c.inventoryHud.inventoryOverallOpacity=0;
            var menu=ChestMenu.sixRows(159,s.mc.player.getInventory());s.mc.player.containerMenu=menu;
            var screen=new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Chest"));s.mc.gui.setScreen(screen);
            layout=InventoryHudRenderer.layout(c,screen.width,screen.height);
            s.check(ItemListHudBridge.exclusions(screen).equals(List.of(area(layout.bounds(HudComponent.SEARCH)))),"fully transparent inventory, equipment and Pet frame do not reserve REI areas");
            c.inventoryHud.inventoryOverallOpacity=1;
            var visible=ItemListHudBridge.exclusions(screen);
            s.check(visible.equals(List.of(area(layout.bounds(HudComponent.SEARCH))))&&!layout.enabled(HudComponent.INVENTORY)&&!layout.enabled(HudComponent.EQUIPMENT)&&layout.petProgressBounds()==null,"ordinary chest hides item rows and Pet frame without phantom REI exclusion areas");
            var search=layout.bounds(HudComponent.SEARCH);var inv=layout.bounds(HudComponent.INVENTORY);
            InventorySearch.click(new MouseButtonEvent(search.x()+5,search.y()+5,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0)),false);
            s.check(InventorySearch.focused()&&ItemListHudBridge.hovered(screen,inv.x()+8,inv.y()+8).isEmpty(),"focused independent inventory search does not supply a REI recipe-key target");
            s.mc.player.containerMenu=s.mc.player.inventoryMenu;s.mc.gui.setScreen(new InventoryScreen(s.mc.player));
            s.check(ItemListHudBridge.exclusions(s.mc.gui.screen()).size()==1,"opening native inventory removes only the hidden HUD item regions");

            server.set(s.mc.getConnection(),new net.minecraft.client.multiplayer.ServerData("REI geometry fixture","localhost",net.minecraft.client.multiplayer.ServerData.Type.OTHER));
            c.inventorySearch.enabled=false;c.storage.enabled=true;c.storage.hudInteraction=true;c.inventoryHud.replaceHotbar=true;
            s.mc.player.containerMenu=menu;screen=new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Ender Chest (1/9)"));s.mc.gui.setScreen(screen);
            s.check(StorageOverlay.owns(screen),"Storage exclusion fixture has a confirmed local SkyBlock context");
            c.hudPositions.place(HudComponent.HOTBAR,new HudLayout.Rect(8,40,182,22),screen.width,screen.height);
            layout=InventoryHudRenderer.layout(c,screen.width,screen.height);
            var storage=StorageOverlay.exclusionBounds(screen);
            s.check(storage.contains(layout.bounds(HudComponent.INVENTORY))&&storage.contains(layout.bounds(HudComponent.HOTBAR)),"Storage excludes independently placed inventory and hotbar separately");
            s.check(storage.contains(layout.petProgressBounds()),"linked Storage excludes its visible Pet frame");
            c.storage.hudInteraction=false;storage=StorageOverlay.exclusionBounds(screen);
            s.check(!storage.contains(layout.petProgressBounds())&&!storage.contains(layout.bounds(HudComponent.EQUIPMENT)),"unlinked Storage excludes neither hidden equipment nor its Pet frame");
            c.storage.hudInteraction=true;c.inventoryHud.inventoryOverallOpacity=0;storage=StorageOverlay.exclusionBounds(screen);
            s.check(!storage.contains(layout.petProgressBounds()),"Storage excludes no invisible Pet frame at zero overall opacity");
            c.inventoryHud.inventoryOverallOpacity=1;
            c.hudPositions.place(HudComponent.INVENTORY,new HudLayout.Rect(10,80,182,62),screen.width,screen.height);
            layout=InventoryHudRenderer.layout(c,screen.width,screen.height);storage=StorageOverlay.exclusionBounds(screen);
            s.check(!layout.inventoryAtDefault()&&!storage.contains(layout.petProgressBounds()),"moving Inventory HUD disables Storage linkage without leaving a phantom Pet exclusion");
        } finally {
            server.set(s.mc.getConnection(),savedServer);data.set(null,savedData);OrbHudClient.config=savedConfig;OrbHudClient.preview=savedPreview;
            s.mc.player.containerMenu=savedMenu;s.mc.gui.setScreen(savedScreen);
        }
    }
    private static ItemListFeature.Area area(HudLayout.Rect r){return new ItemListFeature.Area((int)Math.floor(r.x()),(int)Math.floor(r.y()),(int)Math.ceil(r.width()),(int)Math.ceil(r.height()));}
}

package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import dev.sanctuaryorbs.core.LocalWrites;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.storage.StorageOverlay;

/** Native container/input regression. All menus and commands belong to the isolated local fixture. */
final class StorageRevisionSmoke {
    private static boolean interceptCommands,registered;
    private static int buttonCommands;
    private static final String PROBE="lus_inventory_buttons_probe";
    static void enqueue(VisualSmoke s){
        s.steps.add(()->{
            OrbHudClient.config=new OrbConfig();OrbHudClient.preview=true;OrbHudClient.config.storage.enabled=true;
            var menu=open(s,131,"Ender Chest (1/9)");
            StorageOverlay.message("Profile: LUS_STORAGE_REVISION");
            menu.getSlot(9).set(new ItemStack(Items.DIAMOND,6));fullPacket(s,menu);
            s.check(cached(0,0).is(Items.DIAMOND)&&cached(0,0).getCount()==6,"full content packet caches storage synchronously");
            input(s,menu,ContainerInput.PICKUP);
            s.check(menu.getSlot(9).getItem().isEmpty()&&cached(0,0).isEmpty(),"native pickup removes cached item before a tick or server echo");
            menu.setCarried(ItemStack.EMPTY);open(s,132,"Storage");StorageOverlay.screenClosed();
            s.check(cached(0,0).isEmpty(),"immediate overview reopen preserves removal without revisiting the page");
            menu=open(s,133,"Ender Chest (1/9)");fullPacket(s,menu);
            menu.setCarried(new ItemStack(Items.DIAMOND,4));
            input(s,menu,ContainerInput.PICKUP);
            s.check(cached(0,0).is(Items.DIAMOND)&&cached(0,0).getCount()==4,"native insertion enters cache without server echo");
            s.mc.getConnection().handleContainerSetSlot(new ClientboundContainerSetSlotPacket(menu.containerId,1,9,new ItemStack(Items.EMERALD,2)));
            s.check(cached(0,0).is(Items.EMERALD)&&cached(0,0).getCount()==2,"authoritative slot correction immediately replaces predicted cache");
            open(s,134,"Storage");StorageOverlay.screenClosed();LocalWrites.await();
            ((Map<?,?>)VisualSmoke.staticField(StorageOverlay.class,"contexts")).clear();
            var context=StorageOverlay.class.getDeclaredField("context");context.setAccessible(true);context.set(null,"");StorageOverlay.tick();
            s.check(cached(0,0).is(Items.EMERALD)&&cached(0,0).getCount()==2,"overview reload from disk keeps the latest server correction");
            menu=open(s,135,"Ender Chest (1/9)");StorageOverlay.updated();
            s.check(cached(0,0).is(Items.EMERALD),"uninitialized empty menu never wipes a cached storage page");
            menu.getSlot(9).set(new ItemStack(Items.EMERALD,2));fullPacket(s,menu);
            input(s,menu,ContainerInput.QUICK_MOVE);
            s.check(menu.getSlot(9).getItem().isEmpty()&&cached(0,0).isEmpty(),"native shift transfer refreshes storage cache immediately");
            fullPacket(s,menu);
            s.check(cached(0,0).isEmpty(),"authoritative empty page remains cached as empty");
            buttons(s);
            s.mc.gui.setScreen(null);s.mc.player.containerMenu=s.mc.player.inventoryMenu;StorageOverlay.reset();OrbHudClient.preview=false;
        });
    }
    private static ChestMenu open(VisualSmoke s,int id,String title){
        var menu=ChestMenu.sixRows(id,s.mc.player.getInventory());s.mc.player.containerMenu=menu;
        s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal(title)));return menu;
    }
    private static void fullPacket(VisualSmoke s,ChestMenu menu){
        s.mc.getConnection().handleContainerContent(new ClientboundContainerSetContentPacket(menu.containerId,0,menu.slots.stream().map(slot->slot.getItem().copy()).toList(),menu.getCarried().copy()));
    }
    private static void input(VisualSmoke s,ChestMenu menu,ContainerInput action){
        // Normal input follows render/hit testing; initialize that same slot map before clicking.
        StorageOverlay.hovered((AbstractContainerScreen<?>)s.mc.gui.screen(),0,0);
        s.check(StorageOverlay.slotInteractive(9),"native input targets the visible current storage page");
        s.mc.gameMode.handleContainerInput(menu.containerId,9,0,action,s.mc.player);
    }
    @SuppressWarnings("unchecked")
    private static ItemStack cached(int page,int slot)throws Exception{
        var value=((Map<?,?>)VisualSmoke.staticField(StorageOverlay.class,"pages")).get(page);
        var items=value.getClass().getDeclaredMethod("items");items.setAccessible(true);return ((List<ItemStack>)items.invoke(value)).get(slot);
    }
    private static void buttons(VisualSmoke s)throws Exception{
        if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("inventorybuttons"))return;
        if(!registered){registered=true;net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.ALLOW_COMMAND.register(command->{
            if(!interceptCommands)return true;if(PROBE.equals(command))buttonCommands++;return false;
        });}
        var type=Class.forName("com.panda.inventorybuttons.InventoryButtons");var instance=type.getField("instance");var saved=instance.get(null);
        var config=type.getConstructor().newInstance();type.getField("enabled").setBoolean(config,true);type.getField("hideInCreative").setBoolean(config,false);
        var buttonType=Class.forName("com.panda.inventorybuttons.InventoryButtons$CustomButtonData");
        var button=buttonType.getConstructor(int.class,int.class,String.class,String.class).newInstance(0,0,PROBE,"minecraft:barrier");
        var buttons=new ArrayList<>(List.of(button));type.getField("buttons").set(config,buttons);instance.set(null,config);interceptCommands=true;
        try{
            for(String title:List.of("Storage","Ender Chest (1/9)","Backpack (Slot #1)")){
                open(s,136,title);var screen=(AbstractContainerScreen<?>)s.mc.gui.screen();position(button,screen);
                s.check(StorageOverlay.owns(screen),"fixture storage recognized: "+title);
                int hidden=extract(screen);type.getField("enabled").setBoolean(config,false);int disabled=extract(screen);type.getField("enabled").setBoolean(config,true);
                s.check(hidden==disabled,"Inventory Buttons draw nothing in LUS "+title);
                int tooltip=tooltip(screen);type.getField("enabled").setBoolean(config,false);int tooltipDisabled=tooltip(screen);type.getField("enabled").setBoolean(config,true);
                s.check(tooltip==tooltipDisabled,"native tooltip path cannot redraw Inventory Buttons in "+title);
                buttonCommands=0;click(screen);
                s.check(buttonCommands==0,"hidden Inventory Buttons cannot send a command in "+title);
            }
            OrbHudClient.config.storage.enabled=false;var screen=(AbstractContainerScreen<?>)s.mc.gui.screen();
            type.getField("enabled").setBoolean(config,false);int disabled=extract(screen);type.getField("enabled").setBoolean(config,true);
            s.check(extract(screen)==disabled+1,"disabling LUS storage restores the button model");buttonCommands=0;click(screen);
            s.check(buttonCommands==1,"disabling LUS storage restores button clicks");
            OrbHudClient.config.storage.enabled=true;s.mc.player.containerMenu=s.mc.player.inventoryMenu;s.mc.gui.setScreen(new InventoryScreen(s.mc.player));screen=(AbstractContainerScreen<?>)s.mc.gui.screen();position(button,screen);
            type.getField("enabled").setBoolean(config,false);disabled=extract(screen);type.getField("enabled").setBoolean(config,true);
            s.check(extract(screen)==disabled+1,"ordinary inventory keeps Inventory Buttons with LUS storage enabled");buttonCommands=0;click(screen);
            s.check(buttonCommands==1,"ordinary inventory keeps Inventory Buttons click handling");
            s.check(type.getField("enabled").getBoolean(config)&&type.getField("buttons").get(config)==buttons,"LUS never changes Inventory Buttons settings or button list");
        }finally{interceptCommands=false;instance.set(null,saved);}
    }
    private static void position(Object button,AbstractContainerScreen<?> screen)throws Exception{
        var accessor=Class.forName("com.panda.inventorybuttons.mixin.client.HandledScreenAccessor");
        int left=(int)accessor.getMethod("getXPosition").invoke(screen),top=(int)accessor.getMethod("getYPosition").invoke(screen);
        int width=(int)accessor.getMethod("getBackgroundWidth").invoke(screen),height=(int)accessor.getMethod("getBackgroundHeight").invoke(screen);
        var type=button.getClass();type.getField("anchorRight").setBoolean(button,true);type.getField("anchorBottom").setBoolean(button,true);
        type.getField("x").setInt(button,screen.width-left-width-22);type.getField("y").setInt(button,screen.height-top-height-22);
    }
    private static int extract(AbstractContainerScreen<?> screen){
        var state=new GuiRenderState();screen.extractRenderStateWithTooltipAndSubtitles(new GuiGraphicsExtractor(net.minecraft.client.Minecraft.getInstance(),state,0,0),0,0,0);
        int[] count={0};state.forEachItem(item->count[0]++);return count[0];
    }
    private static int tooltip(AbstractContainerScreen<?> screen){
        var state=new GuiRenderState();((dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor)screen).lus$tooltip(new GuiGraphicsExtractor(net.minecraft.client.Minecraft.getInstance(),state,0,0),0,0);
        int[] count={0};state.forEachItem(item->count[0]++);return count[0];
    }
    private static void click(AbstractContainerScreen<?> screen){
        var event=new MouseButtonEvent(screen.width-18,screen.height-18,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));screen.mouseClicked(event,false);screen.mouseReleased(event);
    }
}

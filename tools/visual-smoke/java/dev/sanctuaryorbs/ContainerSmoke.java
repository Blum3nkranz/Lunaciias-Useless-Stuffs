package dev.sanctuaryorbs;

import java.util.*;
import java.lang.reflect.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.LocalWrites;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudEditorScreen;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.storage.ContainerFeatures;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.storage.StorageOverlay;
import dev.sanctuaryorbs.ui.ClickGuiConfig;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.UiLanguage;

/** Offline real-screen fixture; never connects to Hypixel or sends commands to another player. */
final class ContainerSmoke {
    static void enqueue(VisualSmoke s){
        for(var style:ClickGuiConfig.Style.values())for(var language:List.of(UiLanguage.ZH_CN,UiLanguage.EN_US))for(String section:List.of("storage","search","leftclicker","rightclicker","experiments"))if(BuildEdition.feature(section)){
            s.steps.add(()->{OrbHudClient.config.clickGui.style=style;OrbHudClient.config.language=language;s.mc.gui.setScreen(new LusScreen(section,null,false,""));});
            s.steps.add(()->{s.check(OptimizationSmoke.widget(s,section+".enabled")!=null,"new module control "+section+" "+style+" "+language);s.shot("0911-"+section+"-"+style+"-"+language);});
        }
        s.steps.add(()->{
            s.check(s.mc.hasSingleplayerServer(),"container tests remain on integrated server");
            var field=net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl.class.getDeclaredField("serverData");field.setAccessible(true);
            field.set(s.mc.getConnection(),new net.minecraft.client.multiplayer.ServerData("offline fixture","localhost",net.minecraft.client.multiplayer.ServerData.Type.OTHER));
            OrbHudClient.config=new OrbConfig();OrbHudClient.preview=true;var c=OrbHudClient.config;c.storage.enabled=true;c.inventorySearch.enabled=true;c.inventoryHud.enabled=c.inventoryHud.equipment=c.inventoryHud.replaceHotbar=true;c.language=UiLanguage.ZH_CN;
            c.hudPositions.place(HudComponent.EQUIPMENT,new HudLayout.Rect(4,52,182,22),s.mc.getWindow().getGuiScaledWidth(),s.mc.getWindow().getGuiScaledHeight());
            c.hudPositions.place(HudComponent.HOTBAR,new HudLayout.Rect(4,170,182,22),s.mc.getWindow().getGuiScaledWidth(),s.mc.getWindow().getGuiScaledHeight());
            var menu=ChestMenu.sixRows(91,s.mc.player.getInventory());s.mc.player.containerMenu=menu;
            for(int i=9;i<54;i++){var stack=new ItemStack(i%2==0?Items.DIAMOND:Items.EMERALD,i);menu.getSlot(i).set(stack);}
            s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Ender Chest (1/9)")));ContainerFeatures.updated(91);
        });
        s.steps.add(()->{
            var screen=(AbstractContainerScreen<?>)s.mc.gui.screen();s.check(StorageOverlay.active(),"recognized storage owns only its real container");
            if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("noammaddons")){
                var type=Class.forName("com.github.noamm9.features.impl.general.storageoverlay.StorageOverlay");var feature=type.getField("INSTANCE").get(null);
                var enabled=type.getSuperclass().getDeclaredField("enabled");enabled.setAccessible(true);boolean before=enabled.getBoolean(feature);
                var skyblock=Class.forName("com.github.noamm9.utils.location.LocationUtils").getField("inSkyblock");boolean sky=skyblock.getBoolean(null);
                try{enabled.setBoolean(feature,true);skyblock.setBoolean(null,true);
                    s.check(type.getMethod("onScreenChange",net.minecraft.client.gui.screens.Screen.class,net.minecraft.client.gui.screens.Screen.class).invoke(null,null,screen)==null,"LUS prevents Noamm replacing owned storage screen");
                    s.check(type.getMethod("activeFor",ContainerScreen.class).invoke(null,screen)==null,"Noamm storage overlay cannot also capture LUS container");
                    s.check(enabled.getBoolean(feature),"Noamm enabled setting is unchanged by arbitration");
                }finally{enabled.setBoolean(feature,before);skyblock.setBoolean(null,sky);}
            }
            var g=new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0);screen.extractRenderState(g,0,0,0);
            var layout=HudLayout.resolve(OrbHudClient.config,screen.width,screen.height);var inv=layout.bounds(HudComponent.INVENTORY);var gear=layout.bounds(HudComponent.EQUIPMENT);
            var target=StorageOverlay.hovered(screen,inv.x()+5,inv.y()+5);
            s.check(target!=null&&target.container==s.mc.player.getInventory()&&target.getContainerSlot()==9,"HUD inventory points to actual inventory slot nine");
            s.check(StorageOverlay.hovered(screen,gear.x()+5,gear.y()+5)==null,"armor and pet row has no interactive slot");
            s.check(StorageOverlay.equipmentAt(gear.x()+5,gear.y()+5),"equipment blocks click-through");
            s.check(screen.mouseClicked(new MouseButtonEvent(gear.x()+5,gear.y()+5,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0)),false),"equipment press consumed");
            s.check(screen.mouseReleased(new MouseButtonEvent(gear.x()+5,gear.y()+5,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0))),"equipment release consumed");
            var originalMode=s.mc.gameMode;var spy=new InputSpy(s);s.mc.gameMode=spy;
            try{
                var click=new MouseButtonEvent(inv.x()+5,inv.y()+5,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));
                screen.mouseClicked(click,false);screen.mouseReleased(click);
                s.check(spy.clicks>0&&spy.slot==target.index,"native screen pickup sends mapped player slot");
                s.check(!screen.getMenu().getCarried().isEmpty(),"native pickup moves real stack onto cursor");
                int before=spy.clicks;
                var blocked=new MouseButtonEvent(gear.x()+5,gear.y()+5,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));screen.mouseClicked(blocked,false);screen.mouseDragged(blocked,5,5);screen.mouseReleased(blocked);
                s.check(spy.clicks==before&&!screen.getMenu().getCarried().isEmpty(),"read-only equipment cannot receive carried stack or drag");
                screen.mouseClicked(click,false);screen.mouseReleased(click);s.check(screen.getMenu().getCarried().isEmpty(),"second native pickup returns stack to real inventory");
                s.mc.player.getInventory().setItem(14,ItemStack.EMPTY);s.mc.player.getInventory().setItem(15,ItemStack.EMPTY);screen.getMenu().setCarried(new ItemStack(Items.EMERALD,12));
                var first=new MouseButtonEvent(inv.x()+105,inv.y()+5,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));var second=new MouseButtonEvent(inv.x()+125,inv.y()+5,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));
                screen.mouseClicked(first,false);screen.mouseDragged(first,1,0);screen.mouseDragged(second,20,0);screen.mouseReleased(second);
                s.check(s.mc.player.getInventory().getItem(14).getCount()==6&&s.mc.player.getInventory().getItem(15).getCount()==6,"native quick-craft distributes items across mapped HUD slots");
            }finally{s.mc.gameMode=originalMode;}
            StorageOverlay.message("Profile: LUS_0911_FIXTURE");StorageOverlay.updated();StorageOverlay.screenClosed();
            LocalWrites.await();
            var saved=(Map<?,?>)VisualSmoke.staticField(StorageOverlay.class,"pages");s.check(saved.containsKey(0),"confirmed server page enters profile cache");
            var snapshot=saved.get(0);((Map<?,?>)VisualSmoke.staticField(StorageOverlay.class,"contexts")).clear();
            var context=StorageOverlay.class.getDeclaredField("context");context.setAccessible(true);context.set(null,"");StorageOverlay.tick();
            var loaded=(Map<?,?>)VisualSmoke.staticField(StorageOverlay.class,"pages");s.check(loaded.containsKey(0)&&loaded.get(0)!=snapshot,"storage snapshot reloads through disk codec");
            var items=loaded.get(0).getClass().getDeclaredMethod("items");items.setAccessible(true);var stacks=(List<ItemStack>)items.invoke(loaded.get(0));s.check(ItemStack.matches(stacks.getFirst(),screen.getMenu().getSlot(9).getItem()),"restart codec preserves complete native ItemStack");
            StorageOverlay.message("Profile: LUS_0911_OTHER");StorageOverlay.tick();s.check(((Map<?,?>)VisualSmoke.staticField(StorageOverlay.class,"pages")).isEmpty(),"different confirmed profile never sees previous pages");
            StorageOverlay.message("Profile: LUS_0911_FIXTURE");StorageOverlay.tick();
            InventorySearch.setQuery("diamond && (diamond || emerald)");s.check(InventorySearch.matches(new ItemStack(Items.DIAMOND)),"native item search matches diamond");s.check(!InventorySearch.matches(new ItemStack(Items.EMERALD)),"native item search excludes emerald");
            s.shot("0911-storage-hud-interaction");
            long start=System.nanoTime();for(int i=0;i<100;i++)screen.extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            System.out.println("LUS_STORAGE_EXTRACT_MEAN_MS "+((System.nanoTime()-start)/100_000_000d));
            long builds=(long)VisualSmoke.staticField(StorageOverlay.class,"geometryBuilds");
            for(int i=0;i<200;i++)StorageOverlay.hovered(screen,inv.x()+5,inv.y()+5);
            s.check((long)VisualSmoke.staticField(StorageOverlay.class,"geometryBuilds")==builds,"repeated slot hit testing reuses geometry without rebuilding");
            for(int i=0;i<100;i++){StorageOverlay.tick();StorageOverlay.updated();StorageOverlay.hovered(screen,inv.x()+5,inv.y()+5);}
            s.check((long)VisualSmoke.staticField(StorageOverlay.class,"geometryBuilds")==builds,"100 unchanged storage ticks and item packets retain geometry");
            var config=OrbHudClient.config;
            config.hudPositions.place(HudComponent.INVENTORY,new HudLayout.Rect(4,100,182,62),screen.width,screen.height);
            screen.extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            s.check(!(boolean)VisualSmoke.staticField(StorageOverlay.class,"hudInventory")&&!(boolean)VisualSmoke.staticField(StorageOverlay.class,"hudHotbar")&&config.storage.hudInteraction,"moved Inventory HUD disables linkage without changing configured switch");
            var embedded=StorageOverlay.hovered(screen,(screen.width-182)/2d+5,screen.height-96+5);
            s.check(embedded!=null&&embedded.container==s.mc.player.getInventory()&&embedded.getContainerSlot()==9,"moved HUD uses actual embedded inventory slots");
            var embeddedSpy=new InputSpy(s);s.mc.gameMode=embeddedSpy;
            try{
                var click=new MouseButtonEvent((screen.width-182)/2d+5,screen.height-96+5,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));
                screen.mouseClicked(click,false);screen.mouseReleased(click);
                s.check(embeddedSpy.clicks>0&&embeddedSpy.slot==embedded.index,"moved HUD fallback pickup sends the real embedded inventory slot");
                screen.mouseClicked(click,false);screen.mouseReleased(click);
                s.check(screen.getMenu().getCarried().isEmpty(),"moved HUD fallback returns carried items to the real slot");
            }finally{s.mc.gameMode=originalMode;}
            config.hudPositions.reset(HudComponent.INVENTORY);
            screen.extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            s.check((boolean)VisualSmoke.staticField(StorageOverlay.class,"hudInventory")&&StorageOverlay.hovered(screen,inv.x()+5,inv.y()+5).getContainerSlot()==9,"reset Inventory HUD restores linkage and exact slot mapping");
            var tip=InventoryHudRenderer.hovered(screen.width,screen.height,inv.x()+5,inv.y()+5);
            s.check(tip!=null&&tip.item()==s.mc.player.getInventory().getItem(9),"HUD tooltip uses actual inventory ItemStack");
            s.check(InventoryHudRenderer.hovered(screen.width,screen.height,inv.x()+1,inv.y()+1)==null,"HUD gaps do not expose an unrelated tooltip");
            InventoryHudRenderer.renderTooltip(g,(int)inv.x()+5,(int)inv.y()+5);
            OrbHudClient.config.storage.hudInteraction=false;screen.extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            var fallback=StorageOverlay.hovered(screen,(screen.width-182)/2d+5,screen.height-96+5);
            s.check(fallback!=null&&fallback.getContainerSlot()==9,"disabled HUD interaction uses embedded inventory");
            var oldHotbar=layout.bounds(HudComponent.HOTBAR);
            var old=StorageOverlay.hovered(screen,oldHotbar.x()+5,oldHotbar.y()+5);s.check(old==null||old.container!=s.mc.player.getInventory(),"disabled HUD area does not retain old player-slot map");
        });
        s.steps.add(()->{s.shot("0911-storage-embedded");OrbHudClient.config.storage.enabled=false;s.mc.gui.screen().extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);s.check(!StorageOverlay.active(),"disabling storage restores vanilla container rendering");});
        s.steps.add(()->{
            var screen=(AbstractContainerScreen<?>)s.mc.gui.screen();var r=HudLayout.resolve(OrbHudClient.config,screen.width,screen.height).bounds(HudComponent.SEARCH);
            s.check(screen.mouseClicked(new MouseButtonEvent(r.x()+8,r.y()+8,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0)),false),"container search input receives focus");
            screen.keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_A,'a',com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL));screen.charTyped(new CharacterEvent('2'));screen.charTyped(new CharacterEvent('*'));screen.charTyped(new CharacterEvent('3'));
            s.check(InventorySearch.query().equals("2*3"),"search handles native Ctrl+A and character input");
            screen.keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE,0,0));s.check(!InventorySearch.focused(),"first Escape unfocuses search without closing container");
            s.mc.gui.setScreen(new HudEditorScreen(null));s.shot("0911-search-position-editor");
        });
        s.steps.add(()->{
            s.mc.gameMode.setLocalMode(net.minecraft.world.level.GameType.SURVIVAL);s.mc.player.containerMenu=s.mc.player.inventoryMenu;
            s.mc.gui.setScreen(new InventoryScreen(s.mc.player));InventorySearch.reset();
            var screen=s.mc.gui.screen();screen.extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            s.check(VisualSmoke.staticField(InventorySearch.class,"owner")==screen,"survival inventory actually extracts search field despite recipe-book path");
            screen.keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_F,'f',com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL));s.check(InventorySearch.focused(),"inventory Ctrl+F focuses exactly once");
            screen.keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_A,'a',com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL));for(char c:"diamond".toCharArray())screen.charTyped(new CharacterEvent(c));
            s.check(InventorySearch.query().equals("diamond"),"inventory recipe book cannot steal search characters");
            screen.keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE,0,0));s.check(!InventorySearch.focused()&&s.mc.gui.screen()==screen,"inventory first Escape unfocuses search");
        });
        s.steps.add(()->{
            s.shot("0911-fix-inventory-search");
            var c=OrbHudClient.config;c.storage.enabled=true;c.storage.columns=2;c.storage.scale=.75;
            var menu=ChestMenu.sixRows(94,s.mc.player.getInventory());s.mc.player.containerMenu=menu;
            for(int i=9;i<18;i++){var stack=new ItemStack(i==9?Items.STAINED_GLASS_PANE.purple():Items.STAINED_GLASS_PANE.red());stack.set(DataComponents.CUSTOM_NAME,Component.literal(i==9?"Ender Chest Page 1":"Locked Page"));menu.getSlot(i).set(stack);}
            s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Storage")));ContainerFeatures.updated(94);StorageOverlay.updated();
            s.mc.gui.screen().extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            var tiles=(Map<Integer,HudLayout.Rect>)VisualSmoke.staticField(StorageOverlay.class,"tiles");
            s.check(tiles.containsKey(0)&&tiles.keySet().stream().noneMatch(i->i>0&&i<9),"locked Ender Chest pages removed from layout and hitboxes");
            s.check(Math.abs(tiles.get(0).width()-184*.75)<.01,"configured storage scale controls preview geometry");
            s.check(tiles.get(0).y()==tiles.get(9).y()&&tiles.get(10).y()>tiles.get(0).y(),"two columns pack remaining pages without locked gaps");
        });
        s.steps.add(()->{
            s.shot("0911-fix-storage-columns");s.mc.gui.setScreen(null);s.mc.player.containerMenu=s.mc.player.inventoryMenu;
            long start=System.nanoTime();for(int i=0;i<150;i++)InventoryHudRenderer.render(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),false);
            System.out.println("LUS_INVENTORY_HUD_EXTRACT_MEAN_MS "+((System.nanoTime()-start)/150_000_000d));
            long builds=(long)VisualSmoke.staticField(StorageOverlay.class,"geometryBuilds");
            for(int i=0;i<100;i++)StorageOverlay.tick();s.check((long)VisualSmoke.staticField(StorageOverlay.class,"geometryBuilds")==builds,"closed storage performs no layout work");
        });
        s.steps.add(()->{
            var contexts=(Map<?,?>)VisualSmoke.staticField(StorageOverlay.class,"contexts");int count=contexts.size();StorageOverlay.worldChanged();
            s.check(VisualSmoke.staticField(StorageOverlay.class,"profile").equals("")&&contexts.size()==count,"world change requires fresh profile confirmation while retaining scoped storage cache");
            s.mc.gui.setScreen(null);s.mc.player.containerMenu=s.mc.player.inventoryMenu;OrbHudClient.config=new OrbConfig();OrbHudClient.preview=false;StorageOverlay.reset();InventorySearch.reset();
        });
        if(BuildEdition.CHEAT)s.steps.add(()->Class.forName("dev.sanctuaryorbs.ExperimentsSmoke").getMethod("run",VisualSmoke.class).invoke(null,s));
        TooltipFixSmoke.enqueue(s);
        StorageRevisionSmoke.enqueue(s);
        PetGrowthSmoke.enqueue(s);
        ChatHistorySmoke.enqueue(s);
        ItemListSmoke.enqueue(s);
        DirectFeatureSmoke.enqueue(s);
    }
    static final class InputSpy extends net.minecraft.client.multiplayer.MultiPlayerGameMode{
        final VisualSmoke smoke;int clicks,slot,button;ContainerInput action;
        InputSpy(VisualSmoke s){super(s.mc,s.mc.getConnection());smoke=s;setLocalMode(net.minecraft.world.level.GameType.CREATIVE);}
        @Override public void handleContainerInput(int id,int slot,int button,ContainerInput action,net.minecraft.world.entity.player.Player player){clicks++;this.slot=slot;this.button=button;this.action=action;smoke.check(id==player.containerMenu.containerId,"operation addresses current container");player.containerMenu.clicked(slot,button,action,player);}
    }
}

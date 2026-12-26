package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import dev.sanctuaryorbs.core.ItemTooltipBridge;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.storage.StorageOverlay;
import dev.sanctuaryorbs.ui.UiLanguage;

final class TooltipFixSmoke {
    private static final String EXTRA="LUS third-party tooltip fixture";
    private static boolean callback;
    static List<String> text(GuiRenderState state){var lines=new ArrayList<String>();state.forEachText(t->{var value=new StringBuilder();VisualSmoke.visitText(t.text,(i,style,cp)->{value.appendCodePoint(cp);return true;});lines.add(value.toString());});return lines;}
    static void enqueue(VisualSmoke s){
        s.steps.add(()->EquipmentPetSmoke.run(s::check));
        s.steps.add(()->{
            if(!callback){callback=true;net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack,context,flag,lines)->{if(stack.is(Items.DIAMOND))lines.add(Component.literal(EXTRA));});}
            OrbHudClient.config=new OrbConfig();OrbHudClient.preview=true;var c=OrbHudClient.config;c.inventoryHud.enabled=true;c.inventoryHud.equipment=true;c.language=UiLanguage.EN_US;
            c.hudPositions.place(HudComponent.INVENTORY,new HudLayout.Rect(30,70,182,62),s.mc.getWindow().getGuiScaledWidth(),s.mc.getWindow().getGuiScaledHeight());
            s.mc.player.getInventory().setItem(9,new ItemStack(Items.DIAMOND,12));
            s.mc.gui.setScreen(new ChatScreen("",false));var chat=s.mc.gui.screen();
            var rect=HudLayout.resolve(c,chat.width,chat.height).bounds(HudComponent.INVENTORY);int x=(int)rect.x()+8,y=(int)rect.y()+8;
            var state=new GuiRenderState();chat.extractRenderStateWithTooltipAndSubtitles(new GuiGraphicsExtractor(s.mc,state,x,y),x,y,0);
            s.check(text(state).contains(EXTRA),"real ChatScreen renders HUD tooltip with third-party additions before deferred extraction ends");
            noammChat(s,chat,x,y);
            var mouse=s.mc.mouseHandler;for(String field:List.of("xpos","ypos")){var f=mouse.getClass().getDeclaredField(field);f.setAccessible(true);f.setDouble(mouse,field.equals("xpos")?x*s.mc.getWindow().getScreenWidth()/(double)chat.width:y*s.mc.getWindow().getScreenHeight()/(double)chat.height);}
        });
        s.steps.add(()->{s.shot("0911-fix2-chat-hud-tooltip");var c=OrbHudClient.config;c.storage.enabled=true;c.storage.columns=2;c.storage.scale=.75;c.storage.hudInteraction=false;
            var menu=ChestMenu.sixRows(96,s.mc.player.getInventory());s.mc.player.containerMenu=menu;menu.getSlot(9).set(new ItemStack(Items.DIAMOND,5));
            s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Ender Chest (1/9)")));StorageOverlay.message("Profile: LUS_TOOLTIP_FIXTURE");StorageOverlay.tick();StorageOverlay.received(menu);StorageOverlay.updated();
        });
        s.steps.add(()->{
            var screen=(AbstractContainerScreen<?>)s.mc.gui.screen();var temp=new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0);screen.extractRenderState(temp,0,0,0);
            var tiles=(Map<Integer,HudLayout.Rect>)VisualSmoke.staticField(StorageOverlay.class,"tiles");var tile=tiles.get(0);double scale=(double)VisualSmoke.staticField(StorageOverlay.class,"pageScale");
            int x=(int)(tile.x()+8*scale),y=(int)(tile.y()+25*scale);var state=new GuiRenderState();
            screen.extractRenderStateWithTooltipAndSubtitles(new GuiGraphicsExtractor(s.mc,state,x,y),x,y,0);s.check(text(state).contains(EXTRA),"current storage tooltip keeps third-party item tooltip callback");
            if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("noammaddons"))s.check(((Integer)Class.forName("com.github.noamm9.features.impl.general.ItemTooltip").getMethod("getSlot").invoke(null))==9,"current storage passes through Noamm native container tooltip hook");
            var menu=ChestMenu.sixRows(97,s.mc.player.getInventory());s.mc.player.containerMenu=menu;s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Ender Chest (2/9)")));StorageOverlay.tick();StorageOverlay.received(menu);StorageOverlay.updated();
        });
        s.steps.add(()->{
            var screen=(AbstractContainerScreen<?>)s.mc.gui.screen();screen.extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            var tiles=(Map<Integer,HudLayout.Rect>)VisualSmoke.staticField(StorageOverlay.class,"tiles");var tile=tiles.get(0);double scale=(double)VisualSmoke.staticField(StorageOverlay.class,"pageScale");int x=(int)(tile.x()+8*scale),y=(int)(tile.y()+25*scale);
            s.check(StorageOverlay.previewItem(screen,x,y).is(Items.DIAMOND),"inactive storage preview resolves cached item without opening that page");
            s.check(StorageOverlay.hovered(screen,x,y)==null,"cached preview tooltip never creates an interactive server slot");
            var state=new GuiRenderState();screen.extractRenderStateWithTooltipAndSubtitles(new GuiGraphicsExtractor(s.mc,state,x,y),x,y,0);
            s.check(text(state).contains(EXTRA),"inactive page draws full tooltip with third-party additions");
            if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("noammaddons")){
                s.check(VisualSmoke.staticField(ItemTooltipBridge.class,"noamm")!=null&&!((boolean)VisualSmoke.staticField(ItemTooltipBridge.class,"failed")),"optional Noamm overlay tooltip hook runs without reflection failure");
                s.check(((Integer)Class.forName("com.github.noamm9.features.impl.general.ItemTooltip").getMethod("getSlot").invoke(null))==-1,"cached Noamm tooltip has no fabricated current-page slot");
            }
            s.mc.gui.setScreen(null);s.mc.player.containerMenu=s.mc.player.inventoryMenu;OrbHudClient.config=new OrbConfig();OrbHudClient.preview=false;StorageOverlay.reset();
        });
    }
    private static void noammChat(VisualSmoke s,net.minecraft.client.gui.screens.Screen chat,int x,int y)throws Exception{
        if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("noammaddons"))return;
        var type=Class.forName("com.github.noamm9.features.impl.general.ItemTooltip");var feature=type.getField("INSTANCE").get(null);
        var enabled=type.getField("enabled");boolean wasEnabled=enabled.getBoolean(feature);
        var sky=Class.forName("com.github.noamm9.utils.location.LocationUtils").getField("inSkyblock");boolean wasSky=sky.getBoolean(null);
        var field=type.getDeclaredField("showItemQuality$delegate");field.setAccessible(true);var setting=field.get(null);
        var get=setting.getClass().getMethod("getValue");var set=setting.getClass().getMethod("setValue",Object.class);var old=get.invoke(setting);
        var previous=s.mc.player.getInventory().getItem(9);var actualMenu=s.mc.player.containerMenu;
        try{
            sky.setBoolean(null,true);set.invoke(setting,true);enabled.setBoolean(feature,true);if(!wasEnabled)type.getMethod("onEnable").invoke(feature);
            var item=previous.copy();var tag=new net.minecraft.nbt.CompoundTag();tag.putInt("baseStatBoostPercentage",50);tag.putInt("item_tier",7);
            item.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));s.mc.player.getInventory().setItem(9,item);
            var state=new GuiRenderState();chat.extractRenderStateWithTooltipAndSubtitles(new GuiGraphicsExtractor(s.mc,state,x,y),x,y,0);
            var lines=text(state);s.check(lines.stream().filter(t->t.contains("Quality Bonus:")&&t.contains("50%")).count()==1,"Chat HUD renders actual Noamm ItemTooltip quality extension exactly once");
            s.check(lines.contains(EXTRA),"Chat HUD combines Noamm and Fabric tooltip additions");
            s.check(s.mc.gui.screen()==chat&&s.mc.player.containerMenu==actualMenu,"tooltip compatibility never opens or swaps the active screen or menu");
            set.invoke(setting,false);state=new GuiRenderState();chat.extractRenderStateWithTooltipAndSubtitles(new GuiGraphicsExtractor(s.mc,state,x,y),x,y,0);
            s.check(text(state).stream().noneMatch(t->t.contains("Quality Bonus:")),"Chat HUD respects disabled Noamm tooltip option");
        }finally{
            set.invoke(setting,old);sky.setBoolean(null,wasSky);if(!wasEnabled)type.getMethod("onDisable").invoke(feature);enabled.setBoolean(feature,wasEnabled);s.mc.player.getInventory().setItem(9,previous);
        }
    }
}

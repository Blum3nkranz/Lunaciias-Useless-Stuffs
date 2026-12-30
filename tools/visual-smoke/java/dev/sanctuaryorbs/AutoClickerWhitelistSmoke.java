package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.ui.ClickGuiConfig;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.UiLanguage;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoClicker;
import dev.sanctuaryorbs.automation.AutoExperiments;
// #endif

/** Native input/ItemStack/UI checks; never connects to Hypixel. */
final class AutoClickerWhitelistSmoke {
    static ItemStack item(String uuid,String id,String name){var item=new ItemStack(Items.DIAMOND_SWORD);var tag=new CompoundTag();if(uuid!=null)tag.putString("uuid",uuid);if(id!=null)tag.putString("id",id);item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));item.set(DataComponents.CUSTOM_NAME,Component.literal(name));return item;}
    static void run(VisualSmoke s,ContainerSmoke.InputSpy spy)throws Exception{
        var original=s.mc.player.getMainHandItem().copy();int tick=s.mc.player.tickCount;var oldHit=s.mc.hitResult;
        try{
            var a=item("first","TERMINATOR","§6Test Terminator");var b=item("second","TERMINATOR","§6Test Terminator");
            s.check(AutoClicker.heldItem(ItemStack.EMPTY)==null,"empty hand cannot become a whitelist entry");
            s.check(AutoClicker.heldItem(a).kind().equals("uuid")&&AutoClicker.heldItem(a).label().equals("Test Terminator"),"native item prefers UUID and readable color-stripped name");
            s.check(AutoClicker.heldItem(item(null,"SWORD","Same")).kind().equals("id")&&AutoClicker.heldItem(item(null,null,"Same")).kind().equals("name"),"native item falls back to ID then display name");
            OrbHudClient.config=new OrbConfig();var c=OrbHudClient.config.leftClicker;c.enabled=c.toggleMode=c.whitelistEnabled=true;c.minCps=c.maxCps=12;c.addItem(AutoClicker.heldItem(a));
            s.mc.gui.setScreen(null);s.mc.player.containerMenu=s.mc.player.inventoryMenu;AutoExperiments.reset();InventorySearch.reset();AutoClicker.reset();
            spy.setLocalMode(net.minecraft.world.level.GameType.SURVIVAL);
            s.mc.hitResult=net.minecraft.world.phys.BlockHitResult.miss(net.minecraft.world.phys.Vec3.ZERO,net.minecraft.core.Direction.UP,net.minecraft.core.BlockPos.ZERO);
            s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,b);s.mc.player.tickCount++;s.mc.missTime=7;
            AutoClicker.tick();s.check(s.mc.missTime==7&&!AutoClicker.suppresses(0),"unmatched UUID neither attacks nor suppresses manual attack");
            s.mc.missTime=0;((dev.sanctuaryorbs.mixin.MinecraftAccessor)s.mc).lus$attack();s.check(s.mc.missTime==10,"actual native manual attack passes the mixin when whitelist mismatches");
            s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,a);s.mc.player.tickCount++;s.mc.missTime=7;AutoClicker.tick();
            s.check(s.mc.missTime==10&&AutoClicker.suppresses(0),"matching UUID permits automation and normal input suppression");
            s.mc.player.tickCount++;s.mc.missTime=7;AutoClicker.tick();s.check(s.mc.missTime==7,"12 CPS keeps a fractional tick without attacking");
            s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,b);s.check(!AutoClicker.suppresses(0),"item mismatch is observed before the next scheduler tick");
            s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,a);s.mc.player.tickCount++;AutoClicker.tick();
            s.mc.player.tickCount++;s.mc.missTime=7;AutoClicker.tick();s.check(s.mc.missTime==7,"matching again starts fresh without old accumulated credit");
            var right=OrbHudClient.config.rightClicker;right.enabled=right.toggleMode=right.whitelistEnabled=true;right.addItem(AutoClicker.heldItem(b));
            s.check(AutoClicker.suppresses(0)&&!AutoClicker.suppresses(1),"left and right whitelist interception is independent");

            var menu=ChestMenu.threeRows(176,s.mc.player.getInventory());menu.getSlot(0).set(new ItemStack(Items.DIAMOND,16));s.mc.player.containerMenu=menu;
            var screen=new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Whitelist container"));s.mc.gui.setScreen(screen);c.gui=right.gui=true;AutoClicker.reset();
            var mouse=s.mc.mouseHandler;var xf=mouse.getClass().getDeclaredField("xpos");var yf=mouse.getClass().getDeclaredField("ypos");xf.setAccessible(true);yf.setAccessible(true);double x=xf.getDouble(mouse),y=yf.getDouble(mouse);
            try{
                var access=(dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor)screen;var slot=menu.getSlot(0);
                xf.setDouble(mouse,(access.lus$left()+slot.x+8)*s.mc.getWindow().getScreenWidth()/(double)screen.width);yf.setDouble(mouse,(access.lus$top()+slot.y+8)*s.mc.getWindow().getScreenHeight()/(double)screen.height);
                s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,item("third","TERMINATOR","Test Terminator"));menu.setCarried(a.copy());
                int before=spy.clicks;s.mc.player.tickCount++;AutoClicker.tick();s.check(spy.clicks==before,"matching cursor-carried item cannot bypass unmatched main hand in GUI");
                s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,b);s.mc.player.tickCount++;AutoClicker.tick();s.check(spy.clicks==before+1&&spy.button==1,"only matching right whitelist injects the native container click");
                s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,a);s.mc.player.tickCount++;AutoClicker.tick();s.check(spy.clicks==before+2&&spy.button==0,"only matching left whitelist injects the native container click");
            }finally{xf.setDouble(mouse,x);yf.setDouble(mouse,y);menu.setCarried(ItemStack.EMPTY);}
            c.enabled=right.enabled=false;s.mc.player.containerMenu=s.mc.player.inventoryMenu;
            for(var style:ClickGuiConfig.Style.values())for(var language:List.of(UiLanguage.ZH_CN,UiLanguage.EN_US))for(String section:List.of("leftclicker","rightclicker")){
                OrbHudClient.config.clickGui.style=style;OrbHudClient.config.language=language;var settings=section.equals("leftclicker")?c:right;settings.whitelist.clear();
                s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ItemStack.EMPTY);s.mc.gui.setScreen(new LusScreen(section,null,false,""));
                s.check(!button(s,"clicker.whitelist.add").active,"empty-hand add disabled "+style+" "+language+" "+section);
                s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,a);s.mc.gui.setScreen(new LusScreen(section,null,false,""));
                press(s,"clicker.whitelist.add");s.check(settings.whitelist.size()==1,"add main-hand entry "+style+" "+language+" "+section);
                press(s,"clicker.whitelist.add");s.check(settings.whitelist.size()==1,"duplicate identity not added");
                press(s,"clicker.whitelist.entry");s.check(settings.whitelist.isEmpty(),"remove listed identity");
                press(s,"clicker.whitelist.add");press(s,"clicker.whitelist.clear");s.check(settings.whitelist.isEmpty(),"clear only this direction's list");
            }
        }finally{s.mc.player.tickCount=tick;s.mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,original);s.mc.hitResult=oldHit;s.mc.missTime=0;spy.setLocalMode(net.minecraft.world.level.GameType.CREATIVE);s.mc.player.containerMenu=s.mc.player.inventoryMenu;s.mc.gui.setScreen(null);AutoClicker.reset();OrbHudClient.config=new OrbConfig();}
    }
    static AbstractWidget button(VisualSmoke s,String key)throws Exception{
        Object rows=VisualSmoke.field(s.mc.gui.screen(),"rows");if(OrbHudClient.config.clickGui.style==ClickGuiConfig.Style.DROPDOWN)rows=VisualSmoke.field(((List<?>)VisualSmoke.field(s.mc.gui.screen(),"windows")).getFirst(),"list");
        for(Object row:((AbstractSelectionList<?>)rows).children())if(VisualSmoke.field(row,"key").equals(key))return (AbstractWidget)((List<?>)VisualSmoke.field(row,"widgets")).getFirst();
        throw new AssertionError("missing control "+key);
    }
    static void press(VisualSmoke s,String key)throws Exception{((Button)button(s,key)).onPress(new net.minecraft.client.input.MouseButtonEvent(0,0,new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0)));}
}

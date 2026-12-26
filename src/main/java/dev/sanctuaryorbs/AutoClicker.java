// Terminator conditions adapted from NoammAddons, CC0-1.0, commit 26f11d3.
package dev.sanctuaryorbs;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import dev.sanctuaryorbs.mixin.ContainerAccess;
import dev.sanctuaryorbs.mixin.MinecraftClickAccess;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLMouse;

public final class AutoClicker {
    private static final AutoClickSchedule[] schedules={new AutoClickSchedule(),new AutoClickSchedule()};
    private static final AutoClickerConfig.ItemEntry[] lastItems=new AutoClickerConfig.ItemEntry[2];
    private static final boolean[] lastTerm=new boolean[2];
    private static boolean sending,boss;
    private static Object bossLevel;
    private static final Set<String> SECRET_SKULLS=Set.of("2865274b-3097-394e-8149-ec629c72d850","e0f3e929-869e-3dca-9504-54c666ee6f23","fed95410-aba1-39df-9b95-1d4f361eb66e");
    public static void reset(){reset(0);reset(1);sending=false;}
    public static void reset(int button){schedules[button].reset();lastItems[button]=null;lastTerm[button]=false;}
    public static AutoClickerConfig.ItemEntry heldItem(net.minecraft.world.item.ItemStack item){
        if(item.isEmpty())return null;
        String uuid=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getStringOr("uuid","");
        return AutoClickerConfig.identity(uuid,uuid.isBlank()?AdventureFeatures.itemId(item):"",AdventureFeatures.clean(item.getHoverName().getString()));
    }
    public static void message(String text){if(AdventureLocation.is("dungeon")&&AdventureFeatures.clean(text).startsWith("[BOSS]")&&!text.contains("The Watcher"))boss=true;}
    private static boolean held(Minecraft mc,int button){int b=button==0?InputConstants.MOUSE_BUTTON_LEFT:InputConstants.MOUSE_BUTTON_RIGHT;return (SDLMouse.SDL_GetMouseState(null,null)&(1<<(b-1)))!=0;}
    private static boolean allowed(Minecraft mc){return mc.player!=null&&mc.level!=null&&mc.player.isAlive()&&!mc.player.isSpectator()&&mc.isWindowActive()&&mc.gui.overlay()==null&&!AutoFishing.operating();}
    public static boolean suppresses(int button){
        var mc=Minecraft.getInstance();if(sending||OrbHudClient.config==null||mc.gui.screen()!=null)return false;
        if(!allowed(mc)||AutoExperiments.recognized()||InventorySearch.focused()||dev.sanctuaryorbs.itemlist.ItemListOverlay.focused()){reset();return false;}
        var c=button==0?OrbHudClient.config.leftClicker:OrbHudClient.config.rightClicker;
        return requested(mc,c,button,button==0&&term(mc,c),heldItem(mc.player.getMainHandItem()));
    }
    private static boolean requested(Minecraft mc,AutoClickerConfig c,int button,boolean term,AutoClickerConfig.ItemEntry item){
        if(!c.requested(held(mc,button),term,item)){reset(button);return false;}
        if(lastTerm[button]!=term||c.whitelistEnabled&&(lastItems[button]==null||!lastItems[button].sameItem(item)))schedules[button].reset();
        lastTerm[button]=term;lastItems[button]=item;return true;
    }
    private static boolean term(Minecraft mc,AutoClickerConfig c){
        if(!c.term||mc.gui.screen()!=null||!held(mc,1)||mc.player.isUsingItem())return false;
        var item=mc.player.getMainHandItem();if(!AdventureFeatures.itemId(item).equals("TERMINATOR"))return false;
        if(c.disableRend&&item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompoundOrEmpty("enchantments").contains("ultimate_rend"))return false;
        if(!boss&&mc.hitResult instanceof BlockHitResult hit){var state=mc.level.getBlockState(hit.getBlockPos());
            if(state.is(Blocks.CHEST)||state.is(Blocks.TRAPPED_CHEST)||state.is(Blocks.LEVER))return false;
            if(mc.level.getBlockEntity(hit.getBlockPos()) instanceof SkullBlockEntity skull&&skull.getOwnerProfile()!=null){var id=skull.getOwnerProfile().partialProfile().id();if(id!=null&&SECRET_SKULLS.contains(id.toString()))return false;}
        }return true;
    }
    public static void tick(Minecraft mc){
        if(!OrbHudClient.config.leftClicker.enabled&&!OrbHudClient.config.rightClicker.enabled){reset();return;}
        if(mc.level!=bossLevel){bossLevel=mc.level;boss=false;reset();}
        if(!allowed(mc)){reset();return;}
        if(AutoExperiments.recognized()||InventorySearch.focused()||dev.sanctuaryorbs.itemlist.ItemListOverlay.focused()){reset();return;}
        var item=heldItem(mc.player.getMainHandItem());
        for(int button=0;button<2;button++){
            var c=button==0?OrbHudClient.config.leftClicker:OrbHudClient.config.rightClicker;
            boolean term=button==0&&term(mc,c);
            if(!requested(mc,c,button,term,item))continue;
            double x=0,y=0;
            if(mc.gui.screen()!=null){
                if(!c.gui||!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)){reset(button);continue;}
                x=mc.mouseHandler.xpos()*screen.width/mc.getWindow().getScreenWidth();y=mc.mouseHandler.ypos()*screen.height/mc.getWindow().getScreenHeight();
                var slot=((ContainerAccess)screen).lus$hovered(x,y);
                if(StorageOverlay.equipmentAt(x,y)||InventorySearch.hit(x,y)||dev.sanctuaryorbs.itemlist.ItemListOverlay.hit(screen,x,y)||slot==null||!slot.isActive()||!slot.mayPickup(mc.player)){reset(button);continue;}
            }
            int min=Math.clamp(c.minCps,1,20),max=Math.clamp(c.maxCps,min,20);
            int cps=term?Math.clamp(c.termCps,5,10):ThreadLocalRandom.current().nextInt(min,max+1);
            if(!schedules[button].advance(mc.player.tickCount,cps))continue;
            sending=true;
            try{
                if(mc.gui.screen()==null){if(button==0){mc.missTime=0;((MinecraftClickAccess)mc).lus$attack();}else ((MinecraftClickAccess)mc).lus$use();}
                else if(c.gui&&mc.gui.screen() instanceof AbstractContainerScreen<?> screen){
                    var event=new MouseButtonEvent(x,y,new MouseButtonInfo(button==0?InputConstants.MOUSE_BUTTON_LEFT:InputConstants.MOUSE_BUTTON_RIGHT,0));screen.mouseClicked(event,false);screen.mouseReleased(event);
                }
            }finally{sending=false;}
        }
    }
}

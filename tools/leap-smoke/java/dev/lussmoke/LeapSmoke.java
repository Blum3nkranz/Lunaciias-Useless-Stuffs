package dev.lussmoke;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.*;
import net.minecraft.client.multiplayer.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.scores.*;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;

/** Real client + production mixins; game-mode spy prevents all fixture interaction packets. */
public final class LeapSmoke implements ClientModInitializer {
    interface Step { boolean run() throws Exception; }
    interface Action { void run() throws Exception; }
    final ArrayDeque<Step> steps=new ArrayDeque<>();
    Minecraft mc; Spy spy; int ticks,step,checks; MultiPlayerGameMode original;
    final Path out=Path.of("../screenshots");
    void action(Action a){steps.add(()->{a.run();return true;});}
    void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;System.out.println("LEAP_CHECK "+message);}
    @Override public void onInitializeClient(){
        action(()->{
            Files.createDirectories(out);mc.options.guiScale().set(2);mc.resizeGui();mc.options.renderDistance().set(2);mc.options.simulationDistance().set(5);
            OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;
            mc.setScreen(new LusScreen("leap",null,false,""));
        });
        action(()->shot("01-settings-zh.png"));
        action(()->{OrbHudClient.config.language=UiLanguage.EN_US;mc.setScreen(new LusScreen("leap",null,false,"leap.context.s1"));});
        action(()->shot("02-targets-en.png"));
        action(()->mc.createWorldOpenFlows().createFreshLevel("lus-leap-fixture-"+System.currentTimeMillis(),
            new LevelSettings("LUS Leap fixture",GameType.CREATIVE,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT),
            new WorldOptions(1,false,false),WorldPresets::createFlatWorldDimensions,new TitleScreen()));
        steps.add(()->mc.level!=null&&mc.player!=null&&mc.getOverlay()==null&&mc.screen==null);
        action(this::setup);
        action(this::menuMode);
        action(this::legacyMode);
        action(()->{
            OrbHudClient.config.language=UiLanguage.ZH_CN;OrbHudClient.config.leap.menuOnly=true;
            mc.setScreen(new LusScreen("leap",null,false,""));
        });
        action(()->shot("03-configured-zh.png"));
        action(()->{mc.gameMode=original;ManualLeap.reset();mc.disconnectFromWorld(Component.empty());Files.writeString(out.resolve("result.txt"),"PASS "+checks+" checks\n");System.out.println("LUS_LEAP_SMOKE_COMPLETE checks="+checks);mc.stop();});
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            mc=client;if(mc.getOverlay()!=null)return;if(++ticks%10!=0)return;
            try{if(!steps.isEmpty()&&steps.peek().run()){steps.remove();step++;}if(ticks>3000)throw new AssertionError("timeout step "+step);}
            catch(Throwable e){System.err.println("LUS_LEAP_SMOKE_FAILED step="+step);e.printStackTrace();mc.stop();}
        });
    }
    void setup()throws Exception{
        field(mc.getConnection(),"serverData").set(mc.getConnection(),new ServerData("Offline fixture","127.0.0.1",ServerData.Type.OTHER));
        var sb=mc.level.getScoreboard();var objective=sb.addObjective("leap",ObjectiveCriteria.DUMMY,Component.literal("SKYBLOCK"),ObjectiveCriteria.RenderType.INTEGER,false,null);
        sb.setDisplayObjective(DisplaySlot.SIDEBAR,objective);
        sb.getOrCreatePlayerScore(ScoreHolder.forNameOnly("The Catacombs (M7)"),objective).set(1);
        mc.player.setPos(100,120,80);mc.player.setNoGravity(true);
        var config=OrbHudClient.config.leap;config.enabled=true;config.menuOnly=true;
        config.targets.get(LeapConfig.Context.S1).enabled=true;config.targets.get(LeapConfig.Context.S1).name="Ann";
        var binding=KeyMapping.get("key.sanctuary_orbs.leap");binding.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW_KEY_G));KeyMapping.resetMapping();
        original=mc.gameMode;spy=new Spy();mc.gameMode=spy;ManualLeap.reset();ManualLeap.tick(mc);
        check(mc.getCurrentServer()!=null,"isolated fixture sidebar enabled");
    }
    NotificationStack notices()throws Exception{return (NotificationStack)field(NotificationHud.class,"STACK").get(null);}
    long targetNotices()throws Exception{return notices().frames(System.nanoTime()).stream().filter(f->f.title().contains("Ann[")).count();}
    void menuMode()throws Exception{
        NotificationHud.clear();OrbHudClient.config.language=UiLanguage.ZH_CN;
        mc.getConnection().getPlayerInfo(mc.player.getUUID()).setTabListDisplayName(Component.literal("[400] Ann (Mage 50)"));
        keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(spy.uses==0&&spy.clicks==0,"menu-only key outside menu performs no action");
        menu("Chest",true);keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(spy.clicks==0,"unrelated container untouched");
        menu("Spirit Leap",true);ManualLeap.tick(mc);
        check(spy.clicks==0,"earlier key not queued until menu opens");
        for(String message:List.of("Ann opened a WITHER door!","[BOSS] Storm: Oof","The Energy Laser is charging up!","Ann completed a device!"))ManualLeap.chat(message);
        for(int i=0;i<20;i++)ManualLeap.tick(mc);
        check(spy.clicks==0&&spy.uses==0,"chat and ticks never initiate leap");check(targetNotices()==0,"no target notice before a real click");
        keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(spy.clicks==1&&spy.slot==11&&spy.uses==0,"real keyboard mixin selects exact Ann head in existing menu");
        check(notices().frames(System.nanoTime()).stream().anyMatch(f->f.title().equals("本次 Leap 目标：Ann[M]")),"clicked target notice includes observed Mage abbreviation");
        keyboard(GLFW_REPEAT);keyboard(GLFW_REPEAT);keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(spy.clicks==1,"held key and repeated press cannot double-click same menu");check(targetNotices()==1,"repeated keys do not duplicate target notices");
        menu("Spirit Leap",false);keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        head(11,"Ann");ManualLeap.tick(mc);
        check(spy.clicks==1,"unloaded menu key is not replayed after heads arrive");
        keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);check(spy.clicks==2,"fresh press after load works");
        menu("Spirit Leap",false);head(11,"Anna");keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(spy.clicks==2,"partial username cannot select wrong teammate");
        menu("Spirit Leap",true);head(12,"Ann");keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(spy.clicks==2,"ambiguous heads are rejected");
        menu("Spirit Leap",true);mc.player.containerMenu.setCarried(new ItemStack(Items.DIAMOND));keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(spy.clicks==2,"carried item prevents unintended inventory swap");mc.player.containerMenu.setCarried(ItemStack.EMPTY);
        var binding=KeyMapping.get("key.sanctuary_orbs.leap");binding.setKey(InputConstants.Type.MOUSE.getOrCreate(4));KeyMapping.resetMapping();
        mouse(4,GLFW_PRESS);mouse(4,GLFW_RELEASE);check(spy.clicks==3,"mouse side-button binding reaches menu through real mixin");
        binding.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW_KEY_G));KeyMapping.resetMapping();
        close();heldLeap();mouse(0,GLFW_PRESS);mouse(0,GLFW_RELEASE);
        check(spy.uses==0,"menu-only disables held-Leap left-click shortcut");
    }
    void legacyMode()throws Exception{
        var config=OrbHudClient.config.leap;config.menuOnly=false;fresh();
        mouse(0,GLFW_PRESS);mouse(0,GLFW_RELEASE);
        check(spy.uses==1&&spy.clicks==3,"legacy left-click opens via held item and waits for contents");
        head(11,"Ann");ManualLeap.tick(mc);ManualLeap.tick(mc);
        check(spy.clicks==4&&spy.slot==11,"legacy request selects once after menu fills");
        fresh();keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);check(spy.uses==2,"legacy bound key also opens held Leap");
        close();menu("Spirit Leap",true);ManualLeap.tick(mc);
        check(spy.clicks==4,"closing empty menu cancels pending click permanently");
        fresh();keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);config.menuOnly=true;head(11,"Ann");ManualLeap.tick(mc);
        check(spy.clicks==4,"switching to menu-only cancels an old legacy request");
        config.menuOnly=false;fresh();keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        Object request=field(ManualLeap.class,"pending").get(null);field(request,"deadline").setLong(request,System.nanoTime()-1);
        head(11,"Ann");ManualLeap.tick(mc);check(spy.clicks==4,"expired request never clicks late-arriving target");
        fresh();keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);ManualLeap.reset();head(11,"Ann");ManualLeap.tick(mc);
        check(spy.clicks==4,"world/disconnect reset drops pending requests");
        menu("Spirit Leap",true);config.enabled=false;keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(spy.clicks==4,"disabled feature cannot select a target");config.enabled=true;
    }
    void fresh(){close();heldLeap();ManualLeap.reset();ManualLeap.tick(mc);}
    void close(){mc.setScreen(null);mc.player.containerMenu=mc.player.inventoryMenu;}
    void heldLeap(){var stack=new ItemStack(Items.ENDER_PEARL);var tag=new CompoundTag();tag.putString("id","INFINITE_SPIRIT_LEAP");stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));mc.player.setItemInHand(InteractionHand.MAIN_HAND,stack);}
    void menu(String title,boolean loaded){var menu=ChestMenu.threeRows(51,mc.player.getInventory());mc.player.containerMenu=menu;mc.setScreen(new ContainerScreen(menu,mc.player.getInventory(),Component.literal(title)));if(loaded){head(10,"Anna");head(11,"[MVP+] Ann");}}
    void head(int slot,String name){var head=new ItemStack(Items.PLAYER_HEAD);head.set(DataComponents.CUSTOM_NAME,Component.literal(name));mc.player.containerMenu.getSlot(slot).set(head);}
    void keyboard(int action)throws Exception{var m=KeyboardHandler.class.getDeclaredMethod("keyPress",long.class,int.class,KeyEvent.class);m.setAccessible(true);m.invoke(mc.keyboardHandler,mc.getWindow().handle(),action,new KeyEvent(GLFW_KEY_G,0,0));}
    void mouse(int button,int action)throws Exception{var m=MouseHandler.class.getDeclaredMethod("onButton",long.class,MouseButtonInfo.class,int.class);m.setAccessible(true);m.invoke(mc.mouseHandler,mc.getWindow().handle(),new MouseButtonInfo(button,0),action);}
    static Field field(Object object,String name)throws Exception{Class<?> type=object instanceof Class<?> c?c:object.getClass();for(;type!=null;type=type.getSuperclass())try{var f=type.getDeclaredField(name);f.setAccessible(true);return f;}catch(NoSuchFieldException ignored){}throw new NoSuchFieldException(name);}
    void shot(String name){Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{try{image.writeToFile(out.resolve(name));}catch(Exception e){throw new RuntimeException(e);}finally{image.close();}});}
    class Spy extends MultiPlayerGameMode{
        int uses,clicks,slot;
        Spy(){super(mc,mc.getConnection());setLocalMode(GameType.CREATIVE);}
        @Override public InteractionResult useItem(Player player,InteractionHand hand){uses++;menu("Spirit Leap",false);return InteractionResult.SUCCESS;}
        @Override public void handleContainerInput(int id,int slot,int button,ContainerInput action,Player player){clicks++;this.slot=slot;check(id==51&&button==0&&action==ContainerInput.PICKUP,"vanilla pickup on current container");}
    }
}

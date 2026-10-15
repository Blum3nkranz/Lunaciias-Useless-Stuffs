package dev.lussmoke;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;

/** Packaged-JAR verification in an isolated offline client, never a user world. */
public final class PixelSmoke implements ClientModInitializer {
    interface Step { boolean run() throws Exception; }
    interface Action { void run() throws Exception; }
    final ArrayDeque<Step> steps=new ArrayDeque<>();
    final Path out=Path.of("../screenshots");
    Minecraft mc; int tick,checks,stage,stepTicks=6; long shown;
    void action(Action a){steps.add(()->{a.run();return true;});}
    void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;System.out.println("PIXEL_CHECK "+label);}
    @Override public void onInitializeClient(){
        action(()->{Files.createDirectories(out);Files.writeString(out.resolve("result.txt"),"RUNNING\n");mc.options.pauseOnLostFocus=false;mc.options.guiScale().set(2);mc.resizeGui();mc.options.renderDistance().set(2);
            mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0d);mc.options.save();
            OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;
            // Restore fixture-owned options from the previous run before checking defaults.
            var espKey=KeyMapping.get("key.sanctuary_orbs.esp");espKey.setKey(espKey.getDefaultKey());KeyMapping.resetMapping();
            check(KeyMapping.get("key.sanctuary_orbs.esp").isUnbound(),"ESP shortcut defaults to unbound");
            mc.setScreen(new ArtScreen());});
        for(var style:HudStyle.values()){
            action(()->{OrbHudClient.config.style=style;OrbRenderer.reset();});
            action(()->shot("0"+(style.ordinal()+1)+"-"+style.name().toLowerCase()+".png"));
        }
        action(()->{mc.options.guiScale().set(3);mc.resizeGui();OrbHudClient.config.orbScale=1.25;});
        action(()->shot("05-narrow-large.png"));
        action(()->{mc.options.guiScale().set(2);mc.resizeGui();OrbHudClient.config.orbScale=.65;OrbHudClient.config.animate=false;});
        action(()->shot("06-small-static.png"));
        action(()->{var c=OrbHudClient.config;c.orbScale=1;c.lifeOrb=false;c.showOverflow=false;c.showVitality=false;c.manaColor=0xffa788ed;OrbRenderer.reset();});
        action(()->shot("07-mana-only-custom.png"));
        action(()->{var c=OrbHudClient.config;c.manaOrb=false;c.lifeOrb=true;c.lifeColor=0xffe3a154;c.experienceBar=false;OrbRenderer.reset();});
        action(()->shot("08-life-only-custom.png"));
        revisionSettings();
        layoutAndRuleSettings();
        animatedUiSettings();
        adventureSettings();
        notificationSettings();
        sidebarCategorySettings();
        discoverySettings();
        adventureDiscoverySettings();
        action(()->{OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;mc.setScreen(new LusScreen("esp",null,false,""));});
        action(this::settings);
        action(()->shot("09-settings-notification.png"));
        action(()->{
            var button=find(mc.screen,w->w instanceof UiTheme.FlatButton&&w.getMessage().getString().equals(EspShortcut.binding().getString()));
            check(button!=null,"shortcut row shows current binding");click(button);check(mc.screen instanceof LusScreen,"binding stays in LUS");
            check(field(mc.screen,"captureKey")!=null,"inline binding waits for input");
            mc.screen.keyPressed(new KeyEvent(GLFW_KEY_G,0,0));
            check(KeyMapping.get("key.sanctuary_orbs.esp").matches(new KeyEvent(GLFW_KEY_G,0,0)),"inline keyboard binding applies");
            check(Files.readString(mc.gameDirectory.toPath().resolve("options.txt")).contains("key_key.sanctuary_orbs.esp:key.keyboard.g"),"inline binding saves native options");
        });
        action(()->{
            var b=find(mc.screen,w->w instanceof UiTheme.FlatButton&&w.getMessage().getString().equals(EspShortcut.binding().getString()));click(b);
            mc.screen.keyPressed(new KeyEvent(GLFW_KEY_ESCAPE,0,0));check(KeyMapping.get("key.sanctuary_orbs.esp").matches(new KeyEvent(GLFW_KEY_G,0,0)),"Esc cancels binding without closing screen");
            click(b);clickAt(20,20,4);check(KeyMapping.get("key.sanctuary_orbs.esp").matchesMouse(new MouseButtonEvent(20,20,new MouseButtonInfo(4,0))),"inline mouse binding applies");
            click(b);mc.screen.keyPressed(new KeyEvent(GLFW_KEY_DELETE,0,0));check(KeyMapping.get("key.sanctuary_orbs.esp").isUnbound(),"Delete unbinds shortcut");
            click(b);
        });
        action(()->{shot("10-inline-binding.png");mc.screen.keyPressed(new KeyEvent(GLFW_KEY_ESCAPE,0,0));});
        for(String section:List.of("hud","leap","screens")){
            action(()->{NotificationHud.clear();mc.setScreen(new LusScreen(section,null,false,""));});
            action(()->{var toggle=find(mc.screen,w->w instanceof UiTheme.ToggleButton);click(toggle);var frames=notifications().frames(System.nanoTime());check(frames.size()==1&&!frames.getFirst().title().isBlank(),section+" switch posts exactly one named notification");});
        }
        action(()->{NotificationHud.show("lus.feature",true);NotificationHud.show("leap.title",false);});
        action(()->shot("35-mixed-module-notifications.png"));
        action(()->{mc.setScreen(new ArtScreen());OrbHudClient.config.language=UiLanguage.EN_US;NotificationHud.clear();NotificationHud.showEsp(true);shown=System.nanoTime();});
        action(()->{NotificationHud.showEsp(false);NotificationHud.showEsp(true);});
        action(()->shot("11-stacked-notifications.png"));
        action(()->{FontSizing.activate(2,2);NotificationHud.showEsp(false);});
        action(()->shot("12-toast-large-spacing.png"));
        if(Boolean.getBoolean("lus.smoke.uiOnly"))action(()->{
            Files.writeString(out.resolve("result.txt"),"PASS UI "+checks+" checks\n");
            System.out.println("LUS_PIXEL_SMOKE_UI_COMPLETE checks="+checks);mc.stop();
        });
        else {
        action(()->{FontSizing.activate(1,1);NotificationHud.clear();mc.createWorldOpenFlows().createFreshLevel("lus-pixel-fixture-"+System.currentTimeMillis(),
            new LevelSettings("LUS pixel fixture",GameType.CREATIVE,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT),
            new WorldOptions(1,false,false),WorldPresets::createFlatWorldDimensions,new TitleScreen());});
        steps.add(()->mc.level!=null&&mc.player!=null&&mc.screen==null&&mc.getOverlay()==null);
        action(this::shortcut);
        action(()->{checks+=dev.sanctuaryorbs.AdventureSmoke.install(mc);});
        action(()->shot("65-corpse-waypoints.png"));
        action(()->{checks+=DiscoverySmoke.corpses(mc);});
        action(()->{checks+=dev.sanctuaryorbs.AdventureSmoke.finish(mc);});
        action(()->{checks+=dev.sanctuaryorbs.AdventureSmoke.fishing(mc);});
        action(()->shot("66-fishing-waypoints.png"));
        action(()->{checks+=DiscoverySmoke.fishing(mc);});
        action(()->dev.sanctuaryorbs.AdventureSmoke.prepareHollows(mc));
        steps.add(()->dev.sanctuaryorbs.AdventureSmoke.hollowsLoaded(mc));
        action(()->{checks+=dev.sanctuaryorbs.AdventureSmoke.hollows(mc);});
        action(()->shot("67-hollows-waypoint.png"));
        action(()->{checks+=DiscoverySmoke.structure(mc);});
        action(()->{checks+=dev.sanctuaryorbs.NotificationSmoke.grotto(mc);});
        action(()->shot("68-grotto-pane-count.png"));
        action(()->{checks+=dev.sanctuaryorbs.AdventureSmoke.endHollows();});
        action(()->{checks+=dev.sanctuaryorbs.NotificationSmoke.esp(mc);});
        action(()->shot("69-persistent-esp-counts.png"));
        action(()->{checks+=dev.sanctuaryorbs.NotificationSmoke.removeTargets(mc);});
        steps.add(()->dev.sanctuaryorbs.NotificationSmoke.noPin());
        action(()->{checks+=dev.sanctuaryorbs.NotificationSmoke.finish(mc);});
        action(()->{checks+=DiscoverySmoke.esp(mc);DiscoverySmoke.sevenCards();});
        action(()->{if(notifications().frames(System.nanoTime()).size()!=7)throw new AssertionError("seven visible notifications including persistent ESP");shot("76-seven-notifications.png");});
        action(()->{mc.level.removeEntity(-29301,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);OrbHudClient.config.esp.enabled=false;CustomEsp.tick(mc);NotificationHud.clear();OrbHudClient.config.notifications.maxVisible=3;});
        action(()->shot("13-in-game-toggle.png"));
        action(()->{mc.setScreen(null);keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);});
        action(()->shot("14-in-game-stacked.png"));
        steps.add(()->notifications().frames(System.nanoTime()).isEmpty());
        action(()->{check(notifications().frames(System.nanoTime()).isEmpty(),"notifications expire without another input");shot("15-expired.png");});
        action(()->{mc.disconnectFromWorld(Component.empty());check(notifications().frames(System.nanoTime()).isEmpty(),"disconnect clears notifications");
            Files.writeString(out.resolve("result.txt"),"PASS "+checks+" checks\n");System.out.println("LUS_PIXEL_SMOKE_COMPLETE checks="+checks);mc.stop();});
        }
        ClientTickEvents.END_CLIENT_TICK.register(client->{mc=client;if(mc.getOverlay()!=null)return;if(++tick%stepTicks!=0)return;
            try{if(!steps.isEmpty()&&steps.peek().run()){steps.remove();stage++;}if(tick>3000)throw new AssertionError("timeout "+stage);}
            catch(Throwable e){System.err.println("LUS_PIXEL_SMOKE_FAILED stage="+stage);e.printStackTrace();try{shot("FAILED.png");if(mc.screen instanceof LusScreen)System.err.println("SEARCH_STATE="+((net.minecraft.client.gui.components.EditBox)field(mc.screen,"search")).getValue()+" RESULTS="+SettingsSearch.find(OrbHudClient.config,"ClickGUI style"));Files.writeString(out.resolve("result.txt"),"FAIL stage="+stage+" "+e);}catch(Exception ignored){}mc.stop();}
        });
    }
    Object visualCategory()throws Exception{for(var c:(List<?>)field(mc.screen,"categories"))if(field(c,"key").equals("dropdown.visual"))return c;throw new AssertionError("missing visual category");}
    void categoryClick(int item,int button)throws Exception{
        var c=visualCategory();var rh=LusScreen.class.getDeclaredMethod("categoryRowHeight");rh.setAccessible(true);
        clickAt((int)field(c,"x")+12,(int)field(c,"y")+(item<0?9:24+item*(int)rh.invoke(mc.screen)+9),button);
    }
    Object visualSidebar()throws Exception{return ((List<?>)field(mc.screen,"sidebarGroups")).get(2);}
    void sidebarCategorySettings(){
        action(()->{OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;mc.setScreen(new LusScreen());});
        action(()->{
            var groups=(List<?>)field(mc.screen,"sidebarGroups");check(groups.size()==4,"sidebar has four categories");check(find(mc.screen,w->w.getMessage().getString().equals(UiText.of("lus.done").getString()))==null,"sidebar has no Done button");
            String[] keys={"dropdown.dungeon","dropdown.skyblock","dropdown.visual","dropdown.client"};for(int i=0;i<4;i++)check(field(groups.get(i),"key").equals(keys[i]),"sidebar category order "+keys[i]);
            check(UiText.of(keys[0]).getString().equals("地牢")&&UiText.of(keys[1]).getString().equals("综合"),"Chinese category names");
            click(label("dropdown.visual"));var group=visualSidebar();check((double)field(group,"target")==0&&(double)field(group,"from")==1,"collapse starts from current expanded size");
        });
        action(()->{var buttons=(List<?>)field(visualSidebar(),"items");check(buttons.stream().noneMatch(b->((AbstractWidget)b).active),"collapsed feature buttons cannot receive clicks");shot("71-sidebar-folded.png");click(label("dropdown.visual"));check((double)field(visualSidebar(),"target")==1,"category starts expanding");});
        action(()->{check(label("esp.title").active,"expanded features become interactive");shot("72-sidebar-categories.png");click(label("esp.title"));check(screenMotion().frame(System.nanoTime()).alpha()==1,"category feature navigation does not animate the whole screen");});
        action(()->{mc.options.guiScale().set(3);mc.resizeGui();FontSizing.activate(2,2);mc.setScreen(new LusScreen("clickgui",null,false,""));});
        action(()->{int x=(int)field(mc.screen,"left")+20,y=(int)field(mc.screen,"top")+90;mc.screen.mouseScrolled(x,y,0,-20);check((double)field(mc.screen,"sidebarScroll")>0,"large-font narrow sidebar scrolls");check(label("clickgui.title").active,"last sidebar feature is clickable after scrolling");});
        action(()->{shot("73-sidebar-large-scrolled.png");FontSizing.activate(1,1);mc.options.guiScale().set(2);mc.resizeGui();});
    }
    void discoverySettings(){
        for(var style:ClickGuiConfig.Style.values()){
            action(()->{OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;OrbHudClient.config.clickGui.style=style;var r=new EspConfig.Rule();r.name="坐标筛选";r.nameContains="Zombie";OrbHudClient.config.esp.rules.add(r);mc.setScreen(new LusScreen("esp",r,false,"esp.discovery_override"));});
            action(()->{check(!OrbHudClient.config.esp.rules.getFirst().discoveryOverride&&settingWidget("esp.send_coords")==null&&settingWidget("esp.coords_channel")==null&&settingWidget("esp.local_coords")==null,"child override defaults off with hidden controls "+style);click(settingWidget("esp.discovery_override"));mc.setScreen(new LusScreen("esp",OrbHudClient.config.esp.rules.getFirst(),false,"esp.send_coords"));});
            action(()->{click(settingWidget("esp.send_coords"));mc.setScreen(new LusScreen("esp",OrbHudClient.config.esp.rules.getFirst(),false,"esp.coords_channel"));});
            action(()->{click(settingWidget("esp.coords_channel"));check(OrbHudClient.config.esp.rules.getFirst().discovery.sendCoordinates&&OrbHudClient.config.esp.rules.getFirst().discovery.channel==DiscoveryConfig.Channel.GUILD,"per-filter send/channel controls "+style);mc.setScreen(new LusScreen("esp",OrbHudClient.config.esp.rules.getFirst(),false,"esp.local_coords"));});
            action(()->{click(settingWidget("esp.local_coords"));check(OrbHudClient.config.esp.rules.getFirst().discovery.localCoordinates,"per-filter local option "+style);NotificationHud.clear();});
            action(()->shot("74-discovery-filter-"+style+".png"));
            action(()->mc.setScreen(new LusScreen("hollows",null,false,"hollows.target.fairy_grotto.discovery_override")));
            action(()->{click(settingWidget("hollows.target.fairy_grotto.discovery_override"));check(OrbHudClient.config.hollows.targets.get("FAIRY_GROTTO").discoveryOverride,"structure override reveals settings "+style);mc.setScreen(new LusScreen("hollows",null,false,"hollows.target.fairy_grotto.send_coords"));});
            action(()->{click(settingWidget("hollows.target.fairy_grotto.send_coords"));mc.setScreen(new LusScreen("hollows",null,false,"hollows.target.fairy_grotto.coords_channel"));});
            action(()->{click(settingWidget("hollows.target.fairy_grotto.coords_channel"));OrbHudClient.config.save();var saved=OrbConfig.load();check(saved.hollows.targets.get("FAIRY_GROTTO").discovery.sendCoordinates&&saved.hollows.targets.get("FAIRY_GROTTO").discovery.channel==DiscoveryConfig.Channel.GUILD&&!saved.hollows.targets.get("BLUE").discovery.sendCoordinates,"per-structure controls save independently "+style);NotificationHud.clear();});
            action(()->shot("75-discovery-structure-"+style+".png"));
            action(()->{mc.setScreen(new LusScreen("esp",null,false,"esp.send_coords"));});
            action(()->{click(settingWidget("esp.send_coords"));mc.setScreen(new LusScreen("esp",null,false,"esp.local_coords"));});
            action(()->{click(settingWidget("esp.local_coords"));mc.setScreen(new LusScreen("esp",null,false,"esp.coords_channel"));});
            action(()->{click(settingWidget("esp.coords_channel"));check(OrbHudClient.config.esp.discovery.sendCoordinates&&OrbHudClient.config.esp.discovery.localCoordinates&&OrbHudClient.config.esp.discovery.channel==DiscoveryConfig.Channel.GUILD,"ESP module output controls work "+style);mc.setScreen(new LusScreen("esp",null,false,"esp.coordinate_warning"));});
            action(()->{boolean found=false;var lists=new ArrayList<ContainerEventHandler>();lists.add((ContainerEventHandler)field(mc.screen,"rows"));for(var window:windowList())lists.add((ContainerEventHandler)field(window,"list"));for(var list:lists)for(var row:list.children())if(field(row,"key").equals("esp.coordinate_warning"))found=((Component)field(row,"label")).getString().equals("常见怪物慎用发送坐标！");check(found,"common mob coordinate warning visible "+style);NotificationHud.clear();});
            action(()->shot("80-coordinate-warning-"+style+".png"));
            action(()->mc.setScreen(new LusScreen("hollows",null,false,"hollows.send_coords")));
            action(()->{click(settingWidget("hollows.send_coords"));mc.setScreen(new LusScreen("hollows",null,false,"hollows.local_coords"));});
            action(()->{click(settingWidget("hollows.local_coords"));mc.setScreen(new LusScreen("hollows",null,false,"hollows.coords_channel"));});
            action(()->{click(settingWidget("hollows.coords_channel"));OrbHudClient.config.save();var saved=OrbConfig.load();check(saved.hollows.discovery.sendCoordinates&&saved.hollows.discovery.localCoordinates&&saved.hollows.discovery.channel==DiscoveryConfig.Channel.GUILD,"Hollows module output controls save "+style);NotificationHud.clear();});
            action(()->shot("77-discovery-defaults-"+style+".png"));
            action(()->{});
        }
    }
    void adventureDiscoverySettings(){
        for(var style:ClickGuiConfig.Style.values()){
            action(()->{OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;OrbHudClient.config.clickGui.style=style;mc.setScreen(new LusScreen("fishing",null,false,"fishing.big.send_coords"));});
            action(()->{click(settingWidget("fishing.big.send_coords"));mc.setScreen(new LusScreen("fishing",null,false,"fishing.big.local_coords"));});
            action(()->{click(settingWidget("fishing.big.local_coords"));mc.setScreen(new LusScreen("fishing",null,false,"fishing.big.coords_channel"));});
            action(()->{click(settingWidget("fishing.big.coords_channel"));OrbHudClient.config.save();var c=OrbConfig.load().fishing.bigDiscovery;check(c.sendCoordinates&&c.localCoordinates&&c.channel==DiscoveryConfig.Channel.GUILD,"large sea creature coordinate controls save "+style);NotificationHud.clear();});
            action(()->shot("78-large-creature-coordinates-"+style+".png"));
            action(()->mc.setScreen(new LusScreen("corpses",null,false,"corpses.send_coords")));
            action(()->{click(settingWidget("corpses.send_coords"));mc.setScreen(new LusScreen("corpses",null,false,"corpses.local_coords"));});
            action(()->{click(settingWidget("corpses.local_coords"));mc.setScreen(new LusScreen("corpses",null,false,"corpses.coords_channel"));});
            action(()->{click(settingWidget("corpses.coords_channel"));check(OrbHudClient.config.corpses.discovery.sendCoordinates&&OrbHudClient.config.corpses.discovery.localCoordinates&&OrbHudClient.config.corpses.discovery.channel==DiscoveryConfig.Channel.GUILD,"corpse global controls work "+style);mc.setScreen(new LusScreen("corpses",null,false,"corpses.type.lapis.discovery_override"));});
            action(()->{check(settingWidget("corpses.type.lapis.send_coords")==null,"corpse child controls hidden by default "+style);click(settingWidget("corpses.type.lapis.discovery_override"));mc.setScreen(new LusScreen("corpses",null,false,"corpses.type.lapis.local_coords"));});
            action(()->{click(settingWidget("corpses.type.lapis.local_coords"));mc.setScreen(new LusScreen("corpses",null,false,"corpses.type.lapis.coords_channel"));});
            action(()->{click(settingWidget("corpses.type.lapis.coords_channel"));OrbHudClient.config.save();var c=OrbConfig.load().corpses;var child=c.types.get("LAPIS");check(child.discoveryOverride&&child.discovery.localCoordinates&&!child.discovery.sendCoordinates&&!c.types.get("UMBER").discoveryOverride,"corpse child settings save independently "+style);NotificationHud.clear();});
            action(()->shot("79-corpse-coordinate-override-"+style+".png"));
            action(()->mc.setScreen(new LusScreen("corpses",null,false,"corpses.type.lapis.discovery_override")));
            action(()->{click(settingWidget("corpses.type.lapis.discovery_override"));var c=OrbHudClient.config.corpses;var child=c.types.get("LAPIS");check(settingWidget("corpses.type.lapis.send_coords")==null&&child.effectiveDiscovery(c.discovery)==c.discovery&&child.discovery.localCoordinates,"corpse override off restores inheritance and retains values "+style);});
        }
    }
    long cachedBefore,renderedBefore;
    void notificationSettings(){
        for(var style:ClickGuiConfig.Style.values()){
            action(()->{OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;OrbHudClient.config.clickGui.style=style;mc.setScreen(new LusScreen("fishing",null,false,"notifications.duration.fishing"));});
            action(()->{
                var duration=settingWidget("notifications.duration.fishing");check(duration!=null,"notification duration visible in "+style);
                click(duration);check(Math.abs(OrbHudClient.config.notifications.duration("fishing")-31)<=1,"duration slider changes whole seconds in "+style);
                shot("70-"+style+"-notification-duration.png");
                if(style==ClickGuiConfig.Style.SIDEBAR){click(label("esp.title"));var f=screenMotion().frame(System.nanoTime());check(f.alpha()==1&&f.y()==0,"sidebar category navigation has no entrance motion");check(screenMotion().interactive(System.nanoTime()),"sidebar switches are immediately interactive");}
                mc.setScreen(new LusScreen("clickgui",null,false,"notifications.limit"));
            });
            action(()->{var limit=settingWidget("notifications.limit");check(limit!=null,"notification limit visible in "+style);click(limit);OrbHudClient.config.save();check(OrbConfig.load().notifications.maxVisible==4,"limit slider saves in "+style);});
            action(()->{var rule=new EspConfig.Rule();rule.nameContains="Zombie";OrbHudClient.config.esp.rules.add(rule);mc.setScreen(new LusScreen("esp",rule,false,"esp.max_distance"));});
            action(()->{var distance=settingWidget("esp.max_distance");check(distance!=null,"per-rule distance present in "+style);click(distance);OrbHudClient.config.save();check(Math.abs(OrbConfig.load().esp.rules.getLast().maxDistance-129)<=1,"distance slider applies and saves in "+style);});
        }
    }
    void adventureSettings(){
        for(var style:ClickGuiConfig.Style.values())for(var language:List.of(UiLanguage.ZH_CN,UiLanguage.EN_US))for(String id:List.of("fishing","hollows","corpses")){
            action(()->{OrbHudClient.config=new OrbConfig();OrbHudClient.config.clickGui.style=style;OrbHudClient.config.language=language;mc.setScreen(new LusScreen(id,null,false,""));});
            action(()->{
                check(!AdventureFeatures.enabled(id),id+" defaults off in "+style+" / "+language);
                check(find(mc.screen,w->w instanceof UiTheme.ToggleButton)!=null,id+" settings have actual controls");
                var key=KeyMapping.get("key.sanctuary_orbs."+id);var b=find(mc.screen,w->w instanceof UiTheme.FlatButton&&w.getMessage().equals(key.getTranslatedKeyMessage()));
                check(b!=null,id+" inline binding present");click(b);mc.screen.keyPressed(new KeyEvent(GLFW_KEY_J,0,0));
                check(key.matches(new KeyEvent(GLFW_KEY_J,0,0)),id+" inline binding applies");
                if(language==UiLanguage.ZH_CN)shot("60-"+style+"-"+id+".png");
            });
        }
        action(()->{OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;});
    }
    java.util.concurrent.CompletableFuture<Void> reloaded;
    void revisionSettings(){
        action(()->{OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;mc.setScreen(new LusScreen("clickgui",null,false,"clickgui.style"));});
        action(()->{check(label("lus.language") == null,"language uses value button, not duplicate navigation");shot("16-sidebar.png");click(label("clickgui.style.sidebar"));});
        action(()->{check(OrbHudClient.config.clickGui.style==ClickGuiConfig.Style.DROPDOWN,"two styles: sidebar to dropdown");check(windowList().size()==1,"dropdown opens independent settings window");shot("17-glass-clickgui.png");});
        action(()->{Object list=field(windowList().getLast(),"list");((net.minecraft.client.gui.components.AbstractScrollArea)list).setScrollAmount(0);});
        action(()->{var language=find(mc.screen,w->w instanceof UiTheme.FlatButton&&w.getMessage().getString().equals("简体中文"));check(language!=null,"language is inside ClickGUI");click(language);check(OrbHudClient.config.language==UiLanguage.EN_US,"merged language setting works");});
        action(()->{shot("18-glass-english.png");OrbHudClient.config.language=UiLanguage.ZH_CN;mc.setScreen(new LusScreen("clickgui",null,false,"clickgui.style"));});
        action(()->{click(label("clickgui.style.dropdown"));check(OrbHudClient.config.clickGui.style==ClickGuiConfig.Style.SIDEBAR,"dropdown switches directly back to sidebar");});
        action(()->{OrbHudClient.config.clickGui.style=ClickGuiConfig.Style.DROPDOWN;mc.setScreen(new LusScreen());});
        action(()->{check(windowList().isEmpty(),"home has category panels only");check(((List<?>)field(mc.screen,"categories")).size()==4,"four categories including Dungeon");shot("19-glass-home.png");});
        action(()->{var c=visualCategory();dragAt((int)field(c,"x")+12,(int)field(c,"y")+9,24,25);boolean before=OrbHudClient.config.enabled;categoryClick(0,0);check(OrbHudClient.config.enabled!=before,"left click toggles module");categoryClick(0,1);check(windowList().size()==1,"right click opens settings");});
        action(()->shot("20-glass-hud.png"));
        action(()->verifyWindowMove(90,-12));
        action(()->{
            check(movedButton.getX()==movedX&&movedButton.getY()==movedY,"render keeps dragged control at its new position");
            boolean before=OrbHudClient.config.enabled;click(movedButton);
            check(OrbHudClient.config.enabled!=before,"dragged HUD switch responds at its new coordinates");shot("36-window-dragged.png");
        });
        action(()->{Object w=windowList().getLast();int x=(int)field(w,"x"),y=(int)field(w,"y"),ww=(int)field(w,"w"),h=(int)field(w,"h");dragAt(x+ww-3,y+h-3,x+ww-13,y+h-23);check((int)field(w,"h")<h,"window resizes");});
        action(()->{Object w=windowList().getLast();var list=(net.minecraft.client.gui.components.AbstractScrollArea)field(w,"list");double old=list.scrollAmount();mc.screen.mouseScrolled(list.getX()+30,list.getY()+30,0,-3);check(list.scrollAmount()>old,"wheel scroll changes offset");});
        action(()->shot("21-scroll-middle.png"));
        action(()->verifyWindowMove(-80,-20));
        action(()->shot("37-scrolled-window-dragged.png"));
        action(()->{var list=(net.minecraft.client.gui.components.AbstractScrollArea)field(windowList().getLast(),"list");list.setScrollAmount(0);});
        action(()->{var list=(net.minecraft.client.gui.components.AbstractScrollArea)field(windowList().getLast(),"list");dragAt(list.getRight()-3,list.getY()+6,list.getRight()-3,list.getBottom()-2);check(list.scrollAmount()>list.maxScrollAmount()*.8,"single scrollbar thumb drags to bottom");});
        action(()->shot("22-scroll-bottom.png"));
        action(()->{categoryClick(1,1);check(windowList().size()==2,"multiple module windows stay open");});
        action(()->shot("23-glass-overlap.png"));
        action(()->{Object w=windowList().getLast();clickAt((int)field(w,"x")+(int)field(w,"w")-11,(int)field(w,"y")+12,0);check(((UiMotion)field(w,"motion")).closing(),"close starts top window animation");});
        action(()->check(windowList().size()==1,"close removes top window only"));
        action(()->{var search=find(mc.screen,w->w instanceof net.minecraft.client.gui.components.EditBox);((net.minecraft.client.gui.components.EditBox)search).setValue("语言");});
        action(()->{check(label("lus.language")!=null,"search finds merged language option");shot("24-search-language.png");click(label("lus.language"));});
        action(()->{check(field(windowList().getLast(),"section").equals("clickgui"),"language search opens ClickGUI");shot("25-search-target.png");});
        action(()->{mc.options.guiScale().set(3);mc.resizeGui();mc.setScreen(new LusScreen("hud",null,false,""));});
        action(()->shot("26-glass-narrow.png"));
        action(()->{FontSizing.activate(2,2);mc.setScreen(new LusScreen("hud",null,false,""));});
        action(()->{shot("27-large-spacing.png");FontSizing.activate(1,1);mc.options.guiScale().set(2);mc.resizeGui();mc.setScreen(new LusScreen());});
        action(()->{categoryClick(-1,1);check((boolean)field(visualCategory(),"folded"),"right click folds category");});
        action(()->shot("28-folded.png"));
        action(()->{categoryClick(-1,1);categoryClick(0,1);});
        action(()->{shot("29-flow-a.png");renderedBefore=NvgUiRenderer.rendered;cachedBefore=NvgUiRenderer.cached;});
        action(()->{});action(()->{});action(()->{});
        action(()->{shot("30-idle-b.png");check(NvgUiRenderer.rendered==renderedBefore,"native windows do not redraw NanoVG framebuffer");check(NvgUiRenderer.cached>cachedBefore,"stationary screen vector layer stays cached");});
        action(()->{((net.minecraft.client.gui.components.EditBox)field(mc.screen,"search")).setValue("ClickGUI style");});
        action(()->{check(label("clickgui.style")!=null,"English option search works");click(label("clickgui.style"));});
        action(()->{var button=find(mc.screen,w->w instanceof UiTheme.FlatButton b&&b.swatch==OrbHudClient.config.clickGui.accent);check(button!=null,"accent picker exists");click(button);check(mc.screen instanceof ColorPickerScreen,"opens palette");});
        action(()->{var hex=find(mc.screen,w->w instanceof net.minecraft.client.gui.components.EditBox);((net.minecraft.client.gui.components.EditBox)hex).setValue("#55FFAA");click(label("ui.apply"));check(OrbHudClient.config.clickGui.accent==0xff55ffaa,"custom palette retained");});
        action(()->{shot("31-custom-accent.png");OrbHudClient.config.clickGui=new ClickGuiConfig();OrbHudClient.config.clickGui.style=ClickGuiConfig.Style.DROPDOWN;mc.setScreen(new LusScreen("fonts",null,false,""));});
        action(()->{var choose=find(mc.screen,w->w instanceof UiTheme.FlatButton&&w.getMessage().getString().equals("…"));click(choose);check(mc.screen instanceof FontPickerScreen,"font picker opens");});
        action(()->shot("32-font-scrollbar.png"));
        action(()->{mc.setScreen(new LusScreen("clickgui",null,false,""));NvgUi.available=false;});
        action(()->{shot("33-native-fallback.png");NvgUi.available=true;});
        action(()->{reloaded=mc.reloadResourcePacks();});
        steps.add(()->reloaded.isDone());
        action(()->{reloaded.join();check(NvgUi.available,"resource reload keeps vector rendering available");shot("34-after-resource-reload.png");});
    }
    UiMotion screenMotion()throws Exception{var f=LusScreen.class.getDeclaredField("motion");f.setAccessible(true);return (UiMotion)f.get(mc.screen);}
    void animatedUiSettings(){
        action(()->{stepTicks=1;OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.EN_US;OrbHudClient.config.clickGui.style=ClickGuiConfig.Style.DROPDOWN;mc.setScreen(new LusScreen());});
        action(()->shot("44-dropdown-opening.png"));
        steps.add(()->screenMotion().interactive(System.nanoTime()));
        action(()->{
            var panels=(List<?>)field(mc.screen,"categories");int previous=0,previousY=-1;
            for(var panel:panels){int x=(int)field(panel,"x"),w=(int)field(panel,"w");int y=(int)field(panel,"y");if(y!=previousY)previous=0;check(x>=previous&&x+w<=mc.screen.width,"adaptive categories fit without overlap");previous=x+w;previousY=y;
                for(String id:(List<String>)field(panel,"features")){
                    String key=switch(id){case "hud"->"lus.feature";case "esp"->"esp.title";case "leap"->"leap.title";case "fishing","hollows","corpses"->id+".title";case "screens"->"screens.title";case "fonts"->"ui.fonts.title";default->"clickgui.title";};
                    int reserve=List.of("hud","esp","leap","fishing","hollows","corpses").contains(id)?49:27;
                    check(mc.font.width(UiText.of(key))<=w-reserve,"full English category label fits: "+id);
                }
            }
            check(((List<?>)field(panels.get(0),"features")).equals(List.of("leap")),"Dungeon contains only Quick Leap");
            check(((List<?>)field(panels.get(1),"features")).equals(List.of("fishing","hollows","corpses")),"other SkyBlock modules retain their category");
            shot("45-complete-english-labels.png");categoryClick(0,1);
        });
        action(()->shot("46-window-opening.png"));
        steps.add(()->((UiMotion)field(windowList().getLast(),"motion")).interactive(System.nanoTime()));
        action(()->{var w=windowList().getLast();clickAt((int)field(w,"x")+(int)field(w,"w")-11,(int)field(w,"y")+12,0);check(windowList().size()==1,"closing window remains visible for fade");});
        action(()->shot("47-window-closing.png"));
        steps.add(()->windowList().isEmpty());
        action(()->{check(windowList().isEmpty(),"window disappears after fade");mc.screen.onClose();check(mc.screen instanceof LusScreen,"closing screen remains until exit animation completes");});
        action(()->shot("48-dropdown-closing.png"));
        steps.add(()->!(mc.screen instanceof LusScreen));
        action(()->{check(UiOpacity.color(0xff123456)==0xff123456,"screen exit restores unrelated render opacity");OrbHudClient.config.clickGui.style=ClickGuiConfig.Style.SIDEBAR;mc.setScreen(new LusScreen());});
        action(()->shot("49-sidebar-opening.png"));
        steps.add(()->screenMotion().interactive(System.nanoTime()));
        action(()->{mc.screen.onClose();check(screenMotion().closing(),"sidebar also animates closing");});
        steps.add(()->!(mc.screen instanceof LusScreen));
        action(()->{stepTicks=6;mc.options.guiScale().set(3);mc.resizeGui();OrbHudClient.config.clickGui.style=ClickGuiConfig.Style.DROPDOWN;mc.setScreen(new LusScreen());});
        steps.add(()->screenMotion().interactive(System.nanoTime()));
        action(()->{
            var panel=visualCategory();var widthField=panel.getClass().getDeclaredField("w");widthField.setAccessible(true);widthField.setInt(panel,110);int w=110;
            var method=LusScreen.class.getDeclaredMethod("fitLabel",String.class,int.class);method.setAccessible(true);
            String shortened=(String)method.invoke(mc.screen,"Better Health Bar",w-49);
            check(shortened.endsWith("…")&&mc.font.width(shortened)<=w-49,"narrow categories use a fitting ellipsis");
            int mouseX=(int)field(panel,"x")+12,mouseY=(int)field(panel,"y")+33;
            var g=new GuiGraphicsExtractor(mc,new net.minecraft.client.renderer.state.gui.GuiRenderState(),mouseX,mouseY);
            mc.screen.extractRenderState(g,mouseX,mouseY,0);check(field(g,"deferredTooltip")!=null,"clipped label schedules full-name tooltip");shot("50-narrow-labels.png");
            mc.options.guiScale().set(2);mc.resizeGui();OrbHudClient.config.language=UiLanguage.ZH_CN;mc.setScreen(new LusScreen());
        });
        action(()->{check(UiText.of("lus.feature").getString().equals("更好的血条"),"requested Chinese feature name is applied");shot("51-chinese-labels.png");});
        action(()->{
            var state=new net.minecraft.client.renderer.state.gui.GuiRenderState();var g=new GuiGraphicsExtractor(mc,state,0,0);
            double before=UiOpacity.multiply(.5);
            try{
                g.fillGradient(0,0,10,10,0xff112233,0xff445566);
                g.text(mc.font,"Fade",20,20,0xff112233,false);
                NativeUi.rounded(g,40,40,40,20,5,0xff112233,false);
            }finally{UiOpacity.restore(before);}
            var texts=new ArrayList<net.minecraft.client.renderer.state.gui.GuiTextRenderState>();state.forEachText(texts::add);
            check(texts.size()==1&&texts.getFirst().color>>>24==128,"native text receives opacity exactly once");
            var elements=new ArrayList<net.minecraft.client.renderer.state.gui.GuiElementRenderState>();state.forEachElement(elements::add,net.minecraft.client.renderer.state.gui.GuiRenderState.TraverseRange.ALL);
            check(elements.stream().anyMatch(e->e instanceof net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState r&&r.col1()>>>24==128&&r.col2()>>>24==128),"native gradient endpoints fade together");
            var sprites=elements.stream().filter(e->e instanceof net.minecraft.client.renderer.state.gui.BlitRenderState).map(e->(net.minecraft.client.renderer.state.gui.BlitRenderState)e).toList();
            check(!sprites.isEmpty()&&sprites.stream().allMatch(e->e.color()>>>24==128),"rounded atlas slices receive opacity exactly once");
        });
    }
    AbstractWidget settingWidget(String key)throws Exception{
        var lists=new ArrayList<ContainerEventHandler>();lists.add((ContainerEventHandler)field(mc.screen,"rows"));
        for(var window:windowList())lists.add((ContainerEventHandler)field(window,"list"));
        for(var list:lists)for(var row:list.children())if(field(row,"key").equals(key))return ((List<AbstractWidget>)field(row,"widgets")).getFirst();
        return null;
    }
    void layoutAndRuleSettings(){
        action(()->{OrbHudClient.config=new OrbConfig();OrbHudClient.config.language=UiLanguage.ZH_CN;mc.setScreen(new LusScreen("hud",null,false,"hud.gap"));});
        action(()->{var b=settingWidget("hud.gap");clickAt(b.getX()+4,b.getY()+10,0);check(OrbHudClient.config.orbGap==0,"gap slider reaches zero");mc.setScreen(new LusScreen("hud",null,false,"hud.border_width"));});
        action(()->{var b=settingWidget("hud.border_width");clickAt(b.getRight()-4,b.getY()+10,0);check(OrbHudClient.config.orbBorderWidth==8,"border slider reaches eight pixels");mc.setScreen(new LusScreen("hud",null,false,"hud.color.border"));});
        action(()->{click(settingWidget("hud.color.border"));check(mc.screen instanceof ColorPickerScreen,"orb border opens independent palette");});
        action(()->{var hex=find(mc.screen,w->w instanceof net.minecraft.client.gui.components.EditBox);((net.minecraft.client.gui.components.EditBox)hex).setValue("#22CC88");click(label("ui.apply"));check(OrbHudClient.config.orbBorderColor==0xff22cc88,"border palette applies");});
        action(()->{shot("38-orb-border-settings.png");mc.setScreen(new ArtScreen());check(OrbConfig.load().orbGap==0&&OrbConfig.load().orbBorderWidth==8,"orb layout settings save on leaving settings");});
        action(()->{shot("39-zero-gap-wide-border.png");OrbHudClient.config.orbGap=80;OrbHudClient.config.orbScale=1.25;});
        action(()->{shot("40-maximum-gap.png");OrbHudClient.config.orbBorderWidth=0;});
        action(()->{shot("41-hidden-border.png");mc.setScreen(new LusScreen("hud",null,false,"hud.border_theme"));});
        action(()->{click(settingWidget("hud.border_theme"));check(OrbHudClient.config.orbBorderColor==0,"orb border can return to ClickGUI theme");});
        action(()->{
            var c=new OrbConfig();c.language=UiLanguage.ZH_CN;
            var a=new EspConfig.Rule();a.name="Simple";a.nameContains="Zombie";
            var b=new EspConfig.Rule();b.name="Advanced";b.simpleMode=false;b.condition=new EspCondition();b.condition.text="Skeleton";
            c.esp.rules.add(a);c.esp.rules.add(b);OrbHudClient.config=c;mc.setScreen(new LusScreen("esp",null,false,""));
        });
        action(()->{check(settingWidget("esp.simple")==null,"ESP overview has no global simple mode");mc.setScreen(new LusScreen("esp",OrbHudClient.config.esp.rules.getFirst(),false,"esp.simple"));});
        action(()->{
            check(settingWidget("esp.name_contains")!=null&&!label("ui.open_blocks").active,"simple rule exposes name input and disables blocks");
            click(settingWidget("esp.simple"));check(!OrbHudClient.config.esp.rules.getFirst().simpleMode&&!OrbHudClient.config.esp.rules.getLast().simpleMode,"only selected rule changes mode");
        });
        action(()->{
            check(settingWidget("esp.name_contains")==null&&label("ui.open_blocks").active,"advanced rule enables blocks and hides simple input");
            shot("42-per-rule-advanced.png");click(settingWidget("esp.simple"));
            check(OrbHudClient.config.esp.rules.getFirst().simpleMode&&!OrbHudClient.config.esp.rules.getLast().simpleMode,"mixed per-rule modes coexist");
        });
        action(()->{shot("43-per-rule-simple.png");mc.setScreen(new LusScreen("esp",null,false,""));var saved=OrbConfig.load();check(saved.esp.rules.getFirst().simpleMode&&!saved.esp.rules.getLast().simpleMode,"mixed rule modes persist");});
    }
    AbstractWidget movedButton;int movedX,movedY;
    void verifyWindowMove(int requestedX,int requestedY)throws Exception{
        Object window=windowList().getLast();int x=(int)field(window,"x"),y=(int)field(window,"y");
        var list=(net.minecraft.client.gui.components.AbstractSelectionList<?>)field(window,"list");
        List<net.minecraft.client.gui.layouts.LayoutElement> entries=new ArrayList<>();
        for(Object entry:list.children())entries.add((net.minecraft.client.gui.layouts.LayoutElement)entry);
        var points=entries.stream().map(e->new int[]{e.getX(),e.getY()}).toList();
        var widgets=new ArrayList<AbstractWidget>();
        for(var entry:entries)for(var widget:((ContainerEventHandler)entry).children())if(widget instanceof AbstractWidget w)widgets.add(w);
        var bounds=widgets.stream().map(w->new int[]{w.getX(),w.getY()}).toList();
        double scroll=list.scrollAmount();
        dragAt(x+20,y+10,x+20+requestedX,y+10+requestedY);
        int dx=(int)field(window,"x")-x,dy=(int)field(window,"y")-y;
        check(dx!=0&&dy!=0,"window moves on both axes");
        check(list.scrollAmount()==scroll,"drag preserves scroll position");
        check(entries.equals(list.children()),"drag preserves existing entries and input state");
        boolean rowBounds=true,widgetBounds=true;
        for(int i=0;i<entries.size();i++)rowBounds&=entries.get(i).getX()==points.get(i)[0]+dx&&entries.get(i).getY()==points.get(i)[1]+dy;
        for(int i=0;i<widgets.size();i++)widgetBounds&=widgets.get(i).getX()==bounds.get(i)[0]+dx&&widgets.get(i).getY()==bounds.get(i)[1]+dy;
        check(rowBounds,"all entry labels and cards follow the window immediately");
        check(widgetBounds,"all control hitboxes follow the window before the next render");
        movedButton=widgets.stream().filter(w->w instanceof UiTheme.ToggleButton).findFirst().orElseThrow();movedX=movedButton.getX();movedY=movedButton.getY();
    }
    static Object field(Object target,String name)throws Exception{var f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    @SuppressWarnings("unchecked") List<Object> windowList()throws Exception{return (List<Object>)field(mc.screen,"windows");}
    void clickAt(double x,double y,int button){var e=new MouseButtonEvent(x,y,new MouseButtonInfo(button,0));mc.screen.mouseClicked(e,false);mc.screen.mouseReleased(e);}
    void dragAt(double x,double y,double targetX,double targetY){var start=new MouseButtonEvent(x,y,new MouseButtonInfo(0,0));var end=new MouseButtonEvent(targetX,targetY,new MouseButtonInfo(0,0));mc.screen.mouseClicked(start,false);mc.screen.mouseDragged(end,targetX-x,targetY-y);mc.screen.mouseReleased(end);}
    AbstractWidget label(String key){return find(mc.screen,w->w instanceof UiTheme.FlatButton&&w.getMessage().getString().equals(UiText.of(key).getString()));}
    void settings()throws Exception{
        var toggle=find(mc.screen,w->w instanceof UiTheme.ToggleButton);
        check(toggle!=null,"ESP overview toggle exists");boolean before=OrbHudClient.config.esp.enabled;
        click(toggle);check(OrbHudClient.config.esp.enabled!=before,"settings toggle changes feature");
        check(!notifications().frames(System.nanoTime()).isEmpty(),"settings toggle also posts notification");
        check(OrbConfig.load().esp.enabled==OrbHudClient.config.esp.enabled,"toggle state saves immediately");
        check(SettingsSearch.find(OrbHudClient.config,"自定义高亮 快捷键").stream().anyMatch(e->e.key().equals("esp.binding")),"Chinese search finds shortcut");
    }
    void shortcut()throws Exception{
        var key=KeyMapping.get("key.sanctuary_orbs.esp");key.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW_KEY_G));KeyMapping.resetMapping();mc.options.save();
        check(Files.readString(mc.gameDirectory.toPath().resolve("options.txt")).contains("key_key.sanctuary_orbs.esp:key.keyboard.g"),"shortcut is persisted by native options");
        EspShortcut.setEnabled(false);NotificationHud.clear();
        keyboard(GLFW_PRESS);check(OrbHudClient.config.esp.enabled,"physical keyboard press enables ESP");
        keyboard(GLFW_REPEAT);keyboard(GLFW_REPEAT);keyboard(GLFW_RELEASE);
        check(OrbHudClient.config.esp.enabled&&notifications().frames(System.nanoTime()).size()==1,"hold/release never repeats toggle");
        keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);check(!OrbHudClient.config.esp.enabled,"next physical press disables ESP");
        check(CustomEsp.targets().isEmpty(),"disable clears scanned targets immediately");
        check(!OrbConfig.load().esp.enabled,"shortcut state persists");
        mc.setScreen(new ChatScreen("",false));keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(!OrbHudClient.config.esp.enabled,"typing in chat does not toggle ESP");
        mc.setScreen(new LusScreen("esp",null,false,""));keyboard(GLFW_PRESS);keyboard(GLFW_RELEASE);
        check(!OrbHudClient.config.esp.enabled,"key in menu does not toggle ESP");mc.setScreen(null);
        key.setKey(InputConstants.Type.MOUSE.getOrCreate(4));KeyMapping.resetMapping();mouse(GLFW_PRESS);mouse(GLFW_RELEASE);
        check(OrbHudClient.config.esp.enabled,"mouse side button toggles ESP");
        key.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW_KEY_G));KeyMapping.resetMapping();
        NotificationHud.clear();NotificationHud.showEsp(true);
    }
    NotificationStack notifications()throws Exception{var f=NotificationHud.class.getDeclaredField("STACK");f.setAccessible(true);return (NotificationStack)f.get(null);}
    static AbstractWidget find(GuiEventListener root,java.util.function.Predicate<AbstractWidget> predicate){
        if(root instanceof AbstractWidget w&&predicate.test(w))return w;
        if(root instanceof ContainerEventHandler c)for(var child:c.children()){var found=find(child,predicate);if(found!=null)return found;}return null;
    }
    void click(AbstractWidget w){var e=new MouseButtonEvent(w.getX()+w.getWidth()/2d,w.getY()+w.getHeight()/2d,new MouseButtonInfo(0,0));mc.screen.mouseClicked(e,false);mc.screen.mouseReleased(e);}
    void keyboard(int action)throws Exception{var m=KeyboardHandler.class.getDeclaredMethod("keyPress",long.class,int.class,KeyEvent.class);m.setAccessible(true);m.invoke(mc.keyboardHandler,mc.getWindow().handle(),action,new KeyEvent(GLFW_KEY_G,0,0));}
    void mouse(int action)throws Exception{var m=MouseHandler.class.getDeclaredMethod("onButton",long.class,MouseButtonInfo.class,int.class);m.setAccessible(true);m.invoke(mc.mouseHandler,mc.getWindow().handle(),new MouseButtonInfo(4,0),action);}
    void shot(String name){Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{try(image){image.writeToFile(out.resolve(name));}catch(Exception e){throw new RuntimeException(e);}});}
    static final class ArtScreen extends Screen {
        ArtScreen(){super(Component.literal("LUS pixel HUD validation"));}
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
            g.fill(0,0,width,height,0xff202832);g.text(Minecraft.getInstance().font,"LUS 0.9.0 / "+OrbHudClient.config.style+" / native renderer",12,16,0xffeeeeee,true);
            g.text(Minecraft.getInstance().font,"Demo values / illustrative hotbar / offline test",12,33,0xffaaaaaa,false);
            int x=width/2-91,y=height-22;g.fill(x,y,x+182,y+22,0xff677078);
            for(int i=0;i<9;i++){int xx=x+2+i*20;g.fill(xx,y+2,xx+18,y+20,0xff101820);g.text(Minecraft.getInstance().font,Integer.toString(i+1),xx+6,y+7,0xffabb6be,true);}
            OrbRenderer.render(g,true);
        }
        @Override public void removed(){OrbRenderer.reset();}
    }
}

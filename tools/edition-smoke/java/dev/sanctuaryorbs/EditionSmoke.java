package dev.sanctuaryorbs;

import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Runs only against the packaged Legit JAR, in an offline muted fixture. */
public final class EditionSmoke implements ClientModInitializer {
    interface Step { boolean run() throws Exception; }
    interface Action { void run() throws Exception; }
    final ArrayDeque<Step> steps=new ArrayDeque<>();
    Minecraft mc;int tick,checks;final Path out=Path.of("../screenshots");
    void action(Action a){steps.add(()->{a.run();return true;});}
    void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;System.out.println("EDITION_CHECK "+name);}
    static Object field(Object target,String name)throws Exception{var f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    static Object staticField(Class<?> type,String name)throws Exception{var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(null);}
    void shot(String name){Screenshot.takeScreenshot(mc.getMainRenderTarget(),image->{try(image){image.writeToFile(out.resolve(name));}catch(Exception e){throw new RuntimeException(e);}});}
    Set<String> rowKeys()throws Exception{
        var rows=(AbstractSelectionList<?>)field(mc.screen,"rows");
        if(OrbHudClient.config.clickGui.style==ClickGuiConfig.Style.DROPDOWN){var windows=(List<?>)field(mc.screen,"windows");rows=(AbstractSelectionList<?>)field(windows.getFirst(),"list");}
        Set<String> keys=new HashSet<>();for(Object row:rows.children())keys.add((String)field(row,"key"));return keys;
    }
    @Override public void onInitializeClient(){
        action(()->{
            Files.createDirectories(out);check(!BuildEdition.CHEAT,"packaged Legit edition loaded");
            check(OrbHudClient.config.esp.depthCheck,"Cheat config imported with depth enabled");
            check(Math.abs(OrbHudClient.config.orbScale-.9)<.001,"shared HUD configuration migrated");
            OrbHudClient.config.save();
            var configDir=mc.gameDirectory.toPath().resolve("config");
            check(Files.exists(configDir.resolve("lus-legit.json")),"Legit owns separate config");
            check(Files.readString(configDir.resolve("sanctuary-orbs.json")).contains("\"autoFish\":true"),"Cheat config untouched");
            for(String name:List.of("ManualLeap","LeapState","HollowsScanner","HollowsPatterns","FishingCycle"))check(getClass().getResource("/dev/sanctuaryorbs/"+name+".class")==null,"excluded "+name);
            check(KeyMapping.get("key.sanctuary_orbs.leap")==null,"no Quick Leap binding");
            check(KeyMapping.get("key.sanctuary_orbs.hollows")==null,"no Crystal Hollows binding");
            check(KeyMapping.get("key.sanctuary_orbs.esp")!=null,"Custom ESP shortcut retained");
            check(staticField(EspRenderer.class,"occluded")!=null,"depth pipeline created");
            check(staticField(EspRenderer.class,"throughWalls")==null,"no through-wall Custom ESP pipeline created");
            OrbHudClient.config.esp.depthCheck=false;check(BuildEdition.espDepth(false),"runtime config mutation cannot bypass depth");
            mc.options.guiScale().set(2);mc.resizeGui();mc.options.renderDistance().set(2);
        });
        for(var language:List.of(UiLanguage.ZH_CN,UiLanguage.EN_US))for(var style:ClickGuiConfig.Style.values()){
            action(()->{OrbHudClient.config.language=language;OrbHudClient.config.clickGui.style=style;mc.setScreen(new LusScreen());});
            action(()->{
                var groups=(List<?>)field(mc.screen,style==ClickGuiConfig.Style.SIDEBAR?"sidebarGroups":"categories");
                check(groups.size()==3,style+" removes empty Dungeon category");
                check(field(groups.getFirst(),"key").equals("dropdown.skyblock"),style+" retains category order");
                check(SettingsSearch.find(OrbHudClient.config,"Quick Leap").isEmpty(),"no removed search result");
                shot(language+"-"+style+"-categories.png");
                mc.setScreen(new LusScreen("esp",null,false,""));
            });
            action(()->{var keys=rowKeys();check(keys.contains("esp.enabled"),"ESP controls retained");check(!keys.contains("esp.through_walls"),"no through-wall UI option");shot(language+"-"+style+"-esp.png");mc.setScreen(new LusScreen("fishing",null,false,""));});
            action(()->{
                var keys=rowKeys();for(String key:List.of("fishing.auto","fishing.jump","fishing.move","fishing.rotate","fishing.lotus_keep_jump","fishing.reel_delay","fishing.recast_delay"))check(!keys.contains(key),"no automation setting "+key);
                check(keys.contains("fishing.hotspots")&&keys.contains("fishing.big_alerts"),"manual fishing visuals retained");
                shot(language+"-"+style+"-fishing.png");mc.setScreen(new LusScreen("corpses",null,false,""));
            });
            action(()->{check(rowKeys().contains("corpses.enabled"),"corpses settings retained");});
        }
        action(()->mc.createWorldOpenFlows().createFreshLevel("lus-edition-fixture-"+System.currentTimeMillis(),
            new LevelSettings("LUS edition fixture",GameType.CREATIVE,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT),
            new WorldOptions(1,false,false),WorldPresets::createFlatWorldDimensions,new TitleScreen()));
        steps.add(()->mc.level!=null&&mc.player!=null&&mc.screen==null&&mc.getOverlay()==null);
        action(()->{
            check(BuildEdition.espDepth(false),"depth enforced in world");
            OrbHudClient.config.fishing.enabled=true;OrbHudClient.config.corpses.enabled=true;
            for(int i=0;i<10;i++)AdventureFeatures.tick(mc);
            check(FishingHelper.status().equals(UiText.of("fishing.visual_only").getString()),"fishing remains display-only in world");
            var rule=new EspConfig.Rule();rule.nameContains="Zombie";OrbHudClient.config.esp.rules.add(rule);OrbHudClient.config.esp.enabled=true;
            var mob=net.minecraft.world.entity.EntityType.ZOMBIE.create(mc.level,net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            mob.setId(-29801);mob.setPos(mc.player.position().add(3,0,3));mc.level.addEntity(mob);
            CustomEsp.invalidate();for(int i=0;i<10;i++)CustomEsp.tick(mc);
            check(CustomEsp.targets().size()==1,"Custom ESP still finds loaded entities");
        });
        action(()->shot("legit-world-esp.png"));
        action(()->{
            mc.disconnectFromWorld(Component.empty());});
        action(()->{check(CustomEsp.targets().isEmpty(),"disconnect clears ESP after client-thread reset");
            Files.writeString(out.resolve("result.txt"),"PASS "+checks+" checks\n");System.out.println("LUS_EDITION_SMOKE_COMPLETE checks="+checks);mc.stop();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client->{mc=client;if(mc.getOverlay()!=null)return;if(++tick%8!=0)return;
            try{if(!steps.isEmpty()&&steps.peek().run())steps.remove();if(tick>2400)throw new AssertionError("timeout");}
            catch(Throwable e){System.err.println("LUS_EDITION_SMOKE_FAILED");e.printStackTrace();try{Files.writeString(out.resolve("result.txt"),"FAIL "+e);}catch(Exception ignored){}mc.stop();}
        });
    }
}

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
    public static final List<String> localMessages=new ArrayList<>(),commands=new ArrayList<>();
    net.minecraft.world.entity.decoration.ArmorStand corpse;
    net.minecraft.world.entity.animal.frog.Frog creature;
    net.minecraft.world.entity.decoration.ArmorStand creatureLabel;
    net.minecraft.world.phys.Vec3 corpseFront,corpseBehind;
    final List<net.minecraft.core.BlockPos> wall=new ArrayList<>();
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
        corpseVisibilityChecks();
        largeCreatureVisibilityChecks();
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
    void largeCreatureVisibilityChecks(){
        action(()->{
            AdventureLocation.update("SkyBlock","lotus_atoll","edition-fishing-fixture");AdventureFeatures.tick(mc);
            FishingHelper.reset();DiscoveryChat.reset();DiscoveryChat.begin(mc);NotificationHud.clear();localMessages.clear();commands.clear();
            var c=OrbHudClient.config.fishing;c.enabled=true;c.bigMobs=true;c.bigAlerts=true;c.hotspots=false;c.lotusJumpers=false;
            c.bigDiscovery.localCoordinates=true;c.bigDiscovery.sendCoordinates=true;
            creature=net.minecraft.world.entity.EntityType.FROG.create(mc.level,net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            creature.setId(-29820);creature.setPos(corpseBehind);mc.level.addEntity(creature);
            creatureLabel=new net.minecraft.world.entity.decoration.ArmorStand(mc.level,corpseBehind.x,corpseBehind.y+1,corpseBehind.z);
            creatureLabel.setId(-29821);creatureLabel.setCustomName(Component.literal("[Lv100] Jumper 1/2M❤"));mc.level.addEntity(creatureLabel);
        });
        action(()->{
            check(!TargetVisibility.visible(mc,creature),"large creature behind camera is not visible");
            check(FishingHelper.waypoints().isEmpty()&&localMessages.isEmpty()&&commands.isEmpty(),"behind-camera creature creates no marker or coordinates");
            check(((NotificationStack)staticField(NotificationHud.class,"STACK")).frames(System.nanoTime()).isEmpty(),"no hidden-creature toast");
            moveCreature(corpseFront);
            for(var at:wall)mc.level.setBlock(at,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),3);
        });
        action(()->{
            check(!TargetVisibility.visible(mc,creature),"large creature behind wall is not visible");
            check(FishingHelper.waypoints().isEmpty()&&localMessages.isEmpty()&&commands.isEmpty(),"wall prevents creature discovery and outputs");
            for(var at:wall)mc.level.setBlock(at,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),3);
        });
        action(()->{
            check(TargetVisibility.visible(mc,creature),"large creature visible after wall removed");
            check(FishingHelper.waypoints().size()==1,"visible large creature gets marker");
            check(localMessages.size()==1&&commands.size()==1,"visible creature reports once to each output");
            moveCreature(corpseBehind);
        });
        action(()->{
            check(FishingHelper.waypoints().isEmpty(),"hidden creature loses visible marker");
            moveCreature(corpseFront);
        });
        action(()->{
            check(localMessages.size()==1&&commands.size()==1,"creature reappears without repeated coordinates");
            check(((NotificationStack)staticField(NotificationHud.class,"STACK")).frames(System.nanoTime()).size()==1,"creature reappears without repeated toast");
            DiscoveryChat.reset();DiscoveryChat.begin(mc);localMessages.clear();commands.clear();
            for(int i=0;i<5;i++)FishingHelper.tick(mc);
            moveCreature(corpseBehind);DiscoveryChat.messages.tick(System.nanoTime(),commands::add);
            check(commands.isEmpty(),"queued creature coordinates cancelled after leaving view");
            moveCreature(corpseFront);
        });
        action(()->{
            check(localMessages.size()==1&&commands.size()==1,"visible creature resumes cancelled output without duplicate local report");
            OrbHudClient.config.fishing.enabled=false;FishingHelper.reset();DiscoveryChat.reset();
        });
    }
    void moveCreature(net.minecraft.world.phys.Vec3 position){creature.setPos(position);creatureLabel.setPos(position.add(0,1,0));}

    void corpseVisibilityChecks(){
        action(()->{
            OrbHudClient.config.esp.enabled=false;CustomEsp.tick(mc);OrbHudClient.config.fishing.enabled=false;
            AdventureLocation.update("SkyBlock","mineshaft","edition-visibility-fixture");AdventureFeatures.tick(mc);
            DiscoveryChat.begin(mc);NotificationHud.clear();localMessages.clear();commands.clear();
            mc.player.setYRot(0);mc.player.yRotO=0;mc.player.setXRot(0);mc.player.xRotO=0;
            corpseFront=mc.player.position().add(0,0,6);corpseBehind=mc.player.position().add(0,0,-6);
            corpse=new net.minecraft.world.entity.decoration.ArmorStand(mc.level,corpseBehind.x,corpseBehind.y,corpseBehind.z);corpse.setId(-29810);
            var helmet=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET);
            var tag=new net.minecraft.nbt.CompoundTag();tag.putString("id",CorpseIdentity.LAPIS.helmet);
            helmet.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));
            corpse.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,helmet);mc.level.addEntity(corpse);
            var config=OrbHudClient.config.corpses;config.enabled=true;config.discovery.localCoordinates=true;config.discovery.sendCoordinates=true;
        });
        action(()->{
            check(!TargetVisibility.visible(mc,corpse),"corpse behind camera is not visible");
            check(MineshaftCorpses.waypoints().isEmpty()&&localMessages.isEmpty()&&commands.isEmpty(),"behind-camera corpse creates no marker or coordinate report");
            check(((NotificationStack)staticField(NotificationHud.class,"STACK")).frames(System.nanoTime()).isEmpty(),"no hidden-corpse toast");
            corpse.setPos(corpseFront);
            var origin=net.minecraft.core.BlockPos.containing(mc.player.position().add(0,0,3));
            for(int dx=-2;dx<=2;dx++)for(int dy=0;dy<=3;dy++){
                var at=origin.offset(dx,dy,0);wall.add(at);mc.level.setBlock(at,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),3);
            }
        });
        action(()->{
            check(!TargetVisibility.visible(mc,corpse),"front corpse behind solid wall is not visible");
            check(MineshaftCorpses.waypoints().isEmpty()&&localMessages.isEmpty()&&commands.isEmpty(),"wall prevents discovery and both outputs");
            for(var at:wall)mc.level.setBlock(at,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),3);
        });
        action(()->{
            check(TargetVisibility.visible(mc,corpse),"front corpse becomes visible after removing wall");
            check(MineshaftCorpses.waypoints().size()==1,"visible corpse is located");
            check(localMessages.size()==1&&commands.size()==1,"visible corpse reports once locally and to channel sink");
            check(((NotificationStack)staticField(NotificationHud.class,"STACK")).frames(System.nanoTime()).size()==1,"visible corpse has one discovery toast");
            corpse.setPos(corpseBehind);
        });
        action(()->{
            check(localMessages.size()==1&&commands.size()==1,"turning out of view does not repeat reports");
            DiscoveryChat.reset();DiscoveryChat.begin(mc);localMessages.clear();commands.clear();
            corpse.setPos(corpseFront);for(int i=0;i<5;i++)MineshaftCorpses.tick(mc);
            corpse.setPos(corpseBehind);
            DiscoveryChat.messages.tick(System.nanoTime(),commands::add);
            check(commands.isEmpty(),"queued corpse coordinates cancelled if target leaves view before delivery");
            corpse.setPos(corpseFront);
        });
        action(()->{
            check(commands.size()==1&&localMessages.size()==1,"reappearing corpse can deliver cancelled network output without duplicating local report");
            mc.setScreen(new LusScreen("corpses",null,false,""));
            check(!TargetVisibility.visible(mc,corpse),"covered game view does not count as seeing a corpse");
            mc.setScreen(null);OrbHudClient.config.corpses.enabled=false;DiscoveryChat.reset();
        });
    }

}

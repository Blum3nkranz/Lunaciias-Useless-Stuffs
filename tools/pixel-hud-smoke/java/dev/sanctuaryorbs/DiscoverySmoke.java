package dev.sanctuaryorbs;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.Entity;

public final class DiscoverySmoke {
    public static boolean armed;
    public static final List<String> commands=new ArrayList<>(),local=new ArrayList<>();
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("DISCOVERY_CHECK "+name);}
    static void begin(Minecraft mc){commands.clear();local.clear();armed=true;DiscoveryChat.reset();DiscoveryChat.begin(mc);}
    public static int corpses(Minecraft mc){
        begin(mc);var c=OrbHudClient.config.corpses;c.discovery.localCoordinates=true;c.discovery.sendCoordinates=true;c.discovery.channel=DiscoveryConfig.Channel.GUILD;
        var umber=c.types.get("UMBER");umber.discoveryOverride=true;
        var vanguard=c.types.get("VANGUARD");vanguard.discoveryOverride=true;vanguard.discovery.localCoordinates=true;vanguard.discovery.sendCoordinates=true;vanguard.discovery.channel=DiscoveryConfig.Channel.COOP;
        c.types.get("TUNGSTEN").enabled=false;
        for(int i=0;i<5;i++)MineshaftCorpses.tick(mc);
        var lapis=mc.level.getEntity(-28100);String xyz="x: "+lapis.getBlockX()+", y: "+lapis.getBlockY()+", z: "+lapis.getBlockZ();
        check(local.size()==2&&local.stream().anyMatch(s->s.contains(UiText.of(CorpseIdentity.LAPIS.key()).getString())&&s.contains(xyz)),"corpse global output uses observed type name and actual coordinates");
        long time=System.nanoTime();DiscoveryChat.messages.tick(time,s->mc.getConnection().sendCommand(s));DiscoveryChat.messages.tick(time+2_000_000_000L,s->mc.getConnection().sendCommand(s));
        check(commands.size()==2&&commands.stream().anyMatch(s->s.startsWith("gc "))&&commands.stream().anyMatch(s->s.startsWith("cc ")),"corpse category override changes channel; disabled type and opt-out never send");
        for(int i=0;i<10;i++)MineshaftCorpses.tick(mc);DiscoveryChat.messages.tick(time+2_000_000_000L,s->mc.getConnection().sendCommand(s));
        check(local.size()==2&&commands.size()==2,"repeated corpse observations never resend");
        begin(mc);for(int i=0;i<5;i++)MineshaftCorpses.tick(mc);c.enabled=false;DiscoveryChat.tick(mc);
        check(commands.isEmpty(),"disabling corpse module cancels pending coordinates");
        c.enabled=true;c.discovery=new DiscoveryConfig();for(var mark:c.types.values()){mark.enabled=true;mark.discoveryOverride=false;mark.discovery=new DiscoveryConfig();}
        DiscoveryChat.reset();armed=false;return 4;
    }
    public static int fishing(Minecraft mc){
        begin(mc);var c=OrbHudClient.config.fishing;c.bigMobs=false;c.bigDiscovery.localCoordinates=true;c.bigDiscovery.sendCoordinates=true;
        for(int i=0;i<10;i++){FishingHelper.tick(mc);DiscoveryChat.tick(mc);}
        var mob=mc.level.getEntity(-28201);String xyz="x: "+mob.getBlockX()+", y: "+mob.getBlockY()+", z: "+mob.getBlockZ();
        check(local.size()==1&&local.getFirst().contains("Jumper")&&local.getFirst().contains(xyz),"large sea creature coordinates use mob position rather than its label");
        check(commands.size()==1&&commands.getFirst().startsWith("pc "),"large sea creature coordinates work with highlight off");
        for(int i=0;i<15;i++){FishingHelper.tick(mc);DiscoveryChat.tick(mc);}
        check(local.size()==1&&commands.size()==1,"repeated large sea creature observations never resend");
        begin(mc);for(int i=0;i<5;i++)FishingHelper.tick(mc);c.bigAlerts=false;DiscoveryChat.tick(mc);
        check(commands.isEmpty(),"large sea creature alert toggle cancels pending coordinates");
        begin(mc);c.bigAlerts=true;for(int i=0;i<5;i++)FishingHelper.tick(mc);mc.level.removeEntity(-28201,Entity.RemovalReason.DISCARDED);DiscoveryChat.tick(mc);
        check(commands.isEmpty(),"despawned large sea creature cancels pending coordinates");
        c.bigMobs=true;c.bigDiscovery=new DiscoveryConfig();DiscoveryChat.reset();armed=false;return 5;
    }
    public static int structure(Minecraft mc){
        check(mc.hasSingleplayerServer(),"coordinate delivery fixture stays offline");begin(mc);
        var c=OrbHudClient.config.hollows;var selected=c.targets.get("BLUE");c.discovery.localCoordinates=true;
        HollowsScanner.tick(mc);DiscoveryChat.tick(mc);
        check(local.size()==1&&local.getFirst().contains("x: 600, y: 122, z: 600"),"structure local chat uses observed coordinates");
        check(commands.isEmpty(),"local-only structure coordinates never call sendCommand");
        c.discovery.sendCoordinates=true;c.discovery.channel=DiscoveryConfig.Channel.GUILD;
        for(int i=0;i<20;i++){HollowsScanner.tick(mc);DiscoveryChat.tick(mc);}
        check(commands.size()==1&&commands.getFirst().startsWith("gc ")&&commands.getFirst().contains(UiText.of(HollowsPatterns.Type.BLUE.key()).getString()),"structure chooses its own channel and name exactly once");
        check(local.size()==1,"repeated structure scan does not duplicate local chat");
        selected.discoveryOverride=true;selected.discovery.sendCoordinates=true;selected.discovery.channel=DiscoveryConfig.Channel.COOP;
        begin(mc);HollowsScanner.tick(mc);DiscoveryChat.tick(mc);
        check(commands.size()==1&&commands.getFirst().startsWith("cc ")&&local.isEmpty(),"structure overrides global channel and local flag independently");
        selected.discoveryOverride=false;selected.discovery=new DiscoveryConfig();c.discovery=new DiscoveryConfig();DiscoveryChat.reset();armed=false;return 6;
    }
    public static int esp(Minecraft mc){
        begin(mc);var config=new EspConfig();config.enabled=true;config.discovery.localCoordinates=true;OrbHudClient.config.esp=config;
        for(String name:List.of("Local filter","Party filter")){var r=new EspConfig.Rule();r.name=name;r.nameContains="Discovery fixture";r.discoveryOverride=name.startsWith("Party");r.discovery.sendCoordinates=name.startsWith("Party");config.rules.add(r);}
        var e=new ArmorStand(mc.level,mc.player.getX()+2.8,mc.player.getY(),mc.player.getZ()+2.2);e.setId(-29300);e.setCustomName(Component.literal("Discovery fixture"));mc.level.addEntity(e);
        var second=new ArmorStand(mc.level,mc.player.getX()+6,mc.player.getY(),mc.player.getZ());second.setId(-29302);second.setCustomName(Component.literal("Discovery fixture"));mc.level.addEntity(second);
        String xyz="x: "+e.getBlockX()+", y: "+e.getBlockY()+", z: "+e.getBlockZ();
        CustomEsp.invalidate();for(int i=0;i<20;i++){CustomEsp.tick(mc);DiscoveryChat.tick(mc);}
        DiscoveryChat.messages.tick(System.nanoTime()+2_100_000_000L,t->mc.getConnection().sendCommand(t));
        check(local.size()==1&&local.getFirst().equals("[LUS] Local filter · "+UiText.of("discovery.found_count",2).getString()+" · "+xyz),"ESP local output includes its own filter name and block coordinates");
        check(commands.size()==1&&commands.getFirst().startsWith("pc Party filter · "+UiText.of("discovery.found_count",2).getString()+" · "+xyz+" [")&&commands.getFirst().matches("(?s).* \\[[a-z]{5}\\]"),"overlapping ESP rule independently selects Party output");
        config.rules.getFirst().discoveryOverride=true;config.rules.getFirst().discovery.sendCoordinates=true;config.rules.getFirst().discovery.channel=DiscoveryConfig.Channel.COOP;
        CustomEsp.invalidate();for(int i=0;i<5;i++)CustomEsp.tick(mc);
        e.setPos(mc.player.getX()+100,mc.player.getY(),mc.player.getZ());second.setPos(e.position());for(int i=0;i<5;i++)CustomEsp.tick(mc);
        DiscoveryChat.messages.tick(System.nanoTime()+2_000_000_000L,s->mc.getConnection().sendCommand(s));
        check(commands.size()==1,"pending coordinate command cancels when entity leaves highlight range");
        mc.level.removeEntity(-29300,Entity.RemovalReason.DISCARDED);mc.level.removeEntity(-29302,Entity.RemovalReason.DISCARDED);config.enabled=false;CustomEsp.tick(mc);DiscoveryChat.reset();armed=false;return 3;
    }
    public static void sevenCards(){
        var mc=Minecraft.getInstance();var config=OrbHudClient.config.esp;
        config.discovery=new DiscoveryConfig();for(var rule:config.rules)rule.discovery=new DiscoveryConfig();
        var entity=new ArmorStand(mc.level,mc.player.getX()+3,mc.player.getY(),mc.player.getZ());entity.setId(-29301);entity.setCustomName(Component.literal("Discovery fixture"));mc.level.addEntity(entity);
        config.enabled=true;CustomEsp.invalidate();
        OrbHudClient.config.notifications.maxVisible=7;NotificationHud.clear();CustomEsp.tick(mc);
        for(int i=1;i<=6;i++)NotificationHud.message("esp","坐标通知示例 "+i);
    }
}

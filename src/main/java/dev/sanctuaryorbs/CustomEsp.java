package dev.sanctuaryorbs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

/** Loaded-entity scanning on the client tick; rendering never runs condition/name searches. */
public final class CustomEsp {
    public record Target(Entity entity,EspMatcher.Style style) {}
    private static List<Target> targets=List.of();
    private static EspMatcher matcher;
    private static ClientLevel world;
    private static int ticks;
    private static java.util.Set<DiscoveryMessages.Key> observed=java.util.Set.of();
    public static List<Target> targets() { return targets; }
    public static void invalidate() { matcher=null;ticks=0;targets=List.of();observed=java.util.Set.of(); }
    public static void reset() { invalidate();world=null;NotificationHud.esp("",false); }
    public static void tick(Minecraft mc) {
        if(mc.level!=world){reset();world=mc.level;}
        if(mc.level==null||mc.player==null||!OrbHudClient.config.esp.enabled) { targets=List.of();observed=java.util.Set.of();ticks=0;NotificationHud.esp("",false);return; }
        if(matcher==null)matcher=new EspMatcher(OrbHudClient.config.esp);
        if(matcher.empty()){targets=List.of();observed=java.util.Set.of();NotificationHud.esp("",true);return;}
        if(ticks++%5!=0)return; // 4 scans/second; moving boxes still interpolate at render FPS.
        var entities=new ArrayList<Entity>();
        var names=new HashMap<Entity,List<String>>();
        var linkedLabels=new java.util.HashSet<Entity>();
        for(var entity:mc.level.entitiesForRendering()) {
            if(entity==mc.player||!entity.isAlive())continue;
            entities.add(entity);
            names.put(entity,new ArrayList<>(List.of(EspCondition.normalizeName(entity.getName().getString()))));
        }
        // Like Noamm's StarMobESP, resolve SkyBlock's separate armor-stand name labels
        // onto the nearby living mob. A normal standalone armor stand remains selectable.
        for(var entity:entities)if(entity instanceof ArmorStand&&entity.hasCustomName()&&entity.isInvisible()) {
            var below=entity.getBoundingBox().move(0,-1,0).inflate(.25,.5,.25);
            var mob=mc.level.getEntities(entity,below,e->e instanceof LivingEntity&&!(e instanceof ArmorStand)&&e!=mc.player&&e.isAlive())
                .stream().min(Comparator.comparingDouble(e->e.distanceToSqr(entity))).orElse(null);
            if(mob!=null&&names.containsKey(mob)) {
                names.get(mob).add(EspCondition.normalizeName(entity.getCustomName().getString()));
                linkedLabels.add(entity);
            }
        }
        var next=new ArrayList<Target>();
        var counts=new int[matcher.size()];
        var discoveries=new java.util.HashSet<DiscoveryMessages.Key>();
        for(var entity:entities) {
            if(linkedLabels.contains(entity))continue;
            var style=matcher.matchAndCount(new EspCondition.Subject(names.get(entity),Math.sqrt(entity.distanceToSqr(mc.player))),counts,index->{
                var source=matcher.source(index);var discovery=source.effectiveDiscovery(OrbHudClient.config.esp.discovery);if(!discovery.sendCoordinates&&!discovery.localCoordinates)return;
                var key=new DiscoveryMessages.Key(source,entity.getUUID());discoveries.add(key);
                String name=source.name.isBlank()?UiText.of("esp.unnamed").getString():source.name;
                DiscoveryChat.foundGroup(key,()->source.effectiveDiscovery(OrbHudClient.config.esp.discovery),name,entity.getBlockX(),entity.getBlockY(),entity.getBlockZ(),entity.distanceToSqr(mc.player),
                    ()->OrbHudClient.config.esp.enabled&&source.enabled&&OrbHudClient.config.esp.rules.contains(source)&&observed.contains(key)&&entity.level()==mc.level&&entity.isAlive());
            });
            if(style!=null)next.add(new Target(entity,style));
        }
        targets=List.copyOf(next);
        observed=discoveries;
        var summary=new ArrayList<String>();
        for(int i=0;i<counts.length;i++)if(counts[i]>0)summary.add(matcher.name(i)+" × "+counts[i]);
        NotificationHud.esp(String.join("\n",summary),true);
    }
}

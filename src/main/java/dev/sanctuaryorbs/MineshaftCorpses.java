// Helmet recognition adapted from SkyDiao MineshaftHelperListener, MIT.
package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/** Entity UUIDs and observed coordinates only. Clicks never imply a successful claim. */
public final class MineshaftCorpses {
    private static final CorpseObservations corpses=new CorpseObservations();
    private static int ticks;private static boolean active;
    public static void reset(){corpses.clear();ticks=0;active=false;}
    public static void tick(Minecraft mc){
        var config=OrbHudClient.config.corpses;
        if(!config.enabled||mc.level==null||mc.player==null||!AdventureLocation.is("mineshaft")){if(active)reset();return;}
        active=true;if(++ticks%5!=0)return;
        corpses.begin(mc.level);
        for(var entity:mc.level.entitiesForRendering())if(entity instanceof ArmorStand stand){
            var type=CorpseIdentity.identify(AdventureFeatures.itemId(stand.getItemBySlot(EquipmentSlot.HEAD)));
            if(type!=null){
                if(!BuildEdition.CHEAT&&!TargetVisibility.visible(mc,stand))continue;
                boolean first=corpses.observe(stand.getUUID(),type.helmet,stand.getX(),stand.getY(),stand.getZ());
                var target=config.types.get(type.name());
                if(first&&target.enabled)AdventureFeatures.message("corpses.found",UiText.of(type.key()).getString());
                var discovery=target.effectiveDiscovery(config.discovery);
                if(target.enabled&&(discovery.sendCoordinates||discovery.localCoordinates))
                    DiscoveryChat.found(new DiscoveryMessages.Key(target,stand.getUUID()),()->target.effectiveDiscovery(config.discovery),UiText.of(type.key()).getString(),stand.getBlockX(),stand.getBlockY(),stand.getBlockZ(),
                        ()->OrbHudClient.config.corpses==config&&config.enabled&&target.enabled&&active&&AdventureLocation.is("mineshaft")&&stand.isAlive()&&mc.level!=null&&mc.level.getEntity(stand.getId())==stand&&CorpseIdentity.identify(AdventureFeatures.itemId(stand.getItemBySlot(EquipmentSlot.HEAD)))==type&&(BuildEdition.CHEAT||TargetVisibility.visible(mc,stand)));
            }
        }
        corpses.finish(mc.level::hasChunk);
    }
    public static String status(){
        if(!OrbHudClient.config.corpses.enabled)return UiText.of("adventure.disabled").getString();
        if(!active)return UiText.of("adventure.wrong_area").getString();
        if(corpses.values().isEmpty())return UiText.of("corpses.not_found").getString();
        return UiText.of("corpses.count",corpses.values().stream().filter(s->s.state()==CorpseObservations.State.OBSERVED).count(),corpses.values().size()).getString();
    }
    public static List<LocalWaypoint> waypoints(){
        var config=OrbHudClient.config.corpses;if(!config.enabled||!active)return List.of();
        var result=new ArrayList<LocalWaypoint>();for(var seen:corpses.values()){
            var style=config.types.get(seen.type().name());if(!style.enabled)continue;
            String state=switch(seen.state()){case OBSERVED->"corpses.unknown_state";case CHUNK_UNLOADED->"corpses.unloaded";case NOT_OBSERVED->"corpses.not_observed";};
            String text=UiText.of(seen.type().key()).getString()+" · "+UiText.of(state).getString();
            result.add(new LocalWaypoint(new Vec3(seen.x(),seen.y(),seen.z()),text,style.color|0xff000000,config.tracers,config.distance,false));
        }return result;
    }
}

// Helmet recognition adapted from SkyDiao MineshaftHelperListener, MIT.
package dev.sanctuaryorbs;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/** Entity UUIDs, observed coordinates, and chat-confirmed claim states. */
public final class MineshaftCorpses {
    static final int UNOPENED_BACKGROUND=0xD919C73D;
    static final int OPENED_BACKGROUND=LocalWaypoint.DEFAULT_BACKGROUND;
    private static final Pattern CORPSE_LOOT_PATTERN=Pattern.compile("\\b(LAPIS|UMBER|TUNGSTEN|VANGUARD)\\s+CORPSE\\s+LOOT!",Pattern.CASE_INSENSITIVE);
    private static final Pattern ALREADY_LOOTED_PATTERN=Pattern.compile("(?i)(?:you've|you have|the corpse has)\\s+already\\s+(?:been\\s+)?looted(?:\\s+this\\s+corpse)?!");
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
    public static void onMessage(String raw){
        if(!active||raw==null||raw.isBlank())return;
        var mc=Minecraft.getInstance();if(mc==null||mc.player==null)return;
        String clean=SkyblockContext.stripFormatting(raw).trim();
        var looted=parseLootedType(clean);
        if(looted!=null){
            corpses.markClaimed(looted,mc.player.getX(),mc.player.getY(),mc.player.getZ(),12.0);
            return;
        }
        if(isAlreadyLootedMessage(clean)){
            corpses.markClaimed(null,mc.player.getX(),mc.player.getY(),mc.player.getZ(),8.0);
        }
    }
    static CorpseIdentity parseLootedType(String cleanMessage){
        if(cleanMessage==null||cleanMessage.isEmpty())return null;
        var m=CORPSE_LOOT_PATTERN.matcher(cleanMessage);
        if(!m.find())return null;
        return CorpseIdentity.valueOf(m.group(1).toUpperCase(Locale.ROOT));
    }
    static boolean isAlreadyLootedMessage(String cleanMessage){
        return cleanMessage!=null&&!cleanMessage.isEmpty()&&ALREADY_LOOTED_PATTERN.matcher(cleanMessage).find();
    }
    static String labelFor(String corpseName,boolean opened,String openedText){
        return opened?corpseName+" · "+openedText:corpseName;
    }
    static int backgroundFor(boolean opened){
        return opened?OPENED_BACKGROUND:UNOPENED_BACKGROUND;
    }
    public static String status(){
        if(!OrbHudClient.config.corpses.enabled)return UiText.of("adventure.disabled").getString();
        if(!active)return UiText.of("adventure.wrong_area").getString();
        if(corpses.values().isEmpty())return UiText.of("corpses.not_found").getString();
        return UiText.of("corpses.count",corpses.claimedCount(),corpses.values().size()).getString();
    }
    public static List<LocalWaypoint> waypoints(){
        var config=OrbHudClient.config.corpses;if(!config.enabled||!active)return List.of();
        var result=new ArrayList<LocalWaypoint>();for(var seen:corpses.values()){
            var style=config.types.get(seen.type().name());if(!style.enabled)continue;
            boolean opened=corpses.isClaimed(seen.uuid());
            String text=labelFor(UiText.of(seen.type().key()).getString(),opened,UiText.of("corpses.opened").getString());
            result.add(new LocalWaypoint(new Vec3(seen.x(),seen.y(),seen.z()),text,style.color|0xff000000,config.tracers,config.distance,false,backgroundFor(opened)));
        }return result;
    }
}

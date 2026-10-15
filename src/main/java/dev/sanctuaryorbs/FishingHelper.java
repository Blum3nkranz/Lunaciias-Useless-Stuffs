// Adapted from SkyDiao AutoFish / FishingHotSpot / FishingBigMobRender / LotusAtollHelper
// and E2AMappingListener, Copyright (c) 2026 Super_Shadiao, MIT.
package dev.sanctuaryorbs;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import com.mojang.blaze3d.platform.InputConstants;

public final class FishingHelper {
// #if CHEAT
    private static final FishingCycle cycle=new FishingCycle();
// #endif
    private static final Map<LivingEntity,ArmorStand> names=new IdentityHashMap<>();
    private static final Set<UUID> bigSeen=new HashSet<>(),lavaExcluded=new HashSet<>(),observedBig=new HashSet<>();
    private static final List<LocalWaypoint> marks=new ArrayList<>();
// #if CHEAT
    private static final Random random=new Random();
    private static final Pattern TIMER=Pattern.compile("\\d+:\\d+"),MYTH_BAR=Pattern.compile("\\[\\|+\\]");
    private static final Set<KeyMapping> pressed=new HashSet<>();
    private record Action(long time,Runnable run){}
    private static final List<Action> optionalActions=new ArrayList<>();
    private static boolean active,operating,paused=true,left,packetReady;
    private static ItemStack rod=ItemStack.EMPTY;
    private static int slot=-1,ticks,groundTicks,groundFailures,carrierTicks,catches,recast=350,mythCount,mythInterval=10;
    private static UUID trackedHook,hotspot,mythHook;
    private static Vec3 hotspotPosition;
    private static long mythTitleUntil,mythNext,mythStarted,lastUse;
    public static void reset(){
        release();cycle.reset();names.clear();bigSeen.clear();observedBig.clear();lavaExcluded.clear();marks.clear();optionalActions.clear();
        active=operating=false;paused=true;rod=ItemStack.EMPTY;slot=-1;ticks=groundTicks=groundFailures=carrierTicks=catches=0;
        trackedHook=hotspot=mythHook=null;hotspotPosition=null;packetReady=false;mythTitleUntil=mythNext=lastUse=0;
    }
    public static void pause(){
        var mc=Minecraft.getInstance();var h=ownHook(mc);cycle.pause(h==null?null:h.getUUID());
        release();optionalActions.clear();paused=true;mythHook=null;mythTitleUntil=0;packetReady=false;
    }
    private static void release(){
        for(var key:List.copyOf(pressed))release(key);
    }
    private static void release(KeyMapping key){
        var mc=Minecraft.getInstance();
        if(mc!=null&&mc.getWindow()!=null){
            var bound=KeyMappingHelper.getBoundKeyOf(key);
            boolean physical=bound.getType()==InputConstants.Type.KEYSYM&&bound.getValue()>=0&&InputConstants.isKeyDown(mc.getWindow(),bound.getValue())
                ||bound.getType()==InputConstants.Type.MOUSE&&org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().handle(),bound.getValue())==org.lwjgl.glfw.GLFW.GLFW_PRESS;
            key.setDown(physical);
        }
        pressed.remove(key);
    }
    private static void press(KeyMapping key){key.setDown(true);pressed.add(key);}
    private static boolean rod(Minecraft mc){
        if(mc.player==null)return false;var stack=mc.player.getMainHandItem();String id=AdventureFeatures.itemId(stack);
        return stack.is(Items.FISHING_ROD)&&!id.equals("SOUL_WHIP")&&!id.equals("FLAMING_FLAY")&&!stack.getHoverName().getString().contains("Carnival");
    }
    private static FishingHook ownHook(Minecraft mc){
        if(mc.player==null||mc.level==null)return null;var h=mc.player.fishing;
        return h!=null&&!h.isRemoved()&&h.level()==mc.level&&h.getPlayerOwner()==mc.player?h:null;
    }
    private static long now(){return System.nanoTime()/1_000_000;}
    private static boolean canOperate(Minecraft mc){return active&&OrbHudClient.config.fishing.autoFish&&mc.screen==null&&mc.getOverlay()==null&&mc.player!=null&&mc.player.isAlive()&&!mc.player.isSpectator()&&rod(mc)&&!AdventureLocation.is("kuudra");}
    public static void tick(Minecraft mc){
        var c=OrbHudClient.config.fishing;
        if(!c.enabled||mc.level==null||mc.player==null){if(active)reset();return;}
        active=true;ticks++;
        if(ticks%5==0)observe(mc);
        if(!canOperate(mc)){
            pause();operating=false;return;
        }
        var h=ownHook(mc);UUID id=h==null?null:h.getUUID();long time=now();
        int currentSlot=mc.player.getInventory().getSelectedSlot();
        if(slot!=-1&&(slot!=currentSlot||!ItemStack.isSameItemSameComponents(rod,mc.player.getMainHandItem()))){pause();rod=mc.player.getMainHandItem().copy();slot=currentSlot;return;}
        slot=currentSlot;rod=mc.player.getMainHandItem().copy();
        // Pause invalidates the existing cast; a new manual cast arms the scheduler again.
        paused=false;operating=true;
        if(!Objects.equals(trackedHook,id)){if(h!=null&&cycle.phase()==FishingCycle.Phase.STOPPED)groundFailures=0;trackedHook=id;groundTicks=carrierTicks=0;packetReady=false;}
        if(mythical(mc,h,time))return;
        var action=cycle.tick(id,time,recast+c.recastDelayMs);
        if(action==FishingCycle.Action.REEL){use(mc,time);recast=200+random.nextInt(280);scheduleOptional(mc,time);}
        else if(action==FishingCycle.Action.CAST)use(mc,time);
        else if(action==FishingCycle.Action.TIMEOUT){release();optionalActions.clear();AdventureFeatures.message("fishing.timeout");}
        var due=optionalActions.stream().filter(a->a.time<=time).toList();optionalActions.removeAll(due);
        for(var a:due)if(time-a.time<500&&canOperate(mc))a.run.run();else release();
        if(c.lotusKeepJump&&AdventureLocation.is("lotus_atoll")&&cycle.phase()!=FishingCycle.Phase.STOPPED)press(mc.options.keyJump);
        else if(optionalActions.isEmpty()&&!pressed.isEmpty())release();
        if(h==null||!cycle.acceptsSignals(id))return;
        var liveSignals=new HashSet<UUID>();
        for(var e:mc.level.getEntitiesOfClass(ArmorStand.class,h.getBoundingBox().inflate(2))){
            if(!e.getName().getString().contains("!!!"))continue;liveSignals.add(e.getUUID());
            if(!FishingSignals.ownBite(h.distanceTo(e),otherHookDistance(mc,h,e)))continue;
            if(cycle.signal(e.getUUID(),id,time,c.reelDelayMs)){groundTicks=groundFailures=0;}
        }
        // Keep signal IDs through reel/recast; discard only after the corresponding entity disappears.
        if(ticks%20==0){var present=new HashSet<UUID>();for(var e:mc.level.entitiesForRendering())if(e instanceof ArmorStand)present.add(e.getUUID());cycle.retainSignals(present);}
        var hooked=h.getHookedIn();boolean sea=hooked instanceof LivingEntity living&&
            (living.getMaxHealth()>=500_000_000||names.containsKey(living)&&names.get(living).getName().getString().contains("❤"));
        if(hooked instanceof ArmorStand stand){var mapped=names.entrySet().stream().filter(e->e.getValue()==stand).map(Map.Entry::getKey).findFirst().orElse(null);sea|=mapped!=null&&stand.getName().getString().contains("❤");}
        if(sea)cycle.signal(hooked.getUUID(),id,time,c.reelDelayMs);
        if(h.onGround()){
            if(++groundTicks>60){groundTicks=0;if(++groundFailures>3){emergency(id,"fishing.ground_stop");return;}cycle.signal(UUID.randomUUID(),id,time,c.reelDelayMs);}
        }else groundTicks=0;
        // Stop on an unresolved carrier outside liquid. Do not clone/tick a fake world entity.
        if(hooked instanceof ArmorStand&&!sea&&!liquid(mc,h)){
            if(++carrierTicks>60){emergency(id,"fishing.carrier_stop");return;}
        }else carrierTicks=0;
    }
    private static double otherHookDistance(Minecraft mc,FishingHook own,Entity signal){
        double nearest=Double.POSITIVE_INFINITY;
        for(var e:mc.level.getEntitiesOfClass(FishingHook.class,signal.getBoundingBox().inflate(2)))
            if(e!=own)nearest=Math.min(nearest,e.distanceTo(signal));
        return nearest;
    }
    private static boolean liquid(Minecraft mc,FishingHook hook){
        for(double dy:new double[]{0,-.3}){var f=mc.level.getFluidState(BlockPos.containing(hook.position().add(0,dy,0)));if(f.is(FluidTags.WATER)||f.is(FluidTags.LAVA))return true;}return false;
    }
    private static void emergency(UUID hook,String key){cycle.stop(hook);release();optionalActions.clear();AdventureFeatures.message(key);}
    private static void use(Minecraft mc,long time){
        if(!canOperate(mc)||mc.gameMode==null||time-lastUse<50)return;
        lastUse=time;mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);
    }
    public static void moved(ClientboundMoveEntityPacket packet){
        var mc=Minecraft.getInstance();if(!operating||!canOperate(mc)||AdventureLocation.skyblock()||mc.level==null)return;
        var hook=ownHook(mc);if(hook==null||packet.getEntity(mc.level)!=hook||!hook.isInLiquid())return;
        if(packet.getYa()>0)packetReady=true;
        else if(packetReady&&packet.getYa()<-300){packetReady=false;cycle.signal(UUID.randomUUID(),hook.getUUID(),now(),OrbHudClient.config.fishing.reelDelayMs);groundTicks=groundFailures=0;}
    }
    public static void title(Component title){
        if(!operating||!canOperate(Minecraft.getInstance()))return;
        String s=AdventureFeatures.clean(title.getString()).toLowerCase(Locale.ROOT);
        if(s.contains("mythical fish")||s.contains("神话鱼"))mythTitleUntil=now()+2000;
    }
    public static void serverPosition(){if(operating){pause();AdventureFeatures.message("fishing.position_pause");}}
    private static boolean mythical(Minecraft mc,FishingHook h,long time){
        if(AdventureLocation.skyblock())return false; // This branch is explicitly non-SkyBlock in the reference.
        if(mythHook==null&&h!=null&&time<mythTitleUntil){mythHook=h.getUUID();mythTitleUntil=0;mythCount=0;mythNext=mythStarted=time;}
        if(mythHook==null)return false;
        if(time-mythStarted>30000){UUID stopped=mythHook;mythHook=null;emergency(stopped,"fishing.timeout");return true;}
        if(h==null||!mythHook.equals(h.getUUID())){mythHook=null;cycle.recoverAfterMythical(time);return true;}
        if(time<mythNext)return true;mythNext=time+100;mythCount++;
        var stands=mc.level.getEntitiesOfClass(ArmorStand.class,h.getBoundingBox().inflate(1.1));stands.sort(Comparator.comparingDouble(e->e.distanceTo(h)));
        boolean click=false;
        for(var stand:stands)if(MYTH_BAR.matcher(AdventureFeatures.clean(stand.getName().getString())).matches()){
            for(var part:stand.getName().getSiblings()){
                var color=part.getStyle().getColor();String name=color==null?"":color.toString();
                if(name.equals("red")){if(mythCount!=0&&mythCount%mythInterval==0){mythInterval=7+random.nextInt(6);mythCount=0;click=true;}else{click=false;break;}}
                if(name.equals("green"))click=true;
            }
        }
        if(click)use(mc,time);return true;
    }
    private static void scheduleOptional(Minecraft mc,long time){
        var c=OrbHudClient.config.fishing;long start=time+4000+random.nextInt(3500)+random.nextInt(500);
        if(random.nextInt(3)==1){if(c.jump){optionalActions.add(new Action(start+1000,()->{if(c.jump)press(mc.options.keyJump);}));optionalActions.add(new Action(start+1500,()->release(mc.options.keyJump)));}}
        else if(random.nextInt(10)==5&&c.move){
            var direction=(left=!left)?mc.options.keyLeft:mc.options.keyRight;
            optionalActions.add(new Action(start,()->{if(c.move)press(mc.options.keyShift);}));
            optionalActions.add(new Action(start+500,()->{if(c.move)press(direction);}));
            optionalActions.add(new Action(start+2000,()->release(direction)));
            optionalActions.add(new Action(start+3000,()->release(mc.options.keyShift)));
        }
        if(c.rotate&&catches++%(2+random.nextInt(2))==0){
            float[] base=new float[2];
            float dp=1.3453f*random.nextInt(3)*(random.nextBoolean()?1:-1),dy=1.3453f*random.nextInt(3)*(random.nextBoolean()?1:-1);
            optionalActions.add(new Action(start+1000,()->{if(c.rotate){base[0]=mc.player.getXRot();base[1]=mc.player.getYRot();mc.player.setXRot(Math.clamp(base[0]+dp,-90,90));mc.player.setYRot(base[1]+dy);}}));
            optionalActions.add(new Action(start+3000+random.nextInt(3000),()->{if(c.rotate&&Math.abs(mc.player.getXRot()-base[0]-dp)<15&&Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot()-base[1]-dy))<15){mc.player.setXRot(base[0]);mc.player.setYRot(base[1]);}}));
        }
        if(optionalActions.size()>24){optionalActions.clear();release();}
    }

// #else
    private static final Pattern TIMER=Pattern.compile("\\d+:\\d+");
    private static boolean active;
    private static int ticks;
    private static UUID hotspot;
    private static Vec3 hotspotPosition;
    public static void reset(){names.clear();bigSeen.clear();observedBig.clear();lavaExcluded.clear();marks.clear();active=false;ticks=0;hotspot=null;hotspotPosition=null;}
    public static void pause(){marks.clear();observedBig.clear();}
    private static FishingHook ownHook(Minecraft mc){
        if(mc.player==null||mc.level==null)return null;var h=mc.player.fishing;
        return h!=null&&!h.isRemoved()&&h.level()==mc.level&&h.getPlayerOwner()==mc.player?h:null;
    }
    public static void tick(Minecraft mc){
        if(!OrbHudClient.config.fishing.enabled||mc.level==null||mc.player==null){if(active)reset();return;}
        active=true;if(++ticks%5==0)observe(mc);
    }

// #endif
    private static boolean valid(Minecraft mc,Entity entity){return !entity.isRemoved()&&mc.level.getEntity(entity.getId())==entity;}
    private static double xz(Entity a,Entity b){return Math.hypot(a.getX()-b.getX(),a.getZ()-b.getZ());}
    private static void observe(Minecraft mc){
        var c=OrbHudClient.config.fishing;marks.clear();observedBig.clear();
        names.entrySet().removeIf(e->!valid(mc,e.getKey())||!valid(mc,e.getValue())||xz(e.getKey(),e.getValue())>=2);
        var free=new ArrayList<ArmorStand>();var alive=new HashSet<UUID>();
        for(var e:mc.level.entitiesForRendering()){
            alive.add(e.getUUID());if(e instanceof ArmorStand s&&s.hasCustomName()&&!names.containsValue(s)){
                String name=s.getName().getString();if(name.contains(" ")&&!name.contains("by:")&&!TIMER.matcher(name).find())free.add(s);
            }
        }
        for(var e:mc.level.entitiesForRendering())if(e instanceof LivingEntity l&&!(l instanceof ArmorStand)&&l!=mc.player&&!names.containsKey(l)&&!Double.isInfinite(l.getMaxHealth())){
            ArmorStand nearest=null;double best=Double.POSITIVE_INFINITY;
            for(var s:free){double d=xz(l,s);if(d<=1&&s.getY()+2>=l.getY()&&d<best){best=d;nearest=s;}}
            if(nearest!=null){names.put(l,nearest);free.remove(nearest);}
        }
        bigSeen.retainAll(alive);lavaExcluded.retainAll(alive);
        FishingHook hook=ownHook(mc);boolean hotAlive=false;double nearestHotspot=8;
        for(var e:mc.level.entitiesForRendering()){
            if(c.hotspots&&e instanceof ArmorStand s&&s.hasCustomName()&&AdventureFeatures.clean(s.getName().getString()).equals("HOTSPOT")){
                marks.add(new LocalWaypoint(s.position(),"HOTSPOT",c.hotspotColor|0xff000000,true,true,false));
                if(hook!=null&&s.distanceTo(hook)<nearestHotspot){nearestHotspot=s.distanceTo(hook);hotspot=s.getUUID();hotspotPosition=s.position();}
                if(s.getUUID().equals(hotspot))hotAlive=true;
            }
            if(!(e instanceof LivingEntity l)||!names.containsKey(l))continue;
            String name=names.get(l).getName().getString();
            boolean jumper=c.lotusJumpers&&AdventureLocation.is("lotus_atoll")&&l instanceof Frog&&name.contains("Jumper");
            boolean big=FishingSignals.bigMob(AdventureLocation.water(),AdventureLocation.lava(),true,name,l.getMaxHealth(),l instanceof RemotePlayer);
            if(big&&AdventureLocation.lava()&&!bigSeen.contains(e.getUUID())){
                if(hook==null)big=false;
                else if(e.distanceTo(mc.player)>20||lavaExcluded.contains(e.getUUID())){lavaExcluded.add(e.getUUID());big=false;}
            }
            if(big&&(c.bigMobs||c.bigAlerts)){
                // Keep discovery history while out of view: re-entering must not repeat the toast.
                if(!BuildEdition.CHEAT&&!TargetVisibility.visible(mc,l))continue;
                if(bigSeen.add(e.getUUID())&&c.bigAlerts)AdventureFeatures.message("fishing.big_found",AdventureFeatures.clean(name));
                if(c.bigAlerts){
                    observedBig.add(e.getUUID());
                    if(c.bigDiscovery.sendCoordinates||c.bigDiscovery.localCoordinates)
                        DiscoveryChat.found(new DiscoveryMessages.Key(c,e.getUUID()),()->c.bigDiscovery,AdventureFeatures.clean(name),e.getBlockX(),e.getBlockY(),e.getBlockZ(),
                            ()->OrbHudClient.config.fishing==c&&c.enabled&&c.bigAlerts&&active&&observedBig.contains(e.getUUID())&&e.isAlive()&&valid(mc,e)&&(BuildEdition.CHEAT||TargetVisibility.visible(mc,e)));
                }
                if(c.bigMobs&&!jumper)marks.add(new LocalWaypoint(e.position(),e.getBoundingBox(),AdventureFeatures.clean(name),c.bigColor|0xff000000,true,true,false));
            }else if(AdventureLocation.water())bigSeen.remove(e.getUUID());
            if(jumper)marks.add(new LocalWaypoint(e.position(),e.getBoundingBox(),big?AdventureFeatures.clean(name):"Jumper",c.jumperColor|0xff000000,true,true,false));
        }
        if(c.hotspots&&hotspot!=null&&!hotAlive){if(hotspotPosition!=null&&mc.player.distanceToSqr(hotspotPosition)<400)AdventureFeatures.message("fishing.hotspot_moved");hotspot=null;hotspotPosition=null;}
    }
    public static List<LocalWaypoint> waypoints(){return active&&OrbHudClient.config.fishing.enabled?List.copyOf(marks):List.of();}
// #if CHEAT
    public static String status(){return UiText.of(!OrbHudClient.config.fishing.enabled?"adventure.disabled":paused||cycle.requiresFreshCast()?"fishing.paused":"fishing.phase."+cycle.phase().name().toLowerCase(Locale.ROOT)).getString();}
// #else
    public static String status(){return UiText.of(OrbHudClient.config.fishing.enabled?"fishing.visual_only":"adventure.disabled").getString();}
// #endif

}

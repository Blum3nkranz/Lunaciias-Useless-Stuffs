package dev.sanctuaryorbs;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/** Offline-only synthetic entities, never shipped in the production JAR. */
public final class AdventureSmoke {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("ADVENTURE_CHECK "+name);}
    public static int install(Minecraft mc){
        check(mc.hasSingleplayerServer(),"fixture is an offline integrated server");
        mc.setScreen(null);OrbHudClient.config.corpses.enabled=true;OrbHudClient.config.corpses.tracers=true;
        OrbHudClient.config.esp.enabled=false;AdventureLocation.update("SkyBlock","mineshaft","fixture-shaft-a");AdventureFeatures.tick(mc);
        var forward=mc.player.getLookAngle().multiply(1,0,1).normalize();var center=mc.player.position().add(forward.scale(7));
        var side=new net.minecraft.world.phys.Vec3(-forward.z,0,forward.x);
        for(var type:CorpseIdentity.values()){
            var p=center.add(side.scale((type.ordinal()-1.5)*2));
            var stand=new ArmorStand(mc.level,p.x,p.y,p.z);stand.setId(-28100-type.ordinal());
            var helmet=new ItemStack(Items.LEATHER_HELMET);var tag=new CompoundTag();tag.putString("id",type.helmet);
            helmet.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));stand.setItemSlot(EquipmentSlot.HEAD,helmet);mc.level.addEntity(stand);
        }
        for(int i=0;i<5;i++)MineshaftCorpses.tick(mc);
        check(MineshaftCorpses.waypoints().size()==4,"four equipped corpse fixtures located without Custom ESP");
        check(MineshaftCorpses.waypoints().stream().allMatch(w->w.tracer()),"corpse tracer setting reaches renderer");
        OrbHudClient.config.corpses.types.get("LAPIS").enabled=false;
        check(MineshaftCorpses.waypoints().size()==3,"category switch filters corpse waypoints");OrbHudClient.config.corpses.types.get("LAPIS").enabled=true;
        return 4;
    }
    public static int finish(Minecraft mc){
        mc.level.removeEntity(-28100,Entity.RemovalReason.DISCARDED);for(int i=0;i<5;i++)MineshaftCorpses.tick(mc);
        check(MineshaftCorpses.waypoints().size()==4,"removed entity retains last observation, not fabricated absent state");
        AdventureLocation.update("SkyBlock","mineshaft","fixture-shaft-b");
        check(MineshaftCorpses.waypoints().isEmpty(),"new shaft clears coordinates immediately");
        for(int i=0;i<4;i++)mc.level.removeEntity(-28100-i,Entity.RemovalReason.DISCARDED);
        OrbHudClient.config.corpses.enabled=false;AdventureFeatures.disconnect();
        check(MineshaftCorpses.waypoints().isEmpty(),"disconnect clears all corpse markers");return 3;
    }
    public static int fishing(Minecraft mc){
        AdventureLocation.update("SkyBlock","lotus_atoll","fixture-fishing");AdventureFeatures.tick(mc);
        var config=OrbHudClient.config.fishing;config.enabled=true;config.autoFish=false;
        var center=mc.player.position().add(mc.player.getLookAngle().multiply(1,0,1).normalize().scale(8));
        var hot=new ArmorStand(mc.level,center.x-4,center.y,center.z);hot.setId(-28200);hot.setCustomName(net.minecraft.network.chat.Component.literal("HOTSPOT"));mc.level.addEntity(hot);
        var frog=new net.minecraft.world.entity.animal.frog.Frog(net.minecraft.world.entity.EntityType.FROG,mc.level);frog.setId(-28201);frog.setPos(center);mc.level.addEntity(frog);
        var name=new ArmorStand(mc.level,center.x,center.y+1,center.z);name.setId(-28202);name.setCustomName(net.minecraft.network.chat.Component.literal("[Lv100] Jumper 1/2M❤"));mc.level.addEntity(name);
        for(int i=0;i<5;i++)FishingHelper.tick(mc);
        check(FishingHelper.waypoints().size()==2,"HOTSPOT and mapped Lotus Jumper render; overlapping big-fish mark merges");
        for(int i=0;i<10;i++)FishingHelper.tick(mc);
        check(FishingHelper.waypoints().size()==2,"repeated entity scan does not duplicate markers");
        config.bigMobs=false;for(int i=0;i<5;i++)FishingHelper.tick(mc);
        check(FishingHelper.waypoints().size()==2,"large fish display independent of alerts and Lotus display");
        config.lotusJumpers=false;for(int i=0;i<5;i++)FishingHelper.tick(mc);check(FishingHelper.waypoints().size()==1,"disabling both entity highlights leaves HOTSPOT");
        config.bigMobs=true;for(int i=0;i<5;i++)FishingHelper.tick(mc);check(FishingHelper.waypoints().size()==2,"big-creature highlight works with Lotus display disabled");return 5;
    }
    public static void prepareHollows(Minecraft mc){
        for(int i=0;i<3;i++)mc.level.removeEntity(-28200-i,Entity.RemovalReason.DISCARDED);
        OrbHudClient.config.fishing.enabled=false;AdventureFeatures.disconnect();
        mc.player.getAbilities().flying=true;mc.player.onUpdateAbilities();
        var server=mc.getSingleplayerServer();var uuid=mc.player.getUUID();
        server.execute(()->server.getPlayerList().getPlayer(uuid).teleportTo(600,122,595));
    }
    public static boolean hollowsLoaded(Minecraft mc){return mc.player!=null&&mc.player.getX()>590&&mc.level.hasChunk(37,37);}
    public static int hollows(Minecraft mc){
        var config=OrbHudClient.config.hollows;config.enabled=true;config.tracers=true;
        config.targets.forEach((k,v)->v.enabled=k.equals("BLUE"));
        mc.level.setBlock(new net.minecraft.core.BlockPos(600,122,600),net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState(),3);
        AdventureLocation.update("SkyBlock","crystal_hollows","fixture-hollows-a");AdventureFeatures.tick(mc);
        for(int i=0;i<30&&HollowsScanner.waypoints().isEmpty();i++)HollowsScanner.tick(mc);
        check(HollowsScanner.waypoints().size()==1,"loaded client block pattern creates a coordinate waypoint");
        check(HollowsScanner.waypoints().getFirst().coordinates(),"coordinate setting reaches waypoint renderer");return 2;
    }
    public static int endHollows()throws Exception{
        AdventureLocation.update("SkyBlock","crystal_hollows","fixture-hollows-b");
        check(HollowsScanner.waypoints().isEmpty(),"new lobby clears structure scan and waypoints");
        OrbHudClient.config.hollows.enabled=false;
        var mc=Minecraft.getInstance();AdventureFeatures.tick(mc);
        var oldWorld=AdventureFeatures.class.getDeclaredField("level");oldWorld.setAccessible(true);oldWorld.set(null,new Object());
        AdventureFeatures.tick(mc);
        check(AdventureLocation.is("crystal_hollows")&&AdventureLocation.server().equals("fixture-hollows-b"),"location received before level replacement is retained");
        AdventureFeatures.disconnect();return 2;
    }
}

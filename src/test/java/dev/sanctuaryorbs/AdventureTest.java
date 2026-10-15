package dev.sanctuaryorbs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.HollowsPatterns.*;
import static dev.sanctuaryorbs.FishingCycle.Action.*;

class AdventureTest {
    @TempDir Path dir;
    @Test void upgradePreservesOldModulesAndDisablesAllNewMasters()throws Exception{
        Path p=dir.resolve("old.json");Files.writeString(p,"{\"orbGap\":12,\"esp\":{\"enabled\":true},\"fonts\":{\"chineseScale\":1.5},\"leap\":{\"enabled\":true}}");
        var c=OrbConfig.load(p);assertEquals(12,c.orbGap);assertTrue(c.esp.enabled);assertTrue(c.leap.enabled);assertEquals(1.5,c.fonts.chineseScale);
        assertFalse(c.fishing.enabled);assertFalse(c.hollows.enabled);assertFalse(c.corpses.enabled);
        assertFalse(c.fishing.jump);assertFalse(c.fishing.move);assertFalse(c.fishing.rotate);assertFalse(c.fishing.lotusKeepJump);
        assertEquals(11,c.hollows.targets.size());assertEquals(4,c.corpses.types.size());
    }
    @Test void allNewConfigsRoundTripAndPartialMapsNormalize()throws Exception{
        Path p=dir.resolve("new.json");var c=new OrbConfig();c.fishing.enabled=true;c.fishing.reelDelayMs=725;c.fishing.recastDelayMs=1250;c.fishing.rotate=true;
        c.hollows.enabled=true;c.hollows.tracers=true;c.hollows.targets.get("BLUE").color=0xff123456;c.hollows.targets.get("CORLEONE").enabled=false;
        c.corpses.enabled=true;c.corpses.distance=false;c.corpses.types.get("VANGUARD").color=0xff654321;c.save(p);
        var saved=OrbConfig.load(p);assertEquals(725,saved.fishing.reelDelayMs);assertEquals(1250,saved.fishing.recastDelayMs);assertTrue(saved.fishing.rotate);
        assertTrue(saved.hollows.enabled);assertTrue(saved.hollows.tracers);assertEquals(0xff123456,saved.hollows.targets.get("BLUE").color);assertFalse(saved.hollows.targets.get("CORLEONE").enabled);
        assertTrue(saved.corpses.enabled);assertFalse(saved.corpses.distance);assertEquals(0xff654321,saved.corpses.types.get("VANGUARD").color);
        Files.writeString(p,"{\"fishing\":{\"reelDelayMs\":-1,\"recastDelayMs\":9999},\"hollows\":{\"targets\":{\"BLUE\":null}},\"corpses\":{\"types\":null}}");
        saved=OrbConfig.load(p);assertEquals(0,saved.fishing.reelDelayMs);assertEquals(5000,saved.fishing.recastDelayMs);assertEquals(11,saved.hollows.targets.size());assertEquals(4,saved.corpses.types.size());
    }
    @Test void bilingualSearchCoversEveryNewOption(){
        var c=new OrbConfig();for(String query:List.of("钓鱼","Fishing","水晶洞窟","Crystal Hollows","尸体","Mineshaft","Jumper","Corleone","Vanguard"))assertFalse(SettingsSearch.find(c,query).isEmpty(),query);
        for(var e:SettingsSearch.entries(c))if(Set.of("fishing","hollows","corpses").contains(e.section()))for(var lang:List.of(UiLanguage.ZH_CN,UiLanguage.EN_US))assertNotEquals(e.key(),UiStrings.text(lang,"en_us",e.key()));
    }
    @Test void reelAndCastAreOrderedAndSignalIsDeduplicated(){
        var c=new FishingCycle();var hook=UUID.randomUUID();var signal=UUID.randomUUID();
        assertEquals(NONE,c.tick(hook,100,200));assertTrue(c.signal(signal,hook,150,300));assertFalse(c.signal(signal,hook,160,300));
        assertEquals(NONE,c.tick(hook,399,200));assertEquals(REEL,c.tick(hook,400,200));
        assertEquals(NONE,c.tick(hook,450,200));assertEquals(NONE,c.tick(null,500,200));assertEquals(CAST,c.tick(null,600,200));
        var next=UUID.randomUUID();assertEquals(NONE,c.tick(next,650,200));assertFalse(c.signal(signal,next,700,0));
        assertTrue(c.signal(UUID.randomUUID(),next,700,0));assertEquals(REEL,c.tick(next,700,200));
    }
    @Test void staleSignalsAndOthersBobbersDoNotTrigger(){
        var c=new FishingCycle();var own=UUID.randomUUID();c.tick(own,100,200);
        assertFalse(c.signal(UUID.randomUUID(),UUID.randomUUID(),200,0));
        assertTrue(FishingSignals.ownBite(1.5,1.9));assertFalse(FishingSignals.ownBite(1.5,1.0));assertFalse(FishingSignals.ownBite(1,1));assertFalse(FishingSignals.ownBite(2,99));
        var event=UUID.randomUUID();assertTrue(c.signal(event,own,150,0));c.reset();c.tick(own,200,200);assertTrue(c.signal(event,own,220,0));
    }
    @Test void pauseRequiresANewManualCastAndNeverReplaysPendingCast(){
        var c=new FishingCycle();var own=UUID.randomUUID();c.tick(own,100,200);c.signal(UUID.randomUUID(),own,150,0);
        assertEquals(REEL,c.tick(own,150,200));c.pause(own);assertEquals(NONE,c.tick(null,200,200));assertEquals(NONE,c.tick(own,300,200));
        assertFalse(c.signal(UUID.randomUUID(),own,301,0));var next=UUID.randomUUID();c.tick(next,400,200);assertTrue(c.signal(UUID.randomUUID(),next,450,0));
    }
    @Test void missingRemovalAndLongStallsStopRatherThanCast(){
        var c=new FishingCycle();var h=UUID.randomUUID();c.tick(h,100,300);c.signal(UUID.randomUUID(),h,100,0);assertEquals(REEL,c.tick(h,100,300));
        c.tick(h,1100,300);assertEquals(TIMEOUT,c.tick(h,2100,300));assertEquals(FishingCycle.Phase.STOPPED,c.phase());assertEquals(NONE,c.tick(h,2200,300));
        c.reset();c.tick(h,100,300);c.signal(UUID.randomUUID(),h,100,0);assertEquals(TIMEOUT,c.tick(h,3000,300));assertFalse(c.signal(UUID.randomUUID(),h,3001,0));
    }
    @Test void recastRetriesAreBounded(){
        var c=new FishingCycle();var h=UUID.randomUUID();c.tick(h,100,200);c.signal(UUID.randomUUID(),h,100,0);assertEquals(REEL,c.tick(h,100,200));
        assertEquals(CAST,c.tick(null,300,200));assertEquals(CAST,c.tick(null,1300,200));assertEquals(CAST,c.tick(null,2300,200));assertEquals(TIMEOUT,c.tick(null,3300,200));
        assertEquals(NONE,c.tick(null,4300,200));
    }
    @Test void largeCreatureRulesMatchWaterAndLavaSourceBounds(){
        assertTrue(FishingSignals.bigMob(true,false,true,"[Lv1] Fish 1/2M❤",100,false));
        assertFalse(FishingSignals.bigMob(true,false,true,"[Lv1] Fish 2M❤",100,false));
        assertTrue(FishingSignals.bigMob(false,true,true,"Fish",10_000_000,false));
        assertTrue(FishingSignals.bigMob(false,true,true,"Fish",500_000_000,false));
        assertFalse(FishingSignals.bigMob(false,true,true,"Fish",500_000_001,false));
        assertFalse(FishingSignals.bigMob(false,true,true,"Fish",100_000_000,true));
        assertFalse(FishingSignals.bigMob(false,true,false,"Fish",100_000_000,false));
    }
    static View fixture(Map<Pos,Block> blocks){return p->blocks.getOrDefault(p,Block.OTHER);}
    static void patch(Map<Pos,Block> blocks,Pos p,int radius,int y,Block block,int count){
        for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++)if(count-->0)blocks.put(p.add(x,y,z),block);
    }
    @Test void allElevenSourcePatternsMatchAndRejectWrongBlocks(){
        Pos p=new Pos(601,100,601);
        for(var t:Type.values()){
            Map<Pos,Block> b=new HashMap<>();Pos expected=p;
            switch(t){
                case BLUE,PURPLE,YELLOW,ORANGE,GREEN->b.put(p,Block.BARRIER);
                case FAIRY_GROTTO->b.put(p,Block.MAGENTA);
                case WORM_FISH_SPOT->b.put(p,Block.LAVA);
                case GOBLIN_KING->{patch(b,p,2,0,Block.STONE_BRICKS,25);patch(b,p,2,1,Block.RED_WOOL,6);}
                case DRAGON_LAIR->{patch(b,p,2,0,Block.SMOOTH_SANDSTONE,25);patch(b,p,2,1,Block.RED_TERRACOTTA,8);}
                case BEAR3->{patch(b,p,2,0,Block.OAK_PLANKS,25);b.put(p.add(1,1,1),Block.FIRE);b.put(p.add(-1,1,1),Block.FIRE);b.put(p.add(1,1,-1),Block.COBBLESTONE_WALL);b.put(p.add(-1,1,-1),Block.COBBLESTONE_WALL);}
                case CORLEONE->{patch(b,p,2,0,Block.CYAN_TERRACOTTA,25);b.put(p.add(0,0,4),Block.STONE_BRICKS);b.put(p.add(0,0,-4),Block.STONE_BRICKS);}
            }
            assertEquals(new Result(State.MATCH,expected),match(t,fixture(b),p),t.name());
            assertEquals(State.NO_MATCH,match(t,q->Block.OTHER,p).state(),t.name());
            assertEquals(State.UNLOADED,match(t,q->null,p).state(),t.name());
        }
    }
    @Test void kingAndDragonDownwardOffsetsAndNeighborLoadChecks(){
        Pos base=new Pos(303,100,601);var b=new HashMap<Pos,Block>();patch(b,base,2,0,Block.STONE_BRICKS,25);patch(b,base,2,1,Block.RED_WOOL,5);b.put(base.add(0,1,0),Block.RED_WOOL);
        assertEquals(base,match(Type.GOBLIN_KING,fixture(b),base.add(0,1,0)).position());
        assertEquals(State.UNLOADED,match(Type.GOBLIN_KING,p->p.x()>303?null:fixture(b).at(p),base).state());
        b.put(base.add(2,1,2),Block.RED_WOOL);assertEquals(State.NO_MATCH,match(Type.GOBLIN_KING,fixture(b),base).state());
        b.clear();patch(b,base,2,0,Block.SMOOTH_SANDSTONE,25);patch(b,base,2,1,Block.RED_TERRACOTTA,8);b.put(base.add(0,1,0),Block.RED_TERRACOTTA);
        assertEquals(base,match(Type.DRAGON_LAIR,fixture(b),base.add(0,1,0)).position());
    }
    @Test void sourceRegionsHeightsParityAndNucleusExclusion(){
        var r=Type.BLUE.regions().getFirst();assertEquals(new Region(528,80,528,808,173,808),r);
        assertTrue(Type.BLUE.candidate(r,new Pos(600,122,600)));assertFalse(Type.BLUE.candidate(r,new Pos(600,121,600)));
        assertFalse(Type.BLUE.candidate(r,new Pos(530,124,530)));assertFalse(Type.BLUE.candidate(r,new Pos(600,140,600)));
        assertFalse(Type.FAIRY_GROTTO.candidate(Type.FAIRY_GROTTO.regions().getFirst(),new Pos(600,100,602)));
        assertEquals(new Region(512,64,512,824,189,824),Type.WORM_FISH_SPOT.regions().getFirst());
    }
    @Test void batchedScanWaitsForChunksDeduplicatesAndCancels(){
        var scan=new HollowsScan();Pos target=new Pos(600,122,600);scan.update(EnumSet.of(Type.BLUE),target);
        var unavailable=new HollowsScan.World(){public boolean loaded(int x,int z){return false;}public Block at(Pos p){fail("must not read unloaded world");return null;}};
        for(int i=0;i<5;i++)scan.tick(unavailable,4096,100_000_000);assertTrue(scan.results().isEmpty());assertNotEquals(HollowsScan.Status.NOT_FOUND,scan.status(Type.BLUE));
        var loaded=new HollowsScan.World(){public boolean loaded(int x,int z){return x==37&&z==37;}public Block at(Pos p){assertTrue(loaded(p.x()>>4,p.z()>>4));return p.equals(target)?Block.BARRIER:Block.OTHER;}};
        for(int i=0;i<60&&!scan.results().containsKey(Type.BLUE);i++)scan.tick(loaded,4096,100_000_000);
        assertEquals(target,scan.results().get(Type.BLUE));assertEquals(1,scan.results().size());
        scan.update(EnumSet.of(Type.BLUE),target);assertEquals(1,scan.results().size());scan.update(EnumSet.noneOf(Type.class),target);assertTrue(scan.results().isEmpty());
        scan.clear();scan.update(EnumSet.of(Type.BLUE),target);assertEquals(HollowsScan.Status.SCANNING,scan.status(Type.BLUE));
    }
    @Test void completedEmptyScanDoesNotMeanUnloaded(){
        var scan=new HollowsScan();scan.update(EnumSet.of(Type.BLUE),new Pos(600,122,600));
        var world=new HollowsScan.World(){public boolean loaded(int x,int z){return true;}public Block at(Pos p){return Block.OTHER;}};
        for(int i=0;i<1000&&scan.status(Type.BLUE)!=HollowsScan.Status.NOT_FOUND;i++)scan.tick(world,100_000,100_000_000);
        assertEquals(HollowsScan.Status.NOT_FOUND,scan.status(Type.BLUE));assertTrue(scan.results().isEmpty());
    }
    @Test void fourCorpseTypesRequireExactHelmetId(){
        for(var type:CorpseIdentity.values())assertEquals(type,CorpseIdentity.identify(type.helmet));
        assertNull(CorpseIdentity.identify("Lapis Corpse"));assertNull(CorpseIdentity.identify("LAPIS_ARMOR_BOOTS"));assertNull(CorpseIdentity.identify(""));
    }
    @Test void corpseObservationsDistinguishUnloadRemovalAndNewShaft(){
        var tracker=new CorpseObservations();UUID id=UUID.randomUUID();tracker.begin("shaft-a");assertTrue(tracker.observe(id,"LAPIS_ARMOR_HELMET",1,2,3));tracker.finish((x,z)->true);
        assertEquals(CorpseObservations.State.OBSERVED,tracker.values().iterator().next().state());
        tracker.begin("shaft-a");assertFalse(tracker.observe(id,"LAPIS_ARMOR_HELMET",1,2,3));tracker.finish((x,z)->true);
        tracker.begin("shaft-a");tracker.finish((x,z)->false);assertEquals(CorpseObservations.State.CHUNK_UNLOADED,tracker.values().iterator().next().state());
        tracker.begin("shaft-a");tracker.finish((x,z)->true);assertEquals(CorpseObservations.State.NOT_OBSERVED,tracker.values().iterator().next().state());
        tracker.begin("shaft-b");assertTrue(tracker.values().isEmpty());assertFalse(tracker.observe(UUID.randomUUID(),"Unknown Corpse",1,2,3));assertTrue(tracker.values().isEmpty());
        tracker.clear();assertTrue(tracker.values().isEmpty());
    }
}

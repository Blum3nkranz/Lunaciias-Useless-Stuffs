package dev.sanctuaryorbs;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.SuperpairsHandler.*;

class Automation0911Test {
    private static Reward reward(String id,Tier tier,RewardKind kind){return new Reward(id,id,tier,kind,1);}
    private static Observation back(int i){return new Observation(i,Kind.BACK,null,"back");}
    private static Observation shown(int i,Reward r){return new Observation(i,Kind.REWARD,r,r.identity());}
    private static List<Observation> covered(int n){var list=new ArrayList<Observation>();for(int i=0;i<n;i++)list.add(back(i));return list;}
    private static SuperpairsHandler memory(Reward...rewards){var h=new SuperpairsHandler();var shown=new ArrayList<Observation>();for(int i=0;i<rewards.length;i++)shown.add(shown(i,rewards[i]));h.observe(shown,30,false,0);h.observe(covered(rewards.length),30,false,1);return h;}
    @Test void loreTierUsesWordsNotColor(){assertEquals(Tier.ULTRA_RARE,tier(List.of("§5ULTRA-RARE BOOK!")));assertEquals(Tier.ULTRA_RARE,tier(List.of("ultra rare reward")));assertEquals(Tier.ULTRA_RARE,tier(List.of("ULTRA–RARE")));assertEquals(Tier.RARE,tier(List.of("RARE BOOK")));assertEquals(Tier.NORMAL,tier(List.of("§dLEGENDARY")));}
    @Test void rarityWhitelistBottleAndXpOrder(){var ultra=reward("u",Tier.ULTRA_RARE,RewardKind.ITEM);var rare=reward("r",Tier.RARE,RewardKind.ITEM);var bottle=reward("b",Tier.NORMAL,RewardKind.BOTTLE);var xp=reward("x",Tier.NORMAL,RewardKind.EXPERIENCE);var h=memory(xp,xp,bottle,bottle,rare,rare,ultra,ultra);assertEquals(6,h.recommendation());h=memory(xp,xp,bottle,bottle,rare,rare);assertEquals(2,h.recommendation());h.whitelist(Set.of("r"));assertEquals(4,h.recommendation());}
    @Test void excludedRewardsAreNotPairedOrReopened(){var rare=reward("r",Tier.RARE,RewardKind.ITEM);var common=reward("c",Tier.NORMAL,RewardKind.ITEM);var h=memory(rare,rare,common,common);assertEquals(-1,h.recommendation());h.observe(List.of(shown(0,rare),back(1),back(2),back(3)),12,false,10);assertEquals(-1,h.recommendation());}
    @Test void openAllowedMateWins(){var rare=reward("r",Tier.RARE,RewardKind.ITEM);var xp=reward("x",Tier.NORMAL,RewardKind.EXPERIENCE);var h=memory(xp,xp,rare,rare);h.whitelist(Set.of("r"));h.observe(List.of(shown(0,xp),back(1),back(2),back(3)),20,false,10);assertEquals(1,h.recommendation());}
    @Test void unrelatedUpdatesDoNotAcknowledgePendingClick(){var h=new SuperpairsHandler();h.observe(covered(4),10,false,0);h.start();assertEquals(0,h.next(1000,200));h.submitted(0,1000);h.observe(covered(4),9,false,1050);assertTrue(h.waiting());assertEquals(-1,h.next(1200,200));h.observe(List.of(shown(0,reward("x",Tier.NORMAL,RewardKind.EXPERIENCE)),back(1),back(2),back(3)),9,false,1300);assertFalse(h.waiting());assertEquals(1,h.next(1400,200));}
    @Test void timeoutDoesNotResendAndManualPauseCancels(){var h=new SuperpairsHandler();h.observe(covered(2),5,false,0);h.start();h.submitted(0,1000);assertEquals(-1,h.next(3000,100));assertFalse(h.running());assertEquals("experiments.timeout",h.reason());h.start();h.submitted(0,3100);h.pause("manual");assertFalse(h.waiting());assertEquals(-1,h.next(9999,100));}
    @Test void pairIsNotMatchedWithoutServerEvidence(){var r=reward("x",Tier.NORMAL,RewardKind.EXPERIENCE);var h=new SuperpairsHandler();h.observe(List.of(shown(0,r),shown(1,r)),8,false,1);assertEquals(-1,h.recommendation());assertTrue(h.cards().stream().allMatch(c->c.state()==State.REVEALED));h.observe(List.of(new Observation(0,Kind.MATCHED,null,"matched"),new Observation(1,Kind.MATCHED,null,"matched")),8,false,2);assertTrue(h.cards().stream().allMatch(c->c.state()==State.MATCHED));}
    @Test void instantFindSelectsBestKnownSingleAndResetDropsMemory(){var a=reward("a",Tier.ULTRA_RARE,RewardKind.ITEM);var b=reward("b",Tier.NORMAL,RewardKind.BOTTLE);var h=memory(b,a);h.observe(covered(2),1,true,3);assertEquals(1,h.recommendation());h.reset();assertTrue(h.cards().isEmpty());assertFalse(h.running());}
    @Test void identitiesIncludeLevelQuantity(){var h=memory(reward("book:protection:6:1",Tier.RARE,RewardKind.ITEM),reward("book:protection:7:1",Tier.ULTRA_RARE,RewardKind.ITEM),reward("bottle:titanic:1",Tier.NORMAL,RewardKind.BOTTLE),reward("bottle:titanic:2",Tier.NORMAL,RewardKind.BOTTLE));h.whitelist(Set.of("book:protection:6:1"));assertEquals(-1,h.recommendation());}
    @Test void powerupIsConsumedOnce(){var h=new SuperpairsHandler();h.observe(covered(2),3,false,1);h.start();h.submitted(0,1000);h.observe(List.of(new Observation(0,Kind.POWERUP,null,"+3 Clicks"),back(1)),5,false,1100);assertFalse(h.waiting());assertEquals(1,h.next(1300,200));}
    private static SequenceExperiment.Frame frame(SequenceExperiment.Phase p,Map<Integer,Integer> numbers,Set<Integer> glint,Map<Integer,String> cells,int round){return new SequenceExperiment.Frame(p,numbers,glint,cells,round);}
    @Test void numericSequenceWaitsForCompleteMapAndEachAcknowledgement(){var h=new SequenceExperiment(SequenceExperiment.Type.ULTRASEQUENCER);h.observe(frame(SequenceExperiment.Phase.SHOW,Map.of(13,2),Set.of(),Map.of(),2),0);h.observe(frame(SequenceExperiment.Phase.SHOW,Map.of(13,2,18,1),Set.of(),Map.of(13,"two",18,"one"),2),1);h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.of(13,"cover",18,"cover"),2),2);assertEquals(18,h.next(1000));h.submitted(18,1000,200);assertEquals(-1,h.next(1500));h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.of(13,"cover",18,"done"),2),1550);assertEquals(13,h.next(1600));}
    @Test void chronomatronPartialTransitionAndRepeatedColor(){var h=new SequenceExperiment(SequenceExperiment.Type.CHRONOMATRON);h.observe(frame(SequenceExperiment.Phase.SHOW,Map.of(),Set.of(),Map.of(10,"off"),1),0);h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.of(10,"off"),1),1);h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(10),Map.of(10,"on"),1),2);assertEquals(10,h.next(100));h.submitted(10,100,200);h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.of(10,"clicked"),1),200);h.observe(frame(SequenceExperiment.Phase.SHOW,Map.of(),Set.of(),Map.of(10,"off"),2),300);assertEquals(1,h.completed());h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(10),Map.of(10,"on"),2),400);assertEquals(10,h.next(500));}
    @Test void autoCloseTargetsDependOnSerum(){
        for(var type:SequenceExperiment.Type.values())for(boolean max:List.of(false,true))for(int serum=0;serum<=3;serum++){
            var h=new SequenceExperiment(type);int target=max?(type==SequenceExperiment.Type.CHRONOMATRON?15:20):(type==SequenceExperiment.Type.CHRONOMATRON?11:9)-serum;
            long now=1000;
            for(int round=1;round<=target;round++){
                var nums=new TreeMap<Integer,Integer>();var cells=new TreeMap<Integer,String>();for(int n=1;n<=round;n++){nums.put(9+n,n);cells.put(9+n,"cover");}
                h.observe(frame(SequenceExperiment.Phase.SHOW,nums,Set.of(),Map.copyOf(cells),round),now++);
                h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(10),Map.copyOf(cells),round),now++);
                assertFalse(h.readyToClose(serum,max),"never close on partial next-round input");
                for(int n=0;n<round;n++){now+=300;int slot=h.next(now);assertTrue(slot>=0);h.submitted(slot,now,200);cells.put(slot,"ack "+n);h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.copyOf(cells),round),now+1);}
                assertFalse(h.readyToClose(serum,max),"await server round transition");
                h.observe(frame(SequenceExperiment.Phase.SHOW,Map.of(),Set.of(),Map.of(),round+1),++now);
                assertEquals(round==target,h.readyToClose(serum,max));
            }
        }
    }
    @Test void incompleteNewNumericRoundCannotReuseOldOrder(){
        var h=new SequenceExperiment(SequenceExperiment.Type.ULTRASEQUENCER);
        h.observe(frame(SequenceExperiment.Phase.SHOW,Map.of(12,1),Set.of(),Map.of(),1),1);
        h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.of(12,"cover"),1),2);
        h.submitted(12,3,100);h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.of(12,"done"),1),4);
        h.observe(frame(SequenceExperiment.Phase.SHOW,Map.of(13,1),Set.of(),Map.of(),2),5);
        h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.of(),2),6);
        assertEquals(-1,h.next(999));assertEquals("experiments.sequence_missing",h.reason());
    }
    @Test void manualResumeWaitsForANewDemonstration(){
        var h=new SequenceExperiment(SequenceExperiment.Type.ULTRASEQUENCER);
        h.observe(frame(SequenceExperiment.Phase.SHOW,Map.of(12,1),Set.of(),Map.of(),1),1);
        h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.of(12,"cover"),1),2);
        h.pause("experiments.manual_pause");h.resume();assertEquals(-1,h.next(999));assertEquals("experiments.wait_round",h.reason());
        h.observe(frame(SequenceExperiment.Phase.SHOW,Map.of(13,1,14,2),Set.of(),Map.of(),2),1000);h.resume();
        h.observe(frame(SequenceExperiment.Phase.INPUT,Map.of(),Set.of(),Map.of(),2),1001);assertEquals(13,h.next(1002));
    }
    @Test void duplicateInstantPowerupCannotSupplyInfiniteCredits(){
        var r=reward("xp",Tier.NORMAL,RewardKind.EXPERIENCE);var h=memory(r,reward("b",Tier.NORMAL,RewardKind.BOTTLE));
        var power=new Observation(0,Kind.POWERUP,null,"Instant Find");h.observe(List.of(power,back(1)),5,false,2);h.observe(List.of(power,back(1)),5,false,3);
        assertEquals(1,h.recommendation());h.start();h.submitted(1,1000);h.observe(List.of(power,shown(1,r)),4,false,1100);
        h.observe(List.of(power,back(1)),4,false,1200);assertEquals(-1,h.recommendation());
    }
    @Test void unresolvedRevealedPairPausesInsteadOfGuessingMatch(){var h=new SuperpairsHandler();h.observe(covered(4),10,false,0);h.start();var r=reward("xp",Tier.NORMAL,RewardKind.EXPERIENCE);h.observe(List.of(shown(0,r),shown(1,r),back(2),back(3)),8,false,100);assertEquals(-1,h.next(2200,200));assertEquals("experiments.timeout",h.reason());}
    @Test void fishingOwnSignalAndCancellation(){assertTrue(FishingSignals.ownBite(1,2));assertFalse(FishingSignals.ownBite(1,.5));var c=new FishingCycle();UUID hook=UUID.randomUUID(),signal=UUID.randomUUID();c.tick(hook,100,300);assertTrue(c.signal(signal,hook,150,700));assertEquals(FishingCycle.Action.NONE,c.tick(hook,799,300));assertEquals(FishingCycle.Action.REEL,c.tick(hook,800,300));c.pause(hook);assertEquals(FishingCycle.Action.NONE,c.tick(null,1200,300));assertFalse(c.signal(signal,hook,1500,700));}
}

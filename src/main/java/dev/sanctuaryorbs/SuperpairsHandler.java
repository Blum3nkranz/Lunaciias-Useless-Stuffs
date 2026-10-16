package dev.sanctuaryorbs;

import java.util.*;

/** Client-independent memory and decision engine. Only observations can confirm a flip or match. */
public final class SuperpairsHandler {
    public enum State { UNKNOWN, REVEALED, HIDDEN_KNOWN, MATCHED }
    public enum Kind { BACK, REWARD, MATCHED, POWERUP, UNRECOGNIZED }
    public enum Tier { ULTRA_RARE, RARE, NORMAL }
    public enum RewardKind { ITEM, BOTTLE, EXPERIENCE }
    public record Reward(String identity,String name,Tier tier,RewardKind kind,long amount) {
        public int priority(Set<String> rare){
            if(tier==Tier.ULTRA_RARE)return 0;
            if(tier==Tier.RARE&&rare.contains(identity))return 1;
            if(kind==RewardKind.BOTTLE)return 2;
            if(kind==RewardKind.EXPERIENCE)return 3;
            return Integer.MAX_VALUE;
        }
    }
    public record Observation(int slot,Kind kind,Reward reward,String fingerprint){}
    public record Card(int slot,State state,Reward reward){}
    private final TreeMap<Integer,Card> cards=new TreeMap<>();
    private Map<Integer,Observation> previous=Map.of();
    private Set<String> rare=Set.of();
    private boolean running,instantFind,unknownState;
    private int instantCredits;
    private int remaining=-1,pending=-1;
    private long submitted,sequence,pendingSequence,lastClick,resolutionSince;
    private String reason="experiments.wait_start";
    public void whitelist(Collection<String> ids){rare=Set.copyOf(ids);}
    public Collection<Card> cards(){return List.copyOf(cards.values());}
    public String reason(){return reason;}
    public boolean running(){return running;}
    public boolean waiting(){return pending>=0;}
    public void start(){if(remaining<=0||cards.isEmpty()||unknownState)return;running=true;reason="experiments.running";}
    public void pause(String why){running=false;pending=-1;reason=why;}
    public void reset(){cards.clear();previous=Map.of();remaining=-1;pending=-1;running=false;instantFind=unknownState=false;instantCredits=0;sequence=pendingSequence=submitted=lastClick=resolutionSince=0;reason="experiments.wait_start";}
    public void observe(List<Observation> observations,int clicks,boolean instant,long now){
        var current=new TreeMap<Integer,Observation>();for(var o:observations)current.put(o.slot,o);
        if(current.equals(previous)&&clicks==remaining&&(!instant||instantFind))return;
        if(remaining==0&&clicks>0&&current.values().stream().allMatch(o->o.kind==Kind.BACK))reset();
        sequence++;
        boolean confirmed=false;
        if(pending>=0){var before=previous.get(pending);var after=current.get(pending);confirmed=sequence>pendingSequence&&after!=null&&!Objects.equals(before,after)&&after.kind!=Kind.BACK&&after.kind!=Kind.UNRECOGNIZED;}
        if(!cards.isEmpty()&&!cards.keySet().equals(current.keySet())){pause("experiments.changed");cards.clear();}
        boolean unknown=clicks<0;
        if(confirmed&&instantCredits>0){var after=current.get(pending);if(after.kind!=Kind.POWERUP||!normalize(after.fingerprint).matches(".*(?:instant find|insta-find).*"))instantCredits--;}
        for(var o:observations){
            var old=cards.get(o.slot);Reward reward=o.reward!=null?o.reward:old==null?null:old.reward;
            if(o.kind==Kind.POWERUP&&(old==null||old.state!=State.MATCHED)&&normalize(o.fingerprint).matches(".*(?:instant find|insta-find).*"))instantCredits++;
            State state=switch(o.kind){
                case BACK->old!=null&&old.state==State.MATCHED?State.MATCHED:reward==null?State.UNKNOWN:State.HIDDEN_KNOWN;
                case REWARD->State.REVEALED;
                case MATCHED,POWERUP->State.MATCHED;
                case UNRECOGNIZED->{unknown=true;yield old==null?State.UNKNOWN:old.state;}
            };
            cards.put(o.slot,new Card(o.slot,state,reward));
        }
        previous=current;remaining=clicks;instantFind=instant||instantCredits>0;unknownState=unknown;
        if(cards.values().stream().filter(c->c.state==State.REVEALED).count()>1){if(resolutionSince==0)resolutionSince=now;}else resolutionSince=0;
        if(confirmed)pending=-1;
        if(unknown)pause("experiments.unknown");
        if(clicks==0)pause("experiments.complete");
        checkTimeout(now);
    }
    public void checkTimeout(long now){if(running&&(pending>=0&&now-submitted>=2000||resolutionSince>0&&now-resolutionSince>=2000))pause("experiments.timeout");}
    public int recommendation(){
        if(remaining<=0||cards.isEmpty())return -1;
        var opened=cards.values().stream().filter(c->c.state==State.REVEALED).toList();
        if(opened.size()>1)return -1; // Wait for the server's match/cover result, never infer success.
        if(opened.size()==1){var first=opened.getFirst();
            if(first.reward!=null&&first.reward.priority(rare)<Integer.MAX_VALUE)
                for(var c:cards.values())if(c.state==State.HIDDEN_KNOWN&&same(first,c))return c.slot;
        }
        var ordered=cards.values().stream().filter(c->c.state==State.HIDDEN_KNOWN&&c.reward!=null&&c.reward.priority(rare)<Integer.MAX_VALUE)
            .sorted(Comparator.comparingInt((Card c)->c.reward.priority(rare)).thenComparingInt(Card::slot)).toList();
        if(instantFind&&!ordered.isEmpty())return ordered.getFirst().slot;
        if(opened.isEmpty()&&remaining>=2)for(var c:ordered)for(var b:ordered)if(c.slot!=b.slot&&same(c,b))return c.slot;
        for(var c:cards.values())if(c.state==State.UNKNOWN)return c.slot;
        // An unwanted first card may need a nonmatching allowed card to let the server cover both.
        if(opened.size()==1)for(var c:ordered)if(!same(c,opened.getFirst()))return c.slot;
        return -1;
    }
    private static boolean same(Card a,Card b){return a.reward!=null&&b.reward!=null&&a.reward.identity.equals(b.reward.identity);}
    public int next(long now,int interval){checkTimeout(now);if(!running||pending>=0||now-lastClick<interval)return -1;int slot=recommendation();if(slot<0&&resolutionSince==0)pause("experiments.no_target");return slot;}
    public void submitted(int slot,long now){if(!running||pending>=0)throw new IllegalStateException("One outstanding click only");pending=slot;submitted=lastClick=now;pendingSequence=sequence;}
    public static Tier tier(List<String> lore){
        for(String line:lore){String text=normalize(line);if(text.matches(".*\\bultra[\\s-]+rare\\b.*"))return Tier.ULTRA_RARE;}
        for(String line:lore)if(normalize(line).matches(".*\\brare\\b.*"))return Tier.RARE;
        return Tier.NORMAL;
    }
    private static String normalize(String s){return s.replaceAll("(?i)§[0-9a-fk-orx]","").toLowerCase(Locale.ROOT).replaceAll("[‐‑‒–—−]","-");}
}

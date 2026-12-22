package dev.sanctuaryorbs;

import java.util.List;
import java.util.function.Predicate;

/** Compiles once after edits. Earlier rules win if several rules match one entity. */
public final class EspMatcher {
    public record Style(int color,float width,boolean tracer) {}
    private record Compiled(Predicate<EspCondition.Subject> condition,Style style,String name,EspConfig.Rule source,double maxDistance) {}
    private final List<Compiled> rules;
    public double maxDistance(){return rules.stream().mapToDouble(Compiled::maxDistance).max().orElse(0);}
    public EspMatcher(EspConfig config) {
        rules=config.rules.stream().filter(r->r.enabled)
            .map(r->{
                var condition=r.condition;
                if(r.simpleMode){condition=new EspCondition();condition.text=r.nameContains;}
                if(condition==null||!condition.valid())return null;
                Predicate<EspCondition.Subject> predicate=condition.compile();
                if(r.simpleMode){
                    var names=predicate;
                    double radius=Double.isFinite(r.maxDistance)?Math.clamp(r.maxDistance,1,256):40;
                    String loc=EspLocation.normalize(r.location);
                    predicate=loc.isEmpty()
                        ?s->s.distance()<=radius&&names.test(s)
                        :s->s.distance()<=radius&&EspLocation.matches(loc,s.skyblock(),s.location(),s.dungeonPhase())&&names.test(s);
                }
                double max=r.simpleMode?(Double.isFinite(r.maxDistance)?Math.clamp(r.maxDistance,1,256):40):condition.upperDistance();
                return new Compiled(predicate,new Style(r.argb(),r.width,r.tracer),r.name,r,max);
            }).filter(java.util.Objects::nonNull).toList();
    }
    public boolean empty() { return rules.isEmpty(); }
    public int size(){return rules.size();}
    public String name(int index){return rules.get(index).name;}
    public EspConfig.Rule source(int index){return rules.get(index).source;}
    /** Counts each entity once per matching filter; first match still owns render style. */
    public Style matchAndCount(EspCondition.Subject subject,int[] counts){
        return matchAndCount(subject,counts,null);
    }
    public Style matchAndCount(EspCondition.Subject subject,int[] counts,java.util.function.IntConsumer matched){
        Style first=null;
        for(int i=0;i<rules.size();i++)if(rules.get(i).condition.test(subject)){counts[i]++;if(first==null)first=rules.get(i).style;if(matched!=null)matched.accept(i);}
        return first;
    }
    public Style match(EspCondition.Subject subject) {
        for(var rule:rules)if(rule.condition.test(subject))return rule.style;
        return null;
    }
}

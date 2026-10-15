package dev.sanctuaryorbs;

import java.util.*;
import java.util.function.BiPredicate;

/** Observations are scoped to a world identity; absence of an entity is not proof of absence. */
public final class CorpseObservations {
    public enum State { OBSERVED,CHUNK_UNLOADED,NOT_OBSERVED }
    public record Seen(UUID uuid,CorpseIdentity type,double x,double y,double z,State state){}
    private final Map<UUID,Seen> seen=new LinkedHashMap<>();
    private final Set<UUID> thisPass=new HashSet<>();
    private Object session;
    public void begin(Object session){if(!Objects.equals(this.session,session)){clear();this.session=session;}thisPass.clear();}
    public boolean observe(UUID id,String helmet,double x,double y,double z){
        var type=CorpseIdentity.identify(helmet);if(type==null)return false;
        boolean fresh=!seen.containsKey(id);seen.put(id,new Seen(id,type,x,y,z,State.OBSERVED));thisPass.add(id);return fresh;
    }
    public void finish(BiPredicate<Integer,Integer> loaded){seen.replaceAll((uuid,s)->thisPass.contains(uuid)?s:new Seen(uuid,s.type,s.x,s.y,s.z,
        loaded.test(((int)Math.floor(s.x))>>4,((int)Math.floor(s.z))>>4)?State.NOT_OBSERVED:State.CHUNK_UNLOADED));}
    public Collection<Seen> values(){return Collections.unmodifiableCollection(seen.values());}
    public void clear(){seen.clear();thisPass.clear();session=null;}
}

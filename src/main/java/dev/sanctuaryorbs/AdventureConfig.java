package dev.sanctuaryorbs;

import java.util.LinkedHashMap;
import java.util.Map;

/** Additive configuration: old LUS files retain their settings and all new masters are off. */
public final class AdventureConfig {
    public static final class Mark {
        public boolean enabled=true;
        public int color;
        public DiscoveryConfig discovery=new DiscoveryConfig();
        public boolean discoveryOverride=false;
        public DiscoveryConfig effectiveDiscovery(DiscoveryConfig defaults){return discoveryOverride?discovery:defaults;}
        public Mark(int color){this.color=color;}
    }
    public static final class Fishing {
        public boolean enabled,hotspots=true,bigMobs=true,bigAlerts=true,lotusJumpers=true;
// #if CHEAT
public boolean autoFish=true;
// #endif

// #if CHEAT
        public boolean jump,move,rotate,lotusKeepJump;
// #endif
        public DiscoveryConfig bigDiscovery=new DiscoveryConfig();
// #if CHEAT
        public int reelDelayMs=0,recastDelayMs=0;
// #endif
        public int hotspotColor=0xffff55ff,bigColor=0xffff5555,jumperColor=0xffffaa00;
        public void normalize(){if(bigDiscovery==null)bigDiscovery=new DiscoveryConfig();bigDiscovery.normalize();
// #if CHEAT
reelDelayMs=Math.clamp(reelDelayMs,0,5000);recastDelayMs=Math.clamp(recastDelayMs,0,5000);
// #endif
}
    }
// #if CHEAT
    public static final class StructureMark {
        public boolean enabled=true;
        public int color;
        public DiscoveryConfig discovery=new DiscoveryConfig();
        public boolean discoveryOverride=false;
        public DiscoveryConfig effectiveDiscovery(DiscoveryConfig defaults){return discoveryOverride?discovery:defaults;}
        public StructureMark(int color){this.color=color;}
    }
    public static final class Hollows {
        public boolean enabled,tracers,repeatLobby;
        public DiscoveryConfig discovery=new DiscoveryConfig();
        public boolean distance=true,coordinates=true;
        public Map<String,StructureMark> targets=new LinkedHashMap<>();
        public Hollows(){normalize();}
        public void normalize(){if(discovery==null)discovery=new DiscoveryConfig();discovery.normalize();if(targets==null)targets=new LinkedHashMap<>();for(var t:HollowsPatterns.Type.values()){
            if(targets.get(t.name())==null)targets.put(t.name(),new StructureMark(t.color));
            var mark=targets.get(t.name());if(mark.discovery==null)mark.discovery=new DiscoveryConfig();mark.discovery.normalize();
        }}
    }

// #endif
    public static final class Corpses {
        public boolean enabled,tracers,distance=true;
        public DiscoveryConfig discovery=new DiscoveryConfig();
        public Map<String,Mark> types=new LinkedHashMap<>();
        public Corpses(){normalize();}
        public void normalize(){
            if(discovery==null)discovery=new DiscoveryConfig();discovery.normalize();
            if(types==null)types=new LinkedHashMap<>();for(var t:CorpseIdentity.values()){
                if(types.get(t.name())==null)types.put(t.name(),new Mark(t.color));
                var mark=types.get(t.name());if(mark.discovery==null)mark.discovery=new DiscoveryConfig();mark.discovery.normalize();
            }
        }
    }
}

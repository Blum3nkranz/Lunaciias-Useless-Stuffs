package dev.sanctuaryorbs;

import java.util.ArrayList;
import java.util.List;

public final class ExperimentConfig {
    public boolean enabled,chronomatron=true,ultrasequencer=true,superpairs=true,autoClose=true,maxXp,pairXp=true;
    public int clickDelay=200,delayVariety=50,serumCount,superpairsDelay=200,minXp=0;
    public List<String> rareRewards=new ArrayList<>();
    public java.util.Map<String,String> rareCatalog=new java.util.TreeMap<>();
    public void normalize(){clickDelay=Math.clamp(clickDelay,100,1000);delayVariety=Math.clamp(delayVariety,0,1000);serumCount=Math.clamp(serumCount,0,3);superpairsDelay=Math.clamp(superpairsDelay,100,2000);minXp=Math.clamp(minXp,0,150_000);if(rareCatalog==null)rareCatalog=new java.util.TreeMap<>();if(rareRewards==null)rareRewards=new ArrayList<>();rareRewards.removeIf(s->s==null||s.isBlank());}
    public long effectiveMinXp(){return pairXp?minXp:SuperpairsHandler.DISABLE_XP;}
}

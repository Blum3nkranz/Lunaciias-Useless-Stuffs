package dev.sanctuaryorbs;

public final class AutoClickerConfig {
    public boolean enabled, toggleMode, gui, term, disableRend=true;
    public int minCps=8,maxCps=12,termCps=5;
    public void normalize(){minCps=Math.clamp(minCps,1,20);maxCps=Math.clamp(maxCps,minCps,20);termCps=Math.clamp(termCps,5,10);}
}

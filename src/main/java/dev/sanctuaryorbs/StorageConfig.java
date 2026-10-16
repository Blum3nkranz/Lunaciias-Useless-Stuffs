package dev.sanctuaryorbs;

public final class StorageConfig {
    public boolean enabled, hudInteraction=true;
    public int columns=3;
    public double scale=1;
    public void normalize(){columns=Math.clamp(columns,1,6);scale=Double.isFinite(scale)?Math.clamp(scale,.5,2):1;}
}

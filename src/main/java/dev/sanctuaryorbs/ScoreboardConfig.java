package dev.sanctuaryorbs;

public final class ScoreboardConfig {
    public boolean enabled=false,hideDate=false,hideServerId=false,replaceIp=false;
    public String serverIp="www.hypixel.net";
    public void normalize(){serverIp=serverIp==null?"www.hypixel.net":serverIp.replaceAll("[\\r\\n\\p{Cntrl}]","");if(serverIp.length()>80)serverIp=serverIp.substring(0,80);}
}

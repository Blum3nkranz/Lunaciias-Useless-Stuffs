package dev.sanctuaryorbs;

/** Source thresholds, with an explicit ambiguity rejection for another player's nearby hook. */
public final class FishingSignals {
    public static boolean ownBite(double ownDistance,double nearestOtherDistance){return ownDistance<2&&ownDistance<nearestOtherDistance;}
    public static boolean bigMob(boolean water,boolean lava,boolean mapped,String name,double maxHealth,boolean remotePlayer){
        if(!mapped)return false;
        if(water)return name.contains("/")&&(name.contains("M❤")||name.contains("k❤"));
        return lava&&maxHealth>=10_000_000&&maxHealth<=500_000_000&&!remotePlayer;
    }
}

package dev.sanctuaryorbs.fishing;

/** Source thresholds, with an explicit ambiguity rejection for another player's nearby hook. */
public final class FishingSignals {
    public static boolean ownBite(double ownDistance, double nearestOtherDistance) {
        return ownDistance < 2 && ownDistance < nearestOtherDistance;
    }
}

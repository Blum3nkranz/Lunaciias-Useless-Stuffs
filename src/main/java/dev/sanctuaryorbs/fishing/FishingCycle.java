// Behavior adapted from SkyDiao AutoFishListener (MIT); scheduling rewritten for client ticks.
package dev.sanctuaryorbs.fishing;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Pure, bounded reel/recast scheduler. A pause requires a fresh manual cast. */
public final class FishingCycle {
    public enum Phase {
        OBSERVING,
        REEL_PENDING,
        WAIT_REMOVAL,
        CAST_PENDING,
        WAIT_HOOK,
        STOPPED
    }

    public enum Action {
        NONE,
        REEL,
        CAST,
        TIMEOUT
    }

    private Phase phase = Phase.OBSERVING;
    private UUID hook, blocked;
    private long born, deadline, lastTick;
    private int retries;
    private final Set<UUID> signals = new HashSet<>();

    public Phase phase() {
        return phase;
    }

    public boolean acceptsSignals(UUID current) {
        return current != null
                && current.equals(hook)
                && !current.equals(blocked)
                && phase == Phase.OBSERVING;
    }

    public boolean requiresFreshCast() {
        return blocked != null && phase == Phase.OBSERVING;
    }

    public void recoverAfterMythical(long now) {
        phase = Phase.CAST_PENDING;
        deadline = now + 1000;
        lastTick = now;
    }

    public void reset() {
        phase = Phase.OBSERVING;
        hook = blocked = null;
        born = deadline = lastTick = 0;
        retries = 0;
        signals.clear();
    }

    public void pause(UUID current) {
        phase = Phase.OBSERVING;
        blocked = current;
        hook = current;
        deadline = 0;
        retries = 0;
    }

    public void stop(UUID current) {
        pause(current);
        phase = Phase.STOPPED;
    }

    public void retainSignals(Set<UUID> live) {
        signals.retainAll(live);
    }

    public boolean signal(UUID signal, UUID current, long now, int minimumCastAge) {
        if (!acceptsSignals(current) || !signals.add(signal)) return false;
        deadline = Math.max(now, born + minimumCastAge);
        phase = Phase.REEL_PENDING;
        return true;
    }

    public Action tick(UUID current, long now, int recastDelay) {
        if (lastTick != 0
                && now - lastTick > 2000
                && phase != Phase.OBSERVING
                && phase != Phase.STOPPED) {
            pause(current);
            lastTick = now;
            return Action.TIMEOUT;
        }
        lastTick = now;
        if (phase == Phase.OBSERVING || phase == Phase.STOPPED) {
            if (current != null && !current.equals(hook)) {
                hook = current;
                born = now;
                phase = Phase.OBSERVING;
                blocked = null;
            }
            // Keep cancelled hook identity even while null: reopening a menu never resumes a stale
            // cast.
            return Action.NONE;
        }
        if (phase == Phase.REEL_PENDING) {
            if (!java.util.Objects.equals(hook, current)) {
                pause(current);
                return Action.NONE;
            }
            if (now >= deadline) {
                phase = Phase.WAIT_REMOVAL;
                deadline = now + 2000;
                born = now;
                return Action.REEL;
            }
        } else if (phase == Phase.WAIT_REMOVAL) {
            if (current == null) {
                phase = Phase.CAST_PENDING;
                deadline = born + recastDelay;
            } else if (!current.equals(hook)) {
                pause(current);
                return Action.NONE;
            } else if (now >= deadline) {
                stop(current);
                return Action.TIMEOUT;
            }
        }
        if (phase == Phase.CAST_PENDING) {
            if (current != null) {
                pause(current);
                return Action.NONE;
            }
            if (now >= deadline) {
                phase = Phase.WAIT_HOOK;
                deadline = now + 1000;
                retries = 0;
                return Action.CAST;
            }
        } else if (phase == Phase.WAIT_HOOK) {
            if (current != null) {
                hook = current;
                born = now;
                blocked = null;
                phase = Phase.OBSERVING;
            } else if (now >= deadline) {
                if (++retries > 2) {
                    stop(null);
                    return Action.TIMEOUT;
                }
                deadline = now + 1000;
                return Action.CAST;
            }
        }
        return Action.NONE;
    }
}

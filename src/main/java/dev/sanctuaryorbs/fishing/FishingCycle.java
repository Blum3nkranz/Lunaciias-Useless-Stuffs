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
        AFTER_REEL,
        CAST_PENDING,
        WAIT_HOOK,
        STOPPED
    }

    public enum Action {
        NONE,
        REEL,
        CAST,
        CANCELLED,
        TIMEOUT
    }

    private Phase phase = Phase.OBSERVING;
    private UUID hook, blocked;
    private long born, deadline, lastTick;
    private int retries;
    private boolean recovery;
    private ReelSequence sequence;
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
        sequence = null;
        recovery = false;
        phase = Phase.OBSERVING;
        hook = blocked = null;
        born = deadline = lastTick = 0;
        retries = 0;
        signals.clear();
    }

    public void pause(UUID current) {
        sequence = null;
        recovery = false;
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

    boolean hasSignals() {
        return !signals.isEmpty();
    }

    public boolean signal(UUID signal, UUID current, long now, int minimumCastAge) {
        return signal(signal, current, now, minimumCastAge, 0);
    }

    public boolean signal(
            UUID signal, UUID current, long now, int minimumCastAge, int extraDelayMs) {
        if (!acceptsSignals(current) || !signals.add(signal)) return false;
        deadline = Math.max(now + Math.max(0, extraDelayMs), born + minimumCastAge);
        recovery = false;
        phase = Phase.REEL_PENDING;
        return true;
    }

    void groundRecovery(UUID current, long now, int minimumCastAge) {
        if (signal(UUID.randomUUID(), current, now, minimumCastAge)) recovery = true;
    }

    boolean catchReel() {
        return phase == Phase.WAIT_REMOVAL && !recovery;
    }

    boolean runningPlan() {
        return sequence != null;
    }

    boolean arm(ReelPlan plan, ReelSequence.Hotbar bar) {
        if (!catchReel() || sequence != null) return false;
        sequence = ReelSequence.prepare(plan, bar);
        return sequence != null;
    }

    private Action cancel(UUID current) {
        stop(current);
        return Action.CANCELLED;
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
        if (sequence != null && !sequence.ready()) return cancel(current);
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
                if (sequence != null) {
                    if (now > deadline) return cancel(null);
                    phase = Phase.AFTER_REEL;
                    sequence.start(now);
                } else {
                    phase = Phase.CAST_PENDING;
                    deadline = born + recastDelay;
                }
            } else if (!current.equals(hook)) {
                pause(current);
                return Action.NONE;
            } else if (now >= deadline) {
                stop(current);
                return Action.TIMEOUT;
            }
        }
        if (phase == Phase.AFTER_REEL) {
            if (current != null) return cancel(current);
            return switch (sequence.advance(now)) {
                case WAIT -> Action.NONE;
                case CANCEL -> cancel(null);
                case CAST -> {
                    phase = Phase.WAIT_HOOK;
                    deadline = now + 2000;
                    yield Action.CAST;
                }
            };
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
                if (sequence != null && current.equals(hook)) return cancel(current);
                sequence = null;
                hook = current;
                born = now;
                blocked = null;
                phase = Phase.OBSERVING;
            } else if (now >= deadline) {
                // Never repeat a scripted cast or any preceding action on a late acknowledgement.
                if (sequence != null || ++retries > 2) {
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

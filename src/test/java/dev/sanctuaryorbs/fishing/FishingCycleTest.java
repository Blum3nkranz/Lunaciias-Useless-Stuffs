package dev.sanctuaryorbs.fishing;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.adventure.AdventureConfig;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FishingCycleTest {
    @Test
    void signalExtraDelayWaitsBeforeReeling() {
        var cycle = new FishingCycle();
        var hook = UUID.randomUUID();
        var sig = UUID.randomUUID();

        // Hook spawns at t = 1000ms
        assertEquals(FishingCycle.Action.NONE, cycle.tick(hook, 1000L, 0));
        // Bite arrives at t = 2000ms with minimumCastAge = 700ms and extraDelayMs = 450ms
        assertTrue(cycle.signal(sig, hook, 2000L, 700, 450));
        assertEquals(FishingCycle.Phase.REEL_PENDING, cycle.phase());

        // Still before 2450ms -> must not reel yet
        assertEquals(FishingCycle.Action.NONE, cycle.tick(hook, 2400L, 0));
        assertEquals(FishingCycle.Phase.REEL_PENDING, cycle.phase());

        // At 2450ms -> reels now
        assertEquals(FishingCycle.Action.REEL, cycle.tick(hook, 2450L, 0));
        assertEquals(FishingCycle.Phase.WAIT_REMOVAL, cycle.phase());
    }

    @Test
    void fishingConfigClampsRandomReelDelayTo0To1000() {
        var cfg = new AdventureConfig.Fishing();
        assertEquals(0, cfg.reelRandomDelayMs);

        cfg.reelRandomDelayMs = -50;
        cfg.normalize();
        assertEquals(0, cfg.reelRandomDelayMs);

        cfg.reelRandomDelayMs = 2500;
        cfg.normalize();
        assertEquals(1000, cfg.reelRandomDelayMs);

        cfg.reelRandomDelayMs = 650;
        cfg.normalize();
        assertEquals(650, cfg.reelRandomDelayMs);
    }
}

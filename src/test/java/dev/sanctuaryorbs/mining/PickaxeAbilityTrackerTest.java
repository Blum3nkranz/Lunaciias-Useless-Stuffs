package dev.sanctuaryorbs.mining;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.mining.PickaxeAbilityTracker.Mode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PickaxeAbilityTrackerTest {
    @TempDir Path dir;

    @Test
    void configDefaultsDisabledAndClampsOpacity() {
        var cfg = new PickaxeAbilityConfig();
        assertFalse(cfg.enabled);
        assertEquals(0, cfg.barColor);
        assertEquals(0.78, cfg.bgOpacity, 1e-9);

        cfg.bgOpacity = 1.5;
        cfg.normalize();
        assertEquals(1.0, cfg.bgOpacity, 1e-9);

        cfg.bgOpacity = -0.3;
        cfg.normalize();
        assertEquals(0.0, cfg.bgOpacity, 1e-9);

        cfg.bgOpacity = Double.NaN;
        cfg.normalize();
        assertEquals(0.78, cfg.bgOpacity, 1e-9);
    }

    @Test
    void legacyMiningAssistantConfigMigratesToPickaxeAbility() throws Exception {
        Path file = dir.resolve("legacy.json");
        Files.writeString(
                file,
                "{\"miningAssistant\":{\"abilityBar\":true,\"abilityBarColor\":123456}}");
        OrbConfig loaded = OrbConfig.load(file);
        assertTrue(loaded.pickaxeAbility.enabled);
        assertEquals(123456, loaded.pickaxeAbility.barColor);
        assertEquals(0.78, loaded.pickaxeAbility.bgOpacity, 1e-9);
    }

    @Test
    void parsesTablistFormatsAndIgnoresNone() {
        var obs1 =
                PickaxeAbilityTracker.parseTablist(
                        List.of("Pickaxe Ability:", " §aMining Speed Boost: §aAvailable"));
        assertNotNull(obs1);
        assertEquals("Mining Speed Boost", obs1.abilityName());
        assertTrue(obs1.ready());
        assertEquals(0L, obs1.cooldownMs());

        var obs2 =
                PickaxeAbilityTracker.parseTablist(
                        List.of("Pickaxe Ability:", " Mining Speed Boost: 1m 42s"));
        assertNotNull(obs2);
        assertEquals("Mining Speed Boost", obs2.abilityName());
        assertFalse(obs2.ready());
        assertEquals(102_000L, obs2.cooldownMs());

        var obs3 =
                PickaxeAbilityTracker.parseTablist(
                        List.of("Pickaxe Ability:", " Pickobulus: 45s"));
        assertNotNull(obs3);
        assertEquals("Pickobulus", obs3.abilityName());
        assertEquals(45_000L, obs3.cooldownMs());

        var obs4 =
                PickaxeAbilityTracker.parseTablist(
                        List.of("Pickaxe Ability:", " Vein Seeker: 12.5s"));
        assertNotNull(obs4);
        assertEquals("Vein Seeker", obs4.abilityName());
        assertEquals(12_500L, obs4.cooldownMs());

        var obs5 = PickaxeAbilityTracker.parseTablist(List.of("Pickaxe Ability: Ready"));
        assertNotNull(obs5);
        assertTrue(obs5.ready());

        var obs6 = PickaxeAbilityTracker.parseTablist(List.of("Maniac Miner: 1m 5s"));
        assertNotNull(obs6);
        assertEquals("Maniac Miner", obs6.abilityName());
        assertEquals(65_000L, obs6.cooldownMs());

        assertNull(PickaxeAbilityTracker.parseTablist(List.of("Pickaxe Ability: None")));
        assertNull(
                PickaxeAbilityTracker.parseTablist(
                        List.of("Pickaxe Ability:", " Mining Speed Boost: Locked")));
    }

    @Test
    void interpolatesSmoothlyAndRecalibratesOnlyWhenTablistValueChanges() {
        var tracker = new PickaxeAbilityTracker();
        tracker.observeTablist(List.of("Pickaxe Ability:", " Mining Speed Boost: 85s"), 1_000L);

        var s1 = tracker.displayState(1_400L);
        assertNotNull(s1);
        assertEquals(Mode.COOLDOWN, s1.mode());
        assertEquals(84_600L, s1.remainingMs());

        // Same tab value repeated at t=1300 must NOT reset the sub-second timer back to 85s.
        tracker.observeTablist(List.of("Pickaxe Ability:", " Mining Speed Boost: 85s"), 1_300L);
        var s2 = tracker.displayState(1_600L);
        assertNotNull(s2);
        assertEquals(84_400L, s2.remainingMs());

        // Tab value changes to 84s at t=2050 -> recalibrates anchor to (84000ms, 2050ms).
        tracker.observeTablist(List.of("Pickaxe Ability:", " Mining Speed Boost: 84s"), 2_050L);
        var s3 = tracker.displayState(2_350L);
        assertNotNull(s3);
        assertEquals(Mode.COOLDOWN, s3.mode());
        assertEquals(83_700L, s3.remainingMs());

        // Cooldown bar fills up (progress increases toward 1.0 as remaining decreases).
        assertTrue(s3.progress() > s1.progress());
        assertTrue(s3.progress() > 0.0 && s3.progress() < 1.0);

        // When cooldown reaches 0 naturally, transitions to READY.
        var ready = tracker.displayState(87_000L);
        assertNotNull(ready);
        assertEquals(Mode.READY, ready.mode());
        assertEquals(1.0, ready.progress(), 1e-9);
    }

    @Test
    void activeToCooldownToReadyLifecycle() {
        var tracker = new PickaxeAbilityTracker();
        List<String> lore =
                List.of(
                        "Ability: Mining Speed Boost",
                        "Grants +300% Mining Speed for 20s.",
                        "Cooldown: 120s");

        tracker.onChat("You used your Mining Speed Boost Pickaxe Ability!", lore, 0L);

        var active = tracker.displayState(5_000L);
        assertNotNull(active);
        assertEquals(Mode.ACTIVE, active.mode());
        assertEquals("Mining Speed Boost", active.abilityName());
        assertEquals(15_000L, active.remainingMs());
        assertEquals(0.75, active.progress(), 1e-9);

        // After expiry chat message, switches to COOLDOWN seamlessly.
        tracker.onChat("Your Mining Speed Boost has expired!", lore, 20_000L);
        var cd = tracker.displayState(20_000L);
        assertNotNull(cd);
        assertEquals(Mode.COOLDOWN, cd.mode());
        assertEquals(100_000L, cd.remainingMs());

        // Chat available message transitions immediately to READY.
        tracker.onChat("Mining Speed Boost is now available!", lore, 50_000L);
        var ready = tracker.displayState(50_000L);
        assertNotNull(ready);
        assertEquals(Mode.READY, ready.mode());
        assertEquals(1.0, ready.progress(), 1e-9);

        // Tablist Ready also sets READY.
        tracker.observeTablist(List.of("Pickaxe Ability:", " Pickobulus: 30s"), 60_000L);
        assertEquals(Mode.COOLDOWN, tracker.displayState(61_000L).mode());
        tracker.observeTablist(List.of("Pickaxe Ability:", " Pickobulus: Available"), 62_000L);
        assertEquals(Mode.READY, tracker.displayState(62_000L).mode());
    }

    @Test
    void parsesWrappedHypixelLoreAndRejectsUnrelatedAbilityLore() {
        List<String> drillLore =
                List.of(
                        "Spicy Goblin Omelette Module",
                        "",
                        "Ability: Mining Speed Boost RIGHT CLICK",
                        "Grants +250% ⸕ Mining Speed for",
                        "15s.",
                        "Cooldown: 86s",
                        "",
                        "RARE DRILL");
        assertEquals(
                15_000L,
                PickaxeAbilityTracker.parseDurationFromLore(drillLore, "Mining Speed Boost"));
        assertEquals(
                86_000L,
                PickaxeAbilityTracker.parseCooldownFromLore(drillLore, "Mining Speed Boost"));
        assertTrue(PickaxeAbilityTracker.hasAnyPickaxeAbilityLore(drillLore));

        List<String> dungeonBreakerLore =
                List.of(
                        "Ability: Dungeon Breaker DIG",
                        "20 blocks can be broken at a time, and re-appear after",
                        "10s. 2 charges are regenerated each second.");
        assertEquals(
                0L,
                PickaxeAbilityTracker.parseDurationFromLore(
                        dungeonBreakerLore, "Mining Speed Boost"));
        assertFalse(PickaxeAbilityTracker.hasAnyPickaxeAbilityLore(dungeonBreakerLore));

        // Switching between a 15s drill and a 20s Blue Cheese drill via lore stays exact.
        List<String> blueCheeseLore =
                List.of(
                        "Ability: Mining Speed Boost RIGHT CLICK",
                        "Grants +300% ⸕ Mining Speed for",
                        "20s.",
                        "Cooldown: 96s");
        var tracker = new PickaxeAbilityTracker();
        tracker.onChat("You used your Mining Speed Boost Pickaxe Ability!", drillLore, 0L);
        assertEquals(15_000L, tracker.displayState(0L).totalMs());
        tracker.onChat("Your Mining Speed Boost has expired!", drillLore, 15_000L);

        tracker.onChat("You used your Mining Speed Boost Pickaxe Ability!", blueCheeseLore, 200_000L);
        assertEquals(20_000L, tracker.displayState(200_000L).totalMs());
        assertEquals(96_000L, tracker.displayState(220_000L).totalMs());
    }

    @Test
    void calibratesUpwardWithoutLoreAndIgnoresEarlyAvailableDuringActiveWindow() {
        var tracker = new PickaxeAbilityTracker();
        // First cast with no lore calibrates down from 20s default to 15s.
        tracker.onChat("You used your Mining Speed Boost Pickaxe Ability!", List.of(), 0L);
        tracker.onChat("Your Mining Speed Boost has expired!", List.of(), 15_000L);

        // Next cast with no lore actually lasts 20s -> must calibrate back UP to 20s even though
        // client-side active state expired at 15s.
        tracker.onChat("You used your Mining Speed Boost Pickaxe Ability!", List.of(), 200_000L);
        assertEquals(15_000L, tracker.displayState(200_000L).totalMs());
        assertNull(tracker.active(216_000L));
        tracker.onChat("Your Mining Speed Boost has expired!", List.of(), 220_000L);

        tracker.onChat("You used your Mining Speed Boost Pickaxe Ability!", List.of(), 400_000L);
        assertEquals(20_000L, tracker.displayState(400_000L).totalMs());

        // Delayed "is now available!" 1s after cast must NOT cancel the active bar.
        tracker.onChat("Mining Speed Boost is now available!", List.of(), 401_000L);
        var stillActive = tracker.displayState(402_000L);
        assertNotNull(stillActive);
        assertEquals(Mode.ACTIVE, stillActive.mode());
        assertEquals(18_000L, stillActive.remainingMs());
    }
}

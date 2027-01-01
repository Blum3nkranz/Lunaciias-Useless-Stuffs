package dev.sanctuaryorbs.damage;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.damage.DamageMergeLogic.MergedDamageEntry;
import dev.sanctuaryorbs.damage.DamageMergeLogic.TargetCandidate;
import java.util.List;
import org.junit.jupiter.api.Test;

class DamageMergeLogicTest {
    private static TargetCandidate mob(int id, double x, double y, double z, int hurtTime) {
        return new TargetCandidate(
                id, false, hurtTime, x, y, z, x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
    }

    private static TargetCandidate player(int id, double x, double y, double z) {
        return new TargetCandidate(
                id, true, 0, x, y, z, x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
    }

    @Test
    void mergesAllDamageTypesIntoSingleEntryAndTracksPunchCurve() {
        var entry =
                new MergedDamageEntry(
                        DamageMergeLogic.entityKey(42),
                        42,
                        100_000L,
                        false,
                        false,
                        0xAAAAAA,
                        10,
                        64,
                        10,
                        1.8,
                        1000L);

        // Thunder + Fire + Crit all merge into one total
        entry.mergeHit(50_000L, false, false, 0x00AAAA, 1100L);
        entry.mergeHit(25_000L, false, false, 0xFFAA00, 1150L);
        entry.mergeHit(825_000L, true, false, 0xFFFFFF, 1250L);

        assertEquals(1_000_000L, entry.totalDamage);
        assertTrue(entry.hasCrit);
        assertFalse(entry.hasOverload);
        assertEquals(1250L, entry.lastHitTimeMs);
        assertEquals("1m", DamageNumberParser.formatNumber(entry.totalDamage, true, 1));

        // Cooldown respected (hit at 1250ms >= 1000 + 220 triggers new punch)
        assertEquals(1250L, entry.punchStartTimeMs);
        assertEquals(1.0f, entry.punchScale(1250L, true), 1e-4f);
        assertEquals(1.15f, entry.punchScale(1350L, true), 1e-3f);
        assertEquals(0.96f, entry.punchScale(1450L, true), 1e-3f);
        assertEquals(1.0f, entry.punchScale(1550L, true), 1e-4f);
        assertEquals(1.0f, entry.punchScale(1350L, false), 1e-4f);
        assertEquals(1.30f, entry.punchScale(1350L, true, 2.0f), 1e-3f);
        assertTrue(entry.punchRiseY(1360L, true, 1.0f) > 0.05);
        assertEquals(0.0, entry.punchRiseY(1360L, false, 1.0f), 1e-6);
        assertEquals(0.0, entry.punchRiseY(1550L, true, 1.0f), 1e-6);
    }

    @Test
    void followsLivingTargetThenFloatsAfterTimeoutOrDeadGrace() {
        var entry =
                new MergedDamageEntry(
                        DamageMergeLogic.entityKey(7),
                        7,
                        50_000L,
                        true,
                        false,
                        0xFFFFFF,
                        0,
                        64,
                        0,
                        1.8,
                        1000L);

        // Target moves; anchor follows smoothly
        assertFalse(entry.updateLifecycle(1500L, 2000L, true, 5.5, 65.0, -2.0, 2.0));
        assertFalse(entry.floating);
        assertEquals(5.5, entry.anchorX, 1e-6);
        assertEquals(65.0, entry.anchorY, 1e-6);
        assertEquals(-2.0, entry.anchorZ, 1e-6);
        assertEquals(2.0, entry.entityHeight, 1e-6);

        // Target dies at t=1800 -> stays anchored during 350ms grace
        assertFalse(entry.updateLifecycle(1800L, 2000L, false, 0, 0, 0, 0));
        assertFalse(entry.floating);
        assertTrue(entry.targetDetached);

        // Past 350ms dead grace -> enters floating phase
        assertFalse(entry.updateLifecycle(2200L, 2000L, false, 0, 0, 0, 0));
        assertTrue(entry.floating);
        assertEquals(0f, entry.fadeProgress(2200L), 1e-4f);
        assertEquals(1f, entry.fadeAlpha(2200L), 1e-4f);

        // Mid-float rises and fades quadratically
        assertTrue(entry.floatRiseY(2750L) > 0.3);
        assertTrue(entry.fadeAlpha(2750L) < 0.8f);
        assertTrue(entry.fadeScale(2750L) < 0.95f);

        // Expires after FLOAT_DURATION_MS
        assertTrue(entry.updateLifecycle(2200L + DamageMergeLogic.FLOAT_DURATION_MS, 2000L, false, 0, 0, 0, 0));
    }

    @Test
    void selectsMobOverPlayerCenteredOverOffsetAndHurtTimeTieBreak() {
        TargetCandidate realPlayer = player(1, 0.0, 64.0, 0.0);
        TargetCandidate farMob = mob(2, 1.5, 64.0, 0.0, 0);
        TargetCandidate centeredMob = mob(3, 0.2, 64.0, 0.1, 0);
        assertEquals(
                3,
                DamageMergeLogic.selectBestTarget(0.0, 65.0, 0.0, List.of(realPlayer, farMob, centeredMob))
                        .entityId());

        // Tie on exact distance -> prefer entity with hurtTime > 0
        TargetCandidate idleMob = mob(10, 0.0, 64.0, 0.0, 0);
        TargetCandidate hurtMob = mob(11, 0.0, 64.0, 0.0, 8);
        assertEquals(
                11,
                DamageMergeLogic.selectBestTarget(0.0, 65.0, 0.0, List.of(idleMob, hurtMob)).entityId());

        // Out of range returns null
        assertNull(DamageMergeLogic.selectBestTarget(10.0, 64.0, 10.0, List.of(idleMob)));
    }

    @Test
    void fallbackMergesKillingBlowLeftoverWithinRadius() {
        var active =
                new MergedDamageEntry(
                        DamageMergeLogic.entityKey(5),
                        5,
                        300_000L,
                        true,
                        false,
                        0xFFFFFF,
                        4.0,
                        64.0,
                        4.0,
                        1.8,
                        1000L);
        assertSame(active, DamageMergeLogic.findNearbyFallbackEntry(4.8, 65.0, 4.5, List.of(active)));
        assertNull(DamageMergeLogic.findNearbyFallbackEntry(9.0, 65.0, 9.0, List.of(active)));

        active.floating = true;
        assertNull(DamageMergeLogic.findNearbyFallbackEntry(4.0, 65.0, 4.0, List.of(active)));
    }

    @Test
    void saturatesOverflowSafely() {
        var entry =
                new MergedDamageEntry(
                        "e1", 1, DamageMergeLogic.MAX_TOTAL_DAMAGE - 10, false, false, 0xAAAAAA, 0, 0, 0, 1.0, 0);
        entry.mergeHit(1000L, false, false, 0xAAAAAA, 500L);
        assertEquals(DamageMergeLogic.MAX_TOTAL_DAMAGE, entry.totalDamage);
    }
}

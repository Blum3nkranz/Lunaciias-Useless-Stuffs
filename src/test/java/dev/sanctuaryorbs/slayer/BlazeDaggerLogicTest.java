package dev.sanctuaryorbs.slayer;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.slayer.BlazeDaggerConfig.Mode;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.ActionKind;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.DaggerFamily;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.HellionShield;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.HotbarSnapshot;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.ShieldCandidate;
import java.util.List;
import org.junit.jupiter.api.Test;

class BlazeDaggerLogicTest {

    @Test
    void identifiesAllEightDaggersAndParsesShieldTextAndLore() {
        assertEquals(DaggerFamily.TWILIGHT, DaggerFamily.fromSkyblockId("STARRED_HEARTMAW_DAGGER"));
        assertEquals(DaggerFamily.TWILIGHT, DaggerFamily.fromSkyblockId("HEARTMAW_DAGGER"));
        assertEquals(DaggerFamily.TWILIGHT, DaggerFamily.fromSkyblockId("BURSTMAW_DAGGER"));
        assertEquals(DaggerFamily.TWILIGHT, DaggerFamily.fromSkyblockId("MAWDUST_DAGGER"));

        assertEquals(DaggerFamily.FIREDUST, DaggerFamily.fromSkyblockId("STARRED_HEARTFIRE_DAGGER"));
        assertEquals(DaggerFamily.FIREDUST, DaggerFamily.fromSkyblockId("HEARTFIRE_DAGGER"));
        assertEquals(DaggerFamily.FIREDUST, DaggerFamily.fromSkyblockId("BURSTFIRE_DAGGER"));
        assertEquals(DaggerFamily.FIREDUST, DaggerFamily.fromSkyblockId("FIREDUST_DAGGER"));
        assertNull(DaggerFamily.fromSkyblockId("HYPERION"));

        assertEquals(HellionShield.ASHEN, HellionShield.parseText("§8§lASHEN"));
        assertEquals(HellionShield.AURIC, HellionShield.parseText("§e§lAURIC ♨"));
        assertEquals(HellionShield.SPIRIT, HellionShield.parseText("§f§lSPIRIT"));
        assertEquals(HellionShield.CRYSTAL, HellionShield.parseText("§b§lCRYSTAL"));
        assertNull(HellionShield.parseText("§aSpirituality")); // word boundary prevents false match

        assertEquals(
                HellionShield.CRYSTAL,
                BlazeDaggerLogic.parseAttunementFromLore(
                        DaggerFamily.TWILIGHT, List.of("§7Some stat", "§7Attuned: §bCrystal")));
        assertEquals(
                HellionShield.AURIC,
                BlazeDaggerLogic.parseAttunementFromLore(
                        DaggerFamily.FIREDUST, List.of("§7Attuned: §eAuric")));
        // Wrong family ignored
        assertNull(
                BlazeDaggerLogic.parseAttunementFromLore(
                        DaggerFamily.TWILIGHT, List.of("§7Attuned: §eAuric")));
    }

    @Test
    void selectsClosestShieldInMultiBossSplitAndConeFallback() {
        var candidates =
                List.of(
                        new ShieldCandidate(HellionShield.ASHEN, 4.0, 2.5, 0.0), // Quazii/other nearby
                        new ShieldCandidate(HellionShield.CRYSTAL, 0.2, 2.4, 0.1) // Directly above hit boss
                );
        assertEquals(
                HellionShield.CRYSTAL,
                BlazeDaggerLogic.selectShieldForEntity(0.0, 0.0, 0.0, candidates));

        var coneCandidates =
                List.of(
                        new ShieldCandidate(HellionShield.SPIRIT, 3.0, 1.5, 4.0), // off-center
                        new ShieldCandidate(HellionShield.AURIC, 0.2, 1.5, 4.5) // dead ahead
                );
        assertEquals(
                HellionShield.AURIC,
                BlazeDaggerLogic.selectFallbackInCone(0, 1.5, 0, 0, 0, 1, 6.5, coneCandidates));
    }

    @Test
    void handlesSecondToFirstFlipTimeoutRetryAndPerDaggerIndependence() {
        var tracker = new BlazeDaggerLogic.Tracker();
        var cfg = new BlazeDaggerConfig();
        cfg.enabled = true;
        cfg.mode = Mode.AUTO;
        cfg.swapDelayMs = 0;
        cfg.attuneRetryTimeoutMs = 400;

        // Start on Twilight=CRYSTAL (shields[1]), target SPIRIT (shields[0])
        var hb1 =
                new HotbarSnapshot(
                        0,
                        DaggerFamily.TWILIGHT,
                        0,
                        HellionShield.CRYSTAL,
                        1,
                        HellionShield.ASHEN);
        var d1 = tracker.decideAuto(hb1, HellionShield.SPIRIT, cfg, 1000);
        assertEquals(ActionKind.ATTUNE_ONLY, d1.kind());
        tracker.markAttuneTriggered(DaggerFamily.TWILIGHT, HellionShield.SPIRIT, 1000);

        // Bug regression: must stay SPIRIT (never flip back to CRYSTAL) while pending!
        assertEquals(
                HellionShield.SPIRIT,
                tracker.effectiveShield(DaggerFamily.TWILIGHT, HellionShield.CRYSTAL, 1100, 400));

        // While Twilight is pending, switching to Firedust must NOT be blocked!
        var dSwap = tracker.decideAuto(hb1, HellionShield.AURIC, cfg, 1100);
        assertEquals(ActionKind.SWAP_SLOT_AND_ATTUNE, dSwap.kind());
        assertEquals(1, dSwap.targetSlot());

        // No subtitle or lore update arrives -> after timeout, pending expires and retries cleanly
        var dRetry = tracker.decideAuto(hb1, HellionShield.SPIRIT, cfg, 1450);
        assertEquals(ActionKind.ATTUNE_ONLY, dRetry.kind());

        // Subtitle immediately unlocks and updates confirmed state
        tracker.markAttuneTriggered(DaggerFamily.TWILIGHT, HellionShield.SPIRIT, 1450);
        tracker.onSubtitleConfirmed(HellionShield.SPIRIT, 1520);
        assertFalse(tracker.isPendingOn(DaggerFamily.TWILIGHT, 1520, 400));
        assertEquals(
                HellionShield.SPIRIT,
                tracker.effectiveShield(DaggerFamily.TWILIGHT, null, 1530, 400));
    }

    @Test
    void autoModeRespectsZeroAndPositiveSwapDelay() {
        var tracker = new BlazeDaggerLogic.Tracker();
        var cfg = new BlazeDaggerConfig();
        cfg.enabled = true;
        cfg.mode = Mode.AUTO;
        cfg.swapDelayMs = 80;

        var hb =
                new HotbarSnapshot(
                        0,
                        DaggerFamily.TWILIGHT,
                        0,
                        HellionShield.SPIRIT,
                        2,
                        HellionShield.ASHEN);
        // Holding non-dagger returns NONE
        var hbSword =
                new HotbarSnapshot(3, null, 0, HellionShield.SPIRIT, 2, HellionShield.ASHEN);
        assertEquals(ActionKind.NONE, tracker.decideAuto(hbSword, HellionShield.AURIC, cfg, 1000).kind());

        // Positive swapDelay splits swap then attune
        var step1 = tracker.decideAuto(hb, HellionShield.AURIC, cfg, 1000);
        assertEquals(ActionKind.SWAP_SLOT_ONLY, step1.kind());
        assertEquals(2, step1.targetSlot());
        tracker.markHotbarSwapped(1000);

        var hbSwapped =
                new HotbarSnapshot(
                        2,
                        DaggerFamily.FIREDUST,
                        0,
                        HellionShield.SPIRIT,
                        2,
                        HellionShield.ASHEN);
        assertEquals(
                ActionKind.NONE,
                tracker.decideAuto(hbSwapped, HellionShield.AURIC, cfg, 1050).kind());
        assertEquals(
                ActionKind.ATTUNE_ONLY,
                tracker.decideAuto(hbSwapped, HellionShield.AURIC, cfg, 1090).kind());

        // Zero swapDelay combines into same-tick swap + attune
        cfg.swapDelayMs = 0;
        var instant = tracker.decideAuto(hb, HellionShield.AURIC, cfg, 2000);
        assertEquals(ActionKind.SWAP_SLOT_AND_ATTUNE, instant.kind());
        assertEquals(2, instant.targetSlot());
    }

    @Test
    void semiManualModeHandlesAllFourCombinations() {
        var tracker = new BlazeDaggerLogic.Tracker();
        var cfg = new BlazeDaggerConfig();
        cfg.enabled = true;
        cfg.mode = Mode.SEMI_MANUAL;

        var hb =
                new HotbarSnapshot(
                        0,
                        DaggerFamily.TWILIGHT,
                        0,
                        HellionShield.SPIRIT,
                        1,
                        HellionShield.ASHEN);

        // Wrong dagger, target dagger already matched -> swap only (cancel right-click)
        var d1 = tracker.decideSemiManual(hb, HellionShield.ASHEN, cfg, 1000);
        assertEquals(ActionKind.SWAP_SLOT_ONLY, d1.kind());
        assertEquals(1, d1.targetSlot());

        // Wrong dagger, target dagger wrong attunement -> swap AND allow right-click
        var d2 = tracker.decideSemiManual(hb, HellionShield.AURIC, cfg, 1000);
        assertEquals(ActionKind.SWAP_SLOT_AND_ATTUNE, d2.kind());
        assertEquals(1, d2.targetSlot());

        // Right dagger, wrong attunement -> allow right-click
        var d3 = tracker.decideSemiManual(hb, HellionShield.CRYSTAL, cfg, 1000);
        assertEquals(ActionKind.ATTUNE_ONLY, d3.kind());

        // Right dagger, right attunement -> allow vanilla behavior (preventWrongFlip removed)
        var d4 = tracker.decideSemiManual(hb, HellionShield.SPIRIT, cfg, 1000);
        assertEquals(ActionKind.NONE, d4.kind());
    }

    @Test
    void normalizesConfigFieldsSafely() {
        var cfg = new BlazeDaggerConfig();
        assertFalse(cfg.enabled);
        assertEquals(Mode.AUTO, cfg.mode);
        assertTrue(cfg.predictLastHit);
        assertTrue(cfg.preAttuneDowntime);
        assertTrue(cfg.postKillReset);
        assertTrue(cfg.showHud);

        cfg.mode = null;
        cfg.swapDelayMs = -50;
        cfg.attuneRetryTimeoutMs = 9999;
        cfg.targetRange = Double.NaN;
        cfg.predictDelayMs = 999;
        cfg.predictRollbackMs = 50;
        cfg.hudOffsetY = -500;
        cfg.normalize();

        assertEquals(Mode.AUTO, cfg.mode);
        assertEquals(0, cfg.swapDelayMs);
        assertEquals(1000, cfg.attuneRetryTimeoutMs);
        assertEquals(6.5, cfg.targetRange, 0.001);
        assertEquals(150, cfg.predictDelayMs);
        assertEquals(200, cfg.predictRollbackMs);
        assertEquals(-160, cfg.hudOffsetY);
    }

    @Test
    void parsesHitsRemainingIgnoringTimerAndRotatesFullCycle() {
        var r1 = BlazeDaggerLogic.parseShieldReading("§f§lSPIRIT §c♨1 §e04:05");
        assertNotNull(r1);
        assertEquals(HellionShield.SPIRIT, r1.shield());
        assertEquals(1, r1.hitsLeft());

        var r2 = BlazeDaggerLogic.parseShieldReading("§e§lAURIC §a♨8 §e04:04");
        assertNotNull(r2);
        assertEquals(HellionShield.AURIC, r2.shield());
        assertEquals(8, r2.hitsLeft());

        var r3 = BlazeDaggerLogic.parseShieldReading("§8§lASHEN §e04:00");
        assertNotNull(r3);
        assertEquals(HellionShield.ASHEN, r3.shield());
        assertEquals(-1, r3.hitsLeft());

        assertEquals(HellionShield.SPIRIT, HellionShield.ASHEN.nextInCycle());
        assertEquals(HellionShield.AURIC, HellionShield.SPIRIT.nextInCycle());
        assertEquals(HellionShield.CRYSTAL, HellionShield.AURIC.nextInCycle());
        assertEquals(HellionShield.ASHEN, HellionShield.CRYSTAL.nextInCycle());
    }

    @Test
    void predictsLastHitThenConfirmsOrRollsBackOnWhiff() {
        var tracker = new BlazeDaggerLogic.Tracker();
        var cfg = new BlazeDaggerConfig();
        cfg.enabled = true;
        cfg.predictLastHit = true;
        cfg.predictDelayMs = 50;
        cfg.predictRollbackMs = 350;

        var hb =
                new HotbarSnapshot(
                        0,
                        DaggerFamily.TWILIGHT,
                        0,
                        HellionShield.SPIRIT,
                        1,
                        HellionShield.ASHEN);

        // Must NOT arm on demon minion or hitsLeft > 1
        assertFalse(
                tracker.armLastHitPrediction(
                        new ShieldCandidate(HellionShield.SPIRIT, 1, true, 0, 2, 0),
                        hb,
                        cfg,
                        1000));
        assertFalse(
                tracker.armLastHitPrediction(
                        new ShieldCandidate(HellionShield.SPIRIT, 2, false, 0, 2, 0),
                        hb,
                        cfg,
                        1000));

        // Arm on main boss with hitsLeft == 1
        var bossOne = new ShieldCandidate(HellionShield.SPIRIT, 1, false, 0, 2, 0);
        assertTrue(tracker.armLastHitPrediction(bossOne, hb, cfg, 1000));
        // Inside delay window -> still returns SPIRIT
        assertEquals(HellionShield.SPIRIT, tracker.resolveTargetShield(bossOne, 1020));
        assertFalse(tracker.isPredictionFiring(1020));
        // After delay -> fires AURIC
        assertEquals(HellionShield.AURIC, tracker.resolveTargetShield(bossOne, 1060));
        assertTrue(tracker.isPredictionFiring(1060));
        // Confirm when ArmorStand actually flips to AURIC
        var bossAuric = new ShieldCandidate(HellionShield.AURIC, 8, false, 0, 2, 0);
        assertEquals(HellionShield.AURIC, tracker.resolveTargetShield(bossAuric, 1180));
        assertNull(tracker.predictedNextShield());

        // Whiff rollback test
        var hbAuric =
                new HotbarSnapshot(
                        1,
                        DaggerFamily.FIREDUST,
                        0,
                        HellionShield.SPIRIT,
                        1,
                        HellionShield.AURIC);
        var auricOne = new ShieldCandidate(HellionShield.AURIC, 1, false, 0, 2, 0);
        assertTrue(tracker.armLastHitPrediction(auricOne, hbAuric, cfg, 2000));
        assertEquals(HellionShield.CRYSTAL, tracker.resolveTargetShield(auricOne, 2100));
        // Timeout expires while boss is still AURIC -> rolls back to AURIC
        assertEquals(HellionShield.AURIC, tracker.resolveTargetShield(auricOne, 2450));
        assertNull(tracker.predictedNextShield());
    }

    @Test
    void remembersBossShieldAcrossDemonsplitAndPreAttunesReform() {
        var tracker = new BlazeDaggerLogic.Tracker();
        var cfg = new BlazeDaggerConfig();
        cfg.enabled = true;
        cfg.preAttuneDowntime = true;

        // Main boss had AURIC before split
        tracker.observeScene(true, HellionShield.AURIC, false, 1000);
        assertEquals(HellionShield.AURIC, tracker.rememberedBossShield());

        // Demonsplit active (boss hidden, demons present)
        tracker.observeScene(false, null, true, 2000);
        assertTrue(tracker.isInDemonSplit());

        // Second demon dies -> boss reforming soon
        tracker.observeScene(false, null, false, 6000);
        assertFalse(tracker.isInDemonSplit());
        assertEquals(HellionShield.AURIC, tracker.activeReformPreAttune(6500));

        // Firedust currently on ASHEN -> pre-attune flips it back to AURIC
        var hb =
                new HotbarSnapshot(
                        1,
                        DaggerFamily.FIREDUST,
                        0,
                        HellionShield.SPIRIT,
                        1,
                        HellionShield.ASHEN);
        assertEquals(
                ActionKind.ATTUNE_ONLY,
                tracker.decidePreAttune(hb, HellionShield.AURIC, cfg, 6500).kind());

        // Already on AURIC -> no-op
        var hbReady =
                new HotbarSnapshot(
                        1,
                        DaggerFamily.FIREDUST,
                        0,
                        HellionShield.SPIRIT,
                        1,
                        HellionShield.AURIC);
        assertEquals(
                ActionKind.NONE,
                tracker.decidePreAttune(hbReady, HellionShield.AURIC, cfg, 6600).kind());

        // Downtime demon selector ignores main boss candidates and respects maxRange
        var list =
                List.of(
                        new ShieldCandidate(HellionShield.CRYSTAL, 8, false, 1, 2, 0),
                        new ShieldCandidate(HellionShield.ASHEN, 8, true, 9, 2, 0),
                        new ShieldCandidate(HellionShield.SPIRIT, 8, true, 20, 2, 0));
        assertEquals(
                HellionShield.ASHEN,
                BlazeDaggerLogic.selectDowntimeDemonShield(0, 2, 0, list, 16.0));
    }

    @Test
    void runsPostKillResetSequenceAndRestoresOriginalSlot() {
        assertTrue(BlazeDaggerLogic.isSlayerBossSlainMessage("  §r§e§lSLAYER BOSS SLAIN!"));
        assertTrue(BlazeDaggerLogic.isSlayerBossSlainMessage("§6§lSLAYER QUEST COMPLETE!"));
        assertFalse(BlazeDaggerLogic.isSlayerBossSlainMessage("You killed a zombie."));

        var tracker = new BlazeDaggerLogic.Tracker();
        var cfg = new BlazeDaggerConfig();
        cfg.enabled = true;
        cfg.postKillReset = true;
        cfg.swapDelayMs = 40;

        tracker.startPostKillReset(4, true, 1000);
        // Too early (150ms post-kill delay)
        var hbBothWrong =
                new HotbarSnapshot(
                        4,
                        null,
                        0,
                        HellionShield.CRYSTAL,
                        1,
                        HellionShield.AURIC);
        assertEquals(ActionKind.NONE, tracker.decidePostKillReset(hbBothWrong, cfg, 1050).kind());

        // Step 1: swap to Firedust (slot 1)
        var s1 = tracker.decidePostKillReset(hbBothWrong, cfg, 1200);
        assertEquals(ActionKind.SWAP_SLOT_ONLY, s1.kind());
        assertEquals(1, s1.targetSlot());
        tracker.markHotbarSwapped(1200);

        // Step 2: flip Firedust AURIC -> ASHEN
        var hbOnFd =
                new HotbarSnapshot(
                        1,
                        DaggerFamily.FIREDUST,
                        0,
                        HellionShield.CRYSTAL,
                        1,
                        HellionShield.AURIC);
        var s2 = tracker.decidePostKillReset(hbOnFd, cfg, 1300);
        assertEquals(ActionKind.ATTUNE_ONLY, s2.kind());
        assertEquals(HellionShield.ASHEN, s2.targetShield());
        tracker.markAttuneTriggered(DaggerFamily.FIREDUST, HellionShield.ASHEN, 1300);
        tracker.markHotbarSwapped(1300);

        // Step 3: swap to Twilight (slot 0)
        var hbFdDone =
                new HotbarSnapshot(
                        1,
                        DaggerFamily.FIREDUST,
                        0,
                        HellionShield.CRYSTAL,
                        1,
                        HellionShield.ASHEN);
        var s3 = tracker.decidePostKillReset(hbFdDone, cfg, 1400);
        assertEquals(ActionKind.SWAP_SLOT_ONLY, s3.kind());
        assertEquals(0, s3.targetSlot());
        tracker.markHotbarSwapped(1400);

        // Step 4: flip Twilight CRYSTAL -> SPIRIT
        var hbOnTw =
                new HotbarSnapshot(
                        0,
                        DaggerFamily.TWILIGHT,
                        0,
                        HellionShield.CRYSTAL,
                        1,
                        HellionShield.ASHEN);
        var s4 = tracker.decidePostKillReset(hbOnTw, cfg, 1500);
        assertEquals(ActionKind.ATTUNE_ONLY, s4.kind());
        assertEquals(HellionShield.SPIRIT, s4.targetShield());
        tracker.markAttuneTriggered(DaggerFamily.TWILIGHT, HellionShield.SPIRIT, 1500);
        tracker.markHotbarSwapped(1500);

        // Step 5: both confirmed -> restores original slot 4 and clears reset flag
        var hbAllDone =
                new HotbarSnapshot(
                        0,
                        DaggerFamily.TWILIGHT,
                        0,
                        HellionShield.SPIRIT,
                        1,
                        HellionShield.ASHEN);
        var s5 = tracker.decidePostKillReset(hbAllDone, cfg, 1600);
        assertEquals(ActionKind.SWAP_SLOT_ONLY, s5.kind());
        assertEquals(4, s5.targetSlot());
        assertFalse(tracker.isPostKillResetActive(1600));
    }
}

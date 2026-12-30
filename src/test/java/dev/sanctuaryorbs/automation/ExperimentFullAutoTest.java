package dev.sanctuaryorbs.automation;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.automation.ExperimentFullAuto.*;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

class ExperimentFullAutoTest {
    private static SlotInfo slot(int i, String name, String... lore) {
        return new SlotInfo(i, name, List.of(lore));
    }

    @Test
    void titleClassificationMatchesAllExperimentationMenus() {
        assertEquals(MenuKind.TABLE_MAIN, classifyTitle("Experimentation Table"));
        assertEquals(MenuKind.CHRONOMATRON_STAKES, classifyTitle("§dChronomatron ➜ Stakes"));
        assertEquals(MenuKind.ULTRASEQUENCER_STAKES, classifyTitle("Ultrasequencer ➜ Stakes"));
        assertEquals(MenuKind.SUPERPAIRS_STAKES, classifyTitle("Superpairs ➜ Stakes"));
        assertEquals(MenuKind.EXPERIMENT_OVER, classifyTitle("Experiment Over"));
        assertEquals(MenuKind.SUPERPAIRS_REWARDS, classifyTitle("Superpairs Rewards"));
        assertEquals(MenuKind.BOTTLES_OF_ENCHANTING, classifyTitle("Bottles of Enchanting"));
        assertEquals(MenuKind.ACTIVE_GAME, classifyTitle("Superpairs (Metaphysical)"));
        assertEquals(MenuKind.ACTIVE_GAME, classifyTitle("Chronomatron (High)"));
        assertEquals(MenuKind.ACTIVE_GAME, classifyTitle("Ultrasequencer (Supreme)"));
        assertEquals(MenuKind.OTHER, classifyTitle("SkyBlock Menu"));
    }

    @Test
    void fullRoundFlowChoosesTiersClaimsAndRenewsUntilCapped() {
        var cfg = new ExperimentConfig();
        cfg.fullAuto = true;
        cfg.chronomatronTier = ExperimentConfig.ChronomatronTier.GRAND;
        cfg.ultrasequencerTier = ExperimentConfig.UltrasequencerTier.SUPREME;
        cfg.superpairsTier = ExperimentConfig.SuperpairsTier.TRANSCENDENT;
        cfg.maxRenewals = 0;

        var fa = new ExperimentFullAuto();
        fa.resetForTest(0);

        // 1. Main table with both add-ons playable -> Chronomatron first
        var tableBoth =
                List.of(
                        slot(29, "Chronomatron", "Add-on Experiment", "Click to play!"),
                        slot(33, "Ultrasequencer", "Add-on Experiment", "Click to play!"),
                        slot(22, "Superpairs", "Play add-ons first!"),
                        slot(41, "Experience Bottles", "Click to view!"));
        var d = fa.decide(MenuKind.TABLE_MAIN, tableBoth, 250, cfg, 200);
        assertEquals(Action.CLICK, d.action());
        assertEquals(29, d.slot());

        // 2. Chronomatron Stakes selects configured GRAND tier
        var chronoStakes =
                List.of(
                        slot(20, "High Experiment", "Click to play!"),
                        slot(21, "Grand Experiment", "Click to play!"),
                        slot(24, "Metaphysical Experiment", "Click to play!"));
        d = fa.decide(MenuKind.CHRONOMATRON_STAKES, chronoStakes, 250, cfg, 400);
        assertEquals(Action.CLICK, d.action());
        assertEquals(21, d.slot());

        // 3. Experiment Over clicks Claim, NEVER Decline
        var expOver =
                List.of(
                        slot(11, "Chronomatron", "Rewards:", "Click to claim rewards!"),
                        slot(15, "Decline", "Click to decline rewards!"));
        d = fa.decide(MenuKind.EXPERIMENT_OVER, expOver, 250, cfg, 600);
        assertEquals(Action.CLICK, d.action());
        assertEquals(11, d.slot());

        // 4. Main table after Chronomatron -> Ultrasequencer
        var tableUltra =
                List.of(
                        slot(29, "Chronomatron", "Completed today!"),
                        slot(33, "Ultrasequencer", "Click to play!"),
                        slot(22, "Superpairs", "Play add-ons first!"),
                        slot(41, "Experience Bottles", "Click to view!"));
        d = fa.decide(MenuKind.TABLE_MAIN, tableUltra, 250, cfg, 800);
        assertEquals(Action.CLICK, d.action());
        assertEquals(33, d.slot());

        // 5. Ultrasequencer Stakes selects configured SUPREME tier
        var ultraStakes =
                List.of(
                        slot(21, "Supreme Experiment", "Click to play!"),
                        slot(22, "Transcendent Experiment", "Click to play!"),
                        slot(23, "Metaphysical Experiment", "Click to play!"));
        d = fa.decide(MenuKind.ULTRASEQUENCER_STAKES, ultraStakes, 250, cfg, 1000);
        assertEquals(Action.CLICK, d.action());
        assertEquals(21, d.slot());

        // 6. Main table with only Superpairs left & enough XP (250 >= 200)
        var tableSp =
                List.of(
                        slot(29, "Chronomatron", "Completed today!"),
                        slot(33, "Ultrasequencer", "Completed today!"),
                        slot(22, "Superpairs", "Click to play!"),
                        slot(41, "Experience Bottles", "Click to view!"));
        d = fa.decide(MenuKind.TABLE_MAIN, tableSp, 250, cfg, 1200);
        assertEquals(Action.CLICK, d.action());
        assertEquals(22, d.slot());

        // 7. Superpairs Stakes selects configured TRANSCENDENT tier
        var spStakes =
                List.of(
                        slot(
                                21,
                                "Beginner Experiment",
                                "Starting cost: 25 XP Levels",
                                "Click to play!"),
                        slot(
                                22,
                                "High Experiment",
                                "Starting cost: 50 XP Levels",
                                "Click to play!"),
                        slot(
                                23,
                                "Grand Experiment",
                                "Starting cost: 75 XP Levels",
                                "Click to play!"),
                        slot(
                                30,
                                "Supreme Experiment",
                                "Starting cost: 100 XP Levels",
                                "Click to play!"),
                        slot(
                                31,
                                "Transcendent Experiment",
                                "Starting cost: 200 XP Levels",
                                "Click to play!"),
                        slot(
                                32,
                                "Metaphysical Experiment",
                                "Starting cost: 350 XP Levels",
                                "Click to play!"));
        d = fa.decide(MenuKind.SUPERPAIRS_STAKES, spStakes, 250, cfg, 1400);
        assertEquals(Action.CLICK, d.action());
        assertEquals(31, d.slot());

        // 8. Superpairs Rewards claims
        var spRewards =
                List.of(slot(13, "Superpairs", "Experiment over", "Click to claim rewards!"));
        d = fa.decide(MenuKind.SUPERPAIRS_REWARDS, spRewards, 250, cfg, 1600);
        assertEquals(Action.CLICK, d.action());
        assertEquals(13, d.slot());

        // 9. Renew Experiments (1/3 renewed, sufficient XP & Bits) -> clicks Renew
        var tableRenew =
                List.of(
                        slot(
                                22,
                                "Renew Experiments",
                                "Purchase 1 additional charge for",
                                "the Experimentation Table.",
                                "You've renewed 1/3 charges today!",
                                "Costs",
                                "100 XP Levels",
                                "Your XP: 121",
                                "300 Bits",
                                "Click to purchase!"),
                        slot(41, "Experience Bottles", "Click to view!"));
        d = fa.decide(MenuKind.TABLE_MAIN, tableRenew, 121, cfg, 1800);
        assertEquals(Action.CLICK, d.action());
        assertEquals(22, d.slot());

        // 10. Renew Experiments with Bits missing -> stops
        var tableNoBits =
                List.of(
                        slot(
                                22,
                                "Renew Experiments",
                                "You've renewed 2/3 charges today!",
                                "Not enough Bits!"));
        d = fa.decide(MenuKind.TABLE_MAIN, tableNoBits, 350, cfg, 2000);
        assertEquals(Action.STOP, d.action());
        assertEquals("experiments.full_auto.no_bits", d.reason());

        // 11. Renew Experiments at 3/3 daily cap -> stops
        var tableMaxed =
                List.of(slot(22, "Renew Experiments", "You've renewed 3/3 charges today!"));
        d = fa.decide(MenuKind.TABLE_MAIN, tableMaxed, 350, cfg, 2200);
        assertEquals(Action.STOP, d.action());
        assertEquals("experiments.full_auto.renew_limit", d.reason());
    }

    @Test
    void smartBottleSelectionPrefersGrandForSmallGapTitanicForLargeAndNeverColossalOrBazaar() {
        var ownedNormal =
                slot(
                        11,
                        "Experience Bottle",
                        "Your Exp Level: 348",
                        "Level When Applied: 350",
                        "Cost",
                        "Experience Bottle ✔");
        var ownedGrandSmall =
                slot(
                        12,
                        "Grand Experience Bottle",
                        "Your Exp Level: 310",
                        "Level When Applied: 340",
                        "Cost",
                        "Grand Experience Bottle ✔");
        var ownedTitanic =
                slot(
                        14,
                        "Titanic Experience Bottle",
                        "Your Exp Level: 310",
                        "Level When Applied: 500",
                        "Cost",
                        "Titanic Experience Bottle ✔");
        var ownedColossal =
                slot(
                        15,
                        "Colossal Experience Bottle",
                        "Your Exp Level: 0",
                        "Level When Applied: 600",
                        "Cost",
                        "Colossal Experience Bottle ✔");

        // Small gap (310 -> 350, 1 Grand gives +30 so 2 Grands cover gap of 40) -> Grand
        assertEquals(
                12, selectBottle(List.of(ownedGrandSmall, ownedTitanic, ownedColossal), 310, 350));

        // Tiny gap covered by Normal (348 -> 350) -> Normal
        assertEquals(
                11,
                selectBottle(
                        List.of(ownedNormal, ownedGrandSmall, ownedTitanic, ownedColossal),
                        348,
                        350));

        // Large gap (50 -> 350, Grand gives +30 so far more than 2 Grands needed) -> Titanic
        var grandFrom50 =
                slot(
                        12,
                        "Grand Experience Bottle",
                        "Your Exp Level: 50",
                        "Level When Applied: 80",
                        "Cost",
                        "Grand Experience Bottle ✔");
        assertEquals(14, selectBottle(List.of(grandFrom50, ownedTitanic, ownedColossal), 50, 350));

        // Large gap with no Titanic owned -> falls back to Grand, NEVER Colossal
        assertEquals(12, selectBottle(List.of(grandFrom50, ownedColossal), 50, 350));

        // Only Colossal owned -> -1 (stops instead of using Colossal)
        assertEquals(-1, selectBottle(List.of(ownedColossal), 50, 350));

        // Bazaar-only Grand & Titanic -> -1 (stops instead of buying)
        var bazaarGrand =
                slot(
                        12,
                        "Grand Experience Bottle",
                        "Cost",
                        "Grand Experience Bottle ✖",
                        "You are missing some of the cost,",
                        "Click to buy now!");
        var bazaarTitanic =
                slot(
                        14,
                        "Titanic Experience Bottle",
                        "Cost",
                        "Titanic Experience Bottle ✖",
                        "Click to buy now!");
        assertEquals(-1, selectBottle(List.of(bazaarGrand, bazaarTitanic, ownedColossal), 50, 350));
    }

    @Test
    void lowXpRedirectsToBottlesAndStopsWhenNoBottlesOrRefillDisabled() {
        var cfg = new ExperimentConfig();
        cfg.fullAuto = true;
        cfg.refillXp = true;
        cfg.superpairsTier = ExperimentConfig.SuperpairsTier.METAPHYSICAL;

        var fa = new ExperimentFullAuto();
        fa.resetForTest(0);

        var tableSp =
                List.of(
                        slot(22, "Superpairs", "Click to play!"),
                        slot(41, "Experience Bottles", "Click to view!"));
        var d = fa.decide(MenuKind.TABLE_MAIN, tableSp, 100, cfg, 100);
        assertEquals(Action.CLICK, d.action());
        assertEquals(41, d.slot());
        assertEquals(350, fa.targetXpLevel());

        // Inside Bottles menu with no owned bottles: buys from Bazaar when allowed, stops when
        // disabled
        var emptyBottles =
                List.of(
                        slot(
                                12,
                                "Grand Experience Bottle",
                                "Cost",
                                "Grand Experience Bottle ✖",
                                "Click to buy now!"),
                        slot(
                                15,
                                "Colossal Experience Bottle",
                                "Cost",
                                "Colossal Experience Bottle ✔"),
                        slot(30, "Go Back"));
        d = fa.decide(MenuKind.BOTTLES_OF_ENCHANTING, emptyBottles, 100, cfg, 400);
        assertEquals(Action.CLICK, d.action());
        assertEquals(12, d.slot());
        assertEquals("experiments.full_auto.buying_xp", d.reason());

        cfg.buyFromBazaar = false;
        d = fa.decide(MenuKind.BOTTLES_OF_ENCHANTING, emptyBottles, 100, cfg, 450);
        assertEquals(Action.WAIT, d.action());
        d = fa.decide(MenuKind.BOTTLES_OF_ENCHANTING, emptyBottles, 100, cfg, 2000);
        assertEquals(Action.STOP, d.action());
        assertEquals("experiments.full_auto.no_bottles", d.reason());
        cfg.buyFromBazaar = true;

        // Once XP reaches target -> Go Back
        d = fa.decide(MenuKind.BOTTLES_OF_ENCHANTING, emptyBottles, 355, cfg, 600);
        assertEquals(Action.CLICK, d.action());
        assertEquals(30, d.slot());
        assertEquals(0, fa.targetXpLevel());

        // With refillXp = false -> stops immediately on low XP
        cfg.refillXp = false;
        d = fa.decide(MenuKind.TABLE_MAIN, tableSp, 100, cfg, 800);
        assertEquals(Action.STOP, d.action());
        assertEquals("experiments.full_auto.low_xp", d.reason());
    }

    @Test
    void configDefaultsAndNormalizationClampNewFullAutoFields() {
        var cfg = new ExperimentConfig();
        assertFalse(cfg.fullAuto);
        assertTrue(cfg.refillXp);
        assertEquals(0, cfg.maxRenewals);
        assertEquals(ExperimentConfig.ChronomatronTier.METAPHYSICAL, cfg.chronomatronTier);
        assertEquals(ExperimentConfig.UltrasequencerTier.METAPHYSICAL, cfg.ultrasequencerTier);
        assertEquals(ExperimentConfig.SuperpairsTier.METAPHYSICAL, cfg.superpairsTier);

        cfg.menuDelay = 9999;
        cfg.maxRenewals = 9;
        cfg.chronomatronTier = null;
        cfg.ultrasequencerTier = null;
        cfg.superpairsTier = null;
        cfg.normalize();
        assertEquals(2000, cfg.menuDelay);
        assertEquals(3, cfg.maxRenewals);
        assertEquals(ExperimentConfig.ChronomatronTier.METAPHYSICAL, cfg.chronomatronTier);
        assertEquals(ExperimentConfig.UltrasequencerTier.METAPHYSICAL, cfg.ultrasequencerTier);
        assertEquals(ExperimentConfig.SuperpairsTier.METAPHYSICAL, cfg.superpairsTier);
    }

    @Test
    void fullAutoButtonDisabledInsideStorageOrNonExperimentScreens() {
        assertFalse(AutoExperiments.allowsFullAutoButton(true, true, true, "Experimentation Table"));
        assertFalse(AutoExperiments.allowsFullAutoButton(true, true, false, "Storage"));
        assertFalse(AutoExperiments.allowsFullAutoButton(true, true, false, "Ender Chest (1/9)"));
        assertFalse(AutoExperiments.allowsFullAutoButton(true, false, false, "Experimentation Table"));
        assertTrue(AutoExperiments.allowsFullAutoButton(true, true, false, "Experimentation Table"));
    }

    @Test
    void classifyTitleAcceptsExperimentOverAndRewardsVariants() {
        assertEquals(MenuKind.EXPERIMENT_OVER, classifyTitle("Experiment Over"));
        assertEquals(MenuKind.EXPERIMENT_OVER, classifyTitle("§cExperiment Over!"));
        assertEquals(MenuKind.EXPERIMENT_OVER, classifyTitle("Chronomatron Over"));
        assertEquals(MenuKind.EXPERIMENT_OVER, classifyTitle("Ultrasequencer Over"));
        assertEquals(MenuKind.EXPERIMENT_OVER, classifyTitle("Superpairs Over"));
        assertEquals(MenuKind.SUPERPAIRS_REWARDS, classifyTitle("Superpairs Rewards"));
        assertEquals(MenuKind.SUPERPAIRS_REWARDS, classifyTitle("Superpairs Rewards!"));
    }

    @Test
    void decideClaimMatchesClaimCollectAndSummarySlotsWhileExcludingDeclineCloseBack() {
        var cfg = new ExperimentConfig();
        cfg.fullAuto = true;
        var fa = new ExperimentFullAuto();
        fa.resetForTest(0);

        // Pass 1: "Click to collect!"
        var collectSlots =
                List.of(
                        slot(11, "Decline", "Click to claim!"),
                        slot(12, "Close", "Click to collect!"),
                        slot(13, "Go Back", "Click to claim!"),
                        slot(14, "Reward Chest", "Click to collect!"));
        var d = fa.decide(MenuKind.EXPERIMENT_OVER, collectSlots, 200, cfg, 100);
        assertEquals(Action.CLICK, d.action());
        assertEquals(14, d.slot());

        // Pass 2: name contains "claim" + lore contains "click"
        var claimNameSlots =
                List.of(
                        slot(11, "Decline", "Click to decline"),
                        slot(13, "Claim Rewards", "Click to receive your rewards"));
        d = fa.decide(MenuKind.EXPERIMENT_OVER, claimNameSlots, 200, cfg, 100);
        assertEquals(Action.CLICK, d.action());
        assertEquals(13, d.slot());

        // Pass 3: Hypixel reward summary slot after 300ms
        var summarySlots =
                List.of(
                        slot(
                                13,
                                "Chronomatron",
                                "Rewards:",
                                "+54,000 Enchanting Exp",
                                "+3 Superpairs clicks",
                                "Click to close!"),
                        slot(15, "Close", "Click to close!"));
        d = fa.decide(MenuKind.EXPERIMENT_OVER, summarySlots, 200, cfg, 100);
        assertEquals(Action.WAIT, d.action());
        d = fa.decide(MenuKind.EXPERIMENT_OVER, summarySlots, 200, cfg, 350);
        assertEquals(Action.CLICK, d.action());
        assertEquals(13, d.slot());
    }

    @Test
    void closingActiveGameWaitsForClaimScreenInsteadOfManualPause() {
        var cfg = new ExperimentConfig();
        cfg.fullAuto = true;
        var fa = new ExperimentFullAuto();
        fa.resetForTest(0);

        // Case A: Server closes ACTIVE_GAME directly to null screen
        fa.setLastMenuForTest(MenuKind.ACTIVE_GAME, 7, 100);
        assertFalse(fa.handleNoScreen(200, 350));
        assertTrue(fa.running());
        assertEquals("experiments.full_auto.claiming", fa.statusKey());

        // Claim screen arrives within 2.5s window and clicks Claim
        var overSlots =
                List.of(
                        slot(13, "Claim Rewards", "Click to claim!"),
                        slot(15, "Decline", "Click to decline!"));
        var d = fa.decide(MenuKind.EXPERIMENT_OVER, overSlots, 200, cfg, 800);
        assertEquals(Action.CLICK, d.action());
        assertEquals(13, d.slot());

        // Case B: expectClaimScreen waits up to 2500ms before transitioning to reopen
        fa.resetForTest(0);
        fa.expectClaimScreen(100, 350);
        assertFalse(fa.handleNoScreen(2000, 350));
        assertTrue(fa.running());
        assertFalse(fa.handleNoScreen(2600, 350));
        assertTrue(fa.running());
        assertTrue(fa.handleNoScreen(2650, 350));
    }

    @Test
    void bazaarPurchasesRespectGapRuleAndNeverBuyColossalOrUnaffordable() {
        var cfg = new ExperimentConfig();
        assertTrue(cfg.buyFromBazaar);

        var ownedGrand310 =
                slot(
                        12,
                        "Grand Experience Bottle",
                        "Your Exp Level: 310",
                        "Level When Applied: 340",
                        "Cost",
                        "Grand Experience Bottle ✔");
        var ownedTitanic310 =
                slot(
                        14,
                        "Titanic Experience Bottle",
                        "Your Exp Level: 310",
                        "Level When Applied: 500",
                        "Cost",
                        "Titanic Experience Bottle ✔");
        var bzGrand310 =
                slot(
                        12,
                        "Grand Experience Bottle",
                        "Your Exp Level: 310",
                        "Level When Applied: 340",
                        "Grand Experience Bottle ✖",
                        "You are missing some of the cost,",
                        "Click to buy now!");
        var bzTitanic50 =
                slot(
                        14,
                        "Titanic Experience Bottle",
                        "Your Exp Level: 50",
                        "Level When Applied: 250",
                        "Titanic Experience Bottle ✖",
                        "You are missing some of the cost,",
                        "Click to buy now!");
        var ownedGrand50 =
                slot(
                        12,
                        "Grand Experience Bottle",
                        "Your Exp Level: 50",
                        "Level When Applied: 80",
                        "Grand Experience Bottle ✔");
        var ownedColossal =
                slot(
                        15,
                        "Colossal Experience Bottle",
                        "Your Exp Level: 0",
                        "Level When Applied: 600",
                        "Colossal Experience Bottle ✔");
        var bzColossal =
                slot(
                        15,
                        "Colossal Experience Bottle",
                        "Your Exp Level: 0",
                        "Level When Applied: 600",
                        "Colossal Experience Bottle ✖",
                        "Click to buy now!");

        // Small gap with no owned Grand -> buys Bazaar Grand (not Titanic or Colossal)
        assertEquals(
                12, selectBottle(List.of(bzGrand310, ownedTitanic310, bzColossal), 310, 350, true));
        // Still prefers owned Grand for small gap
        assertEquals(
                12,
                selectBottle(List.of(ownedGrand310, ownedTitanic310, bzColossal), 310, 350, true));
        // Large gap with no owned Titanic -> buys Bazaar Titanic even if Grand is owned
        assertEquals(
                14, selectBottle(List.of(ownedGrand50, bzTitanic50, bzColossal), 50, 350, true));
        // Still prefers owned Titanic for large gap
        assertEquals(
                14,
                selectBottle(
                        List.of(
                                ownedGrand50,
                                slot(
                                        14,
                                        "Titanic Experience Bottle",
                                        "Level When Applied: 250",
                                        "Titanic Experience Bottle ✔"),
                                bzColossal),
                        50,
                        350,
                        true));
        // NEVER buys Colossal even when allowBazaar = true
        assertEquals(-1, selectBottle(List.of(ownedColossal, bzColossal), 50, 350, true));
        // Skips Bazaar bottles marked "Not enough coins!"
        var noCoinsGrand =
                slot(
                        12,
                        "Grand Experience Bottle",
                        "Grand Experience Bottle ✖",
                        "Not enough coins!",
                        "Click to buy now!");
        var noCoinsTitanic =
                slot(
                        14,
                        "Titanic Experience Bottle",
                        "Titanic Experience Bottle ✖",
                        "Not enough coins!",
                        "Click to buy now!");
        assertEquals(
                -1, selectBottle(List.of(noCoinsGrand, noCoinsTitanic, bzColossal), 50, 350, true));

        // BAZAAR_CONFIRM handling
        assertEquals(MenuKind.BAZAAR_CONFIRM, classifyTitle("Confirm Instant Buy"));
        var fa = new ExperimentFullAuto();
        fa.resetForTest(0);
        cfg.fullAuto = true;
        cfg.refillXp = true;
        cfg.buyFromBazaar = true;
        var tableSp =
                List.of(
                        slot(22, "Superpairs", "Click to play!"),
                        slot(41, "Experience Bottles", "Click to view!"));
        // Without targetXpLevel -> unexpected_menu
        var confirmOk =
                List.of(
                        slot(13, "Confirm", "Click to confirm purchase!"),
                        slot(15, "Cancel", "Click to cancel!"));
        var d = fa.decide(MenuKind.BAZAAR_CONFIRM, confirmOk, 50, cfg, 100);
        assertEquals(Action.STOP, d.action());
        assertEquals("experiments.full_auto.unexpected_menu", d.reason());

        // Set targetXpLevel via low XP on table
        fa.decide(MenuKind.TABLE_MAIN, tableSp, 50, cfg, 150);
        assertEquals(350, fa.targetXpLevel());

        // Confirm buy succeeds
        d = fa.decide(MenuKind.BAZAAR_CONFIRM, confirmOk, 50, cfg, 200);
        assertEquals(Action.CLICK, d.action());
        assertEquals(13, d.slot());
        assertEquals("experiments.full_auto.buying_xp", d.reason());

        // Not enough coins -> stops with no_coins
        var confirmNoCoins = List.of(slot(13, "Confirm", "Not enough coins!", "Click to confirm!"));
        d = fa.decide(MenuKind.BAZAAR_CONFIRM, confirmNoCoins, 50, cfg, 250);
        assertEquals(Action.STOP, d.action());
        assertEquals("experiments.full_auto.no_coins", d.reason());

        // buyFromBazaar = false -> unexpected_menu
        cfg.buyFromBazaar = false;
        d = fa.decide(MenuKind.BAZAAR_CONFIRM, confirmOk, 50, cfg, 300);
        assertEquals(Action.STOP, d.action());
        assertEquals("experiments.full_auto.unexpected_menu", d.reason());
    }

    @Test
    void grandBottleMaxThresholdIsConfigurableAndNormalized() {
        var cfg = new ExperimentConfig();
        assertEquals(2, cfg.grandBottleMax);
        cfg.grandBottleMax = -5;
        cfg.normalize();
        assertEquals(0, cfg.grandBottleMax);
        cfg.grandBottleMax = 99;
        cfg.normalize();
        assertEquals(20, cfg.grandBottleMax);

        // Gap = 120 (230 -> 350), 1 Grand gains +30 (4 Grands needed)
        var grand230 =
                slot(
                        12,
                        "Grand Experience Bottle",
                        "Level When Applied: 260",
                        "Grand Experience Bottle ✔");
        var titanic230 =
                slot(
                        14,
                        "Titanic Experience Bottle",
                        "Level When Applied: 430",
                        "Titanic Experience Bottle ✔");
        assertEquals(14, selectBottle(List.of(grand230, titanic230), 230, 350, false, 2));
        assertEquals(12, selectBottle(List.of(grand230, titanic230), 230, 350, false, 5));

        // maxGrandBottles = 0 -> always Titanic even for small gap (20 levels)
        var grand330 =
                slot(
                        12,
                        "Grand Experience Bottle",
                        "Level When Applied: 360",
                        "Grand Experience Bottle ✔");
        var titanic330 =
                slot(
                        14,
                        "Titanic Experience Bottle",
                        "Level When Applied: 530",
                        "Titanic Experience Bottle ✔");
        assertEquals(14, selectBottle(List.of(grand330, titanic330), 330, 350, false, 0));
    }

    @Test
    void fullAutoSummaryTracksDurationBottlesBitsXpAndItems() {
        assertEquals("5s", ExperimentFullAuto.formatDuration(5_000));
        assertEquals("2m 15s", ExperimentFullAuto.formatDuration(135_000));
        assertEquals("1h 05m 12s", ExperimentFullAuto.formatDuration(3_912_000));
        assertEquals(300, ExperimentFullAuto.parseBits(List.of("100 XP Levels", "300 Bits")));
        assertEquals(54_000, ExperimentFullAuto.parseChatXp(" +54,000 Enchanting Exp"));
        assertEquals(1_250_000, ExperimentFullAuto.parseChatXp("§3+1.25m Enchanting XP"));

        var fa = new ExperimentFullAuto();
        fa.resetForTest(1_000);
        fa.recordRenewBitsForTest(List.of("Costs", "100 XP Levels", "150 Bits"));
        fa.recordRenewBitsForTest(List.of("Costs", "100 XP Levels", "300 Bits"));
        fa.recordBottleUseForTest("grand", false);
        fa.recordBottleUseForTest("titanic", true);
        fa.onMessage(" +54,000 Enchanting Exp");
        fa.onMessage(" +49,000 Enchanting Exp");
        var sharp6 =
                new SuperpairsHandler.Reward(
                        "book:sharp6",
                        "Sharpness VI",
                        SuperpairsHandler.Tier.RARE,
                        SuperpairsHandler.RewardKind.ITEM,
                        1);
        var xpPair =
                new SuperpairsHandler.Reward(
                        "xp:yellow:148000:1",
                        "148k Enchanting Exp",
                        SuperpairsHandler.Tier.NORMAL,
                        SuperpairsHandler.RewardKind.EXPERIENCE,
                        148_000);
        fa.observeMatchedRewards(
                List.of(
                        new SuperpairsHandler.Card(10, SuperpairsHandler.State.MATCHED, sharp6),
                        new SuperpairsHandler.Card(11, SuperpairsHandler.State.MATCHED, sharp6),
                        new SuperpairsHandler.Card(12, SuperpairsHandler.State.MATCHED, xpPair),
                        new SuperpairsHandler.Card(13, SuperpairsHandler.State.MATCHED, xpPair)));

        var lines =
                fa.summaryLines(
                        "experiments.full_auto.renew_limit",
                        136_000,
                        (key, args) -> UiStrings.text(UiLanguage.ZH_CN, "zh_cn", key, args));
        String joined = String.join("\n", lines);
        assertTrue(joined.contains("2m 15s"), joined);
        assertTrue(joined.contains("450"), joined);
        assertTrue(joined.contains("Grand ×1"), joined);
        assertTrue(joined.contains("Titanic ×1"), joined);
        assertTrue(joined.contains("251,000"), joined); // 54k + 49k + 148k
        assertTrue(joined.contains("Sharpness VI"), joined);
    }

    @Test
    void enchantmentTitleFormattingProducesProperCasingAndRomanNumerals() {
        assertEquals("Drain IV", ExperimentRewards.formatEnchantment("drain iv"));
        assertEquals("Drain IV", ExperimentRewards.formatEnchantment("drain 4"));
        assertEquals("Respite III", ExperimentRewards.formatEnchantment("respite iii"));
        assertEquals("Woodsplitter VI", ExperimentRewards.formatEnchantment("woodsplitter vi"));
        assertEquals(
                "Projectile Protection VI",
                ExperimentRewards.formatEnchantment("projectile_protection 6"));
        assertEquals("Triple-Strike IV", ExperimentRewards.formatEnchantment("triple-strike iv"));
        assertEquals(
                "Bane of Arthropods VI",
                ExperimentRewards.formatEnchantment("bane_of_arthropods 6"));
        assertEquals("Ultimate Wise V", ExperimentRewards.formatEnchantment("ultimate_wise 5"));
    }

    @Test
    void summaryCountsMatchedEnchantedBooksAsSingleCopiesNotLevels() {
        var fa = new ExperimentFullAuto();
        fa.resetForTest(0);
        var drain4 =
                new SuperpairsHandler.Reward(
                        "book:[drain iv]:1",
                        "Drain IV",
                        SuperpairsHandler.Tier.RARE,
                        SuperpairsHandler.RewardKind.ITEM,
                        1);
        var respite3 =
                new SuperpairsHandler.Reward(
                        "book:[respite iii]:1",
                        "Respite III",
                        SuperpairsHandler.Tier.RARE,
                        SuperpairsHandler.RewardKind.ITEM,
                        1);
        fa.observeMatchedRewards(
                List.of(
                        new SuperpairsHandler.Card(10, SuperpairsHandler.State.MATCHED, drain4),
                        new SuperpairsHandler.Card(11, SuperpairsHandler.State.MATCHED, drain4),
                        new SuperpairsHandler.Card(12, SuperpairsHandler.State.MATCHED, respite3),
                        new SuperpairsHandler.Card(13, SuperpairsHandler.State.MATCHED, respite3)));
        var lines =
                fa.summaryLines(
                        "experiments.full_auto.cannot_renew",
                        5_000,
                        (key, args) -> UiStrings.text(UiLanguage.ZH_CN, "zh_cn", key, args));
        String itemsLine =
                lines.stream().filter(l -> l.contains("Drain IV")).findFirst().orElse("");
        assertTrue(itemsLine.contains("Drain IV"), itemsLine);
        assertTrue(itemsLine.contains("Respite III"), itemsLine);
        assertFalse(itemsLine.contains("Drain IV ×4"), itemsLine);
        assertFalse(itemsLine.contains("Respite III ×3"), itemsLine);
        assertFalse(itemsLine.contains("drain iv"), itemsLine);
    }
}

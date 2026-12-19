package dev.sanctuaryorbs;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExperimentSimulatorTest {
    @Test void bottlesConsumeStockAndRaiseXpLevel() {
        var state = new ExperimentSimState();
        assertEquals(20, state.bottleStock(ExperimentSimState.BottleType.NORMAL));
        assertEquals(20, state.bottleStock(ExperimentSimState.BottleType.GRAND));
        assertEquals(10, state.bottleStock(ExperimentSimState.BottleType.TITANIC));
        assertEquals(5, state.bottleStock(ExperimentSimState.BottleType.COLOSSAL));

        assertEquals(105, state.consumeBottle(ExperimentSimState.BottleType.NORMAL, 100));
        assertEquals(19, state.normalBottles);
        assertEquals(135, state.consumeBottle(ExperimentSimState.BottleType.GRAND, 100));
        assertEquals(19, state.grandBottles);
        assertEquals(300, state.consumeBottle(ExperimentSimState.BottleType.TITANIC, 100));
        assertEquals(9, state.titanicBottles);
        assertEquals(450, state.consumeBottle(ExperimentSimState.BottleType.COLOSSAL, 100));
        assertEquals(4, state.colossalBottles);

        state.setBottleStock(ExperimentSimState.BottleType.TITANIC, 0);
        assertEquals(-1, state.consumeBottle(ExperimentSimState.BottleType.TITANIC, 100));
        assertEquals(0, state.titanicBottles);
    }

    @Test void renewCostsEnforceBitsXpAndDailyCap() {
        var state = new ExperimentSimState();
        state.chronoDone = true;
        state.ultraDone = true;
        state.superpairsDone = true;
        state.bonusClicks = 5;

        assertEquals(150, state.nextRenewBitsCost());
        assertFalse(state.canRenew(99));
        assertEquals(-1, state.tryRenew(99));

        assertEquals(100, state.tryRenew(150));
        assertEquals(4850, state.bits);
        assertEquals(1, state.renewalsToday);
        assertFalse(state.chronoDone);
        assertFalse(state.ultraDone);
        assertFalse(state.superpairsDone);
        assertEquals(0, state.bonusClicks);

        assertEquals(300, state.nextRenewBitsCost());
        assertEquals(100, state.tryRenew(100));
        assertEquals(4550, state.bits);
        assertEquals(2, state.renewalsToday);

        assertEquals(500, state.nextRenewBitsCost());
        assertEquals(100, state.tryRenew(100));
        assertEquals(4050, state.bits);
        assertEquals(3, state.renewalsToday);

        assertFalse(state.canRenew(500));
        assertEquals(-1, state.tryRenew(500));

        // Bits shortage check
        state.resetDay();
        state.bits = 149;
        assertFalse(state.canRenew(500));
        assertEquals(-1, state.tryRenew(500));
    }

    @Test void superpairsBoardIntegrityForAllSizes() {
        for (var tier : ExperimentSimState.PairsTier.values()) {
            var board = ExperimentSimState.generateSuperpairs(tier, 3, new Random(42));
            assertEquals(tier.boardSize, board.slots().size());
            assertEquals(tier.baseClicks + 3, board.remainingClicks());

            var counts = new HashMap<String, Integer>();
            int powerups = 0;
            for (int slot : board.slots()) {
                var card = board.card(slot);
                assertNotNull(card);
                if (card.powerup()) powerups++;
                else counts.merge(card.pairKey(), 1, Integer::sum);
            }
            assertEquals(tier.boardSize >= 20 ? 2 : 0, powerups);
            for (var entry : counts.entrySet()) {
                assertEquals(2, entry.getValue(), "Pair key " + entry.getKey() + " must appear exactly twice");
            }
        }
    }

    @Test void superpairsPowerupsMatchMismatchAndResolveTransitions() {
        var bonus = new ExperimentSimState.SuperpairsCard("p:click", "+479,095 XP", "minecraft:lapis_block", List.of("+1 Click"), true, 1, false);
        var instant = new ExperimentSimState.SuperpairsCard("p:instant", "Instant Find", "minecraft:diamond", List.of("Powerup"), true, 0, true);
        var a = new ExperimentSimState.SuperpairsCard("xp:100k", "100k Enchanting Exp", "minecraft:yellow_dye", List.of("XP"), false, 0, false);
        var b = new ExperimentSimState.SuperpairsCard("xp:200k", "200k Enchanting Exp", "minecraft:cyan_dye", List.of("XP"), false, 0, false);

        var layout = Map.of(10, bonus, 11, instant, 12, a, 13, a, 14, b, 15, b);
        var board = new ExperimentSimState.SuperpairsBoard(List.of(10, 11, 12, 13, 14, 15), layout, 4);

        // +1 click powerup does not spend a click
        assertEquals(ExperimentSimState.ClickOutcome.POWERUP_BONUS, board.click(10));
        assertEquals(5, board.remainingClicks());
        assertTrue(board.isMatched(10));

        // Instant find immediately matches pair
        assertEquals(ExperimentSimState.ClickOutcome.POWERUP_INSTANT, board.click(11));
        assertTrue(board.isInstantFind());
        assertEquals(5, board.remainingClicks());
        assertEquals(ExperimentSimState.ClickOutcome.INSTANT_MATCHED, board.click(12));
        assertEquals(4, board.remainingClicks());
        assertFalse(board.isInstantFind());
        assertTrue(board.isMatched(12) && board.isMatched(13));
        assertEquals(1, board.wonRewards().size());

        // Matching pair directly on remaining cards
        assertEquals(ExperimentSimState.ClickOutcome.REVEALED_FIRST, board.click(14));
        assertEquals(3, board.remainingClicks());
        assertEquals(ExperimentSimState.ClickOutcome.MATCHED_PAIR, board.click(15));
        assertEquals(2, board.remainingClicks());
        assertTrue(board.allMatched());

        // Mismatch + resolve
        var board2 = new ExperimentSimState.SuperpairsBoard(List.of(12, 13, 14, 15), Map.of(12, a, 13, a, 14, b, 15, b), 4);
        assertEquals(ExperimentSimState.ClickOutcome.REVEALED_FIRST, board2.click(12));
        assertEquals(ExperimentSimState.ClickOutcome.MISMATCH_RESOLVING, board2.click(14));
        assertTrue(board2.isResolving());
        assertEquals(ExperimentSimState.ClickOutcome.IGNORED, board2.click(15));
        board2.finishResolve();
        assertFalse(board2.isResolving());
        assertFalse(board2.isVisible(12));
        assertFalse(board2.isVisible(14));
    }

    @Test void chronoAndUltraLayoutsAndBonusClicks() {
        for (var tier : ExperimentSimState.ChronoTier.values()) {
            var pairs = ExperimentSimState.chronoColorPairs(tier);
            assertEquals(tier.colorCount, pairs.size());
        }
        assertEquals(List.of(10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34),
            ExperimentSimState.ultrasequencerSlots(ExperimentSimState.UltraTier.SUPREME));
        assertEquals(28, ExperimentSimState.ultrasequencerSlots(ExperimentSimState.UltraTier.TRANSCENDENT).size());
        assertEquals(36, ExperimentSimState.ultrasequencerSlots(ExperimentSimState.UltraTier.METAPHYSICAL).size());

        assertEquals(0, ExperimentSimState.chronoBonusClicks(ExperimentSimState.ChronoTier.HIGH, 1));
        assertEquals(1, ExperimentSimState.chronoBonusClicks(ExperimentSimState.ChronoTier.HIGH, 2));
        assertEquals(2, ExperimentSimState.chronoBonusClicks(ExperimentSimState.ChronoTier.HIGH, 6));
        assertEquals(2, ExperimentSimState.chronoBonusClicks(ExperimentSimState.ChronoTier.HIGH, 10));
        assertEquals(3, ExperimentSimState.chronoBonusClicks(ExperimentSimState.ChronoTier.METAPHYSICAL, 9));

        assertEquals(0, ExperimentSimState.ultraBonusClicks(ExperimentSimState.UltraTier.SUPREME, 1));
        assertEquals(1, ExperimentSimState.ultraBonusClicks(ExperimentSimState.UltraTier.SUPREME, 2));
        assertEquals(2, ExperimentSimState.ultraBonusClicks(ExperimentSimState.UltraTier.SUPREME, 4));
        assertEquals(2, ExperimentSimState.ultraBonusClicks(ExperimentSimState.UltraTier.SUPREME, 8));
        assertEquals(3, ExperimentSimState.ultraBonusClicks(ExperimentSimState.UltraTier.METAPHYSICAL, 6));
    }
}

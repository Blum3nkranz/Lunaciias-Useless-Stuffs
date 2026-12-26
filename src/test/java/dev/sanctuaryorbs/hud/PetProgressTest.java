package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PetProgressTest {
    @Test
    void levelBoundariesAndFractionsKeepFractionalXp() {
        var start = PetProgress.calculate("SHEEP", "COMMON", 0);
        assertTrue(start.known());
        assertEquals(1, start.level());
        assertEquals(100, start.levelRequiredXp());
        assertEquals(5_624_785, start.maxXp());
        var before = PetProgress.calculate("SHEEP", "COMMON", 99.75);
        assertEquals(1, before.level());
        assertEquals(.9975, before.levelFraction(), 1e-9);
        var next = PetProgress.calculate("SHEEP", "COMMON", 100);
        assertEquals(2, next.level());
        assertEquals(0, next.levelXp());
        assertEquals(110, next.levelRequiredXp());
    }

    @Test
    void everyRarityUsesItsObservedLadder() {
        String[] tiers = {
            "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "SPECIAL", "VERY_SPECIAL"
        };
        long[] totals = {
            5_624_785,
            8_644_220,
            12_626_665,
            18_608_500,
            25_353_230,
            25_353_230,
            18_608_500,
            25_353_230
        };
        int[] first = {100, 175, 275, 440, 660, 660, 440, 660};
        for (int i = 0; i < tiers.length; i++) {
            var pet = PetProgress.calculate("SHEEP", tiers[i], 0);
            assertEquals(totals[i], pet.maxXp(), tiers[i]);
            assertEquals(first[i], pet.levelRequiredXp(), tiers[i]);
            var max = PetProgress.calculate("SHEEP", tiers[i], totals[i]);
            assertTrue(max.maxed());
            assertEquals(100, max.level());
            assertEquals(1, max.levelFraction());
        }
    }

    @Test
    void threeDragonCurvesKeepEggLevelsAndStopAt200() {
        for (String type : new String[] {"GOLDEN_DRAGON", "JADE_DRAGON", "ROSE_DRAGON"}) {
            var egg = PetProgress.calculate(type, "LEGENDARY", 0);
            assertEquals(1, egg.level());
            assertEquals(660, egg.levelRequiredXp());
            assertEquals(214_023_230, egg.maxXp());
            var hatch = PetProgress.calculate(type, "LEGENDARY", 25_353_230);
            assertEquals(100, hatch.level());
            assertEquals(1_886_700, hatch.levelRequiredXp());
            var finalLevel = PetProgress.calculate(type, "LEGENDARY", 214_023_229.5);
            assertEquals(199, finalLevel.level());
            assertEquals(.5, finalLevel.remainingXp());
            var overflow = PetProgress.calculate(type, "LEGENDARY", 300_000_000);
            assertEquals(200, overflow.level());
            assertTrue(overflow.maxed());
            assertEquals(300_000_000, overflow.totalXp());
            assertEquals(1, overflow.totalFraction());
            assertEquals(0, overflow.remainingXp());
        }
    }

    @Test
    void bingoUsesCommonXpEvenAtHigherRarity() {
        for (String rarity :
                new String[] {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"}) {
            var pet = PetProgress.calculate("BINGO", rarity, 100);
            assertEquals(2, pet.level());
            assertEquals(5_624_785, pet.maxXp());
        }
    }

    @Test
    void malformedMissingUnknownAndNonXpPetsRemainUnknown() {
        for (String json :
                new String[] {
                    "",
                    "null",
                    "[]",
                    "{",
                    "{}",
                    "{\"type\":\"SHEEP\",\"tier\":\"LEGENDARY\"}",
                    "{\"type\":\"SHEEP\",\"tier\":\"LEGENDARY\",\"exp\":\"0\"}",
                    "{\"type\":\"SHEEP\",\"tier\":\"LEGENDARY\",\"exp\":null}"
                }) assertFalse(PetProgress.parse(json).known(), json);
        for (String type : new String[] {"NEW_PET", "", "MONTEZUMA", "EAGLE"})
            assertFalse(PetProgress.calculate(type, "LEGENDARY", 0).known());
        assertFalse(PetProgress.calculate("SHEEP", "UNKNOWN", 0).known());
        assertFalse(PetProgress.calculate("GOLDEN_DRAGON", "COMMON", 0).known());
        for (double exp :
                new double[] {-1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
            assertFalse(PetProgress.calculate("SHEEP", "LEGENDARY", exp).known());
    }

    @Test
    void petInfoUsesStoredXpAndTierBoostButNotXpGainModifiers() {
        var boost =
                PetProgress.parse(
                        "{\"type\":\"SHEEP\",\"tier\":\"EPIC\",\"exp\":500,\"heldItem\":\"PET_ITEM_TIER_BOOST\"}");
        assertEquals(1, boost.level());
        assertEquals(660, boost.levelRequiredXp());
        var xpBoost =
                PetProgress.parse(
                        "{\"type\":\"SHEEP\",\"tier\":\"EPIC\",\"exp\":500,\"heldItem\":\"PET_ITEM_ALL_SKILLS_BOOST_COMMON\",\"extraData\":{\"xpMultiplier\":999},\"skin\":\"BLACK\"}");
        assertEquals(2, xpBoost.level());
        assertEquals(60, xpBoost.levelXp());
        var reindeer = PetProgress.calculate("REINDEER", "LEGENDARY", 660);
        assertEquals(2, reindeer.level());
        assertEquals(
                25_353_230,
                reindeer.maxXp(),
                "XP gain multiplier does not multiply cumulative-XP thresholds");
    }

    @Test
    void observedMaximumLevelProvesOnlyTheThreshold() {
        var max = PetProgress.fromLevel("SHEEP", "LEGENDARY", 100, 0);
        assertTrue(max.maxed());
        assertEquals(25_353_230, max.totalXp());
        assertEquals(
                214_023_230, PetProgress.fromLevel("GOLDEN_DRAGON", "LEGENDARY", 200, 0).totalXp());
        assertFalse(PetProgress.fromLevel("SHEEP", "LEGENDARY", 101, 0).known());
        assertFalse(
                PetProgress.fromLevel("SHEEP", "LEGENDARY", 100, 1000).known(),
                "overflow needs an independently verified source");
    }

    @Test
    void hudCompletionUsesReliableLevelAndSpeciesCap() {
        for (String type : new String[] {"GOLDEN_DRAGON", "JADE_DRAGON", "ROSE_DRAGON"}) {
            assertFalse(PetProgress.fromLevel(type, "LEGENDARY", 100, 0).maxed());
            assertFalse(PetProgress.fromLevel(type, "LEGENDARY", 199, 1).maxed());
            assertTrue(PetProgress.fromLevel(type, "LEGENDARY", 200, 0).maxed());
        }
        assertFalse(PetProgress.fromLevel("SHEEP", "LEGENDARY", 99, 1).maxed());
        assertTrue(PetProgress.fromLevel("SHEEP", "LEGENDARY", 100, 0).maxed());
        assertFalse(PetProgress.unknown().maxed());
        assertFalse(new PetProgress(false, "SHEEP", "LEGENDARY", 100, 100, 0, 0, 0, 0).maxed());
    }

    @Test
    void displayedCapDoesNotRequireAnExperienceCurve() {
        for (String type : new String[] {"EAGLE", "MONTEZUMA", "SHEEP", "FUTURE_PET"}) {
            String info = "{\"type\":\"" + type + "\",\"tier\":\"LEGENDARY\"}";
            assertFalse(PetProgress.parse(info).known(), "level-only data must not invent XP");
            assertTrue(PetProgress.itemLevel(info, "§6[Lvl 100] Pet 200 ✦").maxed(), type);
            assertFalse(PetProgress.itemLevel(info, "[Lvl 99] Pet 100").maxed(), type);
            assertFalse(
                    PetProgress.itemLevel(info, "Pet 100").known(),
                    "unlabelled digits are not a level");
            assertFalse(PetProgress.itemLevel(info, "[Lvl 101] Pet").known());
        }
        for (String type : new String[] {"GOLDEN_DRAGON", "JADE_DRAGON", "ROSE_DRAGON"}) {
            String info = "{\"type\":\"" + type + "\"}";
            assertFalse(PetProgress.itemLevel(info, "[Lvl 100] Dragon").maxed());
            assertTrue(PetProgress.itemLevel(info, "[Lvl 200] Dragon").maxed());
            assertFalse(PetProgress.itemLevel(info, "[Lvl 201] Dragon").known());
        }
        assertFalse(PetProgress.itemLevel("{}", "[Lvl 100] Eagle").known());
        assertFalse(PetProgress.itemLevel("broken", "[Lvl 100] Eagle").known());
        assertFalse(PetProgress.itemLevel("{\"type\":\"EAGLE\"}", "[Lvl ?] Eagle").known());
    }
}

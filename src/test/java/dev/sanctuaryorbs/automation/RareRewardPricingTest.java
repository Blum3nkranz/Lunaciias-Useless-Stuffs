package dev.sanctuaryorbs.automation;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.itemlist.MarketPrices;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RareRewardPricingTest {
    private static MarketPrices samplePrices() {
        var lbin = new HashMap<String, Long>();
        lbin.put("EXPERIMENT_THE_FISH", 45_000L);
        lbin.put("METAPHYSICAL_SERUM", 1_250_000L);
        lbin.put("GUARDIAN;0", 150_000L);
        lbin.put("GUARDIAN;3", 2_500_000L);
        lbin.put("GUARDIAN;4", 18_500_000L);
        lbin.put("DYE_NADESHIKO", 1_800_000_000L);
        lbin.put("LOOTING_NEW;5", 42_000_000L);

        var bz = new HashMap<String, MarketPrices.BazaarEntry>();
        String[] books = {
            "BLAST_PROTECTION;6",
            "CHANCE;4",
            "SYPHON;4",
            "ENDER_SLAYER;6",
            "FIRE_PROTECTION;6",
            "GIANT_KILLER;6",
            "GROWTH;6",
            "LIFE_STEAL;4",
            "POWER;6",
            "PROJECTILE_PROTECTION;6",
            "PROTECTION;6",
            "RESPITE;3",
            "SCAVENGER;5",
            "SHARPNESS;6",
            "THUNDERBOLT;6",
            "TITAN_KILLER;6",
            "VENOMOUS;6",
            "ARCANE;6",
            "TITANIC_EXP_BOTTLE"
        };
        for (int i = 0; i < books.length; i++) {
            double p = (i + 1) * 100_000d;
            bz.put(
                    books[i],
                    new MarketPrices.BazaarEntry(p, p * 0.9, p, p * 0.9, 100, 100));
        }
        return new MarketPrices(lbin, Map.of(), Map.of(), bz, 1L, 1L);
    }

    @Test
    void resolvesEveryBuiltInRareReward() {
        var prices = samplePrices();
        for (var entry : SuperpairsHandler.BUILT_IN_RARE.entrySet()) {
            var info = RareRewardPricing.resolve(entry.getKey(), entry.getValue(), prices);
            assertEquals(
                    RareRewardPricing.Status.PRICED,
                    info.status(),
                    "Expected price for " + entry.getKey() + " (" + entry.getValue() + ")");
            assertFalse(info.text().isBlank());
        }
    }

    @Test
    void handlesAliasesRangesAndCustomEntries() {
        var prices = samplePrices();
        assertEquals(
                "SYPHON;4",
                RareRewardPricing.resolveNeuId("custom:drain 4", "Drain IV"));
        assertEquals(
                "ARCANE;6",
                RareRewardPricing.resolveNeuId("custom:woodsplitter 6", "Woodsplitter VI"));

        var guardian = RareRewardPricing.resolve("custom:guardian pet", "Guardian Pet", prices);
        assertEquals(RareRewardPricing.Status.PRICED, guardian.status());
        assertEquals("150K - 18.5M", guardian.text());

        var epicGuardian =
                RareRewardPricing.resolve("custom:epic guardian pet", "Epic Guardian Pet", prices);
        assertEquals("GUARDIAN;3", epicGuardian.neuId());
        assertEquals("2.5M", epicGuardian.text());

        var looting = RareRewardPricing.resolve("custom:looting 5", "Looting V", prices);
        assertEquals("LOOTING_NEW;5", looting.neuId());
        assertEquals("42M", looting.text());

        var dye = RareRewardPricing.resolve("custom:nadeshiko dye", "Nadeshiko Dye", prices);
        assertEquals("DYE_NADESHIKO", dye.neuId());
        assertEquals("1.8B", dye.text());

        var bottle =
                RareRewardPricing.resolve(
                        "custom:2x titanic experience bottle",
                        "2x Titanic Experience Bottle",
                        prices);
        assertEquals("TITANIC_EXP_BOTTLE", bottle.neuId());
        assertEquals(RareRewardPricing.Status.PRICED, bottle.status());

        var direct =
                RareRewardPricing.resolve(
                        "id:METAPHYSICAL_SERUM", "Unknown Label", prices);
        assertEquals("METAPHYSICAL_SERUM", direct.neuId());
        assertEquals("1.25M", direct.text());
    }

    @Test
    void handlesEmptyAndUnpricedSafely() {
        var loading =
                RareRewardPricing.resolve(
                        "custom:sharpness 6", "Sharpness VI", MarketPrices.EMPTY);
        assertEquals(RareRewardPricing.Status.LOADING, loading.status());
        assertEquals("...", loading.text());

        var unpriced =
                RareRewardPricing.resolve(
                        "custom:imaginary relic", "Imaginary Relic", samplePrices());
        assertEquals(RareRewardPricing.Status.UNPRICED, unpriced.status());
        assertEquals("—", unpriced.text());
    }
}

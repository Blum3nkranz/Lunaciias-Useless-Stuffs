package dev.sanctuaryorbs.automation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ExperimentConfig {
    public enum ChronomatronTier {
        HIGH("High Experiment"),
        GRAND("Grand Experiment"),
        SUPREME("Supreme Experiment"),
        TRANSCENDENT("Transcendent Experiment"),
        METAPHYSICAL("Metaphysical Experiment");
        public final String itemName;

        ChronomatronTier(String itemName) {
            this.itemName = itemName;
        }

        public ChronomatronTier next() {
            var v = values();
            return v[(ordinal() + 1) % v.length];
        }

        public String key() {
            return "experiments.tier." + name().toLowerCase(Locale.ROOT);
        }
    }

    public enum UltrasequencerTier {
        SUPREME("Supreme Experiment"),
        TRANSCENDENT("Transcendent Experiment"),
        METAPHYSICAL("Metaphysical Experiment");
        public final String itemName;

        UltrasequencerTier(String itemName) {
            this.itemName = itemName;
        }

        public UltrasequencerTier next() {
            var v = values();
            return v[(ordinal() + 1) % v.length];
        }

        public String key() {
            return "experiments.tier." + name().toLowerCase(Locale.ROOT);
        }
    }

    public enum SuperpairsTier {
        BEGINNER("Beginner Experiment", 25),
        HIGH("High Experiment", 50),
        GRAND("Grand Experiment", 75),
        SUPREME("Supreme Experiment", 100),
        TRANSCENDENT("Transcendent Experiment", 200),
        METAPHYSICAL("Metaphysical Experiment", 350);
        public final String itemName;
        public final int xpCost;

        SuperpairsTier(String itemName, int xpCost) {
            this.itemName = itemName;
            this.xpCost = xpCost;
        }

        public SuperpairsTier next() {
            var v = values();
            return v[(ordinal() + 1) % v.length];
        }

        public String key() {
            return "experiments.tier." + name().toLowerCase(Locale.ROOT);
        }
    }

    public enum InstantFindMode {
        T7_OR_BLIND,
        HIGH_OR_BLIND,
        BEST_KNOWN;

        public InstantFindMode next() {
            var v = values();
            return v[(ordinal() + 1) % v.length];
        }

        public String key() {
            return "experiments.instant_mode." + name().toLowerCase(Locale.ROOT);
        }
    }

    public boolean enabled,
            chronomatron = true,
            ultrasequencer = true,
            superpairs = true,
            autoClose = true,
            maxXp,
            pairXp = true;
    public boolean huntUltraRare = true,
            exploreFirst = true,
            pairTitanicBottle = true,
            pairGrandBottle = false,
            pairNormalBottle = false,
            alertOnUltraRare = true,
            pauseOnUltraRare = false;
    public boolean fullAuto = false, refillXp = true, buyFromBazaar = true, allowBackground = false;
    public int clickDelay = 200,
            delayVariety = 50,
            serumCount,
            superpairsDelay = 200,
            minXp = 0,
            harvestClicks = 4,
            menuDelay = 350,
            maxRenewals = 0,
            grandBottleMax = 2;
    public InstantFindMode instantFindMode = InstantFindMode.T7_OR_BLIND;
    public ChronomatronTier chronomatronTier = ChronomatronTier.METAPHYSICAL;
    public UltrasequencerTier ultrasequencerTier = UltrasequencerTier.METAPHYSICAL;
    public SuperpairsTier superpairsTier = SuperpairsTier.METAPHYSICAL;
    public List<String> rareRewards = new ArrayList<>();
    public java.util.Map<String, String> rareCatalog = new java.util.TreeMap<>();

    public void normalize() {
        clickDelay = Math.clamp(clickDelay, 100, 1000);
        delayVariety = Math.clamp(delayVariety, 0, 1000);
        serumCount = Math.clamp(serumCount, 0, 3);
        superpairsDelay = Math.clamp(superpairsDelay, 100, 2000);
        minXp = Math.clamp(minXp, 0, 150_000);
        harvestClicks = Math.clamp(harvestClicks, 0, 20);
        menuDelay = Math.clamp(menuDelay, 150, 2000);
        maxRenewals = Math.clamp(maxRenewals, 0, 3);
        grandBottleMax = Math.clamp(grandBottleMax, 0, 20);
        if (instantFindMode == null) instantFindMode = InstantFindMode.T7_OR_BLIND;
        if (chronomatronTier == null) chronomatronTier = ChronomatronTier.METAPHYSICAL;
        if (ultrasequencerTier == null) ultrasequencerTier = UltrasequencerTier.METAPHYSICAL;
        if (superpairsTier == null) superpairsTier = SuperpairsTier.METAPHYSICAL;
        if (rareCatalog == null) rareCatalog = new java.util.TreeMap<>();
        if (rareRewards == null) rareRewards = new ArrayList<>();
        rareRewards.removeIf(s -> s == null || s.isBlank());
    }

    public long effectiveMinXp() {
        return pairXp ? minXp : SuperpairsHandler.DISABLE_XP;
    }

    public SuperpairsHandler.Policy superpairsPolicy() {
        return new SuperpairsHandler.Policy(
                huntUltraRare,
                exploreFirst,
                harvestClicks,
                pairNormalBottle,
                pairGrandBottle,
                pairTitanicBottle,
                instantFindMode);
    }
}

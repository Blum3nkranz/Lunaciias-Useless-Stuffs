package dev.sanctuaryorbs.shards;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable solver configuration parameters for shard fusion optimization. Suitable for use as a
 * cache key.
 */
public final class ShardFusionParams {
    public enum PriceMode {
        INSTANT_BUY,
        BUY_ORDER,
        SELL_OFFER,
        INSTANT_SELL
    }

    public static final ShardFusionParams DEFAULT = builder().build();

    private final PriceMode buyMode;
    private final PriceMode sellMode;
    private final int crocodileLevel;
    private final double craftPenaltyCoins;
    private final double bazaarTaxRate;
    private final boolean excludeChameleon;
    private final Map<String, Double> customPrices;
    private final Map<String, Optional<FusionRecipe>> recipeOverrides;

    public ShardFusionParams(
            PriceMode buyMode,
            PriceMode sellMode,
            int crocodileLevel,
            double craftPenaltyCoins,
            double bazaarTaxRate,
            boolean excludeChameleon,
            Map<String, Double> customPrices,
            Map<String, Optional<FusionRecipe>> recipeOverrides) {
        this.buyMode = buyMode == null ? PriceMode.INSTANT_BUY : buyMode;
        this.sellMode = sellMode == null ? PriceMode.SELL_OFFER : sellMode;
        this.crocodileLevel = Math.max(0, Math.min(10, crocodileLevel));
        this.craftPenaltyCoins =
                Double.isFinite(craftPenaltyCoins) && craftPenaltyCoins >= 0.0
                        ? craftPenaltyCoins
                        : 0.0;
        this.bazaarTaxRate =
                Double.isFinite(bazaarTaxRate)
                        ? Math.max(0.0, Math.min(0.5, bazaarTaxRate))
                        : 0.0125;
        this.excludeChameleon = excludeChameleon;
        this.customPrices = copyCustomPrices(customPrices);
        this.recipeOverrides = copyRecipeOverrides(recipeOverrides);
    }

    private static Map<String, Double> copyCustomPrices(Map<String, Double> source) {
        if (source == null || source.isEmpty()) return Map.of();
        var map = new LinkedHashMap<String, Double>(source.size());
        for (var e : source.entrySet()) {
            if (e.getKey() != null && e.getValue() != null) {
                map.put(e.getKey(), e.getValue());
            }
        }
        return map.isEmpty() ? Map.of() : Collections.unmodifiableMap(map);
    }

    private static Map<String, Optional<FusionRecipe>> copyRecipeOverrides(
            Map<String, Optional<FusionRecipe>> source) {
        if (source == null || source.isEmpty()) return Map.of();
        var map = new LinkedHashMap<String, Optional<FusionRecipe>>(source.size());
        for (var e : source.entrySet()) {
            if (e.getKey() != null) {
                map.put(e.getKey(), e.getValue() == null ? Optional.empty() : e.getValue());
            }
        }
        return map.isEmpty() ? Map.of() : Collections.unmodifiableMap(map);
    }

    public PriceMode buyMode() {
        return buyMode;
    }

    public PriceMode sellMode() {
        return sellMode;
    }

    public int crocodileLevel() {
        return crocodileLevel;
    }

    public double craftPenaltyCoins() {
        return craftPenaltyCoins;
    }

    public double bazaarTaxRate() {
        return bazaarTaxRate;
    }

    public boolean excludeChameleon() {
        return excludeChameleon;
    }

    public Map<String, Double> customPrices() {
        return customPrices;
    }

    public Map<String, Optional<FusionRecipe>> recipeOverrides() {
        return recipeOverrides;
    }

    public double crocodileMultiplier() {
        return 1.0 + 0.02 * crocodileLevel;
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ShardFusionParams that)) return false;
        return crocodileLevel == that.crocodileLevel
                && Double.compare(craftPenaltyCoins, that.craftPenaltyCoins) == 0
                && Double.compare(bazaarTaxRate, that.bazaarTaxRate) == 0
                && excludeChameleon == that.excludeChameleon
                && buyMode == that.buyMode
                && sellMode == that.sellMode
                && Objects.equals(customPrices, that.customPrices)
                && Objects.equals(recipeOverrides, that.recipeOverrides);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                buyMode,
                sellMode,
                crocodileLevel,
                craftPenaltyCoins,
                bazaarTaxRate,
                excludeChameleon,
                customPrices,
                recipeOverrides);
    }

    @Override
    public String toString() {
        return "ShardFusionParams{"
                + "buyMode="
                + buyMode
                + ", sellMode="
                + sellMode
                + ", crocodileLevel="
                + crocodileLevel
                + ", craftPenaltyCoins="
                + craftPenaltyCoins
                + ", bazaarTaxRate="
                + bazaarTaxRate
                + ", excludeChameleon="
                + excludeChameleon
                + ", customPrices="
                + customPrices.size()
                + ", recipeOverrides="
                + recipeOverrides.size()
                + '}';
    }

    public static final class Builder {
        private PriceMode buyMode = PriceMode.INSTANT_BUY;
        private PriceMode sellMode = PriceMode.SELL_OFFER;
        private int crocodileLevel = 0;
        private double craftPenaltyCoins = 0.0;
        private double bazaarTaxRate = 0.0125;
        private boolean excludeChameleon = false;
        private final LinkedHashMap<String, Double> customPrices = new LinkedHashMap<>();
        private final LinkedHashMap<String, Optional<FusionRecipe>> recipeOverrides =
                new LinkedHashMap<>();

        public Builder() {}

        public Builder(ShardFusionParams base) {
            if (base != null) {
                this.buyMode = base.buyMode;
                this.sellMode = base.sellMode;
                this.crocodileLevel = base.crocodileLevel;
                this.craftPenaltyCoins = base.craftPenaltyCoins;
                this.bazaarTaxRate = base.bazaarTaxRate;
                this.excludeChameleon = base.excludeChameleon;
                this.customPrices.putAll(base.customPrices);
                this.recipeOverrides.putAll(base.recipeOverrides);
            }
        }

        public Builder buyMode(PriceMode buyMode) {
            this.buyMode = buyMode;
            return this;
        }

        public Builder sellMode(PriceMode sellMode) {
            this.sellMode = sellMode;
            return this;
        }

        public Builder crocodileLevel(int crocodileLevel) {
            this.crocodileLevel = crocodileLevel;
            return this;
        }

        public Builder craftPenaltyCoins(double craftPenaltyCoins) {
            this.craftPenaltyCoins = craftPenaltyCoins;
            return this;
        }

        public Builder bazaarTaxRate(double bazaarTaxRate) {
            this.bazaarTaxRate = bazaarTaxRate;
            return this;
        }

        public Builder excludeChameleon(boolean excludeChameleon) {
            this.excludeChameleon = excludeChameleon;
            return this;
        }

        public Builder customPrice(String shardIdOrInternalId, double price) {
            if (shardIdOrInternalId != null) {
                this.customPrices.put(shardIdOrInternalId, price);
            }
            return this;
        }

        public Builder customPrices(Map<String, Double> prices) {
            this.customPrices.clear();
            if (prices != null) this.customPrices.putAll(prices);
            return this;
        }

        public Builder recipeOverride(String shardId, FusionRecipe recipeOrNullForDirect) {
            if (shardId != null) {
                this.recipeOverrides.put(shardId, Optional.ofNullable(recipeOrNullForDirect));
            }
            return this;
        }

        public Builder recipeOverrides(Map<String, Optional<FusionRecipe>> overrides) {
            this.recipeOverrides.clear();
            if (overrides != null) this.recipeOverrides.putAll(overrides);
            return this;
        }

        public ShardFusionParams build() {
            return new ShardFusionParams(
                    buyMode,
                    sellMode,
                    crocodileLevel,
                    craftPenaltyCoins,
                    bazaarTaxRate,
                    excludeChameleon,
                    customPrices,
                    recipeOverrides);
        }
    }
}

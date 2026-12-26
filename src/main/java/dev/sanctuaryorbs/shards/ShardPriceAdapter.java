package dev.sanctuaryorbs.shards;

import dev.sanctuaryorbs.itemlist.MarketPrices;

/**
 * Maps MarketPrices Bazaar entries and user parameter overrides to shard unit prices and volumes.
 */
public final class ShardPriceAdapter {
    private static final String CHAMELEON_ID = "L4";
    private static final String CHAMELEON_INTERNAL_ID = "SHARD_CHAMELEON";

    private ShardPriceAdapter() {}

    public static double buyUnitPrice(
            ShardDefinition shard, MarketPrices prices, ShardFusionParams params) {
        if (shard == null) return Double.POSITIVE_INFINITY;
        ShardFusionParams effective = params == null ? ShardFusionParams.DEFAULT : params;

        Double custom = lookupCustomPrice(shard, effective);
        if (custom != null) {
            return Double.isFinite(custom) && custom >= 0.0 ? custom : Double.POSITIVE_INFINITY;
        }

        if (effective.excludeChameleon() && isChameleon(shard)) {
            return Double.POSITIVE_INFINITY;
        }

        MarketPrices.BazaarEntry entry = bazaarEntry(shard, prices);
        if (entry == null) return Double.POSITIVE_INFINITY;
        double price = pickPrice(entry, effective.buyMode());
        return price > 0.0 && Double.isFinite(price) ? price : Double.POSITIVE_INFINITY;
    }

    public static double sellUnitPrice(
            ShardDefinition shard, MarketPrices prices, ShardFusionParams params) {
        if (shard == null) return 0.0;
        ShardFusionParams effective = params == null ? ShardFusionParams.DEFAULT : params;

        Double custom = lookupCustomPrice(shard, effective);
        if (custom != null) {
            return Double.isFinite(custom) && custom >= 0.0 ? custom : 0.0;
        }

        if (effective.excludeChameleon() && isChameleon(shard)) {
            return 0.0;
        }

        MarketPrices.BazaarEntry entry = bazaarEntry(shard, prices);
        if (entry == null) return 0.0;
        double price = pickPrice(entry, effective.sellMode());
        return price > 0.0 && Double.isFinite(price) ? price : 0.0;
    }

    public static double weeklyBuyVolume(ShardDefinition shard, MarketPrices prices) {
        MarketPrices.BazaarEntry entry = bazaarEntry(shard, prices);
        return entry != null && Double.isFinite(entry.buyVolumeWeek())
                ? Math.max(0.0, entry.buyVolumeWeek())
                : 0.0;
    }

    public static double weeklySellVolume(ShardDefinition shard, MarketPrices prices) {
        MarketPrices.BazaarEntry entry = bazaarEntry(shard, prices);
        return entry != null && Double.isFinite(entry.sellVolumeWeek())
                ? Math.max(0.0, entry.sellVolumeWeek())
                : 0.0;
    }

    public static boolean isChameleon(ShardDefinition shard) {
        return CHAMELEON_ID.equalsIgnoreCase(shard.id())
                || CHAMELEON_INTERNAL_ID.equalsIgnoreCase(shard.internalId());
    }

    private static Double lookupCustomPrice(ShardDefinition shard, ShardFusionParams params) {
        var custom = params.customPrices();
        if (custom.isEmpty()) return null;
        if (shard.id() != null) {
            Double byId = custom.get(shard.id());
            if (byId != null) return byId;
        }
        if (shard.internalId() != null) {
            Double byInternal = custom.get(shard.internalId());
            if (byInternal != null) return byInternal;
        }
        return null;
    }

    private static MarketPrices.BazaarEntry bazaarEntry(
            ShardDefinition shard, MarketPrices prices) {
        if (shard == null
                || prices == null
                || shard.internalId() == null
                || shard.internalId().isEmpty()) {
            return null;
        }
        return prices.bazaar(shard.internalId());
    }

    private static double pickPrice(
            MarketPrices.BazaarEntry entry, ShardFusionParams.PriceMode mode) {
        return switch (mode) {
            case INSTANT_BUY, SELL_OFFER ->
                    entry.instaBuy() > 0.0 ? entry.instaBuy() : entry.buyPrice();
            case BUY_ORDER, INSTANT_SELL ->
                    entry.instaSell() > 0.0 ? entry.instaSell() : entry.sellPrice();
        };
    }
}

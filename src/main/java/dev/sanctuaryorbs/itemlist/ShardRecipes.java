package dev.sanctuaryorbs.itemlist;

import dev.sanctuaryorbs.shards.ShardCatalog;
import dev.sanctuaryorbs.shards.ShardDefinition;
import dev.sanctuaryorbs.shards.ShardFusionService;

import java.util.*;
import java.util.concurrent.*;

/** Glue between NEU identifiers, the shared LUS market snapshot and the fusion viewer. */
final class ShardRecipes {
    private static final Cache CACHE = new Cache();
    private static volatile CompletableFuture<Void> loading;

    private ShardRecipes() {}

    static boolean useFusion(NeuData data, String id, boolean usages) {
        if (usages || data == null || id == null) return false;
        if (id.startsWith("ATTRIBUTE_SHARD_")) return true;
        // BZ identifiers are also used for missing NEU icons. A real NEU item such as
        // SHARD_OF_THE_SHREDDED must retain its normal item action.
        return id.startsWith("SHARD_")
                && (data.shardNeuIdByBazaar.containsKey(id) || !data.items.containsKey(id));
    }

    static String neuId(NeuData data, ShardDefinition shard) {
        if (shard == null) return "";
        if (data == null) return shard.internalId();
        return data.shardNeuIdByBazaar.getOrDefault(
                shard.internalId(),
                data.shardNeuIdByCode.getOrDefault(shard.id(), shard.internalId()));
    }

    enum Market {
        OFF,
        WAITING,
        READY
    }

    record Result(
            String name,
            ShardDefinition target,
            int pairs,
            double direct,
            Market market,
            long updatedAt,
            ShardPlanner.Routes routes,
            int crocodileLevel,
            boolean buyOrder) {}

    static double price(MarketPrices prices, String product) {
        return price(prices, product, false);
    }

    static double price(MarketPrices prices, String product, boolean buyOrder) {
        var entry = prices.bazaar(product);
        if (entry == null) return ShardPlanner.UNKNOWN;
        double quote = buyOrder ? entry.instaSell() : entry.instaBuy();
        if (!Double.isFinite(quote) || quote <= 0) return ShardPlanner.UNKNOWN;
        return quote;
    }

    static Result calculate(
            ShardCatalog graph, NeuData data, String id, MarketPrices prices, boolean enabled) {
        return calculate(graph, data, id, prices, enabled, 0, false);
    }

    static Result calculate(
            ShardCatalog graph,
            NeuData data,
            String id,
            MarketPrices prices,
            boolean enabled,
            int crocodileLevel,
            boolean buyOrder) {
        int croc = Math.clamp(crocodileLevel, 0, 10);
        String key = id.startsWith("ATTRIBUTE_SHARD_") && !id.contains(";") ? id + ";1" : id;
        String product = data.shardBazaarByNeuId.getOrDefault(key, id);
        ShardDefinition match = graph.byInternalId().get(product);
        if (match == null) {
            // Some NEU shards (e.g. Rainbug) have a code but no Bazaar mapping.
            for (var entry : data.shardNeuIdByCode.entrySet()) {
                if (entry.getValue().equals(key)) {
                    match = graph.shard(entry.getKey());
                    break;
                }
            }
        }
        var item = data.items.get(key);
        String name =
                match != null
                        ? match.name()
                        : item != null ? NeuData.shardName(item.cleanName()) : id;
        var status =
                !enabled ? Market.OFF : prices.bazaar.isEmpty() ? Market.WAITING : Market.READY;
        var market = enabled ? prices : MarketPrices.EMPTY;
        double direct = price(market, match != null ? match.internalId() : product, buyOrder);
        int pairs = match == null ? 0 : graph.recipesFor(match.id()).size();
        var plans =
                pairs == 0
                        ? new ShardPlanner.Routes(null, null)
                        : new ShardPlanner(graph, match, market, croc, buyOrder).solve();
        return new Result(
                name, match, pairs, direct, status, market.bazaarUpdatedAt, plans, croc, buyOrder);
    }

    /**
     * Accessed only by the client thread. Discard the whole generation on a BZ/NEU/data change. Old
     * futures cannot publish into a newer generation or into a different recipe screen.
     */
    static final class Cache {
        private final Map<String, CompletableFuture<Result>> requests = new LinkedHashMap<>();
        private ShardCatalog graph;
        private NeuData data;
        private Map<String, MarketPrices.BazaarEntry> lastBazaar;
        private long updatedAt;
        private boolean enabled;
        private int crocodileLevel;
        private boolean buyOrder;

        CompletableFuture<Result> request(
                ShardCatalog next, NeuData neu, String id, MarketPrices market, boolean on) {
            return request(next, neu, id, market, on, 0, false);
        }

        CompletableFuture<Result> request(
                ShardCatalog next,
                NeuData neu,
                String id,
                MarketPrices market,
                boolean on,
                int crocLevel,
                boolean order) {
            int croc = Math.clamp(crocLevel, 0, 10);
            if (next != graph
                    || neu != data
                    || on != enabled
                    || updatedAt != market.bazaarUpdatedAt
                    || lastBazaar != market.bazaar
                    || croc != crocodileLevel
                    || order != buyOrder) {
                requests.clear();
                graph = next;
                data = neu;
                enabled = on;
                lastBazaar = market.bazaar;
                updatedAt = market.bazaarUpdatedAt;
                crocodileLevel = croc;
                buyOrder = order;
            }
            var pending = requests.get(id);
            if (pending != null) return pending;
            if (requests.size() >= 24) requests.remove(requests.keySet().iterator().next());
            var future =
                    CompletableFuture.supplyAsync(
                            () -> calculate(next, neu, id, market, on, croc, order));
            requests.put(id, future);
            return future;
        }
    }

    /** Null means still loading. The first catalog read and every solve run off the UI thread. */
    static Result poll(String id) {
        var current = loading;
        if (current == null) {
            var next = CompletableFuture.runAsync(ShardFusionService::getOrLoadCatalog);
            loading = next;
            next.whenComplete((catalog, error) -> {
                if (error != null) {
                    ItemListFeature.LOG.warn("Cannot load SkyShards recipes", error);
                    if (loading == next) loading = null;
                }
            });
            current = next;
        }
        if (!current.isDone()) return null;
        if (current.isCompletedExceptionally()) {
            ItemListFeature.LOG.warn("Cannot load SkyShards recipes");
            if (loading == current) loading = null;
            return null;
        }
        var data = ItemListFeature.data();
        if (data == null) return null;
        // A later upstream refreshCatalogAsync() can replace the live catalog.
        return CACHE.request(
                        ShardFusionService.getOrLoadCatalog(),
                        data,
                        id,
                        ItemListFeature.prices(),
                        ItemListFeature.config.fetchPrices,
                        ItemListFeature.config.shardCrocodileLevel,
                        ItemListFeature.config.shardBuyOrder)
                .getNow(null);
    }
}

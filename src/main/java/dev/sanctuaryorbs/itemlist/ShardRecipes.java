package dev.sanctuaryorbs.itemlist;

import dev.sanctuaryorbs.shards.FusionRecipe;
import dev.sanctuaryorbs.shards.ShardCatalog;
import dev.sanctuaryorbs.shards.ShardDefinition;
import dev.sanctuaryorbs.shards.ShardFusionParams;
import dev.sanctuaryorbs.shards.ShardFusionService;
import dev.sanctuaryorbs.shards.ShardFusionSolver;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Glue between NEU identifiers, the shared LUS market snapshot and the fusion viewer. */
final class ShardRecipes {
    private static final Cache CACHE = new Cache();
    private static final SummaryCache SUMMARY_CACHE = new SummaryCache();
    private static final AtomicLong SUMMARY_REVISION = new AtomicLong(1L);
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

    static ShardDefinition resolveShard(ShardCatalog graph, NeuData data, String id) {
        if (graph == null || id == null || id.isBlank()) return null;
        String key = id.startsWith("ATTRIBUTE_SHARD_") && !id.contains(";") ? id + ";1" : id;
        String product = data == null ? id : data.shardBazaarByNeuId.getOrDefault(key, id);
        ShardDefinition match = graph.byInternalId().get(product);
        if (match == null && data != null) {
            // Some NEU shards (e.g. Rainbug) have a code but no Bazaar mapping.
            for (var entry : data.shardNeuIdByCode.entrySet()) {
                if (entry.getValue().equals(key)) {
                    match = graph.shard(entry.getKey());
                    break;
                }
            }
        }
        return match;
    }

    static Map<String, Double> computeFusionCosts(
            ShardCatalog catalog, MarketPrices market, int crocodileLevel, boolean buyOrder) {
        if (catalog == null || market == null || market.bazaar.isEmpty()) return Map.of();
        int croc = Math.clamp(crocodileLevel, 0, 10);
        double crocMult = 1.0 + 0.02 * croc;
        var params =
                ShardFusionParams.builder()
                        .crocodileLevel(croc)
                        .buyMode(
                                buyOrder
                                        ? ShardFusionParams.PriceMode.BUY_ORDER
                                        : ShardFusionParams.PriceMode.INSTANT_BUY);
        for (var item : catalog.allShards()) {
            if (!Double.isFinite(price(market, item.internalId(), buyOrder))) {
                params.customPrice(item.id(), ShardPlanner.UNKNOWN);
            }
        }
        ShardFusionSolver.SolveTable table =
                ShardFusionSolver.solveAll(catalog, market, params.build());
        var costs = new HashMap<String, Double>();
        for (var shard : catalog.allShards()) {
            String shardId = shard.id();
            var recipes = catalog.recipesFor(shardId);
            if (recipes.isEmpty()) continue;
            double unit;
            if (table.bestChoice(shardId) != null) {
                unit = table.minUnitCost(shardId);
            } else {
                unit = Double.POSITIVE_INFINITY;
                for (FusionRecipe r : recipes) {
                    if (reaches(table, r.input1(), shardId)
                            || reaches(table, r.input2(), shardId)) {
                        continue;
                    }
                    ShardDefinition s1 = catalog.shard(r.input1());
                    ShardDefinition s2 = catalog.shard(r.input2());
                    if (s1 == null || s2 == null) continue;
                    double c1 = table.minUnitCost(r.input1());
                    double c2 = table.minUnitCost(r.input2());
                    if (!Double.isFinite(c1) || !Double.isFinite(c2)) continue;
                    double effOut = r.effectiveOutput(crocMult);
                    if (effOut <= 0.0 || !Double.isFinite(effOut)) continue;
                    double candidate = (c1 * s1.fuseAmount() + c2 * s2.fuseAmount()) / effOut;
                    if (candidate < unit) unit = candidate;
                }
            }
            if (Double.isFinite(unit) && unit > 0.0) {
                costs.put(shardId, unit);
            }
        }
        return Map.copyOf(costs);
    }

    private static boolean reaches(
            ShardFusionSolver.SolveTable table, String start, String target) {
        if (start == null || target == null) return false;
        if (start.equals(target)) return true;
        var visited = new HashSet<String>();
        var queue = new ArrayDeque<String>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            String cur = queue.poll();
            FusionRecipe r = table.bestChoice(cur);
            if (r == null) continue;
            if (target.equals(r.input1()) || target.equals(r.input2())) return true;
            if (visited.add(r.input1())) queue.add(r.input1());
            if (visited.add(r.input2())) queue.add(r.input2());
        }
        return false;
    }

    static long summaryRevision() {
        return SUMMARY_REVISION.get();
    }

    static double cheapestFusionCost(NeuData data, String id) {
        if (!ItemListFeature.config.fetchPrices || !useFusion(data, id, false)) return Double.NaN;
        var market = ItemListFeature.prices();
        if (market == null || market.bazaar.isEmpty()) return Double.NaN;
        var current = ensureCatalogLoading();
        if (!current.isDone() || current.isCompletedExceptionally()) return Double.NaN;
        ShardCatalog catalog = ShardFusionService.getOrLoadCatalog();
        Map<String, Double> table =
                SUMMARY_CACHE.get(
                        catalog,
                        market,
                        true,
                        ItemListFeature.config.shardCrocodileLevel,
                        ItemListFeature.config.shardBuyOrder);
        if (table == null) return Double.NaN;
        ShardDefinition shard = resolveShard(catalog, data, id);
        if (shard == null) return Double.NaN;
        return table.getOrDefault(shard.id(), Double.NaN);
    }

    static String formatFusionPriceLine(
            double unitCost, int mult, int crocodileLevel, boolean buyOrder) {
        int croc = Math.clamp(crocodileLevel, 0, 10);
        String line =
                MarketPrices.formatNeuPrice("Cheapest Fusion: ", unitCost * Math.max(1, mult));
        if (croc > 0 && buyOrder) return line + " §8(Croc " + croc + ", Order)";
        if (croc > 0) return line + " §8(Croc " + croc + ")";
        if (buyOrder) return line + " §8(Order)";
        return line;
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
        ShardDefinition match = resolveShard(graph, data, id);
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

    private static final class SummaryCache {
        private ShardCatalog graph;
        private Map<String, MarketPrices.BazaarEntry> lastBazaar;
        private long updatedAt;
        private boolean enabled;
        private int crocodileLevel;
        private boolean buyOrder;
        private volatile Map<String, Double> result;
        private CompletableFuture<Map<String, Double>> pending;

        synchronized Map<String, Double> get(
                ShardCatalog next, MarketPrices market, boolean on, int crocLevel, boolean order) {
            int croc = Math.clamp(crocLevel, 0, 10);
            if (next != graph
                    || on != enabled
                    || updatedAt != market.bazaarUpdatedAt
                    || lastBazaar != market.bazaar
                    || croc != crocodileLevel
                    || order != buyOrder) {
                graph = next;
                enabled = on;
                lastBazaar = market.bazaar;
                updatedAt = market.bazaarUpdatedAt;
                crocodileLevel = croc;
                buyOrder = order;
                result = null;
                pending = null;
            }
            if (result != null) return result;
            if (!on || market.bazaar.isEmpty()) return Map.of();
            if (pending == null) {
                var future =
                        CompletableFuture.supplyAsync(
                                () -> computeFusionCosts(next, market, croc, order));
                pending = future;
                future.whenComplete((computed, error) -> {
                    if (error != null) {
                        ItemListFeature.LOG.warn("Cannot compute shard fusion prices", error);
                        synchronized (SummaryCache.this) {
                            if (pending == future) pending = null;
                        }
                        return;
                    }
                    synchronized (SummaryCache.this) {
                        if (pending == future) {
                            result = computed;
                            SUMMARY_REVISION.incrementAndGet();
                        }
                    }
                });
            }
            return null;
        }
    }

    private static CompletableFuture<Void> ensureCatalogLoading() {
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
        return current;
    }

    /** Null means still loading. The first catalog read and every solve run off the UI thread. */
    static Result poll(String id) {
        var current = ensureCatalogLoading();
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

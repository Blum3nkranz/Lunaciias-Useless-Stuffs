package dev.sanctuaryorbs.shards;

import dev.sanctuaryorbs.itemlist.ItemListHttp;
import dev.sanctuaryorbs.itemlist.MarketPriceService;
import dev.sanctuaryorbs.itemlist.MarketPrices;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * High-level facade for shard fusion catalog loading, cached solving, and market-price
 * coordination. Contains zero Minecraft client dependencies.
 */
public final class ShardFusionService {
    private static final String[] CATALOG_URLS = {
        "https://repo.lunaciia.top/market/fusion-data.json.gz",
        "https://raw.githubusercontent.com/Campionnn/SkyShards/master/public/fusion-data.json"
    };
    private static final long MARKET_SYNC_WINDOW_MS = 10 * 60_000L;
    private static final int MAX_CACHE_ENTRIES = 16;

    private record CacheKey(long catalogRevision, long marketRevision, ShardFusionParams params) {}

    private static volatile ShardCatalog activeCatalog;
    private static volatile long catalogRevision = 1L;
    private static volatile long lastUsedAt;
    private static final Object CATALOG_LOCK = new Object();
    private static final AtomicBoolean refreshInFlight = new AtomicBoolean();

    private static final Map<CacheKey, ShardFusionSolver.SolveTable> SOLVE_CACHE =
            new LinkedHashMap<>(MAX_CACHE_ENTRIES, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(
                        Map.Entry<CacheKey, ShardFusionSolver.SolveTable> eldest) {
                    return size() > MAX_CACHE_ENTRIES;
                }
            };

    private ShardFusionService() {}

    public static ShardCatalog catalog() {
        touchUsage();
        return getOrLoadCatalog();
    }

    public static ShardFusionSolver.SolveTable solveAll() {
        return solveAll(ShardFusionParams.DEFAULT);
    }

    public static ShardFusionSolver.SolveTable solveAll(ShardFusionParams params) {
        touchUsage();
        ShardFusionParams effective = params == null ? ShardFusionParams.DEFAULT : params;
        ShardCatalog cat = getOrLoadCatalog();
        long catRev = catalogRevision;
        MarketPrices prices = MarketPriceService.snapshot();
        long priceRev = MarketPriceService.revision();
        CacheKey key = new CacheKey(catRev, priceRev, effective);
        synchronized (SOLVE_CACHE) {
            ShardFusionSolver.SolveTable cached = SOLVE_CACHE.get(key);
            if (cached != null) return cached;
        }
        ShardFusionSolver.SolveTable solved = ShardFusionSolver.solveAll(cat, prices, effective);
        synchronized (SOLVE_CACHE) {
            SOLVE_CACHE.put(key, solved);
        }
        return solved;
    }

    public static Optional<ShardFusionSolver.FusionPlan> cheapestPath(String query) {
        return cheapestPath(query, 1, ShardFusionParams.DEFAULT);
    }

    public static Optional<ShardFusionSolver.FusionPlan> cheapestPath(String query, int quantity) {
        return cheapestPath(query, quantity, ShardFusionParams.DEFAULT);
    }

    public static Optional<ShardFusionSolver.FusionPlan> cheapestPath(
            String query, int quantity, ShardFusionParams params) {
        touchUsage();
        if (query == null || query.isBlank()) return Optional.empty();
        ShardFusionSolver.SolveTable table = solveAll(params);
        Optional<ShardDefinition> shard = table.catalog().find(query);
        if (shard.isEmpty()) return Optional.empty();
        return Optional.ofNullable(
                ShardFusionSolver.plan(table, shard.get().id(), Math.max(1, quantity)));
    }

    public static List<ShardFusionSolver.AlternativeRoute> alternatives(
            String query, int limit, ShardFusionParams params) {
        touchUsage();
        if (query == null || query.isBlank() || limit <= 0) return List.of();
        ShardFusionSolver.SolveTable table = solveAll(params);
        Optional<ShardDefinition> shard = table.catalog().find(query);
        if (shard.isEmpty()) return List.of();
        return ShardFusionSolver.alternatives(table, shard.get().id(), limit);
    }

    public static List<ShardFusionSolver.ShardFlipOpportunity> topFlips(
            int limit, double minWeeklyVolume, ShardFusionParams params) {
        touchUsage();
        if (limit <= 0) return List.of();
        ShardFusionSolver.SolveTable table = solveAll(params);
        return ShardFusionSolver.topFlips(table, limit, minWeeklyVolume);
    }

    public static boolean hasMarketPrices() {
        MarketPrices prices = MarketPriceService.snapshot();
        return prices != null && !prices.bazaar.isEmpty();
    }

    public static long marketPriceRevision() {
        return MarketPriceService.revision();
    }

    public static boolean needsMarketSync() {
        long used = lastUsedAt;
        return used > 0L && (System.currentTimeMillis() - used) < MARKET_SYNC_WINDOW_MS;
    }

    public static CompletableFuture<ShardCatalog> refreshCatalogAsync() {
        if (!refreshInFlight.compareAndSet(false, true)) {
            return CompletableFuture.completedFuture(getOrLoadCatalog());
        }
        return CompletableFuture.supplyAsync(() -> {
            Exception lastError = null;
            try {
                for (String url : CATALOG_URLS) {
                    try {
                        ShardCatalog fetched = fetchCatalog(url);
                        if (fetched != null
                                && fetched.shardCount() > 0
                                && fetched.recipeCount() > 0) {
                            synchronized (CATALOG_LOCK) {
                                activeCatalog = fetched;
                                catalogRevision++;
                            }
                            synchronized (SOLVE_CACHE) {
                                SOLVE_CACHE.clear();
                            }
                            return fetched;
                        }
                    } catch (Exception e) {
                        lastError = e;
                    }
                }
                if (lastError != null) throw new CompletionException(lastError);
                return getOrLoadCatalog();
            } finally {
                refreshInFlight.set(false);
            }
        });
    }

    private static ShardCatalog fetchCatalog(String url) throws IOException, InterruptedException {
        HttpRequest req =
                HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(30))
                        .header("User-Agent", ItemListHttp.userAgent())
                        .header("Accept-Encoding", "gzip")
                        .build();
        HttpResponse<InputStream> res =
                ItemListHttp.client().send(req, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = res.body()) {
            if (res.statusCode() != 200)
                throw new IOException("HTTP " + res.statusCode() + " from " + url);
            return ShardCatalog.parse(in);
        }
    }

    /**
     * Read the same catalog without starting the market keep-alive window (e.g. offline recipe
     * previews).
     */
    public static ShardCatalog getOrLoadCatalog() {
        ShardCatalog current = activeCatalog;
        if (current != null) return current;
        synchronized (CATALOG_LOCK) {
            if (activeCatalog == null) {
                activeCatalog = ShardCatalog.loadBundled();
            }
            return activeCatalog;
        }
    }

    private static void touchUsage() {
        lastUsedAt = System.currentTimeMillis();
    }
}

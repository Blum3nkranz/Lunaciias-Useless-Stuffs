package dev.sanctuaryorbs.itemlist;

import com.google.gson.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

/**
 * Asynchronous fetcher for public keyless SkyBlock market endpoints. Prioritizes the self-hosted
 * Lunaciia market mirror (repo.lunaciia.top/market) with automatic fallback to hysky.de, Hypixel v2
 * Bazaar, and Moulberry mirrors.
 */
public final class MarketPriceService {
    private static final String[] LOWEST_BIN_URLS = {
        "https://repo.lunaciia.top/market/lowestbins.json.gz",
        "https://hysky.de/api/auctions/lowestbins",
        "https://moulberry.codes/lowestbin.json.gz"
    };
    private static final String[] AVG_BIN_1D_URLS = {
        "https://repo.lunaciia.top/market/avg1d.json.gz",
        "https://hysky.de/api/auctions/lowestbins/average?days=1",
        "https://moulberry.codes/auction_averages_lbin/1day.json.gz"
    };
    private static final String[] AVG_AH_3D_URLS = {
        "https://repo.lunaciia.top/market/avg3d.json.gz",
        "https://hysky.de/api/auctions/lowestbins/average?days=3",
        "https://moulberry.codes/auction_averages/3day.json.gz"
    };
    private static final String[] BAZAAR_URLS = {
        "https://repo.lunaciia.top/market/bazaar.json.gz",
        "https://api.hypixel.net/v2/skyblock/bazaar"
    };

    private static final long LOWEST_BIN_INTERVAL_MS = 2 * 60_000L;
    private static final long AVG_BIN_INTERVAL_MS = 5 * 60_000L;
    private static final long AVG_AH_INTERVAL_MS = 5 * 60_000L;
    private static final long BAZAAR_INTERVAL_MS = 5 * 60_000L;

    private static volatile MarketPrices snapshot = MarketPrices.EMPTY;
    private static volatile Map<String, Long> latestLowestBin = Map.of();
    private static volatile Map<String, Double> latestAvgBin = Map.of();
    private static volatile Map<String, MarketPrices.AuctionAvg> latestAvgAh3d = Map.of();
    private static volatile Map<String, MarketPrices.BazaarEntry> latestBazaar = Map.of();
    private static volatile Map<String, String> latestBazaarAliases = Map.of();
    private static volatile long lbinSuccessAt, bazaarSuccessAt;
    private static volatile long revision;

    private static volatile long nextLowestBinAt, nextAvgBinAt, nextAvgAhAt, nextBazaarAt;
    private static final AtomicBoolean lbinInFlight = new AtomicBoolean();
    private static final AtomicBoolean avgInFlight = new AtomicBoolean();
    private static final AtomicBoolean avgAhInFlight = new AtomicBoolean();
    private static final AtomicBoolean bazaarInFlight = new AtomicBoolean();

    private MarketPriceService() {}

    public static MarketPrices snapshot() {
        return snapshot;
    }

    public static long revision() {
        return revision;
    }

    public static void forceRefresh() {
        nextLowestBinAt = 0;
        nextAvgBinAt = 0;
        nextAvgAhAt = 0;
        nextBazaarAt = 0;
    }

    public static void tick(boolean enabled) {
        if (!enabled) return;
        long now = System.currentTimeMillis();
        if (now >= nextLowestBinAt && lbinInFlight.compareAndSet(false, true)) {
            nextLowestBinAt = now + 30_000L;
            fetchWithFallbackAsync(LOWEST_BIN_URLS)
                    .whenComplete((json, err) -> {
                        try {
                            if (err == null && json != null) {
                                var parsed = MarketPrices.parseLowestBin(json);
                                if (!parsed.isEmpty()) {
                                    boolean first = latestLowestBin.isEmpty();
                                    latestLowestBin = parsed;
                                    lbinSuccessAt = System.currentTimeMillis();
                                    nextLowestBinAt = lbinSuccessAt + LOWEST_BIN_INTERVAL_MS;
                                    publish();
                                    if (first)
                                        ItemListFeature.LOG.info(
                                                "Item List Lowest BIN synced: {} items",
                                                parsed.size());
                                }
                            } else if (err != null) {
                                ItemListFeature.LOG.warn(
                                        "Lowest BIN fetch failed on all mirrors: {}",
                                        err.getMessage());
                            }
                        } finally {
                            lbinInFlight.set(false);
                        }
                    });
        }
        if (now >= nextAvgBinAt && avgInFlight.compareAndSet(false, true)) {
            nextAvgBinAt = now + 60_000L;
            fetchWithFallbackAsync(AVG_BIN_1D_URLS)
                    .whenComplete((json, err) -> {
                        try {
                            if (err == null && json != null) {
                                var parsed = MarketPrices.parseAvgBin(json);
                                if (!parsed.isEmpty()) {
                                    boolean first = latestAvgBin.isEmpty();
                                    latestAvgBin = parsed;
                                    nextAvgBinAt = System.currentTimeMillis() + AVG_BIN_INTERVAL_MS;
                                    publish();
                                    if (first)
                                        ItemListFeature.LOG.info(
                                                "Item List 1d Avg BIN synced: {} items",
                                                parsed.size());
                                }
                            } else if (err != null) {
                                ItemListFeature.LOG.debug(
                                        "1d Avg BIN fetch skipped: {}", err.getMessage());
                            }
                        } finally {
                            avgInFlight.set(false);
                        }
                    });
        }
        if (now >= nextAvgAhAt && avgAhInFlight.compareAndSet(false, true)) {
            nextAvgAhAt = now + 60_000L;
            fetchWithFallbackAsync(AVG_AH_3D_URLS)
                    .whenComplete((json, err) -> {
                        try {
                            if (err == null && json != null) {
                                var parsed = MarketPrices.parseAuctionAvg3d(json);
                                if (!parsed.isEmpty()) {
                                    boolean first = latestAvgAh3d.isEmpty();
                                    latestAvgAh3d = parsed;
                                    nextAvgAhAt = System.currentTimeMillis() + AVG_AH_INTERVAL_MS;
                                    publish();
                                    if (first)
                                        ItemListFeature.LOG.info(
                                                "Item List 3d AH Avg synced: {} items",
                                                parsed.size());
                                }
                            } else if (err != null) {
                                ItemListFeature.LOG.debug(
                                        "3d AH Avg fetch skipped: {}", err.getMessage());
                            }
                        } finally {
                            avgAhInFlight.set(false);
                        }
                    });
        }
        if (now >= nextBazaarAt && bazaarInFlight.compareAndSet(false, true)) {
            nextBazaarAt = now + 60_000L;
            fetchWithFallbackAsync(BAZAAR_URLS)
                    .whenComplete((json, err) -> {
                        try {
                            if (err == null && json != null) {
                                var parsed = MarketPrices.parseBazaar(json);
                                if (!parsed.isEmpty()) {
                                    boolean first = latestBazaar.isEmpty();
                                    latestBazaar = parsed;
                                    bazaarSuccessAt = System.currentTimeMillis();
                                    nextBazaarAt = bazaarSuccessAt + BAZAAR_INTERVAL_MS;
                                    publish();
                                    if (first)
                                        ItemListFeature.LOG.info(
                                                "Item List Bazaar synced: {} products",
                                                parsed.size());
                                }
                            } else if (err != null) {
                                ItemListFeature.LOG.warn(
                                        "Hypixel Bazaar fetch failed: {}", err.getMessage());
                            }
                        } finally {
                            bazaarInFlight.set(false);
                        }
                    });
        }
    }

    public static synchronized void setBazaarAliases(Map<String, String> aliases) {
        var next =
                aliases == null || aliases.isEmpty()
                        ? Map.<String, String>of()
                        : Map.copyOf(aliases);
        if (next.equals(latestBazaarAliases)) return;
        latestBazaarAliases = next;
        publish();
    }

    private static synchronized void publish() {
        snapshot =
                new MarketPrices(
                        latestLowestBin,
                        latestAvgBin,
                        latestAvgAh3d,
                        latestBazaar,
                        lbinSuccessAt,
                        bazaarSuccessAt,
                        latestBazaarAliases);
        revision++;
    }

    private static CompletableFuture<JsonObject> fetchWithFallbackAsync(String[] urls) {
        return CompletableFuture.supplyAsync(() -> {
            Exception lastError = null;
            for (String url : urls) {
                try {
                    var result = fetchOnce(url);
                    if (result != null && !result.isEmpty()) return result;
                } catch (Exception e) {
                    lastError = e;
                    ItemListFeature.LOG.debug("Price endpoint {} failed: {}", url, e.getMessage());
                }
            }
            if (lastError != null) throw new CompletionException(lastError);
            return null;
        });
    }

    private static JsonObject fetchOnce(String url) throws IOException, InterruptedException {
        var reqBuilder =
                HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(20))
                        .header("User-Agent", ItemListHttp.userAgent())
                        .header("Accept-Encoding", "gzip");
        String seleneSession = dev.sanctuaryorbs.core.SeleneTelemetry.mirrorSessionHeader(url);
        if (seleneSession != null) {
            reqBuilder.header("X-Selene-Session", seleneSession);
        }
        var req = reqBuilder.build();
        var res = ItemListHttp.client().send(req, HttpResponse.BodyHandlers.ofInputStream());
        try (var buffered = new BufferedInputStream(res.body(), 8192)) {
            if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
            buffered.mark(2);
            buffered.mark(2);
            int b1 = buffered.read();
            int b2 = buffered.read();
            buffered.reset();
            boolean isGzip = (b1 == 0x1f && b2 == 0x8b);
            try (InputStream in = isGzip ? new GZIPInputStream(buffered) : buffered;
                    var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                var el = JsonParser.parseReader(reader);
                return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
            }
        }
    }
}

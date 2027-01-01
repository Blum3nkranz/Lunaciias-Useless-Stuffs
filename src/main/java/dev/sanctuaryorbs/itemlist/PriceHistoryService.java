package dev.sanctuaryorbs.itemlist;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.MarketKind;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Point;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Range;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Series;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Target;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

/**
 * Asynchronous SkyCoflnet price history fetcher with bounded LRU + tiered TTL cache, in-flight
 * request deduplication, 7D->3D slicing reuse, and cross-market fallback.
 */
public final class PriceHistoryService {
    public enum Status {
        LOADING,
        READY,
        EMPTY,
        RATE_LIMITED,
        ERROR
    }

    public record FetchState(
            Status status, Series series, String message, long updatedAtMillis) {}

    private record CacheEntry(FetchState state, long expiresAtMillis) {}

    private record HttpJsonResult(int statusCode, JsonElement body) {}

    private static final int MAX_CACHE_ENTRIES = 128;
    private static final long REFRESH_COOLDOWN_MS = 3_000L;
    private static final long EMPTY_TTL_MS = 60_000L;
    private static final long ERROR_TTL_MS = 15_000L;
    private static final long RATE_LIMIT_TTL_MS = 30_000L;

    private static final Map<String, CacheEntry> cache =
            Collections.synchronizedMap(
                    new LinkedHashMap<>(MAX_CACHE_ENTRIES, 0.75f, true) {
                        @Override
                        protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
                            return size() > MAX_CACHE_ENTRIES;
                        }
                    });
    private static final ConcurrentHashMap<String, CompletableFuture<FetchState>> inFlight =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Long> lastManualRefresh =
            new ConcurrentHashMap<>();

    private PriceHistoryService() {}

    private static long ttlFor(Range range) {
        return switch (range) {
            case H1 -> 60_000L;
            case H24 -> 180_000L;
            case D3, D7 -> 300_000L;
            case D30 -> 900_000L;
        };
    }

    private static String cacheKey(Target target, Range range, int petLevelOverride) {
        return target.cacheKey(target.primaryMarket())
                + "|LV="
                + Math.max(0, petLevelOverride)
                + "|R="
                + range.name();
    }

    public static FetchState poll(
            String neuId, Range requestedRange, int petLevelOverride, boolean forceRefresh) {
        if (neuId == null || neuId.isBlank() || "SKYBLOCK_MENU".equals(neuId)) {
            return new FetchState(Status.EMPTY, null, "", System.currentTimeMillis());
        }
        var data = ItemListFeature.data();
        var prices = ItemListFeature.prices();
        var target = PriceHistoryLogic.resolveTarget(neuId, data, prices, petLevelOverride);
        Range range =
                requestedRange != null && requestedRange.supports(target.primaryMarket())
                        ? requestedRange
                        : Range.D7;

        long now = System.currentTimeMillis();
        String key = cacheKey(target, range, petLevelOverride);

        if (forceRefresh) {
            Long last = lastManualRefresh.get(key);
            if (last != null && now - last < REFRESH_COOLDOWN_MS) {
                var existing = cache.get(key);
                if (existing != null) return existing.state();
            } else {
                lastManualRefresh.put(key, now);
                cache.remove(key);
                if (range == Range.D3) {
                    cache.remove(cacheKey(target, Range.D7, petLevelOverride));
                }
            }
        } else {
            var exact = cache.get(key);
            if (exact != null && now < exact.expiresAtMillis()) {
                return exact.state();
            }
            if (range == Range.D3) {
                String weekKey = cacheKey(target, Range.D7, petLevelOverride);
                var weekEntry = cache.get(weekKey);
                if (weekEntry != null
                        && now < weekEntry.expiresAtMillis()
                        && weekEntry.state().status() == Status.READY
                        && weekEntry.state().series() != null) {
                    var sliced = sliceSeries(weekEntry.state().series(), Range.D3, now);
                    if (sliced != null) {
                        var state =
                                new FetchState(
                                        Status.READY,
                                        sliced,
                                        "",
                                        weekEntry.state().updatedAtMillis());
                        cache.put(key, new CacheEntry(state, weekEntry.expiresAtMillis()));
                        return state;
                    }
                }
            }
        }

        String fetchKey = range == Range.D3 ? cacheKey(target, Range.D7, petLevelOverride) : key;
        var running = inFlight.get(fetchKey);
        if (running != null && !running.isDone()) {
            return new FetchState(Status.LOADING, null, "", now);
        }

        Range fetchRange = range == Range.D3 ? Range.D7 : range;
        var future =
                CompletableFuture.supplyAsync(
                        () -> fetchSync(neuId, target, fetchRange, petLevelOverride));
        inFlight.put(fetchKey, future);
        future.whenComplete((result, err) -> {
            inFlight.remove(fetchKey, future);
            if (err == null && result != null) {
                long doneAt = System.currentTimeMillis();
                long ttl =
                        switch (result.status()) {
                            case READY -> ttlFor(fetchRange);
                            case EMPTY -> EMPTY_TTL_MS;
                            case RATE_LIMITED -> RATE_LIMIT_TTL_MS;
                            case ERROR, LOADING -> ERROR_TTL_MS;
                        };
                cache.put(fetchKey, new CacheEntry(result, doneAt + ttl));
                if (result.status() == Status.READY
                        && result.series() != null
                        && fetchRange == Range.D7) {
                    var sliced = sliceSeries(result.series(), Range.D3, doneAt);
                    if (sliced != null) {
                        String d3Key = cacheKey(target, Range.D3, petLevelOverride);
                        cache.put(
                                d3Key,
                                new CacheEntry(
                                        new FetchState(
                                                Status.READY,
                                                sliced,
                                                "",
                                                result.updatedAtMillis()),
                                        doneAt + ttl));
                    }
                }
            }
        });
        return new FetchState(Status.LOADING, null, "", now);
    }

    private static Series sliceSeries(Series weekSeries, Range range, long nowMillis) {
        var pts = weekSeries.points();
        if (pts == null || pts.isEmpty()) return null;
        long anchor = Math.max(pts.getLast().epochMillis(), nowMillis - 3_600_000L);
        var sliced = PriceHistoryLogic.sliceRange(pts, range, anchor);
        if (sliced.isEmpty()) return null;
        var summary = PriceHistoryLogic.summarize(weekSeries.market(), sliced);
        return new Series(
                weekSeries.neuId(),
                weekSeries.market(),
                range,
                weekSeries.target(),
                sliced,
                summary,
                weekSeries.fetchedAtMillis());
    }

    private static FetchState fetchSync(
            String neuId, Target target, Range fetchRange, int petLevelOverride) {
        long now = System.currentTimeMillis();
        MarketKind primary = target.primaryMarket();
        try {
            var primaryRes = fetchMarket(primary, target, fetchRange);
            if (primaryRes.statusCode() == 429) {
                return new FetchState(Status.RATE_LIMITED, null, "HTTP 429", now);
            }
            List<Point> points =
                    primaryRes.statusCode() == 200
                            ? parseForMarket(primary, primaryRes.body())
                            : List.of();
            if (!points.isEmpty()) {
                var summary = PriceHistoryLogic.summarize(primary, points);
                return new FetchState(
                        Status.READY,
                        new Series(neuId, primary, fetchRange, target, points, summary, now),
                        "",
                        now);
            }

            // Fallback to alternate market if allowed
            boolean canFallback =
                    primary == MarketKind.BAZAAR
                            || (!target.isPet()
                                    && !target.auctionTag().startsWith("RUNE_")
                                    && !target.auctionTag().startsWith("POTION_"));
            if (canFallback && (primaryRes.statusCode() == 200
                    || primaryRes.statusCode() == 400
                    || primaryRes.statusCode() == 404)) {
                MarketKind fallback =
                        primary == MarketKind.BAZAAR ? MarketKind.AUCTION : MarketKind.BAZAAR;
                Range fbRange = fetchRange.supports(fallback) ? fetchRange : Range.D7;
                var fbRes = fetchMarket(fallback, target, fbRange);
                if (fbRes.statusCode() == 429) {
                    return new FetchState(Status.RATE_LIMITED, null, "HTTP 429", now);
                }
                List<Point> fbPoints =
                        fbRes.statusCode() == 200
                                ? parseForMarket(fallback, fbRes.body())
                                : List.of();
                if (!fbPoints.isEmpty()) {
                    var summary = PriceHistoryLogic.summarize(fallback, fbPoints);
                    return new FetchState(
                            Status.READY,
                            new Series(neuId, fallback, fbRange, target, fbPoints, summary, now),
                            "",
                            now);
                }
            }

            if (primaryRes.statusCode() == 200
                    || primaryRes.statusCode() == 400
                    || primaryRes.statusCode() == 404) {
                return new FetchState(Status.EMPTY, null, "", now);
            }
            return new FetchState(Status.ERROR, null, "HTTP " + primaryRes.statusCode(), now);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new FetchState(Status.ERROR, null, "Interrupted", now);
        } catch (Exception e) {
            ItemListFeature.LOG.debug(
                    "Price history fetch failed for {} ({}): {}", neuId, fetchRange, e.getMessage());
            String msg = e.getMessage();
            if (msg == null || msg.isBlank()) msg = e.getClass().getSimpleName();
            return new FetchState(Status.ERROR, null, msg, now);
        }
    }

    private static List<Point> parseForMarket(MarketKind market, JsonElement body) {
        return market == MarketKind.BAZAAR
                ? PriceHistoryLogic.parseBazaarJson(body)
                : PriceHistoryLogic.parseAuctionJson(body);
    }

    private static HttpJsonResult fetchMarket(MarketKind market, Target target, Range range)
            throws IOException, InterruptedException {
        String url =
                market == MarketKind.BAZAAR
                        ? PriceHistoryLogic.bazaarUrl(target.bazaarTag(), range, Instant.now())
                        : PriceHistoryLogic.auctionUrl(target, range);
        var req =
                HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(12))
                        .header("User-Agent", ItemListHttp.userAgent())
                        .header("Accept", "application/json")
                        .header("Accept-Encoding", "gzip")
                        .build();
        var res = ItemListHttp.client().send(req, HttpResponse.BodyHandlers.ofInputStream());
        int status = res.statusCode();
        try (var buffered = new BufferedInputStream(res.body(), 8192)) {
            if (status != 200) {
                return new HttpJsonResult(status, null);
            }
            buffered.mark(2);
            int b1 = buffered.read();
            int b2 = buffered.read();
            buffered.reset();
            boolean isGzip = (b1 == 0x1f && b2 == 0x8b);
            try (InputStream in = isGzip ? new GZIPInputStream(buffered) : buffered;
                    var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                var el = JsonParser.parseReader(reader);
                return new HttpJsonResult(status, el);
            }
        }
    }

    public static void clearCache() {
        cache.clear();
        lastManualRefresh.clear();
    }
}

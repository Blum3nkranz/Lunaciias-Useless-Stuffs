package dev.sanctuaryorbs.itemlist;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.MarketKind;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Point;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Range;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Summary;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Target;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.YAxis;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Pure SkyCoflnet price history mapping, URL building, JSON parsing, range slicing, statistics, Y
 * axis scaling, and hover snapping. Zero Minecraft dependencies.
 */
public final class PriceHistoryLogic {
    private static final String API_BASE = "https://sky.coflnet.com/api";
    private static final String WEB_BASE = "https://sky.coflnet.com/item/";

    private static final String[] PET_RARITIES = {
        "COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"
    };

    private static final Pattern PLUS_LEVEL = Pattern.compile("^(.+)\\+(\\d+)$");
    private static final Pattern SEMI_INT = Pattern.compile("^([A-Z0-9_]+);(\\d+)$");
    private static final Pattern RUNE_PATTERN = Pattern.compile("^([A-Z0-9_]+)_RUNE;(\\d+)$");
    private static final Pattern POTION_PATTERN = Pattern.compile("^POTION_([A-Z0-9_]+);(\\d+)$");
    private static final Pattern COLON_VARIANT =
            Pattern.compile(
                    "^(INK_SACK|LOG|LOG_2|RAW_FISH|STAINED_CLAY|STAINED_GLASS|WOOL)-(\\d+)$");

    private PriceHistoryLogic() {}

    public static Target resolveTarget(
            String neuId, NeuData data, MarketPrices prices, int petLevelOverride) {
        if (neuId == null || neuId.isBlank()) {
            return new Target(MarketKind.AUCTION, "", "", "", 0, false, false, "");
        }
        String baseId = neuId.trim();
        int extractedLevel = 0;
        var plus = PLUS_LEVEL.matcher(baseId);
        if (plus.matches()) {
            baseId = plus.group(1);
            try {
                extractedLevel = Integer.parseInt(plus.group(2));
            } catch (NumberFormatException ignored) {
                extractedLevel = 0;
            }
        }
        int petLevel = petLevelOverride >= 0 ? petLevelOverride : extractedLevel;

        String rawBz = prices != null ? prices.rawBazaarId(baseId, data) : "";
        boolean hasLiveBz = prices != null && prices.bazaar(baseId) != null;

        String shardBz = "";
        if (data != null) {
            shardBz = data.shardBazaarByNeuId.getOrDefault(baseId, "");
            if (shardBz.isEmpty()
                    && baseId.startsWith("ATTRIBUTE_SHARD_")
                    && baseId.indexOf(';') < 0) {
                shardBz = data.shardBazaarByNeuId.getOrDefault(baseId + ";1", "");
            }
        }

        boolean isPet = false;
        boolean supportsLv200 = false;
        boolean isEnchantBook = false;
        String auctionTag = baseId;
        String auctionRarity = "";
        String bzTag = !rawBz.isEmpty() ? rawBz : shardBz;

        var rune = RUNE_PATTERN.matcher(baseId);
        var potion = POTION_PATTERN.matcher(baseId);
        var semi = SEMI_INT.matcher(baseId);

        if (rune.matches()) {
            auctionTag = "RUNE_" + rune.group(1);
        } else if (potion.matches()) {
            auctionTag = "POTION_" + potion.group(1).toLowerCase(Locale.ROOT);
        } else if (semi.matches()) {
            String prefix = semi.group(1);
            int num = Integer.parseInt(semi.group(2));
            boolean petMatch = num >= 0 && num <= 5 && isPetItem(data, baseId, prefix, petLevelOverride);
            if (petMatch) {
                isPet = true;
                auctionTag = "PET_" + prefix;
                auctionRarity = PET_RARITIES[num];
                supportsLv200 = "GOLDEN_DRAGON".equals(prefix) || "JADE_DRAGON".equals(prefix);
            } else if (!baseId.startsWith("ATTRIBUTE_SHARD_")) {
                isEnchantBook = true;
                if (bzTag.isEmpty()) {
                    bzTag = "ENCHANTMENT_" + prefix + "_" + num;
                }
            }
        }

        if (bzTag.isEmpty()) {
            var colon = COLON_VARIANT.matcher(baseId);
            if (colon.matches()) {
                bzTag = colon.group(1) + ":" + colon.group(2);
            } else {
                bzTag = baseId;
            }
        }

        MarketKind primaryMarket =
                (hasLiveBz || !shardBz.isEmpty() || isEnchantBook)
                        ? MarketKind.BAZAAR
                        : MarketKind.AUCTION;
        if (isPet) {
            primaryMarket = MarketKind.AUCTION;
        }
        String webTag = primaryMarket == MarketKind.BAZAAR ? bzTag : auctionTag;
        return new Target(
                primaryMarket,
                bzTag,
                auctionTag,
                auctionRarity,
                isPet ? Math.max(0, petLevel) : 0,
                isPet,
                supportsLv200,
                webTag);
    }

    private static boolean isPetItem(
            NeuData data, String neuId, String petType, int petLevelOverride) {
        if (petType == null || petType.isEmpty()) return false;
        if (data != null) {
            if (data.petNumbers != null && data.petNumbers.has(petType)) return true;
            var item = data.items.get(neuId);
            if (item != null) {
                String clean = item.cleanName();
                if (clean != null && clean.startsWith("[Lvl")) return true;
            }
            return false;
        }
        // Fallback without loaded NeuData (e.g., unit tests passing null data)
        if (petLevelOverride > 0) return true;
        return "GOLDEN_DRAGON".equals(petType)
                || "JADE_DRAGON".equals(petType)
                || "ENDER_DRAGON".equals(petType)
                || "BLACK_CAT".equals(petType);
    }

    public static String encodePathSegment(String value) {
        if (value == null) return "";
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static String bazaarUrl(String tag, Range range, Instant now) {
        String enc = encodePathSegment(tag);
        Range r = range == null ? Range.D7 : range;
        return switch (r) {
            case H1 -> API_BASE + "/bazaar/" + enc + "/history/hour";
            case H24 -> API_BASE + "/bazaar/" + enc + "/history/day";
            case D3, D7 -> API_BASE + "/bazaar/" + enc + "/history/week";
            case D30 -> {
                Instant end = (now == null ? Instant.now() : now);
                Instant start = end.minus(Duration.ofDays(30));
                String fmtStart = DateTimeFormatter.ISO_INSTANT.format(start);
                String fmtEnd = DateTimeFormatter.ISO_INSTANT.format(end);
                yield API_BASE + "/bazaar/" + enc + "/history?start=" + fmtStart + "&end=" + fmtEnd;
            }
        };
    }

    public static String auctionUrl(Target target, Range range) {
        if (target == null) return "";
        String enc = encodePathSegment(target.auctionTag());
        Range r = range == null ? Range.D7 : range;
        String seg =
                switch (r) {
                    case H1, H24 -> "day";
                    case D3, D7 -> "week";
                    case D30 -> "month";
                };
        var sb = new StringBuilder(API_BASE).append("/item/price/").append(enc).append("/history/").append(seg);
        boolean hasQuery = false;
        if (target.auctionRarity() != null && !target.auctionRarity().isEmpty()) {
            sb.append("?Rarity=").append(encodePathSegment(target.auctionRarity()));
            hasQuery = true;
        }
        if (target.isPet() && target.petLevel() > 0) {
            sb.append(hasQuery ? '&' : '?').append("PetLevel=").append(target.petLevel());
        }
        return sb.toString();
    }

    public static String webUrl(Target target) {
        if (target == null || target.webItemTag() == null || target.webItemTag().isEmpty()) {
            return "https://sky.coflnet.com/";
        }
        var sb = new StringBuilder(WEB_BASE).append(encodePathSegment(target.webItemTag()));
        if (target.primaryMarket() == MarketKind.AUCTION
                && target.auctionRarity() != null
                && !target.auctionRarity().isEmpty()) {
            sb.append("?Rarity=").append(encodePathSegment(target.auctionRarity()));
        }
        return sb.toString();
    }

    public static long parseIsoUtcMillis(String raw) {
        if (raw == null || raw.isBlank()) return -1L;
        String s = raw.trim();
        try {
            if (s.endsWith("Z") || s.indexOf('+', 10) > 0 || (s.length() > 19 && s.lastIndexOf('-') > 18)) {
                return Instant.parse(s).toEpochMilli();
            }
            return LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli();
        } catch (RuntimeException e) {
            return -1L;
        }
    }

    public static List<Point> parseBazaarJson(JsonElement root) {
        if (root == null || !root.isJsonArray()) return List.of();
        var byTime = new TreeMap<Long, Point>();
        for (var el : root.getAsJsonArray()) {
            if (!el.isJsonObject()) continue;
            var obj = el.getAsJsonObject();
            String ts = readString(obj, "timestamp");
            if (ts.isEmpty()) ts = readString(obj, "timeStamp");
            long millis = parseIsoUtcMillis(ts);
            if (millis < 0) continue;

            double buy = readPositiveDouble(obj, "buy");
            double sell = readPositiveDouble(obj, "sell");
            if (buy <= 0 && sell <= 0) continue;

            double maxBuy = readPositiveDouble(obj, "maxBuy");
            double minSell = readPositiveDouble(obj, "minSell");
            double buyVol = readNonNegativeDouble(obj, "buyVolume");
            double sellVol = readNonNegativeDouble(obj, "sellVolume");

            double low = minSell > 0 ? minSell : (sell > 0 ? sell : buy);
            double high = maxBuy > 0 ? maxBuy : (buy > 0 ? buy : sell);
            if (high < low) {
                double tmp = high;
                high = low;
                low = tmp;
            }
            byTime.put(millis, new Point(millis, buy, sell, low, high, buyVol, sellVol));
        }
        return byTime.isEmpty() ? List.of() : List.copyOf(byTime.values());
    }

    public static List<Point> parseAuctionJson(JsonElement root) {
        if (root == null || !root.isJsonArray()) return List.of();
        var byTime = new TreeMap<Long, Point>();
        for (var el : root.getAsJsonArray()) {
            if (!el.isJsonObject()) continue;
            var obj = el.getAsJsonObject();
            String ts = readString(obj, "time");
            if (ts.isEmpty()) ts = readString(obj, "timestamp");
            long millis = parseIsoUtcMillis(ts);
            if (millis < 0) continue;

            double avg = readPositiveDouble(obj, "avg");
            double min = readPositiveDouble(obj, "min");
            double max = readPositiveDouble(obj, "max");
            if (avg <= 0 && min <= 0 && max <= 0) continue;

            double vol = readNonNegativeDouble(obj, "volume");
            double primary = avg > 0 ? avg : (min > 0 ? min : max);
            double secondary = min > 0 ? min : primary;
            double low = min > 0 ? min : primary;
            double high = max > 0 ? max : primary;
            if (high < low) {
                double tmp = high;
                high = low;
                low = tmp;
            }
            byTime.put(millis, new Point(millis, primary, secondary, low, high, vol, 0));
        }
        return byTime.isEmpty() ? List.of() : List.copyOf(byTime.values());
    }

    public static List<Point> sliceRange(List<Point> sortedPoints, Range range, long nowMillis) {
        if (sortedPoints == null || sortedPoints.isEmpty() || range == null) {
            return List.of();
        }
        long cutoff = nowMillis - range.durationMillis();
        var out = new ArrayList<Point>(sortedPoints.size());
        for (var p : sortedPoints) {
            if (p.epochMillis() >= cutoff) out.add(p);
        }
        return List.copyOf(out);
    }

    public static Summary summarize(MarketKind market, List<Point> points) {
        if (points == null || points.isEmpty()) return null;
        double latestPrimary = 0;
        double latestSecondary = 0;
        for (int i = points.size() - 1; i >= 0; i--) {
            var p = points.get(i);
            if (latestPrimary <= 0 && p.primary() > 0) latestPrimary = p.primary();
            if (latestSecondary <= 0 && p.secondary() > 0) latestSecondary = p.secondary();
            if (latestPrimary > 0 && latestSecondary > 0) break;
        }
        double firstPrimary = 0;
        for (var p : points) {
            if (p.primary() > 0) {
                firstPrimary = p.primary();
                break;
            }
        }
        double changePercent =
                firstPrimary > 0 && latestPrimary > 0
                        ? ((latestPrimary - firstPrimary) / firstPrimary) * 100.0
                        : 0.0;

        double periodHigh = 0;
        double periodLow = Double.POSITIVE_INFINITY;
        double totalVolume = 0;
        for (var p : points) {
            double hi = maxPositive(p.high(), maxPositive(p.primary(), p.secondary()));
            double lo = minPositive(p.low(), minPositive(p.secondary(), p.primary()));
            if (hi > periodHigh) periodHigh = hi;
            if (lo > 0 && lo < periodLow) periodLow = lo;
            if (market == MarketKind.AUCTION) {
                totalVolume += p.volume();
            }
        }
        if (market == MarketKind.BAZAAR) {
            var last = points.getLast();
            totalVolume = last.volume() + last.secondaryVolume();
        }
        if (!Double.isFinite(periodLow)) periodLow = 0;

        double spreadPercent = 0;
        if (market == MarketKind.BAZAAR && latestPrimary > 0 && latestSecondary > 0) {
            spreadPercent = ((latestPrimary - latestSecondary) / latestPrimary) * 100.0;
        }
        long firstMillis = points.getFirst().epochMillis();
        long lastMillis = points.getLast().epochMillis();
        double spanDays = Math.max(1.0 / 24.0, (lastMillis - firstMillis) / 86_400_000.0);
        double avgDailyVolume = totalVolume / spanDays;

        return new Summary(
                latestPrimary,
                latestSecondary,
                changePercent,
                periodHigh,
                periodLow,
                spreadPercent,
                totalVolume,
                avgDailyVolume,
                firstMillis,
                lastMillis);
    }

    public static YAxis computeYAxis(
            List<Point> points,
            boolean showPrimary,
            boolean showSecondary,
            boolean showHigh,
            boolean showBand) {
        if (points == null || points.isEmpty()) {
            return new YAxis(0, 1, new double[] {0, 1.0 / 3, 2.0 / 3, 1});
        }
        double minVal = Double.POSITIVE_INFINITY;
        double maxVal = Double.NEGATIVE_INFINITY;
        for (var p : points) {
            if (showPrimary && isPositive(p.primary())) {
                minVal = Math.min(minVal, p.primary());
                maxVal = Math.max(maxVal, p.primary());
            }
            if (showSecondary && isPositive(p.secondary())) {
                minVal = Math.min(minVal, p.secondary());
                maxVal = Math.max(maxVal, p.secondary());
            }
            if (showHigh && isPositive(p.high())) {
                minVal = Math.min(minVal, p.high());
                maxVal = Math.max(maxVal, p.high());
            }
            if (showBand) {
                if (isPositive(p.low())) {
                    minVal = Math.min(minVal, p.low());
                    maxVal = Math.max(maxVal, p.low());
                }
                if (isPositive(p.high())) {
                    minVal = Math.min(minVal, p.high());
                    maxVal = Math.max(maxVal, p.high());
                }
            }
        }
        if (!Double.isFinite(minVal) || !Double.isFinite(maxVal)) {
            return new YAxis(0, 1, new double[] {0, 1.0 / 3, 2.0 / 3, 1});
        }
        double pad =
                maxVal > minVal
                        ? (maxVal - minVal) * 0.08
                        : Math.max(Math.abs(minVal) * 0.05, 1.0);
        double lo = Math.max(0.0, minVal - pad);
        double hi = maxVal + pad;
        if (hi <= lo) hi = lo + 1.0;
        double span = hi - lo;
        return new YAxis(lo, hi, new double[] {lo, lo + span / 3.0, lo + span * 2.0 / 3.0, hi});
    }

    public static int nearestIndex(List<Point> points, double normalizedX) {
        if (points == null || points.isEmpty()) return -1;
        int n = points.size();
        if (n == 1) return 0;
        double clamped = Math.max(0.0, Math.min(1.0, normalizedX));
        long first = points.getFirst().epochMillis();
        long last = points.getLast().epochMillis();
        if (last <= first) {
            return (int) Math.round(clamped * (n - 1));
        }
        long target = first + Math.round(clamped * (last - first));
        int lo = 0;
        int hi = n - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (points.get(mid).epochMillis() < target) lo = mid + 1;
            else hi = mid;
        }
        if (lo > 0) {
            long dPrev = Math.abs(target - points.get(lo - 1).epochMillis());
            long dCurr = Math.abs(points.get(lo).epochMillis() - target);
            if (dPrev <= dCurr) return lo - 1;
        }
        return lo;
    }

    public static double maxVolume(List<Point> points, MarketKind market) {
        double max = 0;
        for (var p : points) {
            double v = market == MarketKind.BAZAAR ? p.volume() + p.secondaryVolume() : p.volume();
            if (Double.isFinite(v) && v > max) max = v;
        }
        return max;
    }

    public static List<Point> sortAscending(List<Point> points) {
        var copy = new ArrayList<>(points);
        copy.sort(Comparator.comparingLong(Point::epochMillis));
        return List.copyOf(copy);
    }

    private static String readString(JsonObject obj, String key) {
        var el = obj.get(key);
        if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
            return el.getAsString();
        }
        return "";
    }

    private static double readPositiveDouble(JsonObject obj, String key) {
        var el = obj.get(key);
        if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
            double v = el.getAsDouble();
            return Double.isFinite(v) && v > 0 ? v : 0;
        }
        return 0;
    }

    private static double readNonNegativeDouble(JsonObject obj, String key) {
        var el = obj.get(key);
        if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
            double v = el.getAsDouble();
            return Double.isFinite(v) && v >= 0 ? v : 0;
        }
        return 0;
    }

    private static boolean isPositive(double v) {
        return Double.isFinite(v) && v > 0;
    }

    private static double maxPositive(double a, double b) {
        return Math.max(isPositive(a) ? a : 0, isPositive(b) ? b : 0);
    }

    private static double minPositive(double a, double b) {
        boolean pa = isPositive(a);
        boolean pb = isPositive(b);
        if (pa && pb) return Math.min(a, b);
        if (pa) return a;
        if (pb) return b;
        return 0;
    }
}

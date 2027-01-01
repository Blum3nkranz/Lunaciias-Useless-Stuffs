package dev.sanctuaryorbs.itemlist;

import java.util.List;

/** Pure immutable data model for SkyCoflnet multi-day price trend history. */
public final class PriceHistoryData {
    public enum MarketKind {
        BAZAAR,
        AUCTION
    }

    public enum Range {
        H1("1H", 3_600_000L, true, false),
        H24("24H", 24L * 3_600_000L, true, true),
        D3("3D", 3L * 24 * 3_600_000L, true, true),
        D7("7D", 7L * 24 * 3_600_000L, true, true),
        D30("30D", 30L * 24 * 3_600_000L, true, true);

        private final String label;
        private final long durationMillis;
        private final boolean bazaarSupported;
        private final boolean auctionSupported;

        Range(String label, long durationMillis, boolean bazaarSupported, boolean auctionSupported) {
            this.label = label;
            this.durationMillis = durationMillis;
            this.bazaarSupported = bazaarSupported;
            this.auctionSupported = auctionSupported;
        }

        public String label() {
            return label;
        }

        public long durationMillis() {
            return durationMillis;
        }

        public boolean supports(MarketKind market) {
            return market == MarketKind.BAZAAR ? bazaarSupported : auctionSupported;
        }

        public static Range parse(String raw) {
            if (raw != null && !raw.isBlank()) {
                for (var r : values()) {
                    if (r.label.equalsIgnoreCase(raw.trim()) || r.name().equalsIgnoreCase(raw.trim())) {
                        return r;
                    }
                }
            }
            return D7;
        }

        public static List<Range> forMarket(MarketKind market) {
            return market == MarketKind.BAZAAR
                    ? List.of(H1, H24, D3, D7, D30)
                    : List.of(H24, D3, D7, D30);
        }
    }

    public record Target(
            MarketKind primaryMarket,
            String bazaarTag,
            String auctionTag,
            String auctionRarity,
            int petLevel,
            boolean isPet,
            boolean supportsLv200,
            String webItemTag) {
        public String cacheKey(MarketKind market) {
            if (market == MarketKind.BAZAAR) {
                return "BZ:" + (bazaarTag == null ? "" : bazaarTag);
            }
            return "AH:"
                    + (auctionTag == null ? "" : auctionTag)
                    + "|R="
                    + (auctionRarity == null ? "" : auctionRarity)
                    + "|L="
                    + Math.max(0, petLevel);
        }
    }

    public record Point(
            long epochMillis,
            double primary,
            double secondary,
            double low,
            double high,
            double volume,
            double secondaryVolume) {}

    public record Summary(
            double latestPrimary,
            double latestSecondary,
            double changePercent,
            double periodHigh,
            double periodLow,
            double spreadPercent,
            double totalVolume,
            double avgDailyVolume,
            long firstMillis,
            long lastMillis) {}

    public record Series(
            String neuId,
            MarketKind market,
            Range range,
            Target target,
            List<Point> points,
            Summary summary,
            long fetchedAtMillis) {}

    public record YAxis(double min, double max, double[] ticks) {}

    private PriceHistoryData() {}
}

package dev.sanctuaryorbs.itemlist;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.MarketKind;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Point;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Range;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PriceHistoryLogicTest {
    @TempDir Path temp;

    @Test
    void preservesRawBazaarProductIdAndKeepsSixArgCompat() {
        var bzRoot =
                JsonParser.parseString(
                                """
                                {"success":true,"products":{
                                  "INK_SACK:3":{"quick_status":{"buyPrice":16.0,"sellPrice":2.1,"buyMovingWeek":100,"sellMovingWeek":200}},
                                  "ENCHANTMENT_ULTIMATE_WISDOM_5":{"quick_status":{"buyPrice":3300000,"sellPrice":2990000,"buyMovingWeek":50,"sellMovingWeek":40}}
                                }}
                                """)
                        .getAsJsonObject();
        var bz = MarketPrices.parseBazaar(bzRoot);
        var prices = new MarketPrices(Map.of(), Map.of(), bz, 1L, 1L);
        assertEquals("INK_SACK:3", prices.rawBazaarId("INK_SACK-3", null));
        assertEquals(
                "ENCHANTMENT_ULTIMATE_WISDOM_5",
                prices.rawBazaarId("ULTIMATE_WISDOM;5", null));

        // Legacy 6-arg constructor still works with empty rawProductId
        var legacy = new MarketPrices.BazaarEntry(10, 9, 10, 9, 100, 100);
        assertEquals("", legacy.rawProductId());
    }

    @Test
    void resolvesTargetsAndBuildsEncodedUrlsAcrossMarkets() throws Exception {
        Path file = temp.resolve("repo.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(zip, "items/ENDER_DRAGON;4.json",
                    "{\"internalname\":\"ENDER_DRAGON;4\",\"displayname\":\"§7[Lvl {LVL}] §6Ender Dragon\"}");
            write(zip, "items/GOLDEN_DRAGON;4.json",
                    "{\"internalname\":\"GOLDEN_DRAGON;4\",\"displayname\":\"§7[Lvl {LVL}] §6Golden Dragon\"}");
            write(zip, "items/HYPERION.json",
                    "{\"internalname\":\"HYPERION\",\"displayname\":\"§6Hyperion\"}");
            write(zip, "items/ATTRIBUTE_SHARD_NIGHT_SQUID;1.json",
                    "{\"internalname\":\"ATTRIBUTE_SHARD_NIGHT_SQUID;1\",\"displayname\":\"§9Night Squid Shard\"}");
            write(zip, "constants/petnums.json", "{\"ENDER_DRAGON\":{},\"GOLDEN_DRAGON\":{}}");
            write(zip, "constants/attribute_shards.json", "{\"ATTRIBUTE_SHARD_NIGHT_SQUID;1\":{\"displayName\":\"Night Squid Shard\",\"bazaarName\":\"SHARD_NIGHT_SQUID\"}}");
        }
        var data = NeuData.readZip(file);
        var bzRoot =
                JsonParser.parseString(
                                """
                                {"success":true,"products":{
                                  "INK_SACK:3":{"quick_status":{"buyPrice":16,"sellPrice":2}},
                                  "ENCHANTMENT_ULTIMATE_WISDOM_5":{"quick_status":{"buyPrice":3300000,"sellPrice":2990000}}
                                }}
                                """)
                        .getAsJsonObject();
        var prices =
                new MarketPrices(Map.of(), Map.of(), MarketPrices.parseBazaar(bzRoot), 1L, 1L)
                        .withBazaarAliases(data.shardBazaarByNeuId);

        // BZ with colon
        var cocoa = PriceHistoryLogic.resolveTarget("INK_SACK-3", data, prices, 0);
        assertEquals(MarketKind.BAZAAR, cocoa.primaryMarket());
        assertEquals("INK_SACK:3", cocoa.bazaarTag());
        assertEquals(
                "https://sky.coflnet.com/api/bazaar/INK_SACK%3A3/history/week",
                PriceHistoryLogic.bazaarUrl(cocoa.bazaarTag(), Range.D7, Instant.EPOCH));

        // BZ 30D query URL
        String d30Url =
                PriceHistoryLogic.bazaarUrl(
                        "BOOSTER_COOKIE", Range.D30, Instant.parse("2026-12-31T00:00:00Z"));
        assertTrue(d30Url.contains("start=2026-12-01T00:00:00Z"));
        assertTrue(d30Url.contains("end=2026-12-31T00:00:00Z"));

        // Enchanted book
        var book = PriceHistoryLogic.resolveTarget("ULTIMATE_WISDOM;5", data, prices, 0);
        assertEquals(MarketKind.BAZAAR, book.primaryMarket());
        assertEquals("ENCHANTMENT_ULTIMATE_WISDOM_5", book.bazaarTag());

        // Shard alias fallback
        var shard = PriceHistoryLogic.resolveTarget("ATTRIBUTE_SHARD_NIGHT_SQUID;1", data, prices, 0);
        assertEquals(MarketKind.BAZAAR, shard.primaryMarket());

        // AH standard item
        var hyp = PriceHistoryLogic.resolveTarget("HYPERION", data, prices, 0);
        assertEquals(MarketKind.AUCTION, hyp.primaryMarket());
        assertEquals(
                "https://sky.coflnet.com/api/item/price/HYPERION/history/month",
                PriceHistoryLogic.auctionUrl(hyp, Range.D30));

        // Pet with rarity and level
        var gdrag = PriceHistoryLogic.resolveTarget("GOLDEN_DRAGON;4", data, prices, 200);
        assertEquals(MarketKind.AUCTION, gdrag.primaryMarket());
        assertTrue(gdrag.isPet());
        assertTrue(gdrag.supportsLv200());
        assertEquals(
                "https://sky.coflnet.com/api/item/price/PET_GOLDEN_DRAGON/history/week?Rarity=LEGENDARY&PetLevel=200",
                PriceHistoryLogic.auctionUrl(gdrag, Range.D7));
        assertEquals(
                "https://sky.coflnet.com/item/PET_GOLDEN_DRAGON?Rarity=LEGENDARY",
                PriceHistoryLogic.webUrl(gdrag));

        // Pet without Lv200 support
        var edrag = PriceHistoryLogic.resolveTarget("ENDER_DRAGON;4", data, prices, 0);
        assertTrue(edrag.isPet());
        assertFalse(edrag.supportsLv200());
        assertEquals(
                "https://sky.coflnet.com/api/item/price/PET_ENDER_DRAGON/history/week?Rarity=LEGENDARY",
                PriceHistoryLogic.auctionUrl(edrag, Range.D7));

        // Rune strips tier suffix
        var rune = PriceHistoryLogic.resolveTarget("MUSIC_RUNE;3", data, prices, 0);
        assertEquals(MarketKind.AUCTION, rune.primaryMarket());
        assertEquals("RUNE_MUSIC", rune.auctionTag());

        // Potion lowercases suffix
        var pot = PriceHistoryLogic.resolveTarget("POTION_SPEED;1", data, prices, 0);
        assertEquals(MarketKind.AUCTION, pot.primaryMarket());
        assertEquals("POTION_speed", pot.auctionTag());
    }

    @Test
    void parsesBazaarAndAuctionPayloadsFiltersInvalidAndSortsAscending() {
        var bzJson =
                JsonParser.parseString(
                        """
                        [
                          {"maxBuy":13300000,"minSell":12900000,"buy":13200000,"sell":13000000,"buyVolume":20000,"sellVolume":50000,"timestamp":"2026-12-31T06:00:00"},
                          {"buy":0,"sell":0,"timestamp":"2026-12-31T05:00:00"},
                          {"buy":13100000,"sell":12800000,"buyVolume":18000,"sellVolume":48000,"timestamp":"2026-12-31T04:00:00Z"},
                          {"buy":13000000,"sell":12750000,"buyVolume":17000,"sellVolume":47000,"timestamp":"2026-12-31T02:00:00.123"}
                        ]
                        """);
        var bzPts = PriceHistoryLogic.parseBazaarJson(bzJson);
        assertEquals(3, bzPts.size());
        assertTrue(bzPts.get(0).epochMillis() < bzPts.get(1).epochMillis());
        assertTrue(bzPts.get(1).epochMillis() < bzPts.get(2).epochMillis());
        // Entry without maxBuy/minSell falls back to buy/sell
        assertEquals(13100000, bzPts.get(1).high(), 0.01);
        assertEquals(12800000, bzPts.get(1).low(), 0.01);
        // Entry with maxBuy/minSell uses them
        assertEquals(13300000, bzPts.get(2).high(), 0.01);
        assertEquals(12900000, bzPts.get(2).low(), 0.01);

        var ahJson =
                JsonParser.parseString(
                        """
                        [
                          {"min":80000000,"max":420000000,"avg":200000000,"volume":10,"time":"2026-12-31T01:00:00"},
                          {"min":0,"max":0,"avg":0,"volume":0,"time":"2026-12-31T02:00:00"},
                          {"min":90000000,"max":430000000,"avg":220000000,"volume":5,"time":"2026-12-31T03:00:00"}
                        ]
                        """);
        var ahPts = PriceHistoryLogic.parseAuctionJson(ahJson);
        assertEquals(2, ahPts.size());
        var sum = PriceHistoryLogic.summarize(MarketKind.AUCTION, ahPts);
        assertNotNull(sum);
        assertEquals(220000000, sum.latestPrimary(), 0.01);
        assertEquals(90000000, sum.latestSecondary(), 0.01);
        assertEquals(10.0, sum.changePercent(), 0.01);
        assertEquals(430000000, sum.periodHigh(), 0.01);
        assertEquals(80000000, sum.periodLow(), 0.01);
        assertEquals(15, sum.totalVolume(), 0.01);
    }

    @Test
    void slicesSummarizesScalesYAxisAndSnapsHoverIndex() {
        long base = Instant.parse("2026-12-24T00:00:00Z").toEpochMilli();
        long day = 86_400_000L;
        var pts =
                List.of(
                        new Point(base, 100, 90, 88, 105, 1000, 800),
                        new Point(base + 4 * day, 110, 100, 99, 112, 1200, 900),
                        new Point(base + 7 * day, 120, 108, 106, 125, 1500, 1100));

        var d3 = PriceHistoryLogic.sliceRange(pts, Range.D3, base + 7 * day);
        assertEquals(2, d3.size());
        assertEquals(base + 4 * day, d3.getFirst().epochMillis());

        var bzSum = PriceHistoryLogic.summarize(MarketKind.BAZAAR, pts);
        assertNotNull(bzSum);
        assertEquals(20.0, bzSum.changePercent(), 0.01);
        assertEquals(10.0, bzSum.spreadPercent(), 0.01);

        var axis = PriceHistoryLogic.computeYAxis(pts, true, true, false, false);
        assertTrue(axis.min() < 90);
        assertTrue(axis.max() > 120);
        assertEquals(4, axis.ticks().length);

        // Flat single point still yields non-zero span
        var flat = PriceHistoryLogic.computeYAxis(
                List.of(new Point(base, 100, 100, 100, 100, 1, 0)), true, false, false, false);
        assertTrue(flat.max() > flat.min());

        assertEquals(0, PriceHistoryLogic.nearestIndex(pts, 0.0));
        assertEquals(1, PriceHistoryLogic.nearestIndex(pts, 0.55));
        assertEquals(2, PriceHistoryLogic.nearestIndex(pts, 1.0));
        assertEquals(-1, PriceHistoryLogic.nearestIndex(List.of(), 0.5));
    }

    @Test
    void normalizesItemListConfigPriceTrendFields() {
        var cfg = new ItemListConfig();
        assertTrue(cfg.shiftClickPriceTrend);
        assertEquals("7D", cfg.priceTrendRange);
        assertFalse(cfg.priceTrendStepLine);

        cfg.priceTrendRange = "INVALID";
        cfg.normalize();
        assertEquals("7D", cfg.priceTrendRange);

        cfg.priceTrendRange = "30d";
        cfg.normalize();
        assertEquals("30D", cfg.priceTrendRange);
    }

    private static void write(ZipOutputStream zip, String name, String content) throws Exception {
        zip.putNextEntry(new ZipEntry("repo/" + name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

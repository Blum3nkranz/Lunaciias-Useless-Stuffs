package dev.sanctuaryorbs.itemlist;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MarketPricesTest {
    @TempDir Path temp;

    @Test
    void transformsHypixelBazaarIdsAndParsesPayloads() {
        assertEquals("SHARPNESS;7", MarketPrices.transformBazaarId("ENCHANTMENT_SHARPNESS_7"));
        assertEquals(
                "ULTIMATE_WISDOM;5",
                MarketPrices.transformBazaarId("ENCHANTMENT_ULTIMATE_WISDOM_5"));
        assertEquals("INK_SACK-3", MarketPrices.transformBazaarId("INK_SACK:3"));

        var bzRoot =
                JsonParser.parseString(
                                """
                                {"success":true,"products":{
                                  "ENCHANTED_DIAMOND":{"quick_status":{"buyPrice":1200.5,"sellPrice":1150.0,"buyMovingWeek":50000,"sellMovingWeek":45000},
                                    "buy_summary":[{"pricePerUnit":1210.0}],
                                    "sell_summary":[{"pricePerUnit":1145.0}]},
                                  "ENCHANTMENT_SHARPNESS_7":{"quick_status":{"buyPrice":50000000,"sellPrice":48000000,"buyMovingWeek":100,"sellMovingWeek":90},
                                    "buy_summary":[{"pricePerUnit":51000000}],
                                    "sell_summary":[{"pricePerUnit":47500000}]}
                                }}
                                """)
                        .getAsJsonObject();
        var bz = MarketPrices.parseBazaar(bzRoot);
        assertTrue(bz.containsKey("ENCHANTED_DIAMOND"));
        assertTrue(bz.containsKey("SHARPNESS;7"));
        assertEquals(1210.0, bz.get("ENCHANTED_DIAMOND").instaBuy());
        assertEquals(47500000.0, bz.get("SHARPNESS;7").instaSell());
    }

    @Test
    void computesRecursiveCraftCostAndGuardsAgainstCycles() throws Exception {
        Path file = temp.resolve("craft.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(zip, "items/DIAMOND.json", "{\"internalname\":\"DIAMOND\",\"vanilla\":true}");
            write(
                    zip,
                    "items/ENCHANTED_DIAMOND.json",
                    "{\"internalname\":\"ENCHANTED_DIAMOND\",\"recipe\":{\"A1\":\"DIAMOND:160\"}}");
            write(
                    zip,
                    "items/ENCHANTED_DIAMOND_BLOCK.json",
                    "{\"internalname\":\"ENCHANTED_DIAMOND_BLOCK\",\"recipe\":{\"A1\":\"ENCHANTED_DIAMOND:160\"}}");
            write(
                    zip,
                    "items/CYCLE_A.json",
                    "{\"internalname\":\"CYCLE_A\",\"recipe\":{\"A1\":\"CYCLE_B:1\"}}");
            write(
                    zip,
                    "items/CYCLE_B.json",
                    "{\"internalname\":\"CYCLE_B\",\"recipe\":{\"A1\":\"CYCLE_A:1\"}}");
            write(zip, "constants/petnums.json", "{}");
        }
        var data = NeuData.readZip(file);
        var avg3d =
                MarketPrices.parseAuctionAvg3d(
                        JsonParser.parseString(
                                        """
                                        {"ENCHANTED_DIAMOND_BLOCK":{"price":305000,"count":1,"clean_price":298000,"sales":12,"clean_sales":8},
                                         "HYPERION":1520000000.4}
                                        """)
                                .getAsJsonObject());
        assertEquals(1520000000d, avg3d.get("HYPERION").price(), 0.01);
        var prices =
                new MarketPrices(
                        Map.of("ENCHANTED_DIAMOND_BLOCK", 300_000L),
                        Map.of("ENCHANTED_DIAMOND_BLOCK", 310_000d),
                        avg3d,
                        Map.of("DIAMOND", new MarketPrices.BazaarEntry(10, 9, 10, 9, 1000, 1000)),
                        1L,
                        1L);

        var craft = prices.craftCost("ENCHANTED_DIAMOND_BLOCK", data);
        assertNotNull(craft);
        assertTrue(craft.fromRecipe());
        assertEquals(10.0 * 160 * 160, craft.cost(), 0.01);

        // Cycle must terminate cleanly without StackOverflowError
        assertNull(prices.craftCost("CYCLE_A", data));

        // NEU-style English tooltip lines regardless of locale flag, with Shift multiplier
        var linesNormal =
                prices.formatTooltipLines("ENCHANTED_DIAMOND_BLOCK", data, 16, false, true);
        assertTrue(
                linesNormal.stream().anyMatch(s -> s.equals("§e§lLowest BIN: §6§l300,000 coins")));
        assertTrue(
                linesNormal.stream()
                        .anyMatch(s -> s.equals("§e§lAVG Lowest BIN: §6§l310,000 coins")));
        assertTrue(
                linesNormal.stream()
                        .anyMatch(s -> s.equals("§e§lAH Price (Clean): §6§l298,000 coins")));
        assertTrue(
                linesNormal.stream()
                        .anyMatch(s -> s.equals("§e§lRaw Craft Cost: §6§l256,000 coins")));
        assertTrue(linesNormal.stream().anyMatch(s -> s.equals("§8[SHIFT show x16]")));

        var linesShift = prices.formatTooltipLines("ENCHANTED_DIAMOND_BLOCK", data, 16, true, true);
        assertTrue(
                linesShift.stream().anyMatch(s -> s.equals("§e§lLowest BIN: §6§l4,800,000 coins")));
    }

    @Test
    void detectsSackAndStackMultipliers() {
        assertEquals(
                12345,
                MarketPrices.detectStoredMultiplier(List.of("Stored: 12,345/20,160"), 1, 64));
        assertEquals(32, MarketPrices.detectStoredMultiplier(List.of("Plain lore"), 32, 64));
        assertEquals(64, MarketPrices.detectStoredMultiplier(List.of(), 1, 64));
        assertEquals(12, MarketPrices.detectStoredMultiplier(List.of("Owned: 12 Shards"), 1, 1));
        assertEquals(1250, MarketPrices.detectStoredMultiplier(List.of("Owned: 1,250"), 1, 1));
        assertEquals(1, MarketPrices.detectStoredMultiplier(List.of("Owned: 3/10"), 1, 1));
    }

    @Test
    void resolvesAttributeShardBazaarPricesViaAliasesAndNeuData() throws Exception {
        Path file = temp.resolve("shard-prices.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(
                    zip,
                    "items/ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1.json",
                    "{\"internalname\":\"ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1\",\"displayname\":\"§6Loch"
                        + " Emperor Shard\"}");
            write(
                    zip,
                    "constants/attribute_shards.json",
                    """
                    {"attributes":[
                      {"bazaarName":"SHARD_SEA_EMPEROR","displayName":"Loch Emperor","internalName":"ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1","abilityName":"Fishing Experience","shardId":"L12"}
                    ]}
                    """);
            write(zip, "constants/petnums.json", "{}");
        }
        var data = NeuData.readZip(file);
        var bz =
                MarketPrices.parseBazaar(
                        JsonParser.parseString(
                                        """
                                        {"success":true,"products":{
                                          "SHARD_SEA_EMPEROR":{"quick_status":{"buyPrice":250000,"sellPrice":210000,"buyMovingWeek":1200,"sellMovingWeek":1000},
                                            "buy_summary":[{"pricePerUnit":255000}],
                                            "sell_summary":[{"pricePerUnit":205000}]}
                                        }}
                                        """)
                                .getAsJsonObject());
        var base = new MarketPrices(Map.of(), Map.of(), Map.of(), bz, 0L, 1L);

        // Without aliases, direct NeuData fallback still renders tooltip price lines
        var tooltipViaData =
                base.formatTooltipLines(
                        "ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1", data, 12, false, false);
        assertTrue(
                tooltipViaData.stream()
                        .anyMatch(s -> s.equals("§e§lBazaar Buy: §6§l250,000 coins")));
        assertTrue(tooltipViaData.stream().anyMatch(s -> s.equals("§8[SHIFT show x12]")));

        // With bazaarAliases (normal runtime state after MarketPriceService.setBazaarAliases), all
        // APIs work without NeuData
        var aliased = base.withBazaarAliases(data.shardBazaarByNeuId);
        assertNotNull(aliased.bazaar("ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1"));
        assertNotNull(aliased.bazaar("ATTRIBUTE_SHARD_FISHING_EXPERIENCE"));
        assertEquals(255000.0, aliased.value("ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1"), 0.01);
        assertEquals(255000.0, aliased.value("ATTRIBUTE_SHARD_FISHING_EXPERIENCE"), 0.01);
        assertEquals(
                510000.0,
                dev.sanctuaryorbs.storage.StorageValuation.itemValue(
                        "ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1", 2, aliased),
                0.01);
    }

    @Test
    void normalizesPetsRunesPotionsCakesColonHatsShinyAndMidas() {
        var lbin =
                MarketPrices.parseLowestBin(
                        JsonParser.parseString(
                                        """
                                        {
                                          "LVL_1_LEGENDARY_WOLF": 1200000,
                                          "LVL_100_LEGENDARY_WOLF": 12000000,
                                          "LVL_1_LEGENDARY_GOLDEN_DRAGON": 500000000,
                                          "LVL_200_LEGENDARY_GOLDEN_DRAGON": 835000000,
                                          "LVL_100_EPIC_ONLY_MAX": 9000000,
                                          "ANTLERS_RUNE_3": 500000,
                                          "BLOOD_2_RUNE_2": 750000,
                                          "ABSORPTION_POTION_1": 10000,
                                          "ABSORPTION_POTION_2_ENHANCED": 25000,
                                          "NEW_YEAR_CAKE_100": 4000000,
                                          "NEW_YEAR_CAKE_250": 1500000,
                                          "CARPET:12": 500,
                                          "PARTY_HAT_CRAB_ANIMATED_AQUA": 25000000,
                                          "SHINY_HYPERION": 2200000000,
                                          "MIDAS_SWORD_50M": 95000000,
                                          "MIDAS_STAFF_100M": 190000000
                                        }
                                        """)
                                .getAsJsonObject());
        var avg1d =
                MarketPrices.parseAvgBin(
                        JsonParser.parseString(
                                        """
                                        {"LVL_1_LEGENDARY_WOLF": 1300000, "LVL_100_LEGENDARY_WOLF": 12500000, "ANTLERS_RUNE_3": 520000}
                                        """)
                                .getAsJsonObject());
        var avg3d =
                MarketPrices.parseAuctionAvg3d(
                        JsonParser.parseString(
                                        """
                                        {"LVL_100_LEGENDARY_WOLF": {"price": 26000000, "count": 2, "clean_price": 12800000, "sales": 4, "clean_sales": 2}}
                                        """)
                                .getAsJsonObject());
        var prices = new MarketPrices(lbin, avg1d, avg3d, Map.of(), 1L, 0L);

        // Pets (Lv1 canonical + level-specific keys + fallback when no Lv1 listing)
        assertEquals(1_200_000L, prices.lowestBin("WOLF;4"));
        assertEquals(12_000_000L, prices.lowestBin("WOLF;4+100"));
        assertEquals(835_000_000L, prices.lowestBin("GOLDEN_DRAGON;4+200"));
        assertEquals(9_000_000L, prices.lowestBin("ONLY_MAX;3"));
        assertEquals(12_500_000d, prices.avgBin1d("WOLF;4+100"), 0.01);
        assertEquals(12_800_000d, prices.auctionAvg3d("WOLF;4+100").cleanPrice(), 0.01);

        // Runes, Potions, Cakes, Colon items, Animated Crab Hats
        assertEquals(500_000L, prices.lowestBin("ANTLERS_RUNE;3"));
        assertEquals(750_000L, prices.lowestBin("BLOOD_2_RUNE;2"));
        assertEquals(10_000L, prices.lowestBin("POTION_ABSORPTION;1"));
        assertEquals(25_000L, prices.lowestBin("POTION_ABSORPTION;2"));
        assertEquals(1_500_000L, prices.lowestBin("NEW_YEAR_CAKE"));
        assertEquals(4_000_000L, prices.lowestBin("NEW_YEAR_CAKE_100"));
        assertEquals(500L, prices.lowestBin("CARPET-12"));
        assertEquals(25_000_000L, prices.lowestBin("PARTY_HAT_CRAB_AQUA_ANIMATED"));

        // Tooltip shows both Lv1 and Lv100/Lv200
        var baseWolfTip = prices.formatTooltipLines("WOLF;4", null, 1, false, false, false);
        assertTrue(
                baseWolfTip.stream()
                        .anyMatch(s -> s.equals("§e§lLowest BIN: §6§l1,200,000 coins")));
        assertTrue(
                baseWolfTip.stream()
                        .anyMatch(s -> s.equals("§e§lLowest BIN (Lv100): §6§l12,000,000 coins")));
        var maxWolfTip = prices.formatTooltipLines("WOLF;4+100", null, 1, false, false, false);
        assertTrue(
                maxWolfTip.stream()
                        .anyMatch(s -> s.equals("§e§lLowest BIN (Lv100): §6§l12,000,000 coins")));
        assertTrue(
                maxWolfTip.stream()
                        .anyMatch(s -> s.equals("§e§lLowest BIN (Lv1): §6§l1,200,000 coins")));

        // ItemIdentity.resolvePriceId & parsePetLevel
        assertEquals(100, ItemIdentity.parsePetLevel("§7[Lvl 100] §6Wolf"));
        assertEquals(200, ItemIdentity.parsePetLevel("[Lv200] Golden Dragon"));
        assertEquals(0, ItemIdentity.parsePetLevel("Hyperion"));
        assertEquals(
                "WOLF;4+100",
                ItemIdentity.resolvePriceId("WOLF;4", "PET", false, 0, 0, 100, prices));
        assertEquals(
                "GOLDEN_DRAGON;4+200",
                ItemIdentity.resolvePriceId("GOLDEN_DRAGON;4", "PET", false, 0, 0, 200, prices));
        assertEquals(
                "WOLF;4", ItemIdentity.resolvePriceId("WOLF;4", "PET", false, 0, 0, 42, prices));
        assertEquals(
                "SHINY_HYPERION",
                ItemIdentity.resolvePriceId("HYPERION", "HYPERION", true, 0, 0, 0, prices));
        assertEquals(
                "MIDAS_SWORD_50M",
                ItemIdentity.resolvePriceId(
                        "MIDAS_SWORD", "MIDAS_SWORD", false, 50_000_000L, 0, 0, prices));
        assertEquals(
                "MIDAS_STAFF_100M",
                ItemIdentity.resolvePriceId(
                        "MIDAS_STAFF", "MIDAS_STAFF", false, 100_000_000L, 0, 0, prices));
        assertEquals(
                "NEW_YEAR_CAKE_100",
                ItemIdentity.resolvePriceId(
                        "NEW_YEAR_CAKE", "NEW_YEAR_CAKE", false, 0, 100, 0, prices));
    }

    @Test
    void resolvesSuperpairsEnchantedBooksFromLoreAndBazaarAliases() {
        assertEquals(
                "SYPHON;4",
                ItemIdentity.resolveEnchantmentBookFromLore(
                        "Enchanted Book",
                        List.of("Rare Book!", "", "Drain IV", "Heals for 0.5%.")));
        assertEquals(
                "ARCANE;6",
                ItemIdentity.resolveEnchantmentBookFromLore(
                        "Enchanted Book",
                        List.of("Rare Book!", "", "Woodsplitter VI", "Increases damage dealt.")));
        assertEquals(
                "PROJECTILE_PROTECTION;6",
                ItemIdentity.resolveEnchantmentBookFromLore(
                        "Enchanted Book",
                        List.of(
                                "Rare Book!",
                                "",
                                "Projectile Protection VI",
                                "Grants +42 Defense.")));
        assertEquals(
                "TITAN_KILLER;6",
                ItemIdentity.resolveEnchantmentBookFromLore(
                        "Enchanted Book", List.of("Titan Killer VI", "", "RARE")));
        assertEquals(
                "ULTIMATE_SOUL_EATER;5",
                ItemIdentity.resolveEnchantmentBookFromLore(
                        "Enchanted Book", List.of("ULTRA-RARE BOOK!", "", "Soul Eater V")));
        assertEquals(
                "ULTIMATE_REITERATE;1",
                ItemIdentity.resolveEnchantmentBookFromLore("Enchanted Book", List.of("Duplex I")));
        assertEquals(
                "RESPITE;3",
                ItemIdentity.resolveEnchantmentBookFromLore(
                        "Enchanted Book", List.of("Respite III")));

        var bz =
                MarketPrices.parseBazaar(
                        JsonParser.parseString(
                                        """
                                        {"success":true,"products":{
                                          "ENCHANTMENT_SYPHON_4":{"quick_status":{"buyPrice":620000,"sellPrice":580000,"buyMovingWeek":2000,"sellMovingWeek":1800},
                                            "buy_summary":[{"pricePerUnit":625000}],
                                            "sell_summary":[{"pricePerUnit":575000}]},
                                          "ENCHANTMENT_ARCANE_6":{"quick_status":{"buyPrice":1450000,"sellPrice":1300000,"buyMovingWeek":500,"sellMovingWeek":450},
                                            "buy_summary":[{"pricePerUnit":1460000}],
                                            "sell_summary":[{"pricePerUnit":1290000}]}
                                        }}
                                        """)
                                .getAsJsonObject());
        var prices = new MarketPrices(Map.of(), Map.of(), Map.of(), bz, 0L, 1L);

        assertEquals(
                "SYPHON;4",
                ItemIdentity.resolvePriceId("DRAIN;4", "ENCHANTED_BOOK", false, 0, 0, 0, prices));
        assertEquals(
                "ARCANE;6",
                ItemIdentity.resolvePriceId(
                        "WOODSPLITTER;6", "ENCHANTED_BOOK", false, 0, 0, 0, prices));
        var drainLines = prices.formatTooltipLines("SYPHON;4", null, 1, false, false, false);
        assertTrue(
                drainLines.stream().anyMatch(s -> s.equals("§e§lBazaar Buy: §6§l620,000 coins")));
        var woodLines = prices.formatTooltipLines("ARCANE;6", null, 1, false, false, false);
        assertTrue(
                woodLines.stream().anyMatch(s -> s.equals("§e§lBazaar Buy: §6§l1,450,000 coins")));
    }

    private static void write(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry("NEU-fixture/" + name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

package dev.sanctuaryorbs.input;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.itemlist.NeuData;
import dev.sanctuaryorbs.itemlist.NeuSearchIndex;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class BetterInputLogicTest {
    @TempDir Path temp;

    @Test
    void classifiesAuctionAndBazaarSigns() {
        assertEquals(
                BetterInputLogic.InputKind.AUCTION_PRICE,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Your auction", "starting bid"},
                        "Create BIN Auction"));
        assertEquals(
                BetterInputLogic.InputKind.AUCTION_PRICE,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Your auction", "starting bid"}, ""));
        assertEquals(
                BetterInputLogic.InputKind.AUCTION_SEARCH,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter query", ""},
                        "Auctions Browser"));
        assertEquals(
                BetterInputLogic.InputKind.BAZAAR_SEARCH,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter query", ""}, "Bazaar"));
        assertEquals(
                BetterInputLogic.InputKind.BAZAAR_AMOUNT,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter amount", "to order"},
                        "Bazaar ➜ Wheat"));
        assertEquals(
                BetterInputLogic.InputKind.BAZAAR_PRICE,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter price", "per unit"},
                        "Bazaar ➜ Wheat"));
        assertEquals(
                BetterInputLogic.InputKind.BAZAAR_PRICE,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter price big nerd", ""},
                        "Bazaar"));
        assertEquals(
                BetterInputLogic.InputKind.BAZAAR_PRICE,
                BetterInputLogic.classify(
                        new String[] {"", "^^Flipping^^", "Enter price", ""}, "Bazaar"));
        assertEquals(
                BetterInputLogic.InputKind.BAZAAR_AMOUNT,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^", "Enter amount", "to order"}, "Bazaar"));
        assertEquals(
                BetterInputLogic.InputKind.AUCTION_AMOUNT,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter amount", ""}, "Auction House"));
        assertEquals(
                BetterInputLogic.InputKind.GENERIC_TEXT,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter query", ""}, "Unknown Menu"));
        assertNull(
                BetterInputLogic.classify(
                        new String[] {"", "Not a prompt", "Your auction", "starting bid"},
                        "Create BIN Auction"));
    }

    @Test
    void classifiesAllSkyblockPromptSignsAndIgnoresVanillaSigns() {
        assertEquals(
                BetterInputLogic.InputKind.BANK_DEPOSIT,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter the amount", "to deposit"},
                        "Personal Bank Account"));
        assertEquals(
                BetterInputLogic.InputKind.BANK_DEPOSIT,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter amount", "to deposit"},
                        "Co-op Bank Account"));
        assertEquals(
                BetterInputLogic.InputKind.BANK_WITHDRAW,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter the amount", "to withdraw"},
                        "Personal Bank Account"));
        assertEquals(
                BetterInputLogic.InputKind.BANK_WITHDRAW,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter amount", "to withdraw"},
                        "Bank"));
        assertEquals(
                BetterInputLogic.InputKind.GENERIC_NUMBER,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter level", "requirement"},
                        "Party Finder"));
        assertEquals(
                BetterInputLogic.InputKind.GENERIC_NUMBER,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter coins", "to trade"}, "Trade"));
        assertEquals(
                BetterInputLogic.InputKind.GENERIC_TEXT,
                BetterInputLogic.classify(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter your note", "for party"},
                        "Party Finder"));
        var twoLineGeneric =
                BetterInputLogic.classifyDetailed(
                        new String[] {"", "", "^^^^^^^^^^^^^^^", "Enter name"}, "Friends");
        assertNotNull(twoLineGeneric);
        assertEquals(BetterInputLogic.InputKind.GENERIC_TEXT, twoLineGeneric.kind());
        assertTrue(twoLineGeneric.twoLineSearch());
        assertEquals(
                "Enter name",
                BetterInputLogic.extractPromptSubtitle(
                        new String[] {"", "", "^^^^^^^^^^^^^^^", "Enter name"}, true));
        assertEquals(
                "Enter level requirement",
                BetterInputLogic.extractPromptSubtitle(
                        new String[] {"", "^^^^^^^^^^^^^^^", "Enter level", "requirement"}, false));

        // Vanilla player-placed signs (no caret prompt line) must NEVER be intercepted
        assertNull(
                BetterInputLogic.classify(new String[] {"Storage", "Chests", "Floor 1", ""}, ""));
        assertNull(
                BetterInputLogic.classify(
                        new String[] {"", "Line 2", "Enter amount", "to deposit"},
                        "Personal Bank Account"));
    }

    @Test
    void parsesPurseAndComputesKeep1BDeposit() {
        assertEquals(
                1_523_456_789L,
                BetterInputLogic.parsePurseFromScoreboardLines(
                        List.of(
                                "§712/27/26 §8m123A",
                                "§fPurse: §61,523,456,789.8",
                                "§ewww.hypixel.net")));
        assertEquals(
                2_000_000_000L,
                BetterInputLogic.parsePurseFromScoreboardLines(
                        List.of("§fPiggy: §62,000,000,000 §e(+5,000)")));
        assertEquals(
                -1L,
                BetterInputLogic.parsePurseFromScoreboardLines(List.of("§7No coins line here")));

        assertEquals(
                523_456_789L,
                BetterInputLogic.computeKeepReserveDeposit(
                        1_523_456_789L, BetterInputLogic.KEEP_1B_RESERVE));
        assertEquals(
                -1L,
                BetterInputLogic.computeKeepReserveDeposit(
                        1_000_000_000L, BetterInputLogic.KEEP_1B_RESERVE));
        assertEquals(
                -1L,
                BetterInputLogic.computeKeepReserveDeposit(
                        500_000_000L, BetterInputLogic.KEEP_1B_RESERVE));
        assertEquals(
                -1L,
                BetterInputLogic.computeKeepReserveDeposit(-1L, BetterInputLogic.KEEP_1B_RESERVE));
    }

    @Test
    void classifiesTwoLineSearchSigns() {
        String[] twoLineSearch = {"", "", "^^^^^^^^^^^^^^^", "Enter query"};
        var ah = BetterInputLogic.classifyDetailed(twoLineSearch, "Auctions Browser");
        assertNotNull(ah);
        assertEquals(BetterInputLogic.InputKind.AUCTION_SEARCH, ah.kind());
        assertTrue(ah.twoLineSearch());

        var cosmetics = BetterInputLogic.classifyDetailed(twoLineSearch, "Cosmetics");
        assertNotNull(cosmetics);
        assertEquals(BetterInputLogic.InputKind.AUCTION_SEARCH, cosmetics.kind());
        assertTrue(cosmetics.twoLineSearch());

        var bz = BetterInputLogic.classifyDetailed(twoLineSearch, "Bazaar");
        assertNotNull(bz);
        assertEquals(BetterInputLogic.InputKind.BAZAAR_SEARCH, bz.kind());
        assertTrue(bz.twoLineSearch());

        var storage = BetterInputLogic.classifyDetailed(twoLineSearch, "Storage");
        assertNotNull(storage);
        assertEquals(BetterInputLogic.InputKind.GENERIC_TEXT, storage.kind());
        assertTrue(storage.twoLineSearch());
    }

    @Test
    void buildsSingleAndTwoLineSignPackets() {
        String[] singleOrig = {"", "^^^^^^^^^^^^^^^", "Your auction", "starting bid"};
        assertEquals(
                List.of("10000000", "^^^^^^^^^^^^^^^", "Your auction", "starting bid"),
                BetterInputLogic.buildSignLines(singleOrig, "10000000", false));
        assertEquals(
                List.of("123456789012345", "^^^^^^^^^^^^^^^", "Your auction", "starting bid"),
                BetterInputLogic.buildSignLines(singleOrig, "12345678901234567890", false));

        String[] twoOrig = {"", "", "^^^^^^^^^^^^^^^", "Enter query"};
        assertEquals(
                List.of("Hyperion", "", "^^^^^^^^^^^^^^^", "Enter query"),
                BetterInputLogic.buildSignLines(twoOrig, "Hyperion", true));
        assertEquals(
                List.of("Aspect of the", "Dragons", "^^^^^^^^^^^^^^^", "Enter query"),
                BetterInputLogic.buildSignLines(twoOrig, "Aspect of the Dragons", true));
        assertEquals(
                List.of("123456789012345", "67890", "^^^^^^^^^^^^^^^", "Enter query"),
                BetterInputLogic.buildSignLines(twoOrig, "12345678901234567890", true));
        var capped =
                BetterInputLogic.buildSignLines(
                        twoOrig, "ABCDEFGHIJKLMNOPQRSTUVWXYZ123456789", true);
        assertEquals(15, capped.get(0).length());
        assertEquals(15, capped.get(1).length());
    }

    @Test
    void parsesCompactNumbersAndCommas() {
        assertEquals(BigDecimal.valueOf(10_000_000L), BetterInputLogic.parseNumber("10m", false));
        assertEquals(BigDecimal.valueOf(5_500L), BetterInputLogic.parseNumber("5.5k", false));
        assertEquals(BigDecimal.valueOf(1_500_000L), BetterInputLogic.parseNumber("1,5m", false));
        assertEquals(
                BigDecimal.valueOf(1_000_000L), BetterInputLogic.parseNumber("1,000,000", false));
        assertEquals(BigDecimal.valueOf(2_000_000_000L), BetterInputLogic.parseNumber("2B", false));
        assertEquals(new BigDecimal("123.4"), BetterInputLogic.parseNumber("123.4", true));
        assertEquals("123.4", BetterInputLogic.formatForSign(new BigDecimal("123.40"), true));
        assertEquals(
                "10000000", BetterInputLogic.formatForSign(BigDecimal.valueOf(10_000_000L), false));
        assertEquals("123", BetterInputLogic.formatForSign(new BigDecimal("123.9"), false));
        assertNull(BetterInputLogic.parseNumber("", false));
        assertNull(BetterInputLogic.parseNumber("abc", false));
        assertNull(BetterInputLogic.parseNumber("-10k", false));
    }

    @Test
    void calculatesUndercutPrice() {
        assertEquals(
                BigDecimal.valueOf(9_999_999L),
                BetterInputLogic.resolveValue(
                        "1",
                        BetterInputLogic.InputKind.AUCTION_PRICE,
                        BetterInputLogic.InputMode.UNDERCUT,
                        10_000_000L));
        assertEquals(
                BigDecimal.ZERO,
                BetterInputLogic.resolveValue(
                        "20m",
                        BetterInputLogic.InputKind.AUCTION_PRICE,
                        BetterInputLogic.InputMode.UNDERCUT,
                        10_000_000L));
        assertNull(
                BetterInputLogic.resolveValue(
                        "1k",
                        BetterInputLogic.InputKind.AUCTION_PRICE,
                        BetterInputLogic.InputMode.UNDERCUT,
                        -1L));
    }

    @Test
    void managesIndependentDeduplicatedHistoryCappedAtTen() {
        var config = new BetterInputConfig();
        for (int i = 1; i <= 12; i++) {
            config.record(BetterInputLogic.InputKind.AUCTION_SEARCH, "item" + i);
        }
        var searchHistory = config.historyFor(BetterInputLogic.InputKind.AUCTION_SEARCH);
        assertEquals(10, searchHistory.size());
        assertEquals("item12", searchHistory.get(0));
        assertEquals("item3", searchHistory.get(9));

        config.record(BetterInputLogic.InputKind.AUCTION_SEARCH, "item5");
        searchHistory = config.historyFor(BetterInputLogic.InputKind.AUCTION_SEARCH);
        assertEquals(10, searchHistory.size());
        assertEquals("item5", searchHistory.get(0));
        assertEquals(1, searchHistory.stream().filter("item5"::equals).count());

        config.record(BetterInputLogic.InputKind.BAZAAR_SEARCH, "wheat");
        assertEquals(List.of("wheat"), config.historyFor(BetterInputLogic.InputKind.BAZAAR_SEARCH));
        assertEquals(10, config.historyFor(BetterInputLogic.InputKind.AUCTION_SEARCH).size());

        config.remove(BetterInputLogic.InputKind.AUCTION_SEARCH, 0);
        assertEquals("item12", config.historyFor(BetterInputLogic.InputKind.AUCTION_SEARCH).get(0));
        assertEquals(9, config.historyFor(BetterInputLogic.InputKind.AUCTION_SEARCH).size());

        config.maxHistory = 99;
        config.normalize();
        assertEquals(10, config.maxHistory);
    }

    @Test
    void matchesNeuItemsWithAcronymsFilteringDedupAndRanking() throws Exception {
        Path file = temp.resolve("better-input-neu.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(
                    zip,
                    "items/ASPECT_OF_THE_DRAGONS.json",
                    """
                    {"internalname":"ASPECT_OF_THE_DRAGONS","displayname":"§6Aspect of the Dragons",
                     "lore":["§6§lLEGENDARY SWORD"]}
                    """);
            write(
                    zip,
                    "items/GOLDEN_DRAGON;3.json",
                    """
                    {"internalname":"GOLDEN_DRAGON;3","displayname":"§7[Lvl {LVL}] §5Golden Dragon",
                     "lore":["§8Combat Pet","§5§lEPIC"]}
                    """);
            write(
                    zip,
                    "items/GOLDEN_DRAGON;4.json",
                    """
                    {"internalname":"GOLDEN_DRAGON;4","displayname":"§7[Lvl {LVL}] §6Golden Dragon",
                     "lore":["§8Combat Pet","§6§lLEGENDARY"]}
                    """);
            write(
                    zip,
                    "items/ENCHANTED_WHEAT.json",
                    """
                    {"internalname":"ENCHANTED_WHEAT","displayname":"§aEnchanted Wheat",
                     "lore":["§a§lUNCOMMON"]}
                    """);
            write(
                    zip,
                    "items/WHEAT.json",
                    """
                    {"internalname":"WHEAT","displayname":"§fWheat",
                     "lore":["§f§lCOMMON"]}
                    """);
            write(
                    zip,
                    "items/SHARPNESS;6.json",
                    """
                    {"internalname":"SHARPNESS;6","displayname":"§fEnchanted Book",
                     "lore":["§9Sharpness VI","§7Increases melee damage.","§9§lRARE"]}
                    """);
            write(
                    zip,
                    "items/DRAGON_MONSTER.json",
                    """
                    {"internalname":"DRAGON_MONSTER","displayname":"§cDragon",
                     "lore":["§cBoss"]}
                    """);
        }

        NeuData data = NeuData.readZip(file);
        NeuSearchIndex index = NeuSearchIndex.build(data);
        MarketPrices prices =
                new MarketPrices(
                        Map.of(
                                "ASPECT_OF_THE_DRAGONS", 1_500_000L,
                                "GOLDEN_DRAGON;3", 400_000_000L,
                                "GOLDEN_DRAGON;4", 600_000_000L),
                        Map.of(),
                        Map.of(),
                        Map.of(
                                "WHEAT", new MarketPrices.BazaarEntry(10, 9, 11, 8, 1000, 1000),
                                "ENCHANTED_WHEAT",
                                        new MarketPrices.BazaarEntry(
                                                1600, 1500, 1650, 1450, 500, 500),
                                "SHARPNESS;6",
                                        new MarketPrices.BazaarEntry(
                                                500_000, 450_000, 520_000, 440_000, 100, 100)),
                        1L,
                        1L);

        // Acronym matching for AH search
        var aotd =
                BetterInputSearch.match(
                        BetterInputLogic.InputKind.AUCTION_SEARCH, "aotd", data, index, prices, 8);
        assertEquals(1, aotd.size());
        assertEquals("ASPECT_OF_THE_DRAGONS", aotd.get(0).neuId());
        assertEquals("Aspect of the Dragons", aotd.get(0).searchText());
        assertEquals(1_500_000L, aotd.get(0).price());

        // Pet prefix stripping & dedup keeping higher price (LEGENDARY over EPIC)
        var gdrag =
                BetterInputSearch.match(
                        BetterInputLogic.InputKind.AUCTION_SEARCH,
                        "golden dragon",
                        data,
                        index,
                        prices,
                        8);
        assertEquals(1, gdrag.size());
        assertEquals("GOLDEN_DRAGON;4", gdrag.get(0).neuId());
        assertEquals("Golden Dragon", gdrag.get(0).searchText());
        assertFalse(gdrag.get(0).displayName().contains("[Lvl"));
        assertEquals(600_000_000L, gdrag.get(0).price());

        // Mob entries filtered out and BZ items excluded from AH search when no AH price
        var dragon =
                BetterInputSearch.match(
                        BetterInputLogic.InputKind.AUCTION_SEARCH,
                        "dragon",
                        data,
                        index,
                        prices,
                        8);
        assertTrue(dragon.stream().noneMatch(s -> s.neuId().equals("DRAGON_MONSTER")));

        // Bazaar search filters to bazaar items and ranks exact match first
        var wheat =
                BetterInputSearch.match(
                        BetterInputLogic.InputKind.BAZAAR_SEARCH, "wheat", data, index, prices, 8);
        assertEquals(2, wheat.size());
        assertEquals("Wheat", wheat.get(0).searchText());
        assertEquals("Enchanted Wheat", wheat.get(1).searchText());
        assertTrue(wheat.get(0).isBazaar());

        // Enchanted book uses lore line 0 as display & search text
        var bookItem = data.items.get("SHARPNESS;6");
        assertEquals("Sharpness VI", BetterInputSearch.cleanSearchText(bookItem));
        assertEquals("§9Sharpness VI", BetterInputSearch.displayLabel(bookItem));
    }

    @Test
    void skipsCombinableInAnvilHeaderOnModernEnchantedBooks() throws Exception {
        Path file = temp.resolve("modern-books-neu.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(
                    zip,
                    "items/OVERLOAD;5.json",
                    """
                    {"internalname":"OVERLOAD;5","displayname":"§aEnchanted Book",
                     "lore":["§8Combinable in Anvil","","§9Overload V","§7Increases §9☠ Crit Damage §7by §a5%§7. Having a Critical chance above §9100%§7.","§a§lUNCOMMON"]}
                    """);
            write(
                    zip,
                    "items/CRITICAL;7.json",
                    """
                    {"internalname":"CRITICAL;7","displayname":"§5Enchanted Book",
                     "lore":["§8Combinable in Anvil","","§9Critical VII","§7Increases §9☠ Crit Damage §7by §a100%§7.","§5§lEPIC"]}
                    """);
            write(
                    zip,
                    "items/ULTIMATE_CHIMERA;5.json",
                    """
                    {"internalname":"ULTIMATE_CHIMERA;5","displayname":"§5Enchanted Book",
                     "lore":["§8Combinable in Anvil","","§d§lChimera V","§7Copies §a100% §7of your active pet's stats.","§5§lEPIC"]}
                    """);
        }

        NeuData data = NeuData.readZip(file);
        NeuSearchIndex index = NeuSearchIndex.build(data);
        MarketPrices prices =
                new MarketPrices(
                        Map.of(),
                        Map.of(),
                        Map.of(),
                        Map.of(
                                "OVERLOAD;5",
                                        new MarketPrices.BazaarEntry(
                                                2_000_000, 1_800_000, 2_100_000, 1_700_000, 100,
                                                100),
                                "CRITICAL;7",
                                        new MarketPrices.BazaarEntry(
                                                1_000_000, 900_000, 1_100_000, 800_000, 100, 100),
                                "ULTIMATE_CHIMERA;5",
                                        new MarketPrices.BazaarEntry(
                                                100_000_000, 95_000_000, 105_000_000, 90_000_000,
                                                10, 10)),
                        1L,
                        1L);

        var overload = data.items.get("OVERLOAD;5");
        var critical = data.items.get("CRITICAL;7");
        var chimera = data.items.get("ULTIMATE_CHIMERA;5");

        assertEquals("Overload V", BetterInputSearch.cleanSearchText(overload));
        assertEquals("Critical VII", BetterInputSearch.cleanSearchText(critical));
        assertEquals("Chimera V", BetterInputSearch.cleanSearchText(chimera));
        assertEquals("§9Overload V", BetterInputSearch.displayLabel(overload));
        assertEquals("§9Critical VII", BetterInputSearch.displayLabel(critical));
        assertEquals("§d§lChimera V", BetterInputSearch.displayLabel(chimera));

        var matches =
                BetterInputSearch.match(
                        BetterInputLogic.InputKind.BAZAAR_SEARCH, "criti", data, index, prices, 8);
        assertEquals(2, matches.size());
        assertEquals("Critical VII", matches.get(0).searchText());
        assertEquals("Overload V", matches.get(1).searchText());
    }

    private static void write(ZipOutputStream zip, String name, String content) throws Exception {
        zip.putNextEntry(new ZipEntry("repo/" + name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

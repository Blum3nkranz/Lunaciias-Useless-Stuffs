package dev.sanctuaryorbs.storage;

import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.itemlist.NeuData;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class StorageValuationTest {
    @TempDir Path temp;

    private NeuData buildData() throws Exception {
        Path file = temp.resolve("repo.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(
                    zip,
                    "items/ENCHANTED_DIAMOND.json",
                    "{\"internalname\":\"ENCHANTED_DIAMOND\",\"displayname\":\"§aEnchanted"
                        + " Diamond\",\"lore\":[\"§aUNCOMMON\"]}");
            write(
                    zip,
                    "items/ENCHANTED_DIAMOND_BLOCK.json",
                    """
                    {"internalname":"ENCHANTED_DIAMOND_BLOCK","displayname":"§9Enchanted Diamond Block",
                     "lore":["§9RARE"],
                     "recipe":{"A1":"ENCHANTED_DIAMOND:32","A2":"ENCHANTED_DIAMOND:32","A3":"ENCHANTED_DIAMOND:32","B1":"ENCHANTED_DIAMOND:32","B2":"ENCHANTED_DIAMOND:32"}}
                    """);
            write(zip, "constants/parents.json", "{}");
            write(zip, "constants/petnums.json", "{}");
        }
        return NeuData.readZip(file);
    }

    @Test
    void summarizesPagesThresholdsAndOwnedCounts() {
        var prices =
                new MarketPrices(
                        Map.of("HYPERION", 1_500_000_000L),
                        Map.of(),
                        Map.of(
                                "ENCHANTED_DIAMOND",
                                new MarketPrices.BazaarEntry(
                                        1_200, 1_100, 1_250, 1_050, 1000, 1000)),
                        1L,
                        1L);
        Map<Integer, List<StorageValuation.ItemEntry>> pages =
                Map.of(
                        0,
                                List.of(
                                        new StorageValuation.ItemEntry("HYPERION", 1),
                                        new StorageValuation.ItemEntry("ENCHANTED_DIAMOND", 10)),
                        1,
                                List.of(
                                        new StorageValuation.ItemEntry("ENCHANTED_DIAMOND", 5),
                                        new StorageValuation.ItemEntry("UNKNOWN_ITEM", 3)));

        var summary = StorageValuation.summarize(pages, prices);
        assertEquals(3, summary.pricedItems());
        assertEquals(1_500_012_500.0, summary.pageTotal(0), 1e-6);
        assertEquals(6_250.0, summary.pageTotal(1), 1e-6);
        assertEquals(1_500_018_750.0, summary.totalCoins(), 1e-6);

        assertTrue(StorageValuation.exceedsThreshold("HYPERION", 1, 1_000_000L, prices));
        assertFalse(StorageValuation.exceedsThreshold("ENCHANTED_DIAMOND", 10, 1_000_000L, prices));

        var owned =
                StorageValuation.mergeOwnedCounts(
                        List.of(new StorageValuation.ItemEntry("ENCHANTED_DIAMOND", 20)), pages);
        assertEquals(35, owned.get("ENCHANTED_DIAMOND"));
        assertEquals(1, owned.get("HYPERION"));
        assertEquals(0xff55ff55, StorageValuation.ownedStatusColor(35, 32));
        assertEquals(0xffffcc55, StorageValuation.ownedStatusColor(10, 32));
        assertEquals(0xffff6666, StorageValuation.ownedStatusColor(0, 32));
    }

    @Test
    void computesRecipeProfitAndCompactTooltip() throws Exception {
        var data = buildData();
        var prices =
                new MarketPrices(
                        Map.of(),
                        Map.of(),
                        Map.of(
                                "ENCHANTED_DIAMOND",
                                        new MarketPrices.BazaarEntry(
                                                1_000, 900, 1_000, 900, 1000, 1000),
                                "ENCHANTED_DIAMOND_BLOCK",
                                        new MarketPrices.BazaarEntry(
                                                200_000, 190_000, 200_000, 190_000, 100, 100)),
                        1L,
                        1L);
        var recipe = data.recipesByOutput.get("ENCHANTED_DIAMOND_BLOCK").getFirst();
        var econ = StorageValuation.recipeEconomics(recipe, data, prices);
        assertNotNull(econ);
        assertEquals(160_000.0, econ.craftCost(), 1e-6);
        assertEquals(200_000.0, econ.marketValue(), 1e-6);
        assertEquals(40_000.0, econ.profit(), 1e-6);
        assertEquals(25.0, econ.marginPct(), 1e-6);
        assertEquals("+40K (+25%)", StorageValuation.formatProfit(econ.profit(), econ.marginPct()));

        var compact =
                prices.formatTooltipLines("ENCHANTED_DIAMOND_BLOCK", data, 1, false, false, true);
        assertTrue(compact.size() <= 3, () -> "Compact tooltip should stay short: " + compact);
        assertTrue(compact.stream().anyMatch(l -> l.contains("BZ: ")));

        var full =
                prices.formatTooltipLines("ENCHANTED_DIAMOND_BLOCK", data, 1, false, false, false);
        assertTrue(full.size() > compact.size());
    }

    @Test
    void storageConfigNormalizesThreshold() {
        var cfg = new StorageConfig();
        assertTrue(cfg.showValueSummary);
        assertFalse(cfg.highlightValuable);
        cfg.valueHighlightThreshold = 100L;
        cfg.normalize();
        assertEquals(10_000L, cfg.valueHighlightThreshold);
    }

    @Test
    void separatesSoulboundAndUnsoulboundValues() {
        assertTrue(StorageValuation.isSoulboundLore(List.of("MYTHIC SWORD", "* Soulbound *")));
        assertTrue(StorageValuation.isSoulboundLore(List.of("§8* Co-op Soulbound *")));
        assertTrue(StorageValuation.isSoulboundLore(List.of("LEGENDARY", "Co-op Soulbound")));
        assertFalse(
                StorageValuation.isSoulboundLore(
                        List.of("LEGENDARY SWORD", "Right-click to use!")));

        var prices =
                new MarketPrices(
                        Map.of("HYPERION", 1_000_000_000L, "NECRON_CHESTPLATE", 200_000_000L),
                        Map.of(),
                        Map.of(
                                "ENCHANTED_DIAMOND",
                                new MarketPrices.BazaarEntry(1_000, 900, 1_000, 900, 100, 100)),
                        1L,
                        1L);
        Map<Integer, List<StorageValuation.ItemEntry>> pages =
                Map.of(
                        0,
                                List.of(
                                        new StorageValuation.ItemEntry("HYPERION", 1, true),
                                        new StorageValuation.ItemEntry(
                                                "NECRON_CHESTPLATE", 1, false)),
                        1, List.of(new StorageValuation.ItemEntry("ENCHANTED_DIAMOND", 10, false)));
        var summary = StorageValuation.summarize(pages, prices);
        assertEquals(1_200_010_000.0, summary.totalCoins(), 1e-6);
        assertEquals(200_010_000.0, summary.unsoulboundCoins(), 1e-6);
        assertEquals(1_200_000_000.0, summary.pageTotal(0), 1e-6);
        assertEquals(200_000_000.0, summary.unsoulboundPageTotal(0), 1e-6);
        assertEquals(10_000.0, summary.unsoulboundPageTotal(1), 1e-6);
    }

    private static void write(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry("NEU-fixture/" + name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

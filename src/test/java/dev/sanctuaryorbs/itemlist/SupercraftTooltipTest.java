package dev.sanctuaryorbs.itemlist;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SupercraftTooltipTest {
    @TempDir Path temp;

    private NeuData buildData() throws Exception {
        Path file = temp.resolve("repo.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(
                    zip,
                    "items/ENCHANTED_GOLD.json",
                    "{\"internalname\":\"ENCHANTED_GOLD\",\"displayname\":\"§aEnchanted Gold"
                        + " Ingot\",\"lore\":[\"§aUNCOMMON\"]}");
            write(
                    zip,
                    "items/ENCHANTED_DIAMOND.json",
                    "{\"internalname\":\"ENCHANTED_DIAMOND\",\"displayname\":\"§aEnchanted"
                        + " Diamond\",\"lore\":[\"§aUNCOMMON\"]}");
            write(
                    zip,
                    "items/WOLF_TOOTH.json",
                    "{\"internalname\":\"WOLF_TOOTH\",\"displayname\":\"§aWolf"
                        + " Tooth\",\"lore\":[\"§aUNCOMMON\"]}");
            write(zip, "constants/parents.json", "{}");
            write(zip, "constants/petnums.json", "{}");
        }
        return NeuData.readZip(file);
    }

    @Test
    void computesExactScreenshotGoldenToothCase() throws Exception {
        var data = buildData();
        var prices =
                new MarketPrices(
                        Map.of(),
                        Map.of(),
                        Map.of(
                                "ENCHANTED_GOLD",
                                new MarketPrices.BazaarEntry(600, 580, 600, 580, 1000, 1000)),
                        1L,
                        1L);
        List<String> tooltip =
                List.of(
                        "§aSupercraft",
                        "§c✖ §c0§7/§a32 §aEnchanted Gold Ingot",
                        "§a✔ §a100,708§7/§a128 §aWolf Tooth",
                        "",
                        "§7Ingredients are taken from your",
                        "§7inventory, sacks, ender chests and",
                        "§7backpacks.",
                        "",
                        "§bRight-Click to set amount!",
                        "§cMissing ingredients!");

        var analysis = SupercraftTooltip.analyze(tooltip, data, prices);
        assertNotNull(analysis);
        assertEquals(786L, analysis.maxCrafts());
        assertEquals(0L, analysis.directCrafts());
        assertEquals(1, analysis.missingItems().size());
        var missing = analysis.missingItems().getFirst();
        assertEquals("Enchanted Gold Ingot", missing.name());
        assertEquals("ENCHANTED_GOLD", missing.neuId());
        assertEquals(25_152L, missing.totalNeeded());
        assertEquals(0L, missing.owned());
        assertEquals(25_152L, missing.missing());
        assertEquals(25_152L * 600.0, missing.estimatedCost(), 1e-6);

        var zh = SupercraftTooltip.formatLines(analysis, true);
        assertTrue(zh.stream().anyMatch(l -> l.contains("786") && l.contains("全部制作")));
        assertTrue(
                zh.stream()
                        .anyMatch(l -> l.contains("25,152") && l.contains("Enchanted Gold Ingot")));

        // Idempotency: analyzing already-appended tooltip returns null
        var combined = new ArrayList<>(tooltip);
        combined.addAll(zh);
        assertNull(SupercraftTooltip.analyze(combined, data, prices));
    }

    @Test
    void handlesPartialOwnedMultipleMissingAndAllSufficient() throws Exception {
        var data = buildData();
        var prices =
                new MarketPrices(
                        Map.of(),
                        Map.of(),
                        Map.of(
                                "ENCHANTED_GOLD",
                                        new MarketPrices.BazaarEntry(100, 90, 100, 90, 100, 100),
                                "ENCHANTED_DIAMOND",
                                        new MarketPrices.BazaarEntry(
                                                1000, 900, 1000, 900, 100, 100)),
                        1L,
                        1L);

        // Partial owned
        var partial =
                SupercraftTooltip.analyze(
                        List.of(
                                "Supercraft",
                                "✖ 100/32 Enchanted Gold Ingot",
                                "✔ 100,708/128 Wolf Tooth",
                                "Right-Click to set amount!"),
                        data,
                        prices);
        assertNotNull(partial);
        assertEquals(786L, partial.maxCrafts());
        assertEquals(3L, partial.directCrafts());
        assertEquals(25_052L, partial.missingItems().getFirst().missing());
        assertEquals(25_152L, partial.missingItems().getFirst().totalNeeded());
        var enLines = SupercraftTooltip.formatLines(partial, false);
        assertTrue(enLines.stream().anyMatch(l -> l.contains("ready: 3")));
        assertTrue(enLines.stream().anyMatch(l -> l.contains("total 25,152")));

        // 3 ingredients -> total estimated cost line included
        var multi =
                SupercraftTooltip.analyze(
                        List.of(
                                "Supercraft",
                                "✖ 0/10 Enchanted Gold Ingot",
                                "✖ 0/1 Enchanted Diamond",
                                "✔ 100/10 Wolf Tooth",
                                "Click to craft!"),
                        data,
                        prices);
        assertNotNull(multi);
        assertEquals(10L, multi.maxCrafts());
        assertEquals(2, multi.missingItems().size());
        assertEquals(100 * 100.0 + 10 * 1000.0, multi.totalEstimatedCost(), 1e-6);
        assertTrue(
                SupercraftTooltip.formatLines(multi, true).stream()
                        .anyMatch(l -> l.contains("预计总花费")));

        // All sufficient
        var enough =
                SupercraftTooltip.analyze(
                        List.of(
                                "Supercraft",
                                "✔ 320/32 Enchanted Gold Ingot",
                                "✔ 1,280/128 Wolf Tooth",
                                "Click to craft!"),
                        data,
                        prices);
        assertNotNull(enough);
        assertEquals(10L, enough.maxCrafts());
        assertTrue(enough.missingItems().isEmpty());
        assertTrue(
                SupercraftTooltip.formatLines(enough, true).stream()
                        .anyMatch(l -> l.contains("10 次")));

        // Non-Supercraft tooltip ignored
        assertNull(
                SupercraftTooltip.analyze(
                        List.of(
                                "Diamond Sword",
                                "10/20 Progress",
                                "Ingredients are taken from your inventory"),
                        data,
                        prices));
    }

    private static void write(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry("NEU-fixture/" + name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

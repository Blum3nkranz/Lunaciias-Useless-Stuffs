package dev.sanctuaryorbs.itemlist;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecipeMaterialTreeTest {
    @TempDir Path temp;

    private NeuData fixture() throws Exception {
        Path zipPath = temp.resolve("neu.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            write(
                    zip,
                    "items/DIAMOND.json",
                    "{\"internalname\":\"DIAMOND\",\"displayname\":\"§fDiamond\",\"vanilla\":true,\"lore\":[\"§fCOMMON\"]}");
            write(
                    zip,
                    "items/ENCHANTED_DIAMOND.json",
                    """
                    {"internalname":"ENCHANTED_DIAMOND","displayname":"§aEnchanted Diamond","lore":["§aUNCOMMON"],
                     "recipe":{"A1":"DIAMOND:32","A2":"DIAMOND:32","A3":"DIAMOND:32","B1":"DIAMOND:32","B2":"DIAMOND:32"}}
                    """);
            write(
                    zip,
                    "items/ENCHANTED_DIAMOND_BLOCK.json",
                    """
                    {"internalname":"ENCHANTED_DIAMOND_BLOCK","displayname":"§9Enchanted Diamond Block","lore":["§9RARE"],
                     "recipe":{"A1":"ENCHANTED_DIAMOND:32","A2":"ENCHANTED_DIAMOND:32","A3":"ENCHANTED_DIAMOND:32","B1":"ENCHANTED_DIAMOND:32","B2":"ENCHANTED_DIAMOND:32"}}
                    """);
            write(
                    zip,
                    "items/CYCLE_A.json",
                    "{\"internalname\":\"CYCLE_A\",\"displayname\":\"A\",\"recipe\":{\"A1\":\"CYCLE_B:1\"}}");
            write(
                    zip,
                    "items/CYCLE_B.json",
                    "{\"internalname\":\"CYCLE_B\",\"displayname\":\"B\",\"recipe\":{\"A1\":\"CYCLE_A:1\"}}");
            write(zip, "constants/parents.json", "{}");
            write(zip, "constants/petnums.json", "{}");
        }
        return NeuData.readZip(zipPath);
    }

    @Test
    void directVsRawExpansionAndIntermediateDeduction() throws Exception {
        var data = fixture();
        var prices =
                new MarketPrices(
                        Map.of(),
                        Map.of(),
                        Map.of(
                                "DIAMOND", new MarketPrices.BazaarEntry(10, 8, 10, 8, 1000, 1000),
                                "ENCHANTED_DIAMOND",
                                        new MarketPrices.BazaarEntry(
                                                1_600, 1_500, 1_600, 1_500, 100, 100),
                                "ENCHANTED_DIAMOND_BLOCK",
                                        new MarketPrices.BazaarEntry(
                                                300_000, 290_000, 300_000, 290_000, 50, 50)),
                        1L,
                        1L);
        var recipe = data.recipesByOutput.get("ENCHANTED_DIAMOND_BLOCK").getFirst();

        // Direct mode needs 160 ENCHANTED_DIAMOND; owning 60 leaves 100 missing @ 1,600 = 160,000.
        var direct =
                RecipeMaterialTree.build(
                        recipe, data, prices, Map.of("ENCHANTED_DIAMOND", 60), false);
        assertEquals(1, direct.rows().size());
        var dRow = direct.rows().getFirst();
        assertEquals("ENCHANTED_DIAMOND", dRow.neuId());
        assertEquals(160.0, dRow.required(), 1e-6);
        assertEquals(60, dRow.owned());
        assertEquals(100, dRow.missing());
        assertEquals(160_000.0, dRow.missingCost(), 1e-6);
        assertTrue(dRow.bazaar());
        assertEquals(44_000.0, direct.profit(), 1e-6);

        // Raw expansion consumes 60 owned ENCHANTED_DIAMOND first, then expands remaining 100 ->
        // 16,000 DIAMOND.
        // Owning 1,000 DIAMOND leaves 15,000 missing @ 10 = 150,000.
        var raw =
                RecipeMaterialTree.build(
                        recipe,
                        data,
                        prices,
                        Map.of("ENCHANTED_DIAMOND", 60, "DIAMOND", 1_000),
                        true);
        assertEquals(1, raw.rows().size());
        var rRow = raw.rows().getFirst();
        assertEquals("DIAMOND", rRow.neuId());
        assertEquals(16_000.0, rRow.required(), 1e-6);
        assertEquals(1_000, rRow.owned());
        assertEquals(15_000, rRow.missing());
        assertEquals(150_000.0, rRow.missingCost(), 1e-6);
    }

    @Test
    void guardsAgainstCyclesAndIncludesDirectCoins() throws Exception {
        var data = fixture();
        var cycleRecipe = data.recipesByOutput.get("CYCLE_A").getFirst();
        var plan = RecipeMaterialTree.build(cycleRecipe, data, MarketPrices.EMPTY, Map.of(), true);
        assertEquals(1, plan.rows().size());
        assertEquals("CYCLE_A", plan.rows().getFirst().neuId());

        var coinRecipe =
                new NeuData.Recipe(
                        NeuData.Kind.FORGE,
                        java.util.List.of(
                                new NeuData.Ingredient("SKYBLOCK_COIN", 50_000),
                                new NeuData.Ingredient("DIAMOND", 10)),
                        new NeuData.Ingredient("ENCHANTED_DIAMOND", 1),
                        "",
                        60,
                        "");
        var coinPlan =
                RecipeMaterialTree.build(
                        coinRecipe, data, MarketPrices.EMPTY, Map.of("DIAMOND", 10), false);
        assertEquals(50_000.0, coinPlan.directCoins(), 1e-6);
        assertEquals(50_000.0, coinPlan.totalMissingCost(), 1e-6);
    }

    private static void write(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry("NEU-fixture/" + name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}

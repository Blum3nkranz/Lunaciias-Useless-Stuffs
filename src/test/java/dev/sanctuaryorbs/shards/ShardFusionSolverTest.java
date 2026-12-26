package dev.sanctuaryorbs.shards;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import dev.sanctuaryorbs.itemlist.MarketPrices;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ShardFusionSolverTest {

    private static MarketPrices pricesOf(Map<String, MarketPrices.BazaarEntry> bz) {
        return new MarketPrices(Map.of(), Map.of(), Map.of(), bz, 0L, 1L);
    }

    private static MarketPrices.BazaarEntry bz(
            double instaBuy, double instaSell, double buyWeek, double sellWeek) {
        return new MarketPrices.BazaarEntry(
                instaBuy, instaSell, instaBuy, instaSell, buyWeek, sellWeek);
    }

    private static ShardCatalog syntheticCatalog(String json) {
        return ShardCatalog.parseJson(JsonParser.parseString(json).getAsJsonObject());
    }

    private static double shoppingTotal(ShardFusionSolver.FusionPlan plan) {
        return plan.shoppingList().stream()
                .mapToDouble(ShardFusionSolver.ShoppingItem::totalPrice)
                .sum();
    }

    @Test
    void bundledCatalogLoadsWithReferentialIntegrity() {
        ShardCatalog catalog = ShardCatalog.loadBundled();
        assertTrue(catalog.shardCount() > 100, "Expected populated shard catalog");
        assertTrue(catalog.recipeCount() > 10_000, "Expected populated recipe catalog");

        for (ShardDefinition shard : catalog.allShards()) {
            assertNotNull(shard.id());
            assertFalse(shard.id().isBlank());
            assertTrue(shard.fuseAmount() >= 1);
            for (FusionRecipe recipe : catalog.recipesFor(shard.id())) {
                assertEquals(shard.id(), recipe.outputId());
                assertNotNull(
                        catalog.shard(recipe.input1()), "Missing input1 shard: " + recipe.input1());
                assertNotNull(
                        catalog.shard(recipe.input2()), "Missing input2 shard: " + recipe.input2());
                assertTrue(recipe.outputQuantity() >= 1);
            }
        }

        // Lookup priority: id, internalId, name, stripped " Shard", fuzzy
        assertEquals("C1", catalog.find("c1").orElseThrow().id());
        assertEquals("C1", catalog.find("SHARD_GROVE").orElseThrow().id());
        assertEquals("C1", catalog.find("grove shard").orElseThrow().id());
        assertEquals("L4", catalog.find("Chameleon").orElseThrow().id());
        assertEquals("L4", catalog.find("SHARD_CHAMELEON").orElseThrow().id());
    }

    @Test
    void solvesDirectOneStepAndMultiStepTrees() {
        ShardCatalog catalog =
                syntheticCatalog(
                        """
                        {
                          "shards": {
                            "A": { "name": "Alpha", "family": "Basic", "type": "Combat", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_A" },
                            "B": { "name": "Beta",  "family": "Basic", "type": "Combat", "rarity": "common", "fuse_amount": 2, "internal_id": "SHARD_B" },
                            "C": { "name": "Gamma", "family": "Basic", "type": "Combat", "rarity": "uncommon", "fuse_amount": 1, "internal_id": "SHARD_C" },
                            "D": { "name": "Delta", "family": "Basic", "type": "Combat", "rarity": "rare", "fuse_amount": 1, "internal_id": "SHARD_D" }
                          },
                          "recipes": {
                            "C": { "2": [["A", "B"]] },
                            "D": { "1": [["C", "A"]] }
                          }
                        }
                        """);

        // Case 1: Direct cheaper for D
        MarketPrices directCheaper =
                pricesOf(
                        Map.of(
                                "SHARD_A", bz(100, 90, 1000, 1000),
                                "SHARD_B", bz(50, 40, 1000, 1000),
                                "SHARD_C", bz(500, 480, 1000, 1000),
                                "SHARD_D", bz(150, 140, 1000, 1000)));
        ShardFusionSolver.SolveTable tDirect =
                ShardFusionSolver.solveAll(catalog, directCheaper, ShardFusionParams.DEFAULT);
        ShardFusionSolver.FusionPlan pDirect = ShardFusionSolver.plan(tDirect, "D", 1);
        assertNotNull(pDirect);
        assertTrue(pDirect.direct());
        assertEquals(0, pDirect.totalFusions());
        assertEquals(150.0, pDirect.totalCost(), 1e-6);
        assertEquals(0.0, pDirect.savingsCoins(), 1e-6);

        // Case 2: 1-step cheaper for C (A*1 + B*2 = 100 + 100 = 200 for 2 -> 100/unit vs 500
        // direct)
        // and multi-step cheaper for D (C*1 + A*1 = 100 + 100 = 200/unit vs 900 direct)
        MarketPrices craftCheaper =
                pricesOf(
                        Map.of(
                                "SHARD_A", bz(100, 90, 1000, 1000),
                                "SHARD_B", bz(50, 40, 1000, 1000),
                                "SHARD_C", bz(500, 480, 1000, 1000),
                                "SHARD_D", bz(900, 850, 1000, 1000)));
        ShardFusionParams params = ShardFusionParams.builder().craftPenaltyCoins(10.0).build();
        ShardFusionSolver.SolveTable tCraft =
                ShardFusionSolver.solveAll(catalog, craftCheaper, params);

        ShardFusionSolver.FusionPlan pC = ShardFusionSolver.plan(tCraft, "C", 2);
        assertNotNull(pC);
        assertFalse(pC.direct());
        assertEquals(1, pC.totalFusions());
        assertEquals(210.0, pC.totalCost(), 1e-6);
        assertEquals(shoppingTotal(pC) + pC.craftPenaltyTotal(), pC.totalCost(), 1e-6);
        assertEquals(790.0, pC.savingsCoins(), 1e-6);

        ShardFusionSolver.FusionPlan pD = ShardFusionSolver.plan(tCraft, "D", 1);
        assertNotNull(pD);
        assertFalse(pD.direct());
        assertEquals(2, pD.totalFusions());
        // Shopping: 2*A (for D + C) + 2*B (for C) = 200 + 100 = 300, plus 2*10 penalty = 320
        assertEquals(320.0, pD.totalCost(), 1e-6);
        assertEquals(shoppingTotal(pD) + pD.craftPenaltyTotal(), pD.totalCost(), 1e-6);
        assertInstanceOf(ShardFusionSolver.RecipeNode.class, pD.tree());
        ShardFusionSolver.RecipeNode root = (ShardFusionSolver.RecipeNode) pD.tree();
        assertInstanceOf(ShardFusionSolver.RecipeNode.class, root.input1());
        assertInstanceOf(ShardFusionSolver.DirectNode.class, root.input2());
    }

    @Test
    void switchesBetweenInstantBuyAndBuyOrderModes() {
        ShardCatalog catalog =
                syntheticCatalog(
                        """
                        {
                          "shards": {
                            "A": { "name": "Alpha", "family": "Basic", "type": "Combat", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_A" }
                          },
                          "recipes": {}
                        }
                        """);
        MarketPrices prices = pricesOf(Map.of("SHARD_A", bz(1000, 600, 500, 500)));

        double insta =
                ShardPriceAdapter.buyUnitPrice(
                        catalog.shard("A"),
                        prices,
                        ShardFusionParams.builder()
                                .buyMode(ShardFusionParams.PriceMode.INSTANT_BUY)
                                .build());
        double order =
                ShardPriceAdapter.buyUnitPrice(
                        catalog.shard("A"),
                        prices,
                        ShardFusionParams.builder()
                                .buyMode(ShardFusionParams.PriceMode.BUY_ORDER)
                                .build());
        assertEquals(1000.0, insta, 1e-6);
        assertEquals(600.0, order, 1e-6);
    }

    @Test
    void crocodileLevel10SnapsTwelveDividedByOnePointTwoToTenCrafts() {
        assertEquals(10.0, ShardFusionSolver.snapToInteger(12.0 / 1.2), 0.0);
        assertEquals(10, ShardFusionSolver.craftsForQuantity(12, 1.2));

        ShardCatalog catalog =
                syntheticCatalog(
                        """
                        {
                          "shards": {
                            "R": { "name": "Newt", "family": "Reptile and Lizard Family", "type": "Hunting", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_NEWT" },
                            "B": { "name": "Base", "family": "Basic", "type": "Combat", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_BASE" },
                            "O": { "name": "Out",  "family": "Basic", "type": "Combat", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_OUT" }
                          },
                          "recipes": {
                            "O": { "1": [["R", "B"]] }
                          }
                        }
                        """);
        MarketPrices prices =
                pricesOf(
                        Map.of(
                                "SHARD_NEWT", bz(10, 9, 1000, 1000),
                                "SHARD_BASE", bz(10, 9, 1000, 1000),
                                "SHARD_OUT", bz(100, 95, 1000, 1000)));
        ShardFusionParams croc10 = ShardFusionParams.builder().crocodileLevel(10).build();
        assertEquals(1.2, croc10.crocodileMultiplier(), 1e-12);

        ShardFusionSolver.SolveTable table = ShardFusionSolver.solveAll(catalog, prices, croc10);
        ShardFusionSolver.FusionPlan plan = ShardFusionSolver.plan(table, "O", 12);
        assertNotNull(plan);
        assertEquals(10, plan.totalFusions(), "12 / 1.2 must snap to exactly 10 crafts, not 11");
        assertEquals(12.0, plan.producedQuantity(), 1e-9);
        assertEquals(shoppingTotal(plan), plan.totalCost(), 1e-6);
    }

    @Test
    void excludeChameleonForcesAlternativeOrDirectRoute() {
        ShardCatalog catalog =
                syntheticCatalog(
                        """
                        {
                          "shards": {
                            "L4": { "name": "Chameleon", "family": "Reptile", "type": "Hunting", "rarity": "legendary", "fuse_amount": 1, "internal_id": "SHARD_CHAMELEON" },
                            "X":  { "name": "Xray",      "family": "Basic",   "type": "Combat",  "rarity": "common",    "fuse_amount": 1, "internal_id": "SHARD_X" },
                            "Y":  { "name": "Yankee",    "family": "Basic",   "type": "Combat",  "rarity": "common",    "fuse_amount": 1, "internal_id": "SHARD_Y" },
                            "T":  { "name": "Target",    "family": "Basic",   "type": "Combat",  "rarity": "rare",      "fuse_amount": 1, "internal_id": "SHARD_T" }
                          },
                          "recipes": {
                            "T": { "1": [["L4", "X"], ["X", "Y"]] }
                          }
                        }
                        """);
        MarketPrices prices =
                pricesOf(
                        Map.of(
                                "SHARD_CHAMELEON", bz(10, 9, 1000, 1000),
                                "SHARD_X", bz(50, 45, 1000, 1000),
                                "SHARD_Y", bz(80, 75, 1000, 1000),
                                "SHARD_T", bz(500, 450, 1000, 1000)));

        ShardFusionSolver.SolveTable withCham =
                ShardFusionSolver.solveAll(catalog, prices, ShardFusionParams.DEFAULT);
        assertEquals("L4", withCham.bestChoice("T").input1());
        assertEquals(60.0, withCham.minUnitCost("T"), 1e-6);

        ShardFusionSolver.SolveTable noCham =
                ShardFusionSolver.solveAll(
                        catalog,
                        prices,
                        ShardFusionParams.builder().excludeChameleon(true).build());
        assertEquals("X", noCham.bestChoice("T").input1());
        assertEquals("Y", noCham.bestChoice("T").input2());
        assertEquals(130.0, noCham.minUnitCost("T"), 1e-6);
    }

    @Test
    void recipeOverridesCreateCycleNodeWithExactQuantities() {
        ShardCatalog catalog =
                syntheticCatalog(
                        """
                        {
                          "shards": {
                            "R": { "name": "Rep", "family": "Reptile", "type": "Hunting", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_REP" },
                            "A": { "name": "Alpha", "family": "Basic", "type": "Combat", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_A" },
                            "B": { "name": "Beta",  "family": "Basic", "type": "Combat", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_B" }
                          },
                          "recipes": {
                            "A": { "2": [["B", "R"]] },
                            "B": { "2": [["A", "R"]] }
                          }
                        }
                        """);
        FusionRecipe aFromB = catalog.recipesFor("A").getFirst();
        FusionRecipe bFromA = catalog.recipesFor("B").getFirst();
        MarketPrices prices =
                pricesOf(
                        Map.of(
                                "SHARD_REP", bz(10, 9, 1000, 1000),
                                "SHARD_A", bz(100, 95, 1000, 1000),
                                "SHARD_B", bz(100, 95, 1000, 1000)));

        ShardFusionParams params =
                ShardFusionParams.builder()
                        .crocodileLevel(10)
                        .recipeOverride("A", aFromB)
                        .recipeOverride("B", bFromA)
                        .build();
        ShardFusionSolver.SolveTable table = ShardFusionSolver.solveAll(catalog, prices, params);
        assertFalse(table.cycles().isEmpty(), "Expected Tarjan SCC cycle for overridden A <-> B");

        ShardFusionSolver.FusionPlan plan = ShardFusionSolver.plan(table, "A", 4);
        assertNotNull(plan);
        assertInstanceOf(ShardFusionSolver.CycleNode.class, plan.tree());
        ShardFusionSolver.CycleNode cycleNode = (ShardFusionSolver.CycleNode) plan.tree();
        assertEquals(2, cycleNode.steps().size());
        assertEquals(
                0,
                cycleNode.craftsNeeded() % 2,
                "Cycle crafts must be a multiple of cycle step count");
        assertEquals(shoppingTotal(plan) + plan.craftPenaltyTotal(), plan.totalCost(), 1e-6);
    }

    @Test
    void alternativesAndTopFlipsApplyTaxAndVolumeFilter() {
        ShardCatalog catalog =
                syntheticCatalog(
                        """
                        {
                          "shards": {
                            "A": { "name": "Alpha", "family": "Basic", "type": "Combat", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_A" },
                            "B": { "name": "Beta",  "family": "Basic", "type": "Combat", "rarity": "common", "fuse_amount": 1, "internal_id": "SHARD_B" },
                            "C": { "name": "Gamma", "family": "Basic", "type": "Combat", "rarity": "rare",   "fuse_amount": 1, "internal_id": "SHARD_C" },
                            "D": { "name": "Delta", "family": "Basic", "type": "Combat", "rarity": "rare",   "fuse_amount": 1, "internal_id": "SHARD_D" }
                          },
                          "recipes": {
                            "C": { "1": [["A", "B"]] },
                            "D": { "1": [["A", "A"]] }
                          }
                        }
                        """);
        var bzMap = new LinkedHashMap<String, MarketPrices.BazaarEntry>();
        bzMap.put("SHARD_A", bz(100, 90, 5000, 5000));
        bzMap.put("SHARD_B", bz(200, 180, 5000, 5000));
        bzMap.put(
                "SHARD_C",
                bz(500, 450, 2000, 2000)); // Craft 300, gross sell 500, net 493.75 -> profit 193.75
        bzMap.put(
                "SHARD_D",
                bz(900, 850, 10, 10)); // Huge profit, but filtered out by minWeeklyVolume

        ShardFusionParams params =
                ShardFusionParams.builder()
                        .buyMode(ShardFusionParams.PriceMode.INSTANT_BUY)
                        .sellMode(ShardFusionParams.PriceMode.SELL_OFFER)
                        .bazaarTaxRate(0.0125)
                        .build();
        ShardFusionSolver.SolveTable table =
                ShardFusionSolver.solveAll(catalog, pricesOf(bzMap), params);

        List<ShardFusionSolver.AlternativeRoute> alts =
                ShardFusionSolver.alternatives(table, "C", 5);
        assertEquals(2, alts.size());
        assertFalse(alts.getFirst().direct());
        assertTrue(alts.getFirst().optimal());
        assertEquals(300.0, alts.getFirst().unitCost(), 1e-6);
        assertEquals(200.0, alts.getFirst().savingsVsDirectCoins(), 1e-6);

        List<ShardFusionSolver.ShardFlipOpportunity> flips =
                ShardFusionSolver.topFlips(table, 10, 500);
        assertEquals(1, flips.size());
        ShardFusionSolver.ShardFlipOpportunity top = flips.getFirst();
        assertEquals("C", top.shard().id());
        assertEquals(300.0, top.craftUnitCost(), 1e-6);
        assertEquals(500.0, top.grossSellPrice(), 1e-6);
        assertEquals(493.75, top.netSellPrice(), 1e-6);
        assertEquals(193.75, top.profitPerUnit(), 1e-6);
        assertEquals(193.75, top.profitPerFusion(), 1e-6);
        assertEquals((193.75 / 300.0) * 100.0, top.roiPercent(), 1e-6);
    }
}

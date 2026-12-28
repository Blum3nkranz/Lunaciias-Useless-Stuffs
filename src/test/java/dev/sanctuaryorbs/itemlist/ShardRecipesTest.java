package dev.sanctuaryorbs.itemlist;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;

import dev.sanctuaryorbs.shards.ShardCatalog;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

class ShardRecipesTest {
    private static ShardCatalog graph;
    private static NeuData data;
    private static final String NAGA = "ATTRIBUTE_SHARD_CHARMED;1";

    @BeforeAll
    static void load(@TempDir Path dir) throws IOException {
        graph = ShardCatalog.loadBundled();
        Files.createDirectory(dir.resolve("items"));
        Files.createDirectory(dir.resolve("constants"));
        Files.writeString(
                dir.resolve("items/" + NAGA + ".json"),
                """
                {"displayname":"Naga Shard"}
                """);
        Files.writeString(dir.resolve("items/SHARD_OF_THE_SHREDDED.json"), "{}");
        Files.writeString(
                dir.resolve("items/SOURCE.json"),
                """
                {"recipes":[{"type":"drops","name":"Mob","level":10,
                 "drops":[{"id":"ATTRIBUTE_SHARD_CHARMED;1","chance":"1/10"}]}]}
                """);
        Files.writeString(
                dir.resolve("items/STICK.json"),
                """
                {"displayname":"Stick","recipe":{"A1":"WOOD:1"}}
                """);
        Files.writeString(
                dir.resolve("constants/attribute_shards.json"),
                """
                {"attributes":[
                 {"internalName":"ATTRIBUTE_SHARD_CHARMED;1","bazaarName":"SHARD_NAGA","shardId":"L11"},
                 {"internalName":"ATTRIBUTE_SHARD_MIRACLE_CHANCE;1","bazaarName":"","shardId":"L49"},
                 {"internalName":"ATTRIBUTE_SHARD_FRAGMENT_EXTRACT;1","bazaarName":"SHARD_PACKMASTER","shardId":"L51"}
                ]}
                """);
        data = NeuData.readDirectory(dir);
    }

    @Test
    void realSnapshotHasAllRecipesAndDistinctIdentifiers() {
        assertEquals(325, graph.allShards().size());
        assertEquals(131748, graph.recipeCount());
        assertEquals(
                314,
                graph.allShards().stream()
                        .filter(s -> !graph.recipesFor(s.id()).isEmpty())
                        .count());
        assertEquals(1, graph.shard("L4").fuseAmount());
        assertEquals(2, graph.shard("C1").fuseAmount());
        assertEquals(5, graph.shard("C38").fuseAmount());
        assertEquals(NAGA, ShardRecipes.neuId(data, graph.shard("L11")));
    }

    @Test
    void leftClickAndHotkeyPreferFusionEvenWhenNeuIndexesDrops() {
        assertEquals(NeuData.Kind.MOB_LOOT, data.recipesByOutput.get(NAGA).getFirst().kind());
        assertTrue(ShardRecipes.useFusion(data, NAGA, false));
        assertTrue(ShardRecipes.useFusion(data, "SHARD_NAGA", false));
        assertTrue(ShardRecipes.useFusion(data, "ATTRIBUTE_SHARD_FRAGMENT_EXTRACT;1", false));
        assertFalse(ShardRecipes.useFusion(data, NAGA, true));
        assertFalse(ShardRecipes.useFusion(data, "PRISMARINE_SHARD", false));
        assertFalse(ShardRecipes.useFusion(data, "SHARD_OF_THE_SHREDDED", false));
        assertFalse(ShardRecipes.useFusion(data, "STICK", false));
    }

    private static MarketPrices market(Map<String, Double> entries, long epoch) {
        Map<String, MarketPrices.BazaarEntry> quotes = new HashMap<>();
        entries.forEach((k, v) -> quotes.put(k, new MarketPrices.BazaarEntry(9, 8, v, 7, 0, 0)));
        return new MarketPrices(Map.of(), Map.of(), quotes, 0, epoch);
    }

    // Hypixel /v2/skyblock/bazaar, 2026-12-26 16:27:46 UTC, buy_summary[0] subset.
    private static final Map<String, Double> QUOTES =
            Map.of(
                    "SHARD_TEPID",
                    2885.4,
                    "SHARD_JOYDIVE",
                    12742.1,
                    "SHARD_EEL",
                    88766.6,
                    "SHARD_THUNDER",
                    9378.3,
                    "SHARD_MORAY_EEL",
                    159997.9,
                    "SHARD_SHELLWISE",
                    34980.8,
                    "SHARD_SEA_SERPENT",
                    169099.2,
                    "SHARD_NAGA",
                    209999.4);

    @Test
    void actualNagaFourStagePathUsesAggregateCountsAndNoDoubleCharging() {
        var result =
                ShardRecipes.calculate(
                        graph, data, "ATTRIBUTE_SHARD_CHARMED", market(QUOTES, 1), true);
        assertEquals("Naga", result.name());
        var p = result.routes().single();
        assertEquals(
                List.of("Eel", "Moray Eel", "Sea Serpent", "Naga"),
                p.steps().stream().map(s -> s.item().name()).toList());
        assertEquals(2, p.output());
        assertEquals(2, p.steps().getFirst().runs());
        assertEquals(320019.6, p.total(), 1e-6);
        assertEquals(160009.8, p.unit(), 1e-6);
        assertEquals(209999.4, result.direct());
        var amounts = new HashMap<String, Long>();
        p.purchases().forEach(line -> amounts.put(line.item().name(), line.count()));
        assertEquals(
                Map.of("Tepid", 10L, "Joydive", 10L, "Thunder", 10L, "Shellwise", 2L), amounts);
    }

    @Test
    void cacheRecalculatesOnPriceChangeAndDirectBargainKeepsFusion() throws Exception {
        var cache = new ShardRecipes.Cache();
        var initial = market(QUOTES, 10);
        var first = cache.request(graph, data, NAGA, initial, true);
        assertSame(first, cache.request(graph, data, NAGA, initial, true));
        var cheap = new HashMap<>(QUOTES);
        cheap.put("SHARD_NAGA", 1.0);
        cheap.put("SHARD_SEA_SERPENT", 10.0);
        var second = cache.request(graph, data, NAGA, market(cheap, 11), true);
        assertNotSame(first, second);
        var result = second.get(10, TimeUnit.SECONDS);
        assertEquals(1.0, result.direct());
        assertEquals(1, result.routes().single().steps().size());
        assertTrue(result.routes().single().unit() > result.direct());
        assertEquals(4, first.get(10, TimeUnit.SECONDS).routes().single().steps().size());
        var off = cache.request(graph, data, NAGA, initial, false).get(10, TimeUnit.SECONDS);
        assertEquals(ShardRecipes.Market.OFF, off.market());
        assertFalse(Double.isFinite(off.direct()));
        assertFalse(Double.isFinite(off.routes().single().total()));
    }

    @Test
    void instantBuyDoesNotFallBackToSellOrRollingPrices() {
        var bz =
                MarketPrices.parseBazaar(
                        JsonParser.parseString(
                                        """
                                        {"products":{"SHARD_NAGA":{"quick_status":{"buyPrice":5000,"sellPrice":4},
                                          "buy_summary":[{"pricePerUnit":51.2},{"pricePerUnit":60}],
                                          "sell_summary":[{"pricePerUnit":2}]}}}
                                        """)
                                .getAsJsonObject());
        var result =
                ShardRecipes.calculate(
                        graph, data, NAGA, new MarketPrices(Map.of(), Map.of(), bz, 0, 1), true);
        assertEquals(51.2, result.direct());
        assertFalse(Double.isFinite(result.routes().single().total()));
        assertNull(result.routes().batch());
        assertEquals(1, result.routes().single().steps().size());
        assertFalse(
                Double.isFinite(
                        ShardRecipes.calculate(
                                        graph,
                                        data,
                                        NAGA,
                                        market(Map.of("SHARD_NAGA", 0d), 1),
                                        true)
                                .direct()));
    }

    @Test
    void missingTargetQuoteCanStillHaveFullyPricedMaterials() {
        var known = new HashMap<>(QUOTES);
        known.remove("SHARD_NAGA");
        var result = ShardRecipes.calculate(graph, data, NAGA, market(known, 1), true);
        assertFalse(Double.isFinite(result.direct()));
        assertEquals(320019.6, result.routes().single().total(), 1e-6);
    }

    @Test
    void unknownNonFusibleAndWaitingAreDistinct() {
        var q = market(Map.of("SHARD_PACKMASTER", 42d), 7);
        var unknown =
                ShardRecipes.calculate(graph, data, "ATTRIBUTE_SHARD_FRAGMENT_EXTRACT;1", q, true);
        assertNull(unknown.target());
        assertEquals(42, unknown.direct());
        var rainbug =
                ShardRecipes.calculate(graph, data, "ATTRIBUTE_SHARD_MIRACLE_CHANCE;1", q, true);
        assertEquals("Rainbug", rainbug.target().name());
        assertNull(rainbug.routes().single());
        var waiting =
                ShardRecipes.calculate(graph, data, "SHARD_CHAMELEON", MarketPrices.EMPTY, true);
        assertEquals(ShardRecipes.Market.WAITING, waiting.market());
        assertEquals(0, waiting.pairs());
        assertEquals("L4", waiting.target().id());
    }

    private static ShardCatalog tiny(String recipes) throws IOException {
        return ShardCatalog.parseJson(
                JsonParser.parseString(
                                ("""
                                {"shards":{
                                  "C1":{"name":"Base","internal_id":"SHARD_BASE","fuse_amount":2},
                                  "C2":{"name":"Catalyst","internal_id":"SHARD_CATALYST","fuse_amount":2},
                                  "C3":{"name":"Middle","internal_id":"SHARD_MIDDLE","fuse_amount":5},
                                  "C4":{"name":"Final","internal_id":"SHARD_FINAL","fuse_amount":5}},
                                  "recipes":{%s}}
                                """)
                                        .formatted(recipes))
                        .getAsJsonObject());
    }

    private static ShardPlanner planner(ShardCatalog g, double middle) {
        return new ShardPlanner(
                g,
                g.shard("C4"),
                market(
                        Map.of(
                                "SHARD_BASE",
                                1d,
                                "SHARD_CATALYST",
                                1d,
                                "SHARD_MIDDLE",
                                middle,
                                "SHARD_FINAL",
                                1d),
                        1));
    }

    @Test
    void noFractionalCraftsAndExactBatchHasNoLeftovers() throws IOException {
        var g =
                tiny(
                        """
                        "C3":{"2":[["C1","C2"]]},"C4":{"1":[["C3","C1"]]}
                        """);
        var routes = planner(g, 0).solve();
        var one = routes.single();
        assertEquals(1, one.output());
        assertEquals(3, one.steps().getFirst().runs());
        assertEquals(1, one.steps().getFirst().surplus());
        assertEquals(14, one.total());
        assertEquals(2, routes.batch().output());
        assertEquals(24, routes.batch().total());
        assertTrue(routes.batch().steps().stream().allMatch(s -> s.surplus() == 0));
        var mix = planner(g, 3).solve();
        assertEquals(13, mix.single().total());
        assertEquals(2, mix.single().steps().getFirst().runs());
        assertEquals(0, mix.single().steps().getFirst().surplus());
    }

    @Test
    void identicalIngredientsAreConsumedTwiceAndPooledBeforeRounding() throws Exception {
        var g =
                tiny(
                        """
                        "C3":{"2":[["C1","C2"]]},"C4":{"2":[["C3","C3"]]}
                        """);
        var plan = planner(g, 99).solve().single();
        assertEquals(5, plan.steps().getFirst().runs());
        assertEquals(10, plan.steps().getFirst().output());
        assertEquals(20, plan.total());
        assertEquals(2, plan.output());
    }

    @Test
    void targetCannotBeItsOwnSourceAndMissingCyclesStayUnknown() throws Exception {
        var g =
                tiny(
                        """
                        "C3":{"2":[["C4","C1"]]},"C4":{"1":[["C3","C1"]]}
                        """);
        var plan = planner(g, 100).solve().single();
        assertEquals(502, plan.total());
        var cycle =
                tiny(
                        """
                        "C2":{"1":[["C3","C1"]]},"C3":{"2":[["C2","C1"]]},"C4":{"1":[["C3","C1"]]}
                        """);
        var unknown =
                new ShardPlanner(cycle, cycle.shard("C4"), market(Map.of("SHARD_BASE", 1d), 1))
                        .solve();
        assertFalse(Double.isFinite(unknown.single().total()));
        assertNull(unknown.batch());
    }

    @Test
    void everyBundledChoiceHasStrictlyDescendingInputCostsAtBaseYields() {
        for (var shard : graph.allShards()) {
            for (var rule : graph.recipesFor(shard.id())) {
                assertTrue(rule.outputQuantity() == 1 || rule.outputQuantity() == 2);
                assertTrue(graph.shard(rule.input1()).fuseAmount() >= rule.outputQuantity());
                assertTrue(graph.shard(rule.input2()).fuseAmount() >= rule.outputQuantity());
                assertNotEquals(shard.id(), rule.input1());
                assertNotEquals(shard.id(), rule.input2());
            }
        }
    }

    @Test
    void crocodileTenBoostsReptileExpectedOutputAndLowersUnitCost() throws IOException {
        var g =
                ShardCatalog.parseJson(
                        JsonParser.parseString(
                                        """
                                        {"shards":{
                                          "C1":{"name":"ReptileBase","family":"Reptile","internal_id":"SHARD_RBASE","fuse_amount":2},
                                          "C2":{"name":"Catalyst","internal_id":"SHARD_RCAT","fuse_amount":2},
                                          "C4":{"name":"Final","internal_id":"SHARD_RFINAL","fuse_amount":5}},
                                          "recipes":{"C4":{"2":[["C1","C2"]]}}}
                                        """)
                                .getAsJsonObject());
        var prices =
                market(
                        Map.of(
                                "SHARD_RBASE", 10d,
                                "SHARD_RCAT", 15d,
                                "SHARD_RFINAL", 100d),
                        1);
        var baseRoutes = new ShardPlanner(g, g.shard("C4"), prices, 0, false).solve();
        var crocRoutes = new ShardPlanner(g, g.shard("C4"), prices, 10, false).solve();
        assertNull(crocRoutes.batch());
        var base = baseRoutes.single();
        var croc = crocRoutes.single();
        assertEquals(2, base.output());
        assertEquals(2.0, base.expectedOutput(), 1e-9);
        assertEquals(2, croc.output());
        assertEquals(2.4, croc.expectedOutput(), 1e-9);
        assertEquals(base.total(), croc.total(), 1e-9);
        assertTrue(croc.unit() < base.unit());
        assertEquals(base.unit() / 1.2, croc.unit(), 1e-9);
    }

    @Test
    void buyOrderUsesInstaSellInsteadOfInstaBuy() {
        var bz =
                MarketPrices.parseBazaar(
                        JsonParser.parseString(
                                        """
                                        {"products":{"SHARD_NAGA":{"quick_status":{"buyPrice":5000,"sellPrice":4},
                                          "buy_summary":[{"pricePerUnit":51.2}],
                                          "sell_summary":[{"pricePerUnit":19.5}]}}}
                                        """)
                                .getAsJsonObject());
        var prices = new MarketPrices(Map.of(), Map.of(), bz, 0, 1);
        var instant = ShardRecipes.calculate(graph, data, NAGA, prices, true, 0, false);
        var order = ShardRecipes.calculate(graph, data, NAGA, prices, true, 0, true);
        assertEquals(51.2, instant.direct(), 1e-9);
        assertEquals(19.5, order.direct(), 1e-9);
        assertFalse(instant.buyOrder());
        assertTrue(order.buyOrder());
    }

    @Test
    void neuIdGuardsNullDataAndNullShard() {
        assertEquals("SHARD_NAGA", ShardRecipes.neuId(null, graph.shard("L11")));
        assertEquals("", ShardRecipes.neuId(null, null));
    }

    @Test
    void cacheInvalidatesOnCrocodileLevelOrBuyOrderChange() throws Exception {
        var cache = new ShardRecipes.Cache();
        var initial = market(QUOTES, 10);
        var first = cache.request(graph, data, NAGA, initial, true, 0, false);
        assertSame(first, cache.request(graph, data, NAGA, initial, true, 0, false));
        var crocChanged = cache.request(graph, data, NAGA, initial, true, 10, false);
        assertNotSame(first, crocChanged);
        var orderChanged = cache.request(graph, data, NAGA, initial, true, 10, true);
        assertNotSame(crocChanged, orderChanged);
        var result = orderChanged.get(10, TimeUnit.SECONDS);
        assertEquals(10, result.crocodileLevel());
        assertTrue(result.buyOrder());
    }

    @Test
    void computeFusionCostsCoversDirectBargainsCrocodileBuyOrderAndNonFusible() throws IOException {
        var costs = ShardRecipes.computeFusionCosts(graph, market(QUOTES, 1), 0, false);
        assertEquals(160009.8, costs.get("L11"), 1e-6);
        assertFalse(costs.containsKey("L4")); // Chameleon has no fusion recipe
        assertFalse(costs.containsKey("L49")); // Rainbug has no fusion recipe

        // Direct bargain on Naga must NOT let Naga fuse itself; fusion price stays > direct quote.
        var cheap = new HashMap<>(QUOTES);
        cheap.put("SHARD_NAGA", 1.0);
        cheap.put("SHARD_SEA_SERPENT", 10.0);
        var bargainCosts = ShardRecipes.computeFusionCosts(graph, market(cheap, 2), 0, false);
        assertTrue(bargainCosts.containsKey("L11"));
        assertTrue(bargainCosts.get("L11") > 1.0);

        // Crocodile 10 lowers Reptile fusion unit cost by 1.2x.
        var g =
                ShardCatalog.parseJson(
                        JsonParser.parseString(
                                        """
                                        {"shards":{
                                          "C1":{"name":"ReptileBase","family":"Reptile","internal_id":"SHARD_RBASE","fuse_amount":2},
                                          "C2":{"name":"Catalyst","internal_id":"SHARD_RCAT","fuse_amount":2},
                                          "C4":{"name":"Final","internal_id":"SHARD_RFINAL","fuse_amount":5}},
                                          "recipes":{"C4":{"2":[["C1","C2"]]}}}
                                        """)
                                .getAsJsonObject());
        var repPrices =
                market(
                        Map.of(
                                "SHARD_RBASE", 10d,
                                "SHARD_RCAT", 15d,
                                "SHARD_RFINAL", 100d),
                        1);
        var baseMap = ShardRecipes.computeFusionCosts(g, repPrices, 0, false);
        var crocMap = ShardRecipes.computeFusionCosts(g, repPrices, 10, false);
        assertEquals(25.0, baseMap.get("C4"), 1e-9);
        assertEquals(25.0 / 1.2, crocMap.get("C4"), 1e-9);

        // Buy order uses instaSell instead of instaBuy.
        var orderBz =
                MarketPrices.parseBazaar(
                        JsonParser.parseString(
                                        """
                                        {"products":{
                                          "SHARD_RBASE":{"quick_status":{"buyPrice":100,"sellPrice":50},
                                            "buy_summary":[{"pricePerUnit":10}],
                                            "sell_summary":[{"pricePerUnit":4}]},
                                          "SHARD_RCAT":{"quick_status":{"buyPrice":100,"sellPrice":50},
                                            "buy_summary":[{"pricePerUnit":15}],
                                            "sell_summary":[{"pricePerUnit":6}]},
                                          "SHARD_RFINAL":{"quick_status":{"buyPrice":500,"sellPrice":400},
                                            "buy_summary":[{"pricePerUnit":100}],
                                            "sell_summary":[{"pricePerUnit":90}]}
                                        }}
                                        """)
                                .getAsJsonObject());
        var orderCosts =
                ShardRecipes.computeFusionCosts(
                        g, new MarketPrices(Map.of(), Map.of(), orderBz, 0, 1), 0, true);
        assertEquals(10.0, orderCosts.get("C4"), 1e-9);
    }

    @Test
    void formatFusionPriceLineIncludesOptionalHintsAndShiftMultiplier() {
        assertEquals(
                "§e§lCheapest Fusion: §6§l160,009 coins",
                ShardRecipes.formatFusionPriceLine(160009.8, 1, 0, false));
        assertEquals(
                "§e§lCheapest Fusion: §6§l1,600,098 coins §8(Croc 5)",
                ShardRecipes.formatFusionPriceLine(160009.8, 10, 5, false));
        assertEquals(
                "§e§lCheapest Fusion: §6§l160,009 coins §8(Order)",
                ShardRecipes.formatFusionPriceLine(160009.8, 1, 0, true));
        assertEquals(
                "§e§lCheapest Fusion: §6§l160,009 coins §8(Croc 10, Order)",
                ShardRecipes.formatFusionPriceLine(160009.8, 1, 10, true));
    }
}

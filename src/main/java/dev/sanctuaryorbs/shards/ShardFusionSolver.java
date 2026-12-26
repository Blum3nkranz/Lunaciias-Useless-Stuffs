package dev.sanctuaryorbs.shards;

import dev.sanctuaryorbs.itemlist.MarketPrices;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Pure-Java port of SkyShards {@code fusionMath.ts}, {@code minCostSolver.ts}, and {@code
 * recipeTree.ts} (MIT, Copyright (c) 2026 Campion). Zero Minecraft client dependencies.
 */
public final class ShardFusionSolver {
    private static final double INTEGER_EPSILON = 1e-12;
    private static final double TOLERANCE = 1e-2;
    private static final double OVERRIDE_CYCLE_SEED_COST = 1e10;

    private ShardFusionSolver() {}

    public sealed interface FusionNode permits DirectNode, RecipeNode, CycleNode {
        ShardDefinition shard();

        int quantity();

        double totalCost();
    }

    public record DirectNode(
            ShardDefinition shard, int quantity, double unitPrice, double totalPrice)
            implements FusionNode {
        @Override
        public double totalCost() {
            return totalPrice;
        }
    }

    public record RecipeNode(
            ShardDefinition shard,
            int quantity,
            int craftsNeeded,
            FusionRecipe recipe,
            FusionNode input1,
            FusionNode input2,
            double unitCost,
            double totalCost)
            implements FusionNode {}

    public record CycleStep(ShardDefinition outputShard, FusionRecipe recipe) {}

    public record CycleNode(
            ShardDefinition shard,
            int quantity,
            int craftsNeeded,
            double multiplier,
            List<CycleStep> steps,
            FusionNode entryTree,
            List<FusionNode> externalInputs,
            double unitCost,
            double totalCost)
            implements FusionNode {}

    public record ShoppingItem(
            ShardDefinition shard, int quantity, double unitPrice, double totalPrice) {}

    public record FusionPlan(
            ShardDefinition target,
            int requestedQuantity,
            double producedQuantity,
            double unitCost,
            double totalCost,
            double directMarketUnitPrice,
            double directMarketTotalPrice,
            double savingsCoins,
            double savingsPercent,
            int totalFusions,
            double craftPenaltyTotal,
            boolean direct,
            FusionNode tree,
            List<ShoppingItem> shoppingList) {}

    public record AlternativeRoute(
            FusionRecipe recipe,
            boolean direct,
            boolean optimal,
            double unitCost,
            double savingsVsDirectCoins,
            double savingsVsDirectPercent) {}

    public record ShardFlipOpportunity(
            ShardDefinition shard,
            double craftUnitCost,
            double grossSellPrice,
            double netSellPrice,
            double profitPerUnit,
            double profitPerFusion,
            double roiPercent,
            double weeklyBuyVolume,
            double weeklySellVolume,
            FusionPlan plan) {}

    public static final class SolveTable {
        private final ShardCatalog catalog;
        private final MarketPrices prices;
        private final ShardFusionParams params;
        private final Map<String, Double> minCosts;
        private final Map<String, FusionRecipe> bestChoices;
        private final Map<String, Double> directCosts;
        private final List<List<String>> cycles;
        private SolveTable noCrocTable;

        SolveTable(
                ShardCatalog catalog,
                MarketPrices prices,
                ShardFusionParams params,
                Map<String, Double> minCosts,
                Map<String, FusionRecipe> bestChoices,
                Map<String, Double> directCosts,
                List<List<String>> cycles) {
            this.catalog = catalog;
            this.prices = prices;
            this.params = params;
            this.minCosts = Collections.unmodifiableMap(minCosts);
            this.bestChoices = Collections.unmodifiableMap(bestChoices);
            this.directCosts = Collections.unmodifiableMap(directCosts);
            this.cycles = List.copyOf(cycles);
        }

        public ShardCatalog catalog() {
            return catalog;
        }

        public MarketPrices prices() {
            return prices;
        }

        public ShardFusionParams params() {
            return params;
        }

        public double minUnitCost(String shardId) {
            return minCosts.getOrDefault(shardId, Double.POSITIVE_INFINITY);
        }

        public FusionRecipe bestChoice(String shardId) {
            return bestChoices.get(shardId);
        }

        public double directUnitCost(String shardId) {
            return directCosts.getOrDefault(shardId, Double.POSITIVE_INFINITY);
        }

        public List<List<String>> cycles() {
            return cycles;
        }

        public boolean isCraftCheaper(String shardId) {
            FusionRecipe best = bestChoices.get(shardId);
            if (best == null) return false;
            double min = minUnitCost(shardId);
            double direct = directUnitCost(shardId);
            return Double.isFinite(min) && min < direct - TOLERANCE;
        }

        synchronized SolveTable noCrocodileTable() {
            if (params.crocodileLevel() == 0 && params.recipeOverrides().isEmpty()) {
                return this;
            }
            if (noCrocTable == null) {
                ShardFusionParams baseParams =
                        params.toBuilder().crocodileLevel(0).recipeOverrides(Map.of()).build();
                noCrocTable = solveAll(catalog, prices, baseParams);
            }
            return noCrocTable;
        }
    }

    /** Rounds {@code value} to the nearest integer if it is only floating-point noise away. */
    public static double snapToInteger(double value) {
        if (!Double.isFinite(value)) return value;
        double rounded = Math.floor(value + 0.5);
        return Math.abs(value - rounded) <= INTEGER_EPSILON * Math.max(1.0, Math.abs(value))
                ? rounded
                : value;
    }

    /**
     * Crafts needed to make {@code quantity}, robust to e.g. {@code 12 / 1.2} landing a hair above
     * 10.
     */
    public static int craftsForQuantity(double quantity, double effectiveOutput) {
        if (quantity <= 0.0) return 0;
        if (effectiveOutput <= 0.0 || !Double.isFinite(effectiveOutput)) return 0;
        return (int) Math.ceil(snapToInteger(quantity / effectiveOutput));
    }

    /** Bellman-Ford / SPFA minimum-cost relaxation over the shard fusion graph. */
    public static SolveTable solveAll(
            ShardCatalog catalog, MarketPrices prices, ShardFusionParams params) {
        if (catalog == null) throw new IllegalArgumentException("ShardCatalog must not be null");
        MarketPrices effectivePrices = prices == null ? MarketPrices.EMPTY : prices;
        ShardFusionParams effectiveParams = params == null ? ShardFusionParams.DEFAULT : params;

        double crocMult = effectiveParams.crocodileMultiplier();
        double craftPenalty = effectiveParams.craftPenaltyCoins();
        Map<String, Optional<FusionRecipe>> overrides = effectiveParams.recipeOverrides();

        List<ShardDefinition> allShards = catalog.allShards();
        var minCosts = new LinkedHashMap<String, Double>(allShards.size());
        var directCosts = new LinkedHashMap<String, Double>(allShards.size());
        var choices = new LinkedHashMap<String, FusionRecipe>(allShards.size());

        for (ShardDefinition shard : allShards) {
            double direct = ShardPriceAdapter.buyUnitPrice(shard, effectivePrices, effectiveParams);
            directCosts.put(shard.id(), direct);
            minCosts.put(shard.id(), direct);
            choices.put(shard.id(), null);
        }

        // Pre-seed overridden shards with their pinned recipe (priced at direct cost initially,
        // matching upstream SkyShards minCostSolver.ts semantics).
        if (!overrides.isEmpty()) {
            for (var e : overrides.entrySet()) {
                String shardId = e.getKey();
                if (!minCosts.containsKey(shardId)) continue;
                Optional<FusionRecipe> opt = e.getValue();
                if (opt != null && opt.isPresent()) {
                    choices.put(shardId, opt.get());
                }
            }
            seedOverrideCycles(choices, minCosts);
        }

        var queue = new ArrayDeque<String>(allShards.size());
        var inQueue = new HashSet<String>(allShards.size() * 2);
        for (ShardDefinition shard : allShards) {
            queue.addLast(shard.id());
            inQueue.add(shard.id());
        }

        while (!queue.isEmpty()) {
            String outputId = queue.pollFirst();
            inQueue.remove(outputId);

            double currentCost = minCosts.getOrDefault(outputId, Double.POSITIVE_INFINITY);
            FusionRecipe currentRecipe = choices.get(outputId);

            if (overrides.containsKey(outputId)) {
                Optional<FusionRecipe> overrideOpt = overrides.get(outputId);
                if (overrideOpt == null || overrideOpt.isEmpty()) {
                    double directCost =
                            directCosts.getOrDefault(outputId, Double.POSITIVE_INFINITY);
                    if (Double.isFinite(directCost) != Double.isFinite(currentCost)
                            || (Double.isFinite(directCost)
                                    && Math.abs(directCost - currentCost) > TOLERANCE)
                            || currentRecipe != null) {
                        minCosts.put(outputId, directCost);
                        choices.put(outputId, null);
                        enqueueDependents(catalog, outputId, queue, inQueue);
                    }
                } else {
                    FusionRecipe overrideRecipe = overrideOpt.get();
                    double newCost =
                            recipeUnitCost(
                                    catalog, overrideRecipe, minCosts, craftPenalty, crocMult);
                    if (newCost < currentCost - TOLERANCE
                            || !overrideRecipe.sameRecipe(currentRecipe)) {
                        minCosts.put(outputId, newCost);
                        choices.put(outputId, overrideRecipe);
                        enqueueDependents(catalog, outputId, queue, inQueue);
                    }
                }
                continue;
            }

            List<FusionRecipe> recipes = catalog.recipesFor(outputId);
            double bestCost = currentCost;
            FusionRecipe bestRecipe = currentRecipe;
            for (FusionRecipe recipe : recipes) {
                double cost = recipeUnitCost(catalog, recipe, minCosts, craftPenalty, crocMult);
                if (cost < bestCost - TOLERANCE) {
                    bestCost = cost;
                    bestRecipe = recipe;
                }
            }

            if (bestCost < currentCost - TOLERANCE || bestRecipe != currentRecipe) {
                minCosts.put(outputId, bestCost);
                choices.put(outputId, bestRecipe);
                enqueueDependents(catalog, outputId, queue, inQueue);
            }
        }

        List<List<String>> cycles =
                (effectiveParams.crocodileLevel() > 0 || !overrides.isEmpty())
                        ? findCycles(choices)
                        : List.of();

        return new SolveTable(
                catalog, effectivePrices, effectiveParams, minCosts, choices, directCosts, cycles);
    }

    private static void enqueueDependents(
            ShardCatalog catalog, String shardId, Deque<String> queue, Set<String> inQueue) {
        for (String dep : catalog.dependentsOf(shardId)) {
            if (inQueue.add(dep)) {
                queue.addLast(dep);
            }
        }
    }

    private static double recipeUnitCost(
            ShardCatalog catalog,
            FusionRecipe recipe,
            Map<String, Double> minCosts,
            double craftPenalty,
            double crocMult) {
        if (recipe == null) return Double.POSITIVE_INFINITY;
        ShardDefinition s1 = catalog.shard(recipe.input1());
        ShardDefinition s2 = catalog.shard(recipe.input2());
        if (s1 == null || s2 == null) return Double.POSITIVE_INFINITY;
        double c1 = minCosts.getOrDefault(recipe.input1(), Double.POSITIVE_INFINITY);
        double c2 = minCosts.getOrDefault(recipe.input2(), Double.POSITIVE_INFINITY);
        if (!Double.isFinite(c1) || !Double.isFinite(c2)) return Double.POSITIVE_INFINITY;
        double effOut = recipe.effectiveOutput(crocMult);
        if (effOut <= 0.0 || !Double.isFinite(effOut)) return Double.POSITIVE_INFINITY;
        return (c1 * s1.fuseAmount() + c2 * s2.fuseAmount() + craftPenalty) / effOut;
    }

    private static void seedOverrideCycles(
            Map<String, FusionRecipe> choices, Map<String, Double> minCosts) {
        for (List<String> cycle : findCycles(choices)) {
            boolean allInfinite = true;
            for (String shardId : cycle) {
                if (Double.isFinite(minCosts.getOrDefault(shardId, Double.POSITIVE_INFINITY))) {
                    allInfinite = false;
                    break;
                }
            }
            if (allInfinite) {
                for (String shardId : cycle) {
                    minCosts.put(shardId, OVERRIDE_CYCLE_SEED_COST);
                }
            }
        }
    }

    /** Tarjan SCC detection over the chosen recipe graph. */
    static List<List<String>> findCycles(Map<String, FusionRecipe> choices) {
        var graph = new LinkedHashMap<String, List<String>>();
        for (var e : choices.entrySet()) {
            FusionRecipe recipe = e.getValue();
            if (recipe != null) {
                graph.put(e.getKey(), List.of(recipe.input1(), recipe.input2()));
            }
        }

        int[] indexCounter = {0};
        var indices = new HashMap<String, Integer>();
        var lowLinks = new HashMap<String, Integer>();
        var onStack = new HashSet<String>();
        var stack = new ArrayDeque<String>();
        var cycles = new ArrayList<List<String>>();

        for (String node : graph.keySet()) {
            if (!indices.containsKey(node)) {
                strongConnect(node, graph, indexCounter, indices, lowLinks, onStack, stack, cycles);
            }
        }
        return cycles;
    }

    private static void strongConnect(
            String node,
            Map<String, List<String>> graph,
            int[] indexCounter,
            Map<String, Integer> indices,
            Map<String, Integer> lowLinks,
            Set<String> onStack,
            Deque<String> stack,
            List<List<String>> cycles) {
        int idx = indexCounter[0]++;
        indices.put(node, idx);
        lowLinks.put(node, idx);
        stack.push(node);
        onStack.add(node);

        for (String neighbor : graph.getOrDefault(node, List.of())) {
            if (!graph.containsKey(neighbor)) continue;
            if (!indices.containsKey(neighbor)) {
                strongConnect(
                        neighbor, graph, indexCounter, indices, lowLinks, onStack, stack, cycles);
                lowLinks.put(node, Math.min(lowLinks.get(node), lowLinks.get(neighbor)));
            } else if (onStack.contains(neighbor)) {
                lowLinks.put(node, Math.min(lowLinks.get(node), indices.get(neighbor)));
            }
        }

        if (lowLinks.get(node).equals(indices.get(node))) {
            var scc = new ArrayList<String>();
            String member;
            do {
                member = stack.pop();
                onStack.remove(member);
                scc.add(member);
            } while (!member.equals(node));

            if (scc.size() > 1 || graph.getOrDefault(node, List.of()).contains(node)) {
                cycles.add(List.copyOf(scc));
            }
        }
    }

    /** Builds a full quantified fusion plan for {@code quantity} units of {@code shardId}. */
    public static FusionPlan plan(SolveTable table, String shardId, int quantity) {
        if (table == null || shardId == null) return null;
        ShardDefinition target = table.catalog().shard(shardId);
        if (target == null) return null;

        int reqQty = Math.max(1, quantity);
        double crocMult = table.params().crocodileMultiplier();
        double penalty = table.params().craftPenaltyCoins();

        int[] craftCounter = {0};
        var shoppingQuantities = new LinkedHashMap<String, Integer>();

        FusionNode tree =
                buildQuantifiedNode(
                        table,
                        shardId,
                        reqQty,
                        table.cycles(),
                        crocMult,
                        penalty,
                        craftCounter,
                        shoppingQuantities,
                        new HashSet<>());

        FusionRecipe targetRecipe = table.bestChoice(shardId);
        double producedQuantity;
        if (targetRecipe == null) {
            producedQuantity = reqQty;
        } else {
            double effOut = targetRecipe.effectiveOutput(crocMult);
            producedQuantity = snapToInteger(craftsForQuantity(reqQty, effOut) * effOut);
        }

        var shoppingList = new ArrayList<ShoppingItem>(shoppingQuantities.size());
        double materialTotal = 0.0;
        for (var e : shoppingQuantities.entrySet()) {
            ShardDefinition s = table.catalog().shard(e.getKey());
            int q = e.getValue();
            if (s == null || q <= 0) continue;
            double unitPrice = table.directUnitCost(s.id());
            double itemTotal =
                    Double.isFinite(unitPrice) ? unitPrice * q : Double.POSITIVE_INFINITY;
            shoppingList.add(new ShoppingItem(s, q, unitPrice, itemTotal));
            materialTotal += itemTotal;
        }
        shoppingList.sort(
                Comparator.comparingDouble(ShoppingItem::totalPrice)
                        .reversed()
                        .thenComparing(item -> item.shard().id()));

        int totalFusions = craftCounter[0];
        double craftPenaltyTotal = totalFusions * penalty;
        double totalCost = materialTotal + craftPenaltyTotal;
        double unitCost = producedQuantity > 0.0 ? totalCost / producedQuantity : 0.0;

        double directUnit = table.directUnitCost(shardId);
        double directTotal =
                Double.isFinite(directUnit)
                        ? directUnit * producedQuantity
                        : Double.POSITIVE_INFINITY;
        double savingsCoins = 0.0;
        if (Double.isFinite(directTotal) && Double.isFinite(totalCost)) {
            double diff = directTotal - totalCost;
            savingsCoins = Math.abs(diff) <= 1e-9 ? 0.0 : diff;
        }
        double savingsPercent =
                (Double.isFinite(directTotal) && directTotal > 0.0 && Double.isFinite(totalCost))
                        ? (savingsCoins / directTotal) * 100.0
                        : 0.0;

        boolean direct = tree instanceof DirectNode;

        return new FusionPlan(
                target,
                reqQty,
                producedQuantity,
                unitCost,
                totalCost,
                directUnit,
                directTotal,
                savingsCoins,
                savingsPercent,
                totalFusions,
                craftPenaltyTotal,
                direct,
                tree,
                List.copyOf(shoppingList));
    }

    private static FusionNode buildQuantifiedNode(
            SolveTable table,
            String shardId,
            double requiredQuantity,
            List<List<String>> cycleNodes,
            double crocMult,
            double penalty,
            int[] craftCounter,
            Map<String, Integer> shoppingQuantities,
            Set<String> activePath) {
        ShardDefinition shard = table.catalog().shard(shardId);
        int intQty = toRoundedInt(requiredQuantity);

        List<String> cycle = findContainingCycle(cycleNodes, shardId);
        if (cycle != null) {
            return buildCycleNode(
                    table,
                    shard,
                    intQty,
                    requiredQuantity,
                    cycle,
                    crocMult,
                    penalty,
                    craftCounter,
                    shoppingQuantities);
        }

        FusionRecipe recipe = table.bestChoice(shardId);
        if (recipe == null || !activePath.add(shardId)) {
            double unitPrice = table.directUnitCost(shardId);
            double totalPrice =
                    Double.isFinite(unitPrice) ? unitPrice * intQty : Double.POSITIVE_INFINITY;
            if (intQty > 0) {
                shoppingQuantities.merge(shardId, intQty, Integer::sum);
            }
            return new DirectNode(shard, intQty, unitPrice, totalPrice);
        }

        try {
            double effOut = recipe.effectiveOutput(crocMult);
            int craftsNeeded = craftsForQuantity(requiredQuantity, effOut);
            craftCounter[0] += craftsNeeded;

            ShardDefinition s1 = table.catalog().shard(recipe.input1());
            ShardDefinition s2 = table.catalog().shard(recipe.input2());
            double qty1 = craftsNeeded * (double) s1.fuseAmount();
            double qty2 = craftsNeeded * (double) s2.fuseAmount();

            FusionNode n1 =
                    buildQuantifiedNode(
                            table,
                            recipe.input1(),
                            qty1,
                            cycleNodes,
                            crocMult,
                            penalty,
                            craftCounter,
                            shoppingQuantities,
                            activePath);
            FusionNode n2 =
                    buildQuantifiedNode(
                            table,
                            recipe.input2(),
                            qty2,
                            cycleNodes,
                            crocMult,
                            penalty,
                            craftCounter,
                            shoppingQuantities,
                            activePath);

            double totalCost = n1.totalCost() + n2.totalCost() + craftsNeeded * penalty;
            double produced = snapToInteger(craftsNeeded * effOut);
            double unitCost = produced > 0.0 ? totalCost / produced : 0.0;
            return new RecipeNode(shard, intQty, craftsNeeded, recipe, n1, n2, unitCost, totalCost);
        } finally {
            activePath.remove(shardId);
        }
    }

    private static FusionNode buildCycleNode(
            SolveTable table,
            ShardDefinition targetShard,
            int intQty,
            double requiredQuantity,
            List<String> cycle,
            double crocMult,
            double penalty,
            int[] craftCounter,
            Map<String, Integer> shoppingQuantities) {
        var steps = new ArrayList<CycleStep>(cycle.size());
        CycleStep outputStep = null;
        for (String nodeId : cycle) {
            FusionRecipe recipe = table.bestChoice(nodeId);
            ShardDefinition nodeShard = table.catalog().shard(nodeId);
            if (recipe != null && nodeShard != null) {
                CycleStep step = new CycleStep(nodeShard, recipe);
                steps.add(step);
                if (nodeId.equals(targetShard.id())) {
                    outputStep = step;
                }
            }
        }
        if (outputStep == null || steps.isEmpty()) {
            double unitPrice = table.directUnitCost(targetShard.id());
            double totalPrice =
                    Double.isFinite(unitPrice) ? unitPrice * intQty : Double.POSITIVE_INFINITY;
            if (intQty > 0) {
                shoppingQuantities.merge(targetShard.id(), intQty, Integer::sum);
            }
            return new DirectNode(targetShard, intQty, unitPrice, totalPrice);
        }

        // Exact port of computeCycleQuantities from fusionMath.ts
        double expectedOutput = outputStep.recipe().effectiveOutput(crocMult);
        int totalInputsConsumed = 0;
        for (CycleStep step : steps) {
            String in1 = step.recipe().input1();
            String in2 = step.recipe().input2();
            if (in1.equals(targetShard.id())) totalInputsConsumed += targetShard.fuseAmount();
            if (in2.equals(targetShard.id())) totalInputsConsumed += targetShard.fuseAmount();
        }
        double netOutputPerCycle = snapToInteger(expectedOutput - totalInputsConsumed);
        int expectedCrafts =
                craftsForQuantity(
                        requiredQuantity,
                        netOutputPerCycle > 0.0 ? netOutputPerCycle : expectedOutput);
        int stepCount = steps.size();
        int roundedCrafts = ((expectedCrafts + stepCount - 1) / stepCount) * stepCount;
        int laps = roundedCrafts / stepCount;

        var outputShards = new HashSet<String>(steps.size());
        for (CycleStep step : steps) {
            outputShards.add(step.outputShard().id());
        }

        var externalInputQuantities = new LinkedHashMap<String, Integer>();
        for (CycleStep step : steps) {
            for (String inputId : List.of(step.recipe().input1(), step.recipe().input2())) {
                if (!outputShards.contains(inputId)) {
                    ShardDefinition inShard = table.catalog().shard(inputId);
                    if (inShard != null) {
                        externalInputQuantities.merge(inputId, inShard.fuseAmount(), Integer::sum);
                    }
                }
            }
        }

        SolveTable noCroc = table.noCrocodileTable();

        // Enter the loop through its cheapest member, built with one fuse's worth of it.
        ShardDefinition entryShard = targetShard;
        double entryCost = noCroc.minUnitCost(targetShard.id());
        for (CycleStep step : steps) {
            double c = noCroc.minUnitCost(step.outputShard().id());
            if (c < entryCost) {
                entryCost = c;
                entryShard = step.outputShard();
            }
        }
        // Entry tree is built with crocodileMultiplier = 1.0 (matches recipeTree.ts line 70)
        // and its materials + crafts count toward the plan totals (matches recipeTree.ts line 183).
        FusionNode entryTree =
                buildQuantifiedNode(
                        noCroc,
                        entryShard.id(),
                        entryShard.fuseAmount(),
                        List.of(),
                        1.0,
                        penalty,
                        craftCounter,
                        shoppingQuantities,
                        new HashSet<>());

        craftCounter[0] += roundedCrafts;

        var externalNodes = new ArrayList<FusionNode>(externalInputQuantities.size());
        double externalTotalCost = 0.0;
        for (var e : externalInputQuantities.entrySet()) {
            double extQty = (double) e.getValue() * laps;
            FusionNode extNode =
                    buildQuantifiedNode(
                            noCroc,
                            e.getKey(),
                            extQty,
                            List.of(),
                            crocMult,
                            penalty,
                            craftCounter,
                            shoppingQuantities,
                            new HashSet<>());
            externalNodes.add(extNode);
            externalTotalCost += extNode.totalCost();
        }

        double totalCost = entryTree.totalCost() + externalTotalCost + roundedCrafts * penalty;
        double unitCost = intQty > 0 ? totalCost / intQty : 0.0;

        return new CycleNode(
                targetShard,
                intQty,
                roundedCrafts,
                crocMult,
                List.copyOf(steps),
                entryTree,
                List.copyOf(externalNodes),
                unitCost,
                totalCost);
    }

    private static List<String> findContainingCycle(List<List<String>> cycles, String shardId) {
        for (List<String> cycle : cycles) {
            if (cycle.contains(shardId)) return cycle;
        }
        return null;
    }

    private static int toRoundedInt(double value) {
        if (!Double.isFinite(value) || value <= 0.0) return 0;
        return (int) Math.round(snapToInteger(value));
    }

    /** Returns the cheapest direct and recipe routes for obtaining {@code shardId}. */
    public static List<AlternativeRoute> alternatives(SolveTable table, String shardId, int limit) {
        if (table == null || shardId == null || limit <= 0) return List.of();
        if (table.catalog().shard(shardId) == null) return List.of();

        double crocMult = table.params().crocodileMultiplier();
        double penalty = table.params().craftPenaltyCoins();
        double directCost = table.directUnitCost(shardId);
        FusionRecipe bestRecipe = table.bestChoice(shardId);

        var routes = new ArrayList<AlternativeRoute>();
        if (Double.isFinite(directCost)) {
            routes.add(new AlternativeRoute(null, true, bestRecipe == null, directCost, 0.0, 0.0));
        }

        for (FusionRecipe recipe : table.catalog().recipesFor(shardId)) {
            double cost =
                    recipeUnitCost(table.catalog(), recipe, table.minCosts, penalty, crocMult);
            if (!Double.isFinite(cost)) continue;
            boolean optimal = bestRecipe != null && bestRecipe.sameRecipe(recipe);
            double savingsCoins = Double.isFinite(directCost) ? directCost - cost : 0.0;
            double savingsPct =
                    (Double.isFinite(directCost) && directCost > 0.0)
                            ? (savingsCoins / directCost) * 100.0
                            : 0.0;
            routes.add(
                    new AlternativeRoute(recipe, false, optimal, cost, savingsCoins, savingsPct));
        }

        routes.sort(
                Comparator.comparingDouble(AlternativeRoute::unitCost)
                        .thenComparing(r -> !r.optimal())
                        .thenComparing(r -> !r.direct()));

        if (routes.size() > limit) {
            return List.copyOf(routes.subList(0, limit));
        }
        return List.copyOf(routes);
    }

    /** Ranks profitable fusion-to-Bazaar flip opportunities above the weekly volume floor. */
    public static List<ShardFlipOpportunity> topFlips(
            SolveTable table, int limit, double minWeeklyVolume) {
        if (table == null || limit <= 0) return List.of();
        double taxRate = table.params().bazaarTaxRate();
        double crocMult = table.params().crocodileMultiplier();
        double volumeFloor = Math.max(0.0, minWeeklyVolume);

        var flips = new ArrayList<ShardFlipOpportunity>();
        for (ShardDefinition shard : table.catalog().allShards()) {
            FusionRecipe best = table.bestChoice(shard.id());
            if (best == null) continue;

            double craftUnitCost = table.minUnitCost(shard.id());
            if (!Double.isFinite(craftUnitCost) || craftUnitCost <= 0.0) continue;

            double grossSell =
                    ShardPriceAdapter.sellUnitPrice(shard, table.prices(), table.params());
            if (!Double.isFinite(grossSell) || grossSell <= 0.0) continue;

            double weeklyBuy = ShardPriceAdapter.weeklyBuyVolume(shard, table.prices());
            double weeklySell = ShardPriceAdapter.weeklySellVolume(shard, table.prices());
            if (volumeFloor > 0.0 && Math.min(weeklyBuy, weeklySell) < volumeFloor) continue;

            double netSell = grossSell * (1.0 - taxRate);
            double profitPerUnit = netSell - craftUnitCost;
            if (profitPerUnit <= 0.0) continue;

            FusionPlan plan = plan(table, shard.id(), 1);
            if (plan == null || plan.direct()) continue;

            double profitPerFusion = profitPerUnit * best.effectiveOutput(crocMult);
            double roiPercent = (profitPerUnit / craftUnitCost) * 100.0;
            flips.add(
                    new ShardFlipOpportunity(
                            shard,
                            craftUnitCost,
                            grossSell,
                            netSell,
                            profitPerUnit,
                            profitPerFusion,
                            roiPercent,
                            weeklyBuy,
                            weeklySell,
                            plan));
        }

        flips.sort(
                Comparator.comparingDouble(ShardFlipOpportunity::profitPerUnit)
                        .reversed()
                        .thenComparing(
                                Comparator.comparingDouble(ShardFlipOpportunity::roiPercent)
                                        .reversed()));

        if (flips.size() > limit) {
            return List.copyOf(flips.subList(0, limit));
        }
        return List.copyOf(flips);
    }
}

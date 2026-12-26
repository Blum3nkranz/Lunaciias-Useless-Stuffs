package dev.sanctuaryorbs.itemlist;

import dev.sanctuaryorbs.shards.*;

import java.util.*;

/** Turns the upstream solver's unit choices into pooled, whole-craft shopping and fusion steps. */
final class ShardPlanner {
    static final double UNKNOWN = Double.POSITIVE_INFINITY;

    record Purchase(ShardDefinition item, long count, double price) {
        double total() {
            return count * price;
        }
    }

    record Step(
            ShardDefinition item,
            ShardDefinition first,
            ShardDefinition second,
            long runs,
            long output,
            double expectedOutput,
            long surplus) {
        Step(
                ShardDefinition item,
                ShardDefinition first,
                ShardDefinition second,
                long runs,
                long output,
                long surplus) {
            this(item, first, second, runs, output, output, surplus);
        }

        long firstCount() {
            return runs * first.fuseAmount();
        }

        long secondCount() {
            return runs * second.fuseAmount();
        }
    }

    record Plan(List<Purchase> purchases, List<Step> steps, double total) {
        long output() {
            return steps.getLast().output();
        }

        double expectedOutput() {
            return steps.getLast().expectedOutput();
        }

        double unit() {
            return total / expectedOutput();
        }
    }

    record Routes(Plan single, Plan batch) {}

    private final ShardDefinition target;
    private final ShardFusionSolver.SolveTable table;
    private final List<ShardDefinition> order;
    private final int crocodileLevel;

    ShardPlanner(ShardCatalog catalog, ShardDefinition target, MarketPrices market) {
        this(catalog, target, market, 0, false);
    }

    ShardPlanner(
            ShardCatalog catalog,
            ShardDefinition target,
            MarketPrices market,
            int crocodileLevel,
            boolean buyOrder) {
        this.target = target;
        this.crocodileLevel = Math.clamp(crocodileLevel, 0, 10);
        // Lock the target out of intermediate routes, including direct purchases. Its real
        // quote is compared separately. Do not let a rolling average replace an absent ask.
        var params =
                ShardFusionParams.builder()
                        .recipeOverride(target.id(), null)
                        .customPrice(target.id(), UNKNOWN)
                        .crocodileLevel(this.crocodileLevel)
                        .buyMode(
                                buyOrder
                                        ? ShardFusionParams.PriceMode.BUY_ORDER
                                        : ShardFusionParams.PriceMode.INSTANT_BUY);
        for (var item : catalog.allShards()) {
            if (!Double.isFinite(ShardRecipes.price(market, item.internalId(), buyOrder)))
                params.customPrice(item.id(), UNKNOWN);
        }
        table = ShardFusionSolver.solveAll(catalog, market, params.build());

        // With base yields each ingredient's fuseAmount >= yield, so a chosen recipe
        // costs strictly more per unit than either input. Pool parents before their children.
        order = new ArrayList<>(catalog.allShards());
        order.sort(
                Comparator.comparingDouble((ShardDefinition s) -> table.minUnitCost(s.id()))
                        .reversed());
        // Unpriced example ingredients also have infinite costs. The root must precede them.
        order.remove(target);
        order.addFirst(target);
    }

    Routes solve() {
        var recipes = table.catalog().recipesFor(target.id());
        if (recipes.isEmpty()) return new Routes(null, null);
        var ranked = ShardFusionSolver.alternatives(table, target.id(), recipes.size());
        if (ranked.isEmpty()) {
            // Explicitly labelled example. Never treat unknown input prices as zero.
            var example =
                    recipes.stream().max(Comparator.comparingInt(this::quotedInputs)).orElseThrow();
            var plan =
                    crocodileLevel > 0
                            ? expandExpected(example, 1, true)
                            : expand(example, 1, false, true);
            return new Routes(plan, null);
        }
        if (crocodileLevel > 0) {
            return solveExpected(ranked);
        }
        var best = ranked.getFirst().recipe();
        Plan batch = null;
        Plan single = null;
        try {
            long runs = 1;
            // The catalog has only 1x and 2x yields. Doubling clears at least one
            // odd demand without invalidating any earlier exact divisions.
            while ((batch = expand(best, runs, true, false)) == null) {
                runs = Math.multiplyExact(runs, 2);
            }
            if (runs == 1) single = batch;
        } catch (ArithmeticException overflow) {
            // An exact batch may exceed display range. Still try a single craft below.
        }
        // A fractional cost is a lower bound on a whole craft. Stop as soon as no
        // remaining candidate can beat the current cost per output.
        if (single == null) {
            for (var candidate : ranked) {
                if (single != null && candidate.unitCost() >= single.unit()) break;
                var recipe = candidate.recipe();
                try {
                    var next = expand(recipe, 1, false, false);
                    // A costly rounded subtree can make simply buying both inputs cheaper.
                    if (next.steps().size() > 1 && quotedInputs(recipe) == 2) {
                        var direct = expand(recipe, 1, false, true);
                        if (direct.total() < next.total()) next = direct;
                    }
                    if (single == null || next.unit() < single.unit()) single = next;
                } catch (ArithmeticException overflow) {
                    // Never wrap quantities or return a partially counted list.
                }
            }
        }
        if (single == null) throw new ArithmeticException("Shard quantities exceed display range");
        return new Routes(single, batch);
    }

    private Routes solveExpected(List<ShardFusionSolver.AlternativeRoute> ranked) {
        Plan single = null;
        for (var candidate : ranked) {
            if (single != null && candidate.unitCost() >= single.unit()) break;
            var recipe = candidate.recipe();
            try {
                var next = expandExpected(recipe, 1, false);
                if (next.steps().size() > 1 && quotedInputs(recipe) == 2) {
                    var direct = expandExpected(recipe, 1, true);
                    if (direct.unit() < next.unit()) next = direct;
                }
                if (single == null || next.unit() < single.unit()) single = next;
            } catch (ArithmeticException overflow) {
                var fallback = fallbackFromSolver(recipe);
                if (fallback != null && (single == null || fallback.unit() < single.unit())) {
                    single = fallback;
                }
            }
        }
        if (single == null) throw new ArithmeticException("Shard quantities exceed display range");
        return new Routes(single, null);
    }

    private int quotedInputs(FusionRecipe recipe) {
        return (Double.isFinite(table.directUnitCost(recipe.input1())) ? 1 : 0)
                + (Double.isFinite(table.directUnitCost(recipe.input2())) ? 1 : 0);
    }

    private Plan expandExpected(FusionRecipe root, long runs, boolean buyInputs) {
        double crocMult = 1.0 + 0.02 * crocodileLevel;
        var demand = new HashMap<String, Double>();
        demand.put(target.id(), runs * root.effectiveOutput(crocMult));
        var purchases = new ArrayList<Purchase>();
        var steps = new ArrayList<Step>();
        double total = 0;
        for (var shard : order) {
            String id = shard.id();
            Double needObj = demand.remove(id);
            if (needObj == null) continue;
            double need = needObj;
            var recipe = shard.equals(target) ? root : buyInputs ? null : table.bestChoice(id);
            double price = table.directUnitCost(id);
            long purchase = Math.max(0L, (long) Math.ceil(need - 1e-9));
            if (recipe != null) {
                double eff = recipe.effectiveOutput(crocMult);
                if (eff <= 0 || !Double.isFinite(eff))
                    throw new ArithmeticException("Unsupported yield");
                if (shard.equals(target)) {
                    purchase = 0;
                    long crafts = runs;
                    double expectedMade = crafts * eff;
                    long baseMade = Math.multiplyExact(crafts, recipe.outputQuantity());
                    long surplus = Math.max(0L, (long) Math.floor(expectedMade - need + 1e-9));
                    var a = table.catalog().shard(recipe.input1());
                    var b = table.catalog().shard(recipe.input2());
                    steps.add(new Step(shard, a, b, crafts, baseMade, expectedMade, surplus));
                    demand.merge(
                            a.id(),
                            (double) Math.multiplyExact(crafts, a.fuseAmount()),
                            Double::sum);
                    demand.merge(
                            b.id(),
                            (double) Math.multiplyExact(crafts, b.fuseAmount()),
                            Double::sum);
                } else {
                    double rem = need - Math.floor(need / eff + 1e-9) * eff;
                    if (rem > 1e-9) {
                        long remBuy = (long) Math.ceil(rem - 1e-9);
                        purchase =
                                Double.isFinite(price)
                                                && price * remBuy < table.minUnitCost(id) * eff
                                        ? remBuy
                                        : 0;
                    } else {
                        purchase = 0;
                    }
                    double remainingNeed = need - purchase;
                    long crafts =
                            remainingNeed <= 1e-9
                                    ? 0L
                                    : Math.max(1L, (long) Math.ceil(remainingNeed / eff - 1e-9));
                    if (crafts > 0) {
                        double expectedMade = crafts * eff;
                        long baseMade = Math.multiplyExact(crafts, recipe.outputQuantity());
                        long surplus =
                                Math.max(
                                        0L, (long) Math.floor(expectedMade - remainingNeed + 1e-9));
                        var a = table.catalog().shard(recipe.input1());
                        var b = table.catalog().shard(recipe.input2());
                        steps.add(new Step(shard, a, b, crafts, baseMade, expectedMade, surplus));
                        demand.merge(
                                a.id(),
                                (double) Math.multiplyExact(crafts, a.fuseAmount()),
                                Double::sum);
                        demand.merge(
                                b.id(),
                                (double) Math.multiplyExact(crafts, b.fuseAmount()),
                                Double::sum);
                    }
                }
            }
            if (purchase > 0) {
                purchases.add(new Purchase(shard, purchase, price));
                total += purchase * price;
            }
        }
        if (!demand.isEmpty()) throw new ArithmeticException("Cyclic shard dependencies");
        Collections.reverse(steps);
        return new Plan(List.copyOf(purchases), List.copyOf(steps), total);
    }

    private Plan fallbackFromSolver(FusionRecipe root) {
        var params = table.params().toBuilder().recipeOverride(target.id(), root).build();
        var rootTable = ShardFusionSolver.solveAll(table.catalog(), table.prices(), params);
        var solverPlan = ShardFusionSolver.plan(rootTable, target.id(), 1);
        if (solverPlan == null) return null;
        double crocMult = 1.0 + 0.02 * crocodileLevel;
        var purchases = new ArrayList<Purchase>();
        double total = 0;
        for (var s : solverPlan.shoppingList()) {
            purchases.add(new Purchase(s.shard(), s.quantity(), s.unitPrice()));
            total += s.totalPrice();
        }
        var steps = new ArrayList<Step>();
        collectSteps(solverPlan.tree(), crocMult, solverPlan.producedQuantity(), true, steps);
        if (steps.isEmpty()) return null;
        return new Plan(List.copyOf(purchases), List.copyOf(steps), total);
    }

    private void collectSteps(
            ShardFusionSolver.FusionNode node,
            double crocMult,
            double rootProduced,
            boolean isRoot,
            List<Step> steps) {
        var catalog = table.catalog();
        if (node instanceof ShardFusionSolver.RecipeNode r) {
            collectSteps(r.input1(), crocMult, rootProduced, false, steps);
            collectSteps(r.input2(), crocMult, rootProduced, false, steps);
            long crafts = Math.max(1L, r.craftsNeeded());
            long baseMade = Math.multiplyExact(crafts, r.recipe().outputQuantity());
            double expectedMade =
                    isRoot ? rootProduced : crafts * r.recipe().effectiveOutput(crocMult);
            long surplus = Math.max(0L, (long) Math.floor(expectedMade - r.quantity() + 1e-9));
            steps.add(
                    new Step(
                            r.shard(),
                            catalog.shard(r.recipe().input1()),
                            catalog.shard(r.recipe().input2()),
                            crafts,
                            baseMade,
                            expectedMade,
                            surplus));
        } else if (node instanceof ShardFusionSolver.CycleNode c) {
            collectSteps(c.entryTree(), crocMult, rootProduced, false, steps);
            for (var ext : c.externalInputs()) {
                collectSteps(ext, crocMult, rootProduced, false, steps);
            }
            long laps = Math.max(1L, c.craftsNeeded() / Math.max(1, c.steps().size()));
            ShardFusionSolver.CycleStep targetStep = null;
            for (var cs : c.steps()) {
                if (cs.outputShard().equals(c.shard())) {
                    targetStep = cs;
                    continue;
                }
                long baseMade = Math.multiplyExact(laps, cs.recipe().outputQuantity());
                double expectedMade = laps * cs.recipe().effectiveOutput(crocMult);
                steps.add(
                        new Step(
                                cs.outputShard(),
                                catalog.shard(cs.recipe().input1()),
                                catalog.shard(cs.recipe().input2()),
                                laps,
                                baseMade,
                                expectedMade,
                                0L));
            }
            if (targetStep != null) {
                long baseMade = Math.multiplyExact(laps, targetStep.recipe().outputQuantity());
                double expectedMade =
                        isRoot
                                ? rootProduced
                                : laps * targetStep.recipe().effectiveOutput(crocMult);
                steps.add(
                        new Step(
                                targetStep.outputShard(),
                                catalog.shard(targetStep.recipe().input1()),
                                catalog.shard(targetStep.recipe().input2()),
                                laps,
                                baseMade,
                                expectedMade,
                                0L));
            }
        }
    }

    private Plan expand(FusionRecipe root, long runs, boolean exact, boolean buyInputs) {
        var demand = new HashMap<String, Long>();
        demand.put(target.id(), Math.multiplyExact(runs, root.outputQuantity()));
        var purchases = new ArrayList<Purchase>();
        var steps = new ArrayList<Step>();
        double total = 0;
        for (var shard : order) {
            String id = shard.id();
            Long need = demand.remove(id);
            if (need == null) continue;
            var recipe = shard.equals(target) ? root : buyInputs ? null : table.bestChoice(id);
            double price = table.directUnitCost(id);
            long purchase = need;
            if (recipe != null) {
                int yield = recipe.outputQuantity();
                if (yield != 1 && yield != 2) throw new ArithmeticException("Unsupported yield");
                long odd = need % yield;
                if (odd != 0 && exact) return null;
                // Buy the final odd unit if cheaper than making an extra batch.
                purchase = odd != 0 && price < table.minUnitCost(id) * yield ? odd : 0;
                long crafts = Math.ceilDiv(need - purchase, yield);
                if (crafts > 0) {
                    long made = Math.multiplyExact(crafts, yield);
                    var a = table.catalog().shard(recipe.input1());
                    var b = table.catalog().shard(recipe.input2());
                    steps.add(new Step(shard, a, b, crafts, made, made - (need - purchase)));
                    demand.merge(
                            a.id(), Math.multiplyExact(crafts, a.fuseAmount()), Math::addExact);
                    demand.merge(
                            b.id(), Math.multiplyExact(crafts, b.fuseAmount()), Math::addExact);
                }
            }
            if (purchase > 0) {
                purchases.add(new Purchase(shard, purchase, price));
                total += purchase * price;
            }
        }
        if (!demand.isEmpty()) throw new ArithmeticException("Cyclic shard dependencies");
        Collections.reverse(steps);
        return new Plan(List.copyOf(purchases), List.copyOf(steps), total);
    }
}

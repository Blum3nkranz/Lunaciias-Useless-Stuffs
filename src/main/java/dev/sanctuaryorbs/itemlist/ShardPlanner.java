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
            long surplus) {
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

        double unit() {
            return total / output();
        }
    }

    record Routes(Plan single, Plan batch) {}

    private final ShardDefinition target;
    private final ShardFusionSolver.SolveTable table;
    private final List<ShardDefinition> order;

    ShardPlanner(ShardCatalog catalog, ShardDefinition target, MarketPrices market) {
        this.target = target;
        // Lock the target out of intermediate routes, including direct purchases. Its real
        // quote is compared separately. Do not let a rolling average replace an absent ask.
        var params =
                ShardFusionParams.builder()
                        .recipeOverride(target.id(), null)
                        .customPrice(target.id(), UNKNOWN);
        for (var item : catalog.allShards()) {
            if (!Double.isFinite(ShardRecipes.price(market, item.internalId())))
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
            return new Routes(expand(example, 1, false, true), null);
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

    private int quotedInputs(FusionRecipe recipe) {
        return (Double.isFinite(table.directUnitCost(recipe.input1())) ? 1 : 0)
                + (Double.isFinite(table.directUnitCost(recipe.input2())) ? 1 : 0);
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

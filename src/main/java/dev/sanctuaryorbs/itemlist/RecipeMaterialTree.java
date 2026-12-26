package dev.sanctuaryorbs.itemlist;

import java.util.*;

/**
 * Pure recursive crafting/shopping material tree planner combining NEU recipes, live MarketPrices,
 * and owned inventory + storage counts. Zero Minecraft client dependencies.
 */
public final class RecipeMaterialTree {
    private static final int MAX_DEPTH = 6;

    public record MaterialRow(
            String neuId,
            double required,
            int owned,
            int missing,
            double unitPrice,
            double missingCost,
            boolean bazaar) {}

    public record Plan(
            List<MaterialRow> rows,
            double totalCost,
            double totalMissingCost,
            double directCoins,
            double outputMarketValue,
            double profit,
            double marginPct) {
        public static final Plan EMPTY = new Plan(List.of(), 0.0, 0.0, 0.0, -1.0, 0.0, 0.0);

        public boolean isSatisfied() {
            for (var r : rows) if (r.missing() > 0) return false;
            return true;
        }
    }

    private RecipeMaterialTree() {}

    public static boolean supportsMaterials(NeuData.Recipe recipe) {
        if (recipe == null || recipe.inputs().isEmpty() || recipe.hasVariableCost()) return false;
        return switch (recipe.kind()) {
            case CRAFTING, FORGE, NPC_SHOP, KAT, TRADE -> true;
            case MOB_LOOT, ESSENCE -> false;
        };
    }

    public static Plan build(
            NeuData.Recipe recipe,
            NeuData data,
            MarketPrices prices,
            Map<String, Integer> ownedCounts,
            boolean expandRaw) {
        if (!supportsMaterials(recipe)) return Plan.EMPTY;

        Map<String, Integer> pool = new HashMap<>();
        if (ownedCounts != null) {
            ownedCounts.forEach((k, v) -> {
                if (k != null && !k.isEmpty() && v != null && v > 0) pool.put(k, v);
            });
        }
        Map<String, Double> leafRequired = new LinkedHashMap<>();
        Map<String, Integer> leafOwnedConsumed = new HashMap<>();
        double[] coins = {0.0};
        Set<String> visiting = new HashSet<>();
        if (!recipe.output().id().isEmpty()) {
            visiting.add(recipe.output().id());
        }

        Map<String, Double> mergedInputs = new LinkedHashMap<>();
        for (var ing : recipe.inputs()) {
            if (ing == null || ing.id().isEmpty() || ing.amount() <= 0) continue;
            mergedInputs.merge(ing.id(), ing.amount(), Double::sum);
        }
        for (var entry : mergedInputs.entrySet()) {
            accumulate(
                    entry.getKey(),
                    entry.getValue(),
                    data,
                    pool,
                    leafRequired,
                    leafOwnedConsumed,
                    coins,
                    visiting,
                    expandRaw,
                    0);
        }

        List<MaterialRow> rows = new ArrayList<>(leafRequired.size());
        double totalLeafCost = 0.0;
        double totalMissingCost = coins[0];
        boolean hasPrices = prices != null && prices.hasData();

        for (var e : leafRequired.entrySet()) {
            String id = e.getKey();
            double req = e.getValue();
            int reqCeil =
                    (int) Math.min(Integer.MAX_VALUE, Math.max(1L, (long) Math.ceil(req - 1e-9)));
            int owned =
                    expandRaw
                            ? leafOwnedConsumed.getOrDefault(id, 0)
                            : (ownedCounts == null
                                    ? 0
                                    : Math.max(0, ownedCounts.getOrDefault(id, 0)));
            int missing = Math.max(0, reqCeil - owned);
            double unitPrice = hasPrices ? Math.max(0.0, prices.value(id)) : 0.0;
            if (!Double.isFinite(unitPrice)) unitPrice = 0.0;
            double missingCost = missing * unitPrice;
            boolean bazaar = hasPrices && prices.bazaar(id) != null;

            totalLeafCost += req * unitPrice;
            totalMissingCost += missingCost;
            rows.add(new MaterialRow(id, req, owned, missing, unitPrice, missingCost, bazaar));
        }

        rows.sort((a, b) -> {
            boolean am = a.missing() > 0, bm = b.missing() > 0;
            if (am != bm) return am ? -1 : 1;
            int mc = Double.compare(b.missingCost(), a.missingCost());
            if (mc != 0) return mc;
            int mi = Integer.compare(b.missing(), a.missing());
            if (mi != 0) return mi;
            return Double.compare(b.required(), a.required());
        });

        double totalCost = totalLeafCost + coins[0];
        double outCount = recipe.output().amount() > 0 ? recipe.output().amount() : 1.0;
        double unitMarket =
                hasPrices && !recipe.output().id().isEmpty()
                        ? prices.value(recipe.output().id())
                        : -1.0;
        double marketVal =
                unitMarket > 0.0 && Double.isFinite(unitMarket) ? unitMarket * outCount : -1.0;
        double profit = (marketVal > 0.0 && totalCost > 0.0) ? (marketVal - totalCost) : 0.0;
        double margin = (marketVal > 0.0 && totalCost > 0.0) ? (profit / totalCost) * 100.0 : 0.0;

        return new Plan(
                Collections.unmodifiableList(rows),
                totalCost,
                totalMissingCost,
                coins[0],
                marketVal,
                profit,
                margin);
    }

    private static void accumulate(
            String id,
            double amount,
            NeuData data,
            Map<String, Integer> pool,
            Map<String, Double> leafRequired,
            Map<String, Integer> leafOwnedConsumed,
            double[] coins,
            Set<String> visiting,
            boolean expandRaw,
            int depth) {
        if ("SKYBLOCK_COIN".equals(id)) {
            coins[0] += amount;
            return;
        }
        if (!expandRaw) {
            leafRequired.merge(id, amount, Double::sum);
            return;
        }

        int needInt =
                (int) Math.min(Integer.MAX_VALUE, Math.max(1L, (long) Math.ceil(amount - 1e-9)));
        int available = pool.getOrDefault(id, 0);
        int used = Math.min(available, needInt);
        if (used > 0) {
            pool.put(id, available - used);
        }
        double shortage = Math.max(0.0, amount - used);

        if (shortage > 1e-9 && depth < MAX_DEPTH && data != null && !visiting.contains(id)) {
            NeuData.Recipe sub = findExpandableRecipe(id, data);
            if (sub != null) {
                double outAmount = sub.output().amount() > 0 ? sub.output().amount() : 1.0;
                double batches = Math.ceil((shortage - 1e-9) / outAmount);
                visiting.add(id);
                Map<String, Double> childMerged = new LinkedHashMap<>();
                for (var child : sub.inputs()) {
                    if (child == null || child.id().isEmpty() || child.amount() <= 0) continue;
                    childMerged.merge(child.id(), child.amount() * batches, Double::sum);
                }
                for (var child : childMerged.entrySet()) {
                    accumulate(
                            child.getKey(),
                            child.getValue(),
                            data,
                            pool,
                            leafRequired,
                            leafOwnedConsumed,
                            coins,
                            visiting,
                            true,
                            depth + 1);
                }
                visiting.remove(id);
                return;
            }
        }

        // Leaf item: record total amount required and how much was satisfied from pool.
        leafRequired.merge(id, amount, Double::sum);
        if (used > 0) {
            leafOwnedConsumed.merge(id, used, Integer::sum);
        }
    }

    private static NeuData.Recipe findExpandableRecipe(String id, NeuData data) {
        var item = data.items.get(id);
        if (item != null && item.vanilla()) return null;
        var list = data.recipesByOutput.get(id);
        if (list == null || list.isEmpty()) return null;
        for (var r : list) {
            if ((r.kind() == NeuData.Kind.CRAFTING || r.kind() == NeuData.Kind.FORGE)
                    && !r.hasVariableCost()
                    && !r.inputs().isEmpty()) {
                return r;
            }
        }
        return null;
    }
}

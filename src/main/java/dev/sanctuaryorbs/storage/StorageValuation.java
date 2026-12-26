package dev.sanctuaryorbs.storage;

import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.itemlist.NeuData;
import java.util.*;

/**
 * Pure valuation, recipe economics, and owned-item aggregation logic shared between StorageOverlay,
 * ItemRecipeScreen, and AutoCloseChest. Zero Minecraft client dependencies.
 */
public final class StorageValuation {
    public record ItemEntry(String neuId, int count, boolean soulbound) {
        public ItemEntry(String neuId, int count) {
            this(neuId, count, false);
        }
    }

    public record Summary(
            double totalCoins,
            double unsoulboundCoins,
            Map<Integer, Double> pageCoins,
            Map<Integer, Double> unsoulboundPageCoins,
            int pricedItems) {
        public static final Summary EMPTY = new Summary(0.0, 0.0, Map.of(), Map.of(), 0);

        public Summary(double totalCoins, Map<Integer, Double> pageCoins, int pricedItems) {
            this(totalCoins, totalCoins, pageCoins, pageCoins, pricedItems);
        }

        public double pageTotal(int pageIndex) {
            return pageCoins.getOrDefault(pageIndex, 0.0);
        }

        public double unsoulboundPageTotal(int pageIndex) {
            return unsoulboundPageCoins.getOrDefault(pageIndex, 0.0);
        }
    }

    public record RecipeEconomics(
            double craftCost, double marketValue, double profit, double marginPct) {
        public boolean hasMarketValue() {
            return marketValue > 0.0;
        }
    }

    private StorageValuation() {}

    public static double itemValue(String neuId, int count, MarketPrices prices) {
        if (neuId == null || neuId.isEmpty() || prices == null || !prices.hasData()) return -1.0;
        double unit = prices.value(neuId);
        if (unit <= 0.0 || !Double.isFinite(unit)) return -1.0;
        return unit * Math.max(1, count);
    }

    public static boolean exceedsThreshold(
            String neuId, int count, long threshold, MarketPrices prices) {
        if (threshold <= 0L) return false;
        double val = itemValue(neuId, count, prices);
        return val >= threshold;
    }

    public static boolean isSoulboundLore(List<String> cleanLore) {
        if (cleanLore == null || cleanLore.isEmpty()) return false;
        int start = Math.max(0, cleanLore.size() - 5);
        for (int i = cleanLore.size() - 1; i >= start; i--) {
            String raw = cleanLore.get(i);
            if (raw == null || raw.isBlank()) continue;
            String clean =
                    dev.sanctuaryorbs.core.SkyblockContext.stripFormatting(raw)
                            .trim()
                            .toLowerCase(Locale.ROOT);
            if (clean.equals("* soulbound *")
                    || clean.equals("* co-op soulbound *")
                    || clean.equals("soulbound")
                    || clean.equals("co-op soulbound")) {
                return true;
            }
        }
        return false;
    }

    public static Summary summarize(Map<Integer, List<ItemEntry>> pages, MarketPrices prices) {
        if (pages == null || pages.isEmpty() || prices == null || !prices.hasData())
            return Summary.EMPTY;
        double total = 0.0;
        double unsoulbound = 0.0;
        int priced = 0;
        Map<Integer, Double> perPage = new HashMap<>(pages.size() * 2);
        Map<Integer, Double> unsoulboundPerPage = new HashMap<>(pages.size() * 2);
        for (var entry : pages.entrySet()) {
            double pageSum = 0.0;
            double pageUnsoulbound = 0.0;
            var list = entry.getValue();
            if (list != null) {
                for (var item : list) {
                    if (item == null
                            || item.neuId() == null
                            || item.neuId().isEmpty()
                            || item.count() <= 0) continue;
                    double v = itemValue(item.neuId(), item.count(), prices);
                    if (v > 0.0) {
                        pageSum += v;
                        if (!item.soulbound()) pageUnsoulbound += v;
                        priced++;
                    }
                }
            }
            if (pageSum > 0.0) {
                perPage.put(entry.getKey(), pageSum);
                total += pageSum;
            }
            if (pageUnsoulbound > 0.0) {
                unsoulboundPerPage.put(entry.getKey(), pageUnsoulbound);
                unsoulbound += pageUnsoulbound;
            }
        }
        return new Summary(
                total,
                unsoulbound,
                Collections.unmodifiableMap(perPage),
                Collections.unmodifiableMap(unsoulboundPerPage),
                priced);
    }

    public static RecipeEconomics recipeEconomics(
            NeuData.Recipe recipe, NeuData data, MarketPrices prices) {
        if (recipe == null || prices == null || !prices.hasData() || recipe.hasVariableCost())
            return null;
        if (recipe.kind() == NeuData.Kind.MOB_LOOT || recipe.kind() == NeuData.Kind.ESSENCE)
            return null;
        if (recipe.inputs().isEmpty() || recipe.output().id().isEmpty()) return null;

        double totalCost = 0.0;
        boolean hasAnyInput = false;
        for (var ing : recipe.inputs()) {
            if (ing == null || ing.id().isEmpty() || ing.amount() <= 0) continue;
            hasAnyInput = true;
            if ("SKYBLOCK_COIN".equals(ing.id())) {
                totalCost += ing.amount();
                continue;
            }
            double unitCost = -1.0;
            var cc = data != null ? prices.craftCost(ing.id(), data) : null;
            if (cc != null && cc.cost() > 0.0) unitCost = cc.cost();
            else unitCost = prices.value(ing.id());
            if (unitCost <= 0.0 || !Double.isFinite(unitCost)) return null;
            totalCost += unitCost * ing.amount();
        }
        if (!hasAnyInput || totalCost <= 0.0 || !Double.isFinite(totalCost)) return null;

        double outCount = recipe.output().amount() > 0 ? recipe.output().amount() : 1.0;
        double unitMarket = prices.value(recipe.output().id());
        double marketTotal =
                unitMarket > 0.0 && Double.isFinite(unitMarket) ? unitMarket * outCount : -1.0;
        if (marketTotal > 0.0) {
            double profit = marketTotal - totalCost;
            double margin = (profit / totalCost) * 100.0;
            return new RecipeEconomics(totalCost, marketTotal, profit, margin);
        }
        return new RecipeEconomics(totalCost, -1.0, 0.0, 0.0);
    }

    public static Map<String, Integer> mergeOwnedCounts(
            Iterable<ItemEntry> inventory, Map<Integer, List<ItemEntry>> storagePages) {
        Map<String, Integer> counts = new HashMap<>();
        if (inventory != null) {
            for (var e : inventory) addCount(counts, e);
        }
        if (storagePages != null) {
            for (var page : storagePages.values()) {
                if (page == null) continue;
                for (var e : page) addCount(counts, e);
            }
        }
        return counts.isEmpty() ? Map.of() : Collections.unmodifiableMap(counts);
    }

    private static void addCount(Map<String, Integer> counts, ItemEntry entry) {
        if (entry == null || entry.neuId() == null || entry.neuId().isEmpty() || entry.count() <= 0)
            return;
        counts.merge(
                entry.neuId(),
                entry.count(),
                (a, b) -> {
                    long sum = (long) a + b;
                    return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
                });
    }

    public static int ownedStatusColor(int owned, int needed) {
        if (owned >= needed) return 0xff55ff55;
        if (owned > 0) return 0xffffcc55;
        return 0xffff6666;
    }

    public static String formatProfit(double profit, double marginPct) {
        String sign = profit >= 0 ? "+" : "-";
        String abs = MarketPrices.formatShort(Math.abs(profit));
        int pct = (int) Math.round(marginPct);
        String pctSign = pct >= 0 ? "+" : "";
        return sign + abs + " (" + pctSign + pct + "%)";
    }
}

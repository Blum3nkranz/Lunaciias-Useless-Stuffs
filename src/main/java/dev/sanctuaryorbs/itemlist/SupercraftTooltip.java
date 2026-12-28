package dev.sanctuaryorbs.itemlist;

import java.text.NumberFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure calculator for Hypixel SkyBlock's Supercraft tooltip. Computes the maximum number of crafts
 * supported by the most abundant ingredient and reports how much of each other ingredient is needed
 * to craft all of them. Zero Minecraft client/screen dependencies.
 */
public final class SupercraftTooltip {
    public record IngredientLine(String name, long owned, long perCraft) {}

    public record MissingItem(
            String name,
            String neuId,
            long totalNeeded,
            long owned,
            long missing,
            double estimatedCost) {}

    public record Analysis(
            long maxCrafts,
            long directCrafts,
            List<MissingItem> missingItems,
            double totalEstimatedCost) {}

    private static final Pattern INGREDIENT_LINE =
            Pattern.compile("^[✔✓✖✘✗×]?\\s*([\\d,]+)\\s*/\\s*([\\d,]+)\\s+(.+)$");

    private static volatile NeuData cachedData;
    private static volatile Map<String, List<String>> idsByName = Map.of();

    private SupercraftTooltip() {}

    public static Analysis analyze(List<String> rawLines, NeuData data, MarketPrices prices) {
        if (rawLines == null || rawLines.size() < 2) return null;

        boolean sawTitle = false;
        boolean sawMarker = false;
        boolean inIngredients = false;
        List<IngredientLine> ingredients = new ArrayList<>();

        for (String raw : rawLines) {
            if (raw == null) continue;
            String clean = NeuData.stripFormatting(raw).strip();
            if (clean.isEmpty()) continue;

            if (clean.contains("[Selene] 全部制作")
                    || clean.contains("[Selene] Craft All")
                    || clean.contains("[Selene] 当前材料最多可制作")
                    || clean.contains("[Selene] Max craftable")) {
                return null;
            }

            if (!sawTitle) {
                if (!clean.equalsIgnoreCase("Supercraft")) return null;
                sawTitle = true;
                inIngredients = true;
                continue;
            }

            String lower = clean.toLowerCase(Locale.ROOT);
            if (lower.startsWith("ingredients are taken from your")
                    || lower.startsWith("right-click to set amount")
                    || lower.startsWith("click to craft")
                    || lower.startsWith("missing ingredients")) {
                sawMarker = true;
                inIngredients = false;
                continue;
            }

            if (inIngredients) {
                Matcher m = INGREDIENT_LINE.matcher(clean);
                if (m.matches()) {
                    try {
                        long owned = Long.parseLong(m.group(1).replace(",", ""));
                        long perCraft = Long.parseLong(m.group(2).replace(",", ""));
                        String name = m.group(3).strip();
                        if (owned >= 0 && perCraft > 0 && !name.isEmpty()) {
                            ingredients.add(new IngredientLine(name, owned, perCraft));
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        if (!sawTitle || !sawMarker || ingredients.isEmpty()) return null;

        long maxCrafts = 0L;
        long directCrafts = Long.MAX_VALUE;
        for (var ing : ingredients) {
            long crafts = ing.owned() / ing.perCraft();
            if (crafts > maxCrafts) maxCrafts = crafts;
            if (crafts < directCrafts) directCrafts = crafts;
        }
        if (directCrafts == Long.MAX_VALUE) directCrafts = 0L;
        if (maxCrafts <= 0L) return null;

        boolean hasPrices = prices != null && prices.hasData();
        List<MissingItem> missingItems = new ArrayList<>();
        double totalCost = 0.0;
        boolean anyPriced = false;

        for (var ing : ingredients) {
            long totalNeeded =
                    maxCrafts > Long.MAX_VALUE / ing.perCraft()
                            ? Long.MAX_VALUE
                            : maxCrafts * ing.perCraft();
            if (totalNeeded <= ing.owned()) continue;
            long missing = totalNeeded - ing.owned();
            String neuId = resolveNeuId(ing.name(), data, prices);
            double estCost = -1.0;
            if (hasPrices && !neuId.isEmpty()) {
                double unit = prices.value(neuId);
                if (unit > 0.0 && Double.isFinite(unit)) {
                    estCost = unit * missing;
                    totalCost += estCost;
                    anyPriced = true;
                }
            }
            missingItems.add(
                    new MissingItem(ing.name(), neuId, totalNeeded, ing.owned(), missing, estCost));
        }

        return new Analysis(
                maxCrafts, directCrafts, List.copyOf(missingItems), anyPriced ? totalCost : -1.0);
    }

    public static List<String> formatLines(Analysis analysis, boolean zh) {
        if (analysis == null) return List.of();
        List<String> out = new ArrayList<>();
        out.add("");

        if (analysis.missingItems().isEmpty()) {
            out.add(
                    zh
                            ? "§b[Selene] §a当前材料最多可制作: §f" + fmt(analysis.maxCrafts()) + " 次"
                            : "§b[Selene] §aMax craftable: §f" + fmt(analysis.maxCrafts()));
            return out;
        }

        String header =
                zh
                        ? "§b[Selene] 全部制作 (§f×" + fmt(analysis.maxCrafts()) + "§b):"
                        : "§b[Selene] Craft All (§f×" + fmt(analysis.maxCrafts()) + "§b):";
        if (analysis.directCrafts() > 0) {
            header +=
                    zh
                            ? " §7(当前可做 " + fmt(analysis.directCrafts()) + " 次)"
                            : " §7(ready: " + fmt(analysis.directCrafts()) + ")";
        }
        out.add(header);

        for (var m : analysis.missingItems()) {
            var line = new StringBuilder();
            line.append(zh ? "  §e还需 §f" : "  §eNeed §f")
                    .append(fmt(m.missing()))
                    .append(" §a")
                    .append(m.name());
            if (m.owned() > 0) {
                line.append(zh ? " §7(共需 " : " §7(total ").append(fmt(m.totalNeeded())).append(')');
            }
            if (m.estimatedCost() > 0) {
                line.append(" §6(≈")
                        .append(MarketPrices.formatShort(m.estimatedCost()))
                        .append(')');
            }
            out.add(line.toString());
        }

        if (analysis.missingItems().size() >= 2 && analysis.totalEstimatedCost() > 0) {
            out.add(
                    "  §6"
                            + (zh ? "预计总花费: " : "Est. Total: ")
                            + MarketPrices.formatCoins(analysis.totalEstimatedCost()));
        }
        return out;
    }

    private static String resolveNeuId(String itemName, NeuData data, MarketPrices prices) {
        if (data == null || itemName == null || itemName.isBlank()) return "";
        var index = nameIndex(data);
        var ids = index.get(itemName.strip().toLowerCase(Locale.ROOT));
        if (ids == null || ids.isEmpty()) return "";
        if (ids.size() == 1 || prices == null || !prices.hasData()) return ids.getFirst();
        for (String id : ids) {
            if (prices.value(id) > 0.0) return id;
        }
        return ids.getFirst();
    }

    private static Map<String, List<String>> nameIndex(NeuData data) {
        if (data == cachedData) return idsByName;
        var map = new HashMap<String, List<String>>(data.items.size());
        for (var item : data.items.values()) {
            String key = item.cleanName().strip().toLowerCase(Locale.ROOT);
            if (!key.isEmpty()) map.computeIfAbsent(key, k -> new ArrayList<>(1)).add(item.id());
        }
        cachedData = data;
        idsByName = map;
        return map;
    }

    private static String fmt(long value) {
        return NumberFormat.getIntegerInstance(Locale.US).format(value);
    }
}

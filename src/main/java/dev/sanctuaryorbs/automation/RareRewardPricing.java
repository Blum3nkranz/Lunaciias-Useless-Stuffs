package dev.sanctuaryorbs.automation;

import dev.sanctuaryorbs.itemlist.ItemIdentity;
import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.itemlist.NeuData;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Pure price resolver mapping Auto Experiments Superpairs whitelist entries (built-in catalog,
 * observed server rewards, and custom user entries) to market prices without client/screen state.
 */
public final class RareRewardPricing {
    public enum Status {
        PRICED,
        LOADING,
        UNPRICED
    }

    public record PriceInfo(Status status, String neuId, double coins, double maxCoins, String text) {
        public static final PriceInfo LOADING = new PriceInfo(Status.LOADING, "", -1d, -1d, "...");
        public static final PriceInfo UNPRICED = new PriceInfo(Status.UNPRICED, "", -1d, -1d, "—");

        public boolean priced() {
            return status == Status.PRICED;
        }
    }

    private static final Pattern QTY_EDGE =
            Pattern.compile("(?i)^\\d+\\s*[x×]\\s+|\\s+[x×]\\s*\\d+$");
    private static final Pattern DIRECT_ID = Pattern.compile("^[A-Z0-9_;-]+$");
    private static final Pattern GUARDIAN_PREFIX =
            Pattern.compile(
                    "(?i)^(?:(common|uncommon|rare|epic|legendary|mythic)\\s+)?guardian(?:\\s+pet)?$");

    private static final Map<String, String> KNOWN_ITEMS =
            Map.ofEntries(
                    Map.entry("experiment the fish", "EXPERIMENT_THE_FISH"),
                    Map.entry("metaphysical serum", "METAPHYSICAL_SERUM"),
                    Map.entry("titanic experience bottle", "TITANIC_EXP_BOTTLE"),
                    Map.entry("grand experience bottle", "GRAND_EXP_BOTTLE"),
                    Map.entry("experience bottle", "EXP_BOTTLE"),
                    Map.entry("nadeshiko dye", "DYE_NADESHIKO"),
                    Map.entry("a beginner's guide to pesthunting", "PESTHUNTING_GUIDE"),
                    Map.entry("chain of the end times", "CHAIN_END_TIMES"),
                    Map.entry("end stone idol", "ENDSTONE_IDOL"),
                    Map.entry("ensnared snail", "ENSNARED_SNAIL"),
                    Map.entry("fateful stinger", "FATEFUL_STINGER"),
                    Map.entry("gold bottle cap", "GOLD_BOTTLE_CAP"),
                    Map.entry("golden bounty", "GOLDEN_BOUNTY"),
                    Map.entry("octopus tendril", "OCTOPUS_TENDRIL"),
                    Map.entry("severed hand", "SEVERED_HAND"),
                    Map.entry("severed pincer", "SEVERED_PINCER"),
                    Map.entry("troubled bubble", "TROUBLED_BUBBLE"),
                    Map.entry("vibrant coral", "VIBRANT_CORAL"));

    private static final Map<String, Integer> RARITY_TIER =
            Map.of(
                    "common", 0,
                    "uncommon", 1,
                    "rare", 2,
                    "epic", 3,
                    "legendary", 4,
                    "mythic", 5);

    private RareRewardPricing() {}

    public static String cleanDisplayName(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String stripped = NeuData.stripFormatting(raw);
        return QTY_EDGE.matcher(stripped).replaceAll("").strip();
    }

    public static PriceInfo resolve(String key, String displayName, MarketPrices prices) {
        return resolve(key, displayName, prices, null);
    }

    public static PriceInfo resolve(
            String key, String displayName, MarketPrices prices, NeuData data) {
        if (prices == null || !prices.hasData()) return PriceInfo.LOADING;
        String cleanName = cleanDisplayName(displayName);
        String keyBody = stripKeyPrefix(key);
        String cleanKeyBody = cleanDisplayName(keyBody);

        PriceInfo guardian = resolveGuardian(cleanName, prices);
        if (guardian != null) return guardian;
        if (!cleanKeyBody.equalsIgnoreCase(cleanName)) {
            guardian = resolveGuardian(cleanKeyBody, prices);
            if (guardian != null) return guardian;
        }

        PriceInfo direct = resolveDirectId(keyBody, prices);
        if (direct != null) return direct;

        PriceInfo known = resolveKnown(cleanName, prices);
        if (known != null) return known;
        known = resolveKnown(cleanKeyBody, prices);
        if (known != null) return known;

        PriceInfo enchant = resolveEnchant(cleanName, prices);
        if (enchant != null) return enchant;
        enchant = resolveEnchant(cleanKeyBody, prices);
        if (enchant != null) return enchant;

        if (data != null && !data.items.isEmpty()) {
            PriceInfo fromRepo = resolveFromNeuData(cleanName, prices, data);
            if (fromRepo != null) return fromRepo;
            if (!cleanKeyBody.equalsIgnoreCase(cleanName)) {
                fromRepo = resolveFromNeuData(cleanKeyBody, prices, data);
                if (fromRepo != null) return fromRepo;
            }
        }

        if (!cleanName.isEmpty()) {
            String guess =
                    cleanName
                            .toUpperCase(Locale.ROOT)
                            .replace("'", "")
                            .replace('-', '_')
                            .replaceAll("\\s+", "_");
            double v = prices.value(guess);
            if (v > 0) return single(guess, v);
        }

        return PriceInfo.UNPRICED;
    }

    /** Resolves the primary NEU ID for an entry, useful for testing and fallback inspection. */
    public static String resolveNeuId(String key, String displayName) {
        String cleanName = cleanDisplayName(displayName);
        String keyBody = stripKeyPrefix(key);
        String cleanKeyBody = cleanDisplayName(keyBody);

        var gm = GUARDIAN_PREFIX.matcher(cleanName);
        if (gm.matches()) {
            String tierName = gm.group(1);
            return tierName == null
                    ? "GUARDIAN"
                    : "GUARDIAN;" + RARITY_TIER.get(tierName.toLowerCase(Locale.ROOT));
        }

        if (key != null && (key.startsWith("id:") || key.startsWith("item:"))) {
            String upper = keyBody.toUpperCase(Locale.ROOT);
            if (DIRECT_ID.matcher(upper).matches()) return upper;
        }

        String known = KNOWN_ITEMS.get(cleanName.toLowerCase(Locale.ROOT));
        if (known != null) return known;
        known = KNOWN_ITEMS.get(cleanKeyBody.toLowerCase(Locale.ROOT));
        if (known != null) return known;

        String enchant = ItemIdentity.enchantmentNeuId(cleanName);
        if (!enchant.isEmpty()) return enchant;
        enchant = ItemIdentity.enchantmentNeuId(cleanKeyBody);
        if (!enchant.isEmpty()) return enchant;

        if (key != null && !key.startsWith(SuperpairsHandler.CUSTOM_PREFIX)) {
            String upper = key.trim().toUpperCase(Locale.ROOT);
            if (DIRECT_ID.matcher(upper).matches()) return upper;
        }
        return "";
    }

    private static String stripKeyPrefix(String key) {
        if (key == null || key.isBlank()) return "";
        if (key.startsWith(SuperpairsHandler.CUSTOM_PREFIX)) {
            return key.substring(SuperpairsHandler.CUSTOM_PREFIX.length()).strip();
        }
        if (key.startsWith("id:")) return key.substring(3).strip();
        if (key.startsWith("item:")) return key.substring(5).strip();
        return key.strip();
    }

    private static PriceInfo resolveGuardian(String cleanName, MarketPrices prices) {
        if (cleanName.isEmpty()) return null;
        var m = GUARDIAN_PREFIX.matcher(cleanName);
        if (!m.matches()) return null;
        String tierName = m.group(1);
        if (tierName != null) {
            String id = "GUARDIAN;" + RARITY_TIER.get(tierName.toLowerCase(Locale.ROOT));
            double v = prices.value(id);
            return v > 0 ? single(id, v) : PriceInfo.UNPRICED;
        }
        double min = Double.POSITIVE_INFINITY;
        double max = -1d;
        String bestId = "";
        for (int tier = 0; tier <= 4; tier++) {
            String id = "GUARDIAN;" + tier;
            double v = prices.value(id);
            if (v > 0) {
                if (v < min) min = v;
                if (v > max) {
                    max = v;
                    bestId = id;
                }
            }
        }
        if (max <= 0) return PriceInfo.UNPRICED;
        if (Math.abs(max - min) < 0.5d) return single(bestId, max);
        String text = MarketPrices.formatShort(min) + " - " + MarketPrices.formatShort(max);
        return new PriceInfo(Status.PRICED, bestId, min, max, text);
    }

    private static PriceInfo resolveDirectId(String candidate, MarketPrices prices) {
        if (candidate.isEmpty()) return null;
        String upper = candidate.toUpperCase(Locale.ROOT);
        if (!DIRECT_ID.matcher(upper).matches()) return null;
        double v = prices.value(upper);
        return v > 0 ? single(upper, v) : null;
    }

    private static PriceInfo resolveKnown(String cleanName, MarketPrices prices) {
        if (cleanName.isEmpty()) return null;
        String id = KNOWN_ITEMS.get(cleanName.toLowerCase(Locale.ROOT));
        if (id == null) return null;
        double v = prices.value(id);
        return v > 0 ? single(id, v) : PriceInfo.UNPRICED;
    }

    private static PriceInfo resolveEnchant(String cleanName, MarketPrices prices) {
        if (cleanName.isEmpty()) return null;
        String id = ItemIdentity.enchantmentNeuId(cleanName);
        if (id.isEmpty()) return null;
        double v = prices.value(id);
        if (v > 0) return single(id, v);
        int semi = id.indexOf(';');
        if (semi > 0) {
            String base = id.substring(0, semi);
            String lv = id.substring(semi + 1);
            if (!base.startsWith("ULTIMATE_")) {
                String ult = "ULTIMATE_" + base + ";" + lv;
                double uv = prices.value(ult);
                if (uv > 0) return single(ult, uv);
            }
            if ("LOOTING".equals(base)) {
                String alt = "LOOTING_NEW;" + lv;
                double av = prices.value(alt);
                if (av > 0) return single(alt, av);
            }
        }
        return null;
    }

    private static PriceInfo resolveFromNeuData(
            String cleanName, MarketPrices prices, NeuData data) {
        if (cleanName.isEmpty()) return null;
        String target = cleanName.toLowerCase(Locale.ROOT);
        for (var entry : data.items.entrySet()) {
            var item = entry.getValue();
            if (item == null || item.displayName() == null) continue;
            String repoName = NeuData.stripFormatting(item.displayName()).strip();
            if (repoName.equalsIgnoreCase(target)) {
                double v = prices.value(entry.getKey());
                if (v > 0) return single(entry.getKey(), v);
            }
        }
        return null;
    }

    private static PriceInfo single(String neuId, double coins) {
        return new PriceInfo(Status.PRICED, neuId, coins, coins, MarketPrices.formatShort(coins));
    }
}

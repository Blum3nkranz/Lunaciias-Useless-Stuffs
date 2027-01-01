package dev.sanctuaryorbs.itemlist;

import com.google.gson.*;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Immutable market price snapshot (Lowest BIN, 1d Avg BIN, 3d AH Avg, Hypixel Bazaar) and pure
 * recursive cycle-safe raw craft cost calculator + NEU-style English tooltip formatter. Adapted
 * from NotEnoughUpdates APIManager & ItemPriceInformation (LGPL-3.0-or-later).
 */
public final class MarketPrices {
    public record BazaarEntry(
            double buyPrice,
            double sellPrice,
            double instaBuy,
            double instaSell,
            double buyVolumeWeek,
            double sellVolumeWeek,
            String rawProductId) {
        public BazaarEntry(
                double buyPrice,
                double sellPrice,
                double instaBuy,
                double instaSell,
                double buyVolumeWeek,
                double sellVolumeWeek) {
            this(buyPrice, sellPrice, instaBuy, instaSell, buyVolumeWeek, sellVolumeWeek, "");
        }
    }

    public record AuctionAvg(double price, double cleanPrice, double sales, double cleanSales) {}

    public record CraftCost(double cost, boolean fromRecipe) {}

    public static final MarketPrices EMPTY =
            new MarketPrices(Map.of(), Map.of(), Map.of(), Map.of(), 0L, 0L);

    private static final Pattern BAZAAR_ENCHANT_PATTERN =
            Pattern.compile("ENCHANTMENT_(.+)_(\\d+)");
    private static final Pattern AH_PET_PATTERN =
            Pattern.compile(
                    "^LVL_(\\d+)_(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC)_([A-Z0-9_]+)$");
    private static final Pattern AH_RUNE_PATTERN = Pattern.compile("^([A-Z0-9_]+_RUNE)_(\\d+)$");
    private static final Pattern AH_POTION_PATTERN =
            Pattern.compile("^([A-Z0-9_]+)_POTION_(\\d+)((?:_(?:ENHANCED|EXTENDED|SPLASH))*)$");
    private static final Pattern AH_CRAB_HAT_ANIMATED_PATTERN =
            Pattern.compile("^PARTY_HAT_CRAB_ANIMATED_([A-Z]+)$");
    private static final Pattern AH_NEW_YEAR_CAKE_PATTERN =
            Pattern.compile("^NEW_YEAR_CAKE_(\\d+)$");
    private static final List<String> PET_RARITIES =
            List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");
    private static final Set<String> HARDCODED_VANILLA =
            Set.of(
                    "WOOD_AXE",
                    "WOOD_HOE",
                    "WOOD_PICKAXE",
                    "WOOD_SPADE",
                    "WOOD_SWORD",
                    "GOLD_AXE",
                    "GOLD_HOE",
                    "GOLD_PICKAXE",
                    "GOLD_SPADE",
                    "GOLD_SWORD",
                    "ROOKIE_HOE");
    private static final Pattern STORED_SACK = Pattern.compile(".*Stored:\\s*([\\d,]+)/.*");
    private static final Pattern STORED_AMOUNT = Pattern.compile(".*Amount:\\s*([\\d,]+).*");
    private static final Pattern STORED_COMPOST =
            Pattern.compile(".*Compost Available:\\s*([\\d,]+).*");
    private static final Pattern STORED_BAZAAR =
            Pattern.compile(".*(?:Offer|Order) amount:\\s*([\\d,]+)x.*");
    private static final Pattern STORED_OWNED =
            Pattern.compile(".*Owned:\\s*([\\d,]+)(?:\\s+Shards?)?\\s*$");
    private static final ThreadLocal<DecimalFormat> FMT_COINS =
            ThreadLocal.withInitial(() ->
                    new DecimalFormat("#,##0.#", DecimalFormatSymbols.getInstance(Locale.US)));
    private static final ThreadLocal<DecimalFormat> FMT_SHORT =
            ThreadLocal.withInitial(
                    () -> new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US)));
    private static final ThreadLocal<DecimalFormat> FMT_INT =
            ThreadLocal.withInitial(
                    () -> new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US)));

    public final Map<String, Long> lowestBin;
    public final Map<String, Double> avgBin1d;
    public final Map<String, AuctionAvg> auctionAvg3d;
    public final Map<String, BazaarEntry> bazaar;
    private final Map<String, String> bazaarAliases;
    public final long lowestBinUpdatedAt;
    public final long bazaarUpdatedAt;

    private final ConcurrentHashMap<String, Optional<CraftCost>> craftCostCache =
            new ConcurrentHashMap<>();

    public MarketPrices(
            Map<String, Long> lowestBin,
            Map<String, Double> avgBin1d,
            Map<String, BazaarEntry> bazaar,
            long lowestBinUpdatedAt,
            long bazaarUpdatedAt) {
        this(lowestBin, avgBin1d, Map.of(), bazaar, lowestBinUpdatedAt, bazaarUpdatedAt, Map.of());
    }

    public MarketPrices(
            Map<String, Long> lowestBin,
            Map<String, Double> avgBin1d,
            Map<String, AuctionAvg> auctionAvg3d,
            Map<String, BazaarEntry> bazaar,
            long lowestBinUpdatedAt,
            long bazaarUpdatedAt) {
        this(
                lowestBin,
                avgBin1d,
                auctionAvg3d,
                bazaar,
                lowestBinUpdatedAt,
                bazaarUpdatedAt,
                Map.of());
    }

    public MarketPrices(
            Map<String, Long> lowestBin,
            Map<String, Double> avgBin1d,
            Map<String, AuctionAvg> auctionAvg3d,
            Map<String, BazaarEntry> bazaar,
            long lowestBinUpdatedAt,
            long bazaarUpdatedAt,
            Map<String, String> bazaarAliases) {
        this.lowestBin = Map.copyOf(lowestBin);
        this.avgBin1d = Map.copyOf(avgBin1d);
        this.auctionAvg3d = Map.copyOf(auctionAvg3d);
        this.bazaar = Map.copyOf(bazaar);
        this.bazaarAliases = bazaarAliases == null ? Map.of() : Map.copyOf(bazaarAliases);
        this.lowestBinUpdatedAt = lowestBinUpdatedAt;
        this.bazaarUpdatedAt = bazaarUpdatedAt;
    }

    public MarketPrices withBazaarAliases(Map<String, String> aliases) {
        return new MarketPrices(
                lowestBin,
                avgBin1d,
                auctionAvg3d,
                bazaar,
                lowestBinUpdatedAt,
                bazaarUpdatedAt,
                aliases);
    }

    public boolean hasData() {
        return !lowestBin.isEmpty() || !bazaar.isEmpty() || !auctionAvg3d.isEmpty();
    }

    public long lowestBin(String neuId) {
        if (neuId == null || neuId.isEmpty()) return -1L;
        return lowestBin.getOrDefault(neuId, -1L);
    }

    public double avgBin1d(String neuId) {
        if (neuId == null || neuId.isEmpty()) return -1d;
        return avgBin1d.getOrDefault(neuId, -1d);
    }

    public AuctionAvg auctionAvg3d(String neuId) {
        return neuId == null || neuId.isEmpty() ? null : auctionAvg3d.get(neuId);
    }

    public BazaarEntry bazaar(String neuId) {
        return resolveBazaarEntry(neuId, null);
    }

    public String rawBazaarId(String neuId, NeuData data) {
        var entry = resolveBazaarEntry(neuId, data);
        if (entry != null && entry.rawProductId() != null && !entry.rawProductId().isEmpty()) {
            return entry.rawProductId();
        }
        return "";
    }

    private BazaarEntry resolveBazaarEntry(String neuId, NeuData data) {
        if (neuId == null || neuId.isEmpty()) return null;
        var direct = bazaar.get(neuId);
        if (direct != null) return direct;
        String alias = bazaarAliases.get(neuId);
        if (alias != null) {
            var hit = bazaar.get(alias);
            if (hit != null) return hit;
        }
        boolean shardNoTier = neuId.startsWith("ATTRIBUTE_SHARD_") && neuId.indexOf(';') < 0;
        if (shardNoTier) {
            String tierAlias = bazaarAliases.get(neuId + ";1");
            if (tierAlias != null) {
                var hit = bazaar.get(tierAlias);
                if (hit != null) return hit;
            }
        }
        if (data != null) {
            String dataAlias = data.shardBazaarByNeuId.get(neuId);
            if (dataAlias != null) {
                var hit = bazaar.get(dataAlias);
                if (hit != null) return hit;
            }
            if (shardNoTier) {
                String tierDataAlias = data.shardBazaarByNeuId.get(neuId + ";1");
                if (tierDataAlias != null) {
                    var hit = bazaar.get(tierDataAlias);
                    if (hit != null) return hit;
                }
            }
        }
        return null;
    }

    /**
     * Primary market value used for sorting and raw craft pricing: Bazaar insta-buy/buy, else
     * Lowest BIN, else 3d AH.
     */
    public double value(String neuId) {
        var bz = bazaar(neuId);
        if (bz != null) {
            if (bz.instaBuy() > 0) return bz.instaBuy();
            if (bz.buyPrice() > 0) return bz.buyPrice();
        }
        long lbin = lowestBin(neuId);
        if (lbin > 0) return lbin;
        var avg = auctionAvg3d(neuId);
        if (avg != null) {
            if (avg.cleanPrice() > 0) return avg.cleanPrice();
            if (avg.price() > 0) return avg.price();
        }
        return -1d;
    }

    public static String transformBazaarId(String hypixelId) {
        if (hypixelId == null) return "";
        var m = BAZAAR_ENCHANT_PATTERN.matcher(hypixelId);
        if (m.matches()) return m.group(1) + ";" + m.group(2);
        return hypixelId.replace(':', '-');
    }

    public static Map<String, Long> parseLowestBin(JsonObject json) {
        if (json == null) return Map.of();
        var map = new HashMap<String, Long>(json.size() * 2);
        var fallback = new HashMap<String, Long>();
        for (var e : json.entrySet()) {
            if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
                long v = e.getValue().getAsLong();
                if (v > 0) insertAuctionValue(map, fallback, e.getKey(), v, v);
            }
        }
        fallback.forEach(map::putIfAbsent);
        return map;
    }

    public static Map<String, Double> parseAvgBin(JsonObject json) {
        if (json == null) return Map.of();
        var map = new HashMap<String, Double>(json.size() * 2);
        var fallback = new HashMap<String, Double>();
        for (var e : json.entrySet()) {
            if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
                double v = e.getValue().getAsDouble();
                if (Double.isFinite(v) && v > 0) {
                    double rounded = Math.rint(v);
                    insertAuctionValue(map, fallback, e.getKey(), rounded, rounded);
                }
            }
        }
        fallback.forEach(map::putIfAbsent);
        return map;
    }

    public static Map<String, AuctionAvg> parseAuctionAvg3d(JsonObject json) {
        if (json == null) return Map.of();
        var map = new HashMap<String, AuctionAvg>(json.size() * 2);
        var fallback = new HashMap<String, AuctionAvg>();
        for (var e : json.entrySet()) {
            var val = e.getValue();
            if (val.isJsonPrimitive() && val.getAsJsonPrimitive().isNumber()) {
                // Flat number format from hysky.de/api/auctions/lowestbins/average?days=3
                double v = val.getAsDouble();
                if (Double.isFinite(v) && v > 0) {
                    double rounded = Math.rint(v);
                    insertAuctionValue(
                            map, fallback, e.getKey(), new AuctionAvg(rounded, 0, 0, 0), rounded);
                }
            } else if (val.isJsonObject()) {
                // Nested object format from moulberry.codes/auction_averages/3day.json.gz
                var obj = val.getAsJsonObject();
                double rawPrice = NeuData.number(obj, "price", 0);
                double count = Math.max(1, NeuData.number(obj, "count", 1));
                double unitPrice = rawPrice > 0 ? rawPrice / count : 0;
                double cleanPrice = NeuData.number(obj, "clean_price", 0);
                double sales = NeuData.number(obj, "sales", 0);
                double cleanSales = NeuData.number(obj, "clean_sales", 0);
                if (unitPrice > 0 || cleanPrice > 0) {
                    double cmp = cleanPrice > 0 ? cleanPrice : unitPrice;
                    insertAuctionValue(
                            map,
                            fallback,
                            e.getKey(),
                            new AuctionAvg(unitPrice, cleanPrice, sales, cleanSales),
                            cmp);
                }
            }
        }
        fallback.forEach(map::putIfAbsent);
        return map;
    }

    private static <T> void insertAuctionValue(
            Map<String, T> map,
            Map<String, T> fallback,
            String rawKey,
            T value,
            double numericPrice) {
        if (rawKey == null || rawKey.isEmpty()) return;
        map.put(rawKey, value);

        var pet = AH_PET_PATTERN.matcher(rawKey);
        if (pet.matches()) {
            int level = Integer.parseInt(pet.group(1));
            int tier = PET_RARITIES.indexOf(pet.group(2));
            String type = pet.group(3);
            if (tier >= 0) {
                String baseId = type + ";" + tier;
                map.put(baseId + "+" + level, value);
                if (level == 1) {
                    map.put(baseId, value);
                } else {
                    putMinFallback(fallback, baseId, value, numericPrice);
                }
            }
            return;
        }

        var rune = AH_RUNE_PATTERN.matcher(rawKey);
        if (rune.matches()) {
            map.put(rune.group(1) + ";" + rune.group(2), value);
            return;
        }

        var potion = AH_POTION_PATTERN.matcher(rawKey);
        if (potion.matches()) {
            String neuPotion = "POTION_" + potion.group(1) + ";" + potion.group(2);
            if (potion.group(3).isEmpty()) {
                map.put(neuPotion, value);
            } else {
                putMinFallback(fallback, neuPotion, value, numericPrice);
            }
            return;
        }

        var crab = AH_CRAB_HAT_ANIMATED_PATTERN.matcher(rawKey);
        if (crab.matches()) {
            map.put("PARTY_HAT_CRAB_" + crab.group(1) + "_ANIMATED", value);
            return;
        }

        if (AH_NEW_YEAR_CAKE_PATTERN.matcher(rawKey).matches()) {
            putMinFallback(fallback, "NEW_YEAR_CAKE", value, numericPrice);
            return;
        }

        if (rawKey.indexOf(':') >= 0) {
            map.put(rawKey.replace(':', '-'), value);
        }
    }

    private static <T> void putMinFallback(
            Map<String, T> fallback, String key, T value, double candidatePrice) {
        T prev = fallback.get(key);
        if (prev == null || candidatePrice < priceOf(prev)) {
            fallback.put(key, value);
        }
    }

    private static double priceOf(Object value) {
        if (value instanceof Long l) return l;
        if (value instanceof Double d) return d;
        if (value instanceof AuctionAvg a) return a.cleanPrice() > 0 ? a.cleanPrice() : a.price();
        return Double.POSITIVE_INFINITY;
    }

    public static Map<String, BazaarEntry> parseBazaar(JsonObject root) {
        if (root == null || !root.has("products") || !root.get("products").isJsonObject())
            return Map.of();
        var products = root.getAsJsonObject("products");
        var map = new HashMap<String, BazaarEntry>(products.size() * 2);
        for (var e : products.entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            var prod = e.getValue().getAsJsonObject();
            if (!prod.has("quick_status") || !prod.get("quick_status").isJsonObject()) continue;
            var qs = prod.getAsJsonObject("quick_status");
            double buyPrice = NeuData.number(qs, "buyPrice", 0);
            double sellPrice = NeuData.number(qs, "sellPrice", 0);
            double buyWeek = NeuData.number(qs, "buyMovingWeek", 0);
            double sellWeek = NeuData.number(qs, "sellMovingWeek", 0);
            double instaBuy = firstSummaryPrice(prod, "buy_summary");
            double instaSell = firstSummaryPrice(prod, "sell_summary");
            if (buyPrice <= 0 && sellPrice <= 0 && instaBuy <= 0 && instaSell <= 0) continue;
            map.put(
                    transformBazaarId(e.getKey()),
                    new BazaarEntry(
                            buyPrice, sellPrice, instaBuy, instaSell, buyWeek, sellWeek, e.getKey()));
        }
        return map;
    }

    private static double firstSummaryPrice(JsonObject prod, String key) {
        if (!prod.has(key) || !prod.get(key).isJsonArray()) return 0;
        var arr = prod.getAsJsonArray(key);
        if (arr.isEmpty() || !arr.get(0).isJsonObject()) return 0;
        return NeuData.number(arr.get(0).getAsJsonObject(), "pricePerUnit", 0);
    }

    public CraftCost craftCost(String neuId, NeuData data) {
        if (neuId == null || neuId.isEmpty() || data == null) return null;
        var cached = craftCostCache.get(neuId);
        if (cached != null) return cached.orElse(null);
        var computed = computeCraftCost(neuId, data, new HashSet<>());
        craftCostCache.put(neuId, Optional.ofNullable(computed));
        return computed;
    }

    private CraftCost computeCraftCost(String neuId, NeuData data, Set<String> visited) {
        var cached = craftCostCache.get(neuId);
        if (cached != null) return cached.orElse(null);
        if (!visited.add(neuId)) return null;

        boolean vanilla = isVanilla(neuId, data);
        double best = Double.POSITIVE_INFINITY;
        var bz = resolveBazaarEntry(neuId, data);
        if (bz != null && bz.instaBuy() > 0) best = Math.min(best, bz.instaBuy());
        else if (bz != null && bz.buyPrice() > 0) best = Math.min(best, bz.buyPrice());

        if (!vanilla) {
            long lbin = lowestBin(neuId);
            if (lbin > 0) {
                best = Math.min(best, lbin);
            } else {
                var avg = auctionAvg3d(neuId);
                if (avg != null && avg.price() > 0) best = Math.min(best, avg.price());
            }
        }

        boolean fromRecipe = false;
        var recipes = data.recipesByOutput.get(neuId);
        if (recipes != null) {
            RECIPE_LOOP:
            for (var r : recipes) {
                if (r.kind() != NeuData.Kind.CRAFTING
                        && r.kind() != NeuData.Kind.FORGE
                        && r.kind() != NeuData.Kind.NPC_SHOP) {
                    continue;
                }
                if (r.kind() == NeuData.Kind.NPC_SHOP && vanilla) continue;
                if (r.hasVariableCost() || r.inputs().isEmpty()) continue;
                double total = 0;
                boolean hasAnyIngredient = false;
                for (var ing : r.inputs()) {
                    if (ing.id().isEmpty() || ing.amount() <= 0) continue;
                    hasAnyIngredient = true;
                    if ("SKYBLOCK_COIN".equals(ing.id())) {
                        total += ing.amount();
                        continue;
                    }
                    var sub = computeCraftCost(ing.id(), data, visited);
                    if (sub == null) continue RECIPE_LOOP;
                    total += sub.cost() * ing.amount();
                }
                if (!hasAnyIngredient) continue;
                double outCount = r.output().amount() > 0 ? r.output().amount() : 1;
                double perUnit = total / outCount;
                if (perUnit > 0 && perUnit < best) {
                    best = perUnit;
                    fromRecipe = true;
                }
            }
        }
        visited.remove(neuId);
        if (!Double.isFinite(best) || best <= 0) return null;
        return new CraftCost(best, fromRecipe);
    }

    private static boolean isVanilla(String neuId, NeuData data) {
        if (HARDCODED_VANILLA.contains(neuId)) return true;
        String base = neuId.split("-")[0];
        var item = data.items.get(base);
        return item != null && item.vanilla();
    }

    public static int detectStoredMultiplier(
            List<String> cleanLore, int stackCount, int maxStackSize) {
        if (cleanLore != null) {
            for (String line : cleanLore) {
                for (Pattern p :
                        new Pattern[] {
                            STORED_SACK, STORED_AMOUNT, STORED_COMPOST, STORED_BAZAAR, STORED_OWNED
                        }) {
                    var m = p.matcher(line);
                    if (m.matches()) {
                        try {
                            int n = Integer.parseInt(m.group(1).replace(",", ""));
                            if (n > 0) return n;
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        }
        return stackCount > 1 ? stackCount : Math.max(1, maxStackSize);
    }

    /** Formats tooltip price lines in exact NotEnoughUpdates English style. */
    public List<String> formatTooltipLines(
            String neuId, NeuData data, int shiftMultiplier, boolean shiftHeld) {
        return formatTooltipLines(neuId, data, shiftMultiplier, shiftHeld, false, false);
    }

    public List<String> formatTooltipLines(
            String neuId,
            NeuData data,
            int shiftMultiplier,
            boolean shiftHeld,
            boolean ignoredLocale) {
        return formatTooltipLines(neuId, data, shiftMultiplier, shiftHeld, ignoredLocale, false);
    }

    public List<String> formatTooltipLines(
            String neuId,
            NeuData data,
            int shiftMultiplier,
            boolean shiftHeld,
            boolean ignoredLocale,
            boolean compact) {
        if (neuId == null || neuId.isEmpty() || "SKYBLOCK_MENU".equals(neuId)) return List.of();
        var bz = resolveBazaarEntry(neuId, data);
        long lbin = lowestBin(neuId);
        double avg1d = avgBin1d(neuId);
        var avg3d = auctionAvg3d(neuId);
        var craft = craftCost(neuId, data);
        if (bz == null
                && lbin <= 0
                && avg1d <= 0
                && avg3d == null
                && (craft == null || !craft.fromRecipe())) {
            return List.of();
        }

        int mult = shiftHeld ? Math.max(1, shiftMultiplier) : 1;
        int plusIdx = neuId.indexOf('+');
        String basePetId = plusIdx > 0 ? neuId.substring(0, plusIdx) : "";
        String petLevelTag = plusIdx > 0 ? neuId.substring(plusIdx + 1) : "";
        boolean hasPetLevel =
                !petLevelTag.isEmpty() && petLevelTag.chars().allMatch(Character::isDigit);
        String levelSuffix = hasPetLevel ? " (Lv" + petLevelTag + ")" : "";
        long altPetBin = -1L;
        String altPetLabel = "";
        if (bz == null && hasPetLevel) {
            long lv1 = lowestBin(basePetId + "+1");
            if (lv1 > 0 && lv1 != lbin) {
                altPetBin = lv1;
                altPetLabel = "Lv1";
            }
        } else if (bz == null && !hasPetLevel) {
            long lv200 = lowestBin(neuId + "+200");
            long lv100 = lowestBin(neuId + "+100");
            if (lv200 > 0 && lv200 != lbin) {
                altPetBin = lv200;
                altPetLabel = "Lv200";
            } else if (lv100 > 0 && lv100 != lbin) {
                altPetBin = lv100;
                altPetLabel = "Lv100";
            }
        }

        var out = new ArrayList<String>(compact ? 4 : 8);
        out.add("");
        if (compact) {
            if (bz != null) {
                if (bz.buyPrice() > 0 || bz.sellPrice() > 0) {
                    String buy = bz.buyPrice() > 0 ? formatShort(bz.buyPrice() * mult) : "-";
                    String sell = bz.sellPrice() > 0 ? formatShort(bz.sellPrice() * mult) : "-";
                    out.add(
                            "§e§lBZ: §6§lBuy "
                                    + buy
                                    + " §7/ §6§lSell "
                                    + sell
                                    + (mult > 1 ? " §8(x" + formatInteger(mult) + ")" : ""));
                } else if (bz.instaBuy() > 0 || bz.instaSell() > 0) {
                    String buy = bz.instaBuy() > 0 ? formatShort(bz.instaBuy() * mult) : "-";
                    String sell = bz.instaSell() > 0 ? formatShort(bz.instaSell() * mult) : "-";
                    out.add(
                            "§e§lBZ Insta: §6§l"
                                    + buy
                                    + " §7/ §6§l"
                                    + sell
                                    + (mult > 1 ? " §8(x" + formatInteger(mult) + ")" : ""));
                }
            } else if (lbin > 0) {
                String line =
                        formatNeuPrice("Lowest BIN" + levelSuffix + ": ", lbin * (double) mult);
                if (altPetBin > 0)
                    line +=
                            " §7/ §6§l"
                                    + altPetLabel
                                    + " "
                                    + formatShort(altPetBin * (double) mult);
                out.add(line);
            } else if (avg3d != null && (avg3d.cleanPrice() > 0 || avg3d.price() > 0)) {
                out.add(
                        formatNeuPrice(
                                (avg3d.cleanPrice() > 0 ? "AH Price (Clean)" : "AH Price")
                                        + levelSuffix
                                        + ": ",
                                (avg3d.cleanPrice() > 0 ? avg3d.cleanPrice() : avg3d.price())
                                        * mult));
            }
            if (craft != null && craft.fromRecipe() && craft.cost() > 0) {
                out.add(formatNeuPrice("Raw Craft Cost: ", craft.cost() * mult));
            }
            return out;
        }
        if (bz != null) {
            if (!shiftHeld && shiftMultiplier > 1) {
                out.add("§8[SHIFT show x" + formatInteger(shiftMultiplier) + "]");
            }
            if (bz.buyPrice() > 0) out.add(formatNeuPrice("Bazaar Buy: ", bz.buyPrice() * mult));
            if (bz.sellPrice() > 0) out.add(formatNeuPrice("Bazaar Sell: ", bz.sellPrice() * mult));
            if (bz.instaBuy() > 0)
                out.add(formatNeuPrice("Bazaar Insta-Buy: ", bz.instaBuy() * mult));
            if (bz.instaSell() > 0)
                out.add(formatNeuPrice("Bazaar Insta-Sell: ", bz.instaSell() * mult));
            if (craft != null && craft.fromRecipe() && craft.cost() > 0) {
                out.add(formatNeuPrice("Raw Craft Cost: ", craft.cost() * mult));
            }
        } else {
            if (!shiftHeld && shiftMultiplier > 1 && (lbin > 0 || avg1d > 0 || avg3d != null)) {
                out.add("§8[SHIFT show x" + formatInteger(shiftMultiplier) + "]");
            }
            if (lbin > 0)
                out.add(formatNeuPrice("Lowest BIN" + levelSuffix + ": ", lbin * (double) mult));
            if (altPetBin > 0)
                out.add(
                        formatNeuPrice(
                                "Lowest BIN (" + altPetLabel + "): ", altPetBin * (double) mult));
            if (avg1d > 0)
                out.add(formatNeuPrice("AVG Lowest BIN" + levelSuffix + ": ", avg1d * mult));
            if (avg3d != null) {
                if (avg3d.cleanPrice() > 0) {
                    out.add(
                            formatNeuPrice(
                                    "AH Price (Clean)" + levelSuffix + ": ",
                                    avg3d.cleanPrice() * mult));
                } else if (avg3d.price() > 0) {
                    out.add(formatNeuPrice("AH Price" + levelSuffix + ": ", avg3d.price() * mult));
                }
            }
            if (craft != null && craft.fromRecipe() && craft.cost() > 0) {
                out.add(formatNeuPrice("Raw Craft Cost: ", craft.cost() * mult));
            }
        }
        return out;
    }

    public static String formatNeuPrice(String label, double price) {
        var fmt = FMT_COINS.get();
        String number =
                (price > 5 && price < Integer.MAX_VALUE)
                        ? fmt.format((int) price)
                        : fmt.format(price);
        return "§e§l" + label + "§6§l" + number + " coins";
    }

    public static String formatCoins(double coins) {
        return FMT_COINS.get().format(coins) + " coins";
    }

    public static String formatShort(double value) {
        double abs = Math.abs(value);
        if (abs >= 1_000_000_000d) return trim(value / 1_000_000_000d) + "B";
        if (abs >= 1_000_000d) return trim(value / 1_000_000d) + "M";
        if (abs >= 1_000d) return trim(value / 1_000d) + "K";
        return trim(value);
    }

    private static String trim(double v) {
        return FMT_SHORT.get().format(v);
    }

    private static String formatInteger(int n) {
        return FMT_INT.get().format(n);
    }
}

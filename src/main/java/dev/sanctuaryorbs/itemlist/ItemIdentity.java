package dev.sanctuaryorbs.itemlist;

import com.google.gson.JsonParser;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * Adapted from Skyblocker ItemUtils.getNeuId, 64fd061b9eee19cdd2392d3baf96ef780acc6435,
 * LGPL-3.0-or-later.
 */
public final class ItemIdentity {
    private record Cached(
            CustomData custom, Component name, ItemLore lore, Object repository, String id) {}

    private record PriceMeta(
            String skyblockId,
            boolean isShiny,
            long winningBid,
            int cakeYear,
            boolean soulboundNbt) {}

    private static final int MAX_PRICE_META_CACHE = 4096;
    private static final Map<ItemStack, Cached> cache = new WeakHashMap<>();
    private static final IdentityHashMap<CustomData, PriceMeta> priceMetaCache =
            new IdentityHashMap<>();
    private static final PriceMeta EMPTY_PRICE_META = new PriceMeta("", false, 0L, 0, false);

    private ItemIdentity() {}

    private static PriceMeta priceMeta(CustomData custom) {
        if (custom == null || custom.isEmpty()) return EMPTY_PRICE_META;
        synchronized (priceMetaCache) {
            var cached = priceMetaCache.get(custom);
            if (cached != null) return cached;
        }
        CompoundTag data = custom.copyTag();
        boolean soulboundNbt =
                data.getBooleanOr("donated_museum", false)
                        || data.getByteOr("donated_museum", (byte) 0) != 0
                        || data.getBooleanOr("soulbound", false)
                        || data.getByteOr("soulbound", (byte) 0) != 0;
        var meta =
                new PriceMeta(
                        data.getStringOr("id", ""),
                        data.getBooleanOr("is_shiny", false)
                                || data.getByteOr("is_shiny", (byte) 0) != 0,
                        data.getLongOr("winning_bid", 0L),
                        data.getIntOr("new_years_cake", 0),
                        soulboundNbt);
        synchronized (priceMetaCache) {
            if (priceMetaCache.size() >= MAX_PRICE_META_CACHE) priceMetaCache.clear();
            priceMetaCache.put(custom, meta);
        }
        return meta;
    }

    public static boolean isSoulbound(ItemStack item) {
        if (item == null || item.isEmpty()) return false;
        if (priceMeta(item.get(DataComponents.CUSTOM_DATA)).soulboundNbt()) return true;
        ItemLore lore = item.get(DataComponents.LORE);
        if (lore == null || lore.lines().isEmpty()) return false;
        var lines = lore.lines();
        int start = Math.max(0, lines.size() - 5);
        var tail = new ArrayList<String>(lines.size() - start);
        for (int i = start; i < lines.size(); i++) tail.add(lines.get(i).getString());
        return dev.sanctuaryorbs.storage.StorageValuation.isSoulboundLore(tail);
    }

    public static String skyblockId(ItemStack item) {
        return item == null || item.isEmpty()
                ? ""
                : priceMeta(item.get(DataComponents.CUSTOM_DATA)).skyblockId();
    }

    private static CompoundTag tag(ItemStack item) {
        return item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    public static synchronized String neuId(ItemStack item) {
        if (item.isEmpty()) return "";
        var custom = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        var name = item.get(DataComponents.CUSTOM_NAME);
        var lore = item.get(DataComponents.LORE);
        var repository = ItemListFeature.data();
        var known = cache.get(item);
        if (known != null
                && known.custom == custom
                && known.name == name
                && known.lore == lore
                && known.repository == repository) return known.id;
        String id = resolve(item, custom.copyTag());
        cache.put(item, new Cached(custom, name, lore, repository, id));
        return id;
    }

    private static String resolve(ItemStack item, CompoundTag data) {
        String explicit = data.getStringOr("lus_neu_id", "");
        if (!explicit.isEmpty()) return explicit;
        String id = data.getStringOr("id", "");
        return switch (id) {
            case "ENCHANTED_BOOK" -> {
                String nbtId = numbered(data.getCompoundOrEmpty("enchantments"), "");
                if (!nbtId.isEmpty()) yield nbtId;
                var lore = item.get(DataComponents.LORE);
                List<String> lines =
                        (lore == null || lore.lines().isEmpty()) ? List.of() : cleanLore(lore);
                yield resolveEnchantmentBookFromLore(
                        dev.sanctuaryorbs.customize.ItemCustomize.originalHoverName(item)
                                .getString(),
                        lines);
            }
            case "RUNE", "UNIQUE_RUNE" -> numbered(data.getCompoundOrEmpty("runes"), "_RUNE");
            case "PET" -> {
                try {
                    var pet =
                            JsonParser.parseString(data.getStringOr("petInfo", ""))
                                    .getAsJsonObject();
                    int tier =
                            List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC")
                                    .indexOf(NeuData.text(pet, "tier", ""));
                    if (tier >= 0
                            && "PET_ITEM_TIER_BOOST".equals(NeuData.text(pet, "heldItem", ""))
                            && tier < 5) {
                        tier++;
                    }
                    yield tier < 0 ? "" : NeuData.text(pet, "type", "") + ";" + tier;
                } catch (RuntimeException e) {
                    yield "";
                }
            }
            case "ABICASE" -> {
                String model = data.getStringOr("model", "").toUpperCase(Locale.ROOT);
                yield model.isEmpty() ? id : "ABICASE_" + model;
            }
            case "POTION" ->
                    "POTION_"
                            + data.getStringOr("potion", "").toUpperCase(Locale.ROOT)
                            + ";"
                            + data.getIntOr("potion_level", 0);
            case "ATTRIBUTE_SHARD" -> {
                var attrs = data.getCompoundOrEmpty("attributes");
                String attrKey = attrs.keySet().stream().sorted().findFirst().orElse("");
                int attrLevel = attrKey.isEmpty() ? 0 : attrs.getIntOr(attrKey, 0);
                yield resolveShard(
                        id,
                        attrKey,
                        attrLevel,
                        dev.sanctuaryorbs.customize.ItemCustomize.originalHoverName(item)
                                .getString(),
                        cleanLore(item.get(DataComponents.LORE)),
                        ItemListFeature.data());
            }
            case "" -> {
                var lore = item.get(DataComponents.LORE);
                List<String> lines =
                        (lore == null || lore.lines().isEmpty()) ? List.of() : cleanLore(lore);
                String hover =
                        dev.sanctuaryorbs.customize.ItemCustomize.originalHoverName(item)
                                .getString();
                if (item.is(net.minecraft.world.item.Items.ENCHANTED_BOOK)
                        || NeuData.stripFormatting(hover)
                                .trim()
                                .equalsIgnoreCase("Enchanted Book")) {
                    String bookId = resolveEnchantmentBookFromLore(hover, lines);
                    if (!bookId.isEmpty()) yield bookId;
                }
                yield resolveShard("", "", 0, hover, lines, ItemListFeature.data());
            }
            case "PARTY_HAT_CRAB", "BALLOON_HAT_2024", "BALLOON_HAT_2025", "CAKE_HAT_2026" ->
                    id + "_" + data.getStringOr("party_hat_color", "").toUpperCase(Locale.ROOT);
            case "PARTY_HAT_CRAB_ANIMATED" ->
                    "PARTY_HAT_CRAB_"
                            + data.getStringOr("party_hat_color", "").toUpperCase(Locale.ROOT)
                            + "_ANIMATED";
            case "PARTY_HAT_SLOTH" ->
                    id + "_" + data.getStringOr("party_hat_emoji", "").toUpperCase(Locale.ROOT);
            case "FACTION_RABBIT" ->
                    id + "_" + data.getStringOr("faction_rabbit_id", "").toUpperCase(Locale.ROOT);
            default ->
                    id.startsWith("SHARD_")
                            ? resolveShard(id, "", 0, "", List.of(), ItemListFeature.data())
                            : id.replace(':', '-');
        };
    }

    static String resolveShard(
            String skyblockId,
            String attrKey,
            int attrLevel,
            String hoverName,
            List<String> cleanLore,
            NeuData repository) {
        if ("ATTRIBUTE_SHARD".equals(skyblockId)) {
            String attrCandidate =
                    (attrKey != null && !attrKey.isEmpty() && attrLevel > 0)
                            ? "ATTRIBUTE_SHARD_"
                                    + attrKey.toUpperCase(Locale.ROOT)
                                    + ";"
                                    + attrLevel
                            : "";
            if (!attrCandidate.isEmpty()
                    && repository != null
                    && (repository.items.containsKey(attrCandidate)
                            || repository.shardBazaarByNeuId.containsKey(attrCandidate))) {
                return attrCandidate;
            }
            if (repository != null) {
                String resolved = repository.resolveShardNeuId(hoverName, cleanLore);
                if (!resolved.isEmpty()) return resolved;
            }
            String fallback = NeuData.fallbackShardBazaarId(hoverName);
            if (!fallback.isEmpty()) return fallback;
            return attrCandidate.isEmpty() ? "ATTRIBUTE_SHARD" : attrCandidate;
        }
        if (skyblockId == null || skyblockId.isEmpty()) {
            String cleanName = NeuData.stripFormatting(hoverName).trim();
            boolean nameSignal =
                    cleanName.endsWith(" Shard")
                            || ((cleanName.startsWith("BUY ") || cleanName.startsWith("SELL "))
                                    && cleanName.contains(" Shard"));
            boolean loreSignal = false;
            if (cleanLore != null) {
                for (String line : cleanLore) {
                    if (line == null || line.isEmpty()) continue;
                    String upper = line.toUpperCase(Locale.ROOT);
                    if ((upper.contains("(ID ") && upper.contains("SHARD"))
                            || upper.contains("HUNTING BOX")
                            || upper.contains("SYPHON")
                            || (upper.contains("SOURCE:") && upper.contains("SHARD"))) {
                        loreSignal = true;
                        break;
                    }
                }
            }
            if (!nameSignal && !loreSignal) return "";
            if (repository != null) {
                String resolved = repository.resolveShardNeuId(hoverName, cleanLore);
                if (!resolved.isEmpty()) return resolved;
            }
            if (cleanName.contains(" Shard")) {
                String fallback = NeuData.fallbackShardBazaarId(hoverName);
                if (!fallback.isEmpty()) return fallback;
            }
            return "";
        }
        if (skyblockId.startsWith("SHARD_")) {
            return repository == null
                    ? skyblockId
                    : repository.shardNeuIdByBazaar.getOrDefault(skyblockId, skyblockId);
        }
        return "";
    }

    private static List<String> cleanLore(ItemLore lore) {
        if (lore == null || lore.lines().isEmpty()) return List.of();
        var out = new ArrayList<String>(lore.lines().size());
        for (var line : lore.lines()) out.add(NeuData.stripFormatting(line.getString()));
        return out;
    }

    private static final java.util.regex.Pattern PET_LEVEL_PATTERN =
            java.util.regex.Pattern.compile("^\\[Lvl?\\s*(\\d+)]");

    static int parsePetLevel(String cleanName) {
        if (cleanName == null || cleanName.isEmpty()) return 0;
        var m = PET_LEVEL_PATTERN.matcher(NeuData.stripFormatting(cleanName).trim());
        if (!m.find()) return 0;
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static String resolvePriceId(
            String neuId,
            String skyblockId,
            boolean isShiny,
            long winningBid,
            int newYearCakeYear,
            int petLevel,
            MarketPrices prices) {
        if (neuId == null || neuId.isEmpty()) return "";
        if (prices == null || !prices.hasData()) return neuId;
        if (isShiny && prices.value("SHINY_" + neuId) > 0) return "SHINY_" + neuId;
        if ("MIDAS_SWORD".equals(neuId)
                && winningBid >= 50_000_000L
                && prices.value("MIDAS_SWORD_50M") > 0) return "MIDAS_SWORD_50M";
        if ("MIDAS_STAFF".equals(neuId)
                && winningBid >= 100_000_000L
                && prices.value("MIDAS_STAFF_100M") > 0) return "MIDAS_STAFF_100M";
        if ("NEW_YEAR_CAKE".equals(skyblockId)
                && newYearCakeYear > 0
                && prices.value("NEW_YEAR_CAKE_" + newYearCakeYear) > 0) {
            return "NEW_YEAR_CAKE_" + newYearCakeYear;
        }
        if ("PET".equals(skyblockId)) {
            if (petLevel >= 200 && prices.value(neuId + "+200") > 0) return neuId + "+200";
            if (petLevel >= 100 && prices.value(neuId + "+100") > 0) return neuId + "+100";
        }
        int semi = neuId.indexOf(';');
        if (semi > 0 && prices.value(neuId) <= 0) {
            String base = neuId.substring(0, semi);
            String lv = neuId.substring(semi + 1);
            String alias = ENCHANT_ID_ALIASES.get(base);
            if (alias != null && prices.value(alias + ";" + lv) > 0) return alias + ";" + lv;
            if (!base.startsWith("ULTIMATE_") && prices.value("ULTIMATE_" + base + ";" + lv) > 0)
                return "ULTIMATE_" + base + ";" + lv;
            if ("LOOTING".equals(base) && prices.value("LOOTING_NEW;" + lv) > 0)
                return "LOOTING_NEW;" + lv;
        }
        return neuId;
    }

    private static final java.util.regex.Pattern ENCHANT_BOOK_LINE =
            java.util.regex.Pattern.compile("^([A-Za-z][A-Za-z '\\-]+?)\\s+([IVXLCDM]+|\\d+)$");
    private static final Map<String, String> ENCHANT_ID_ALIASES =
            Map.ofEntries(
                    Map.entry("DRAIN", "SYPHON"),
                    Map.entry("WOODSPLITTER", "ARCANE"),
                    Map.entry("DRAGON_TRACER", "AIMING"),
                    Map.entry("GRAVITY", "DRAGON_HUNTER"),
                    Map.entry("PRISMATIC", "PRISTINE"),
                    Map.entry("PYROCLASM", "MAGMARIZER"),
                    Map.entry("VIVACIOUS_VITALITY", "FEROCIOUS_MANA"),
                    Map.entry("HARDENED_VITALITY", "HARDENED_MANA"),
                    Map.entry("STRONG_VITALITY", "STRONG_MANA"),
                    Map.entry("VAMPIRIC_VITALITY", "MANA_VAMPIRE"),
                    Map.entry("TURBO_CACTI", "TURBO_CACTUS"),
                    Map.entry("TURBO_COCOA", "TURBO_COCO"),
                    Map.entry("DUPLEX", "ULTIMATE_REITERATE"),
                    Map.entry("BANK", "ULTIMATE_BANK"),
                    Map.entry("BOBBIN_TIME", "ULTIMATE_BOBBIN_TIME"),
                    Map.entry("CHIMERA", "ULTIMATE_CHIMERA"),
                    Map.entry("COMBO", "ULTIMATE_COMBO"),
                    Map.entry("CROP_FEVER", "ULTIMATE_CROP_FEVER"),
                    Map.entry("FATAL_TEMPO", "ULTIMATE_FATAL_TEMPO"),
                    Map.entry("FIRST_IMPRESSION", "ULTIMATE_FIRST_IMPRESSION"),
                    Map.entry("FLASH", "ULTIMATE_FLASH"),
                    Map.entry("FLOWSTATE", "ULTIMATE_FLOWSTATE"),
                    Map.entry("HABANERO_TACTICS", "ULTIMATE_HABANERO_TACTICS"),
                    Map.entry("INFERNO", "ULTIMATE_INFERNO"),
                    Map.entry("LAST_STAND", "ULTIMATE_LAST_STAND"),
                    Map.entry("LEGION", "ULTIMATE_LEGION"),
                    Map.entry("MISSILE", "ULTIMATE_MISSILE"),
                    Map.entry("NO_PAIN_NO_GAIN", "ULTIMATE_NO_PAIN_NO_GAIN"),
                    Map.entry("ONE_FOR_ALL", "ULTIMATE_ONE_FOR_ALL"),
                    Map.entry("REFRIGERATE", "ULTIMATE_REFRIGERATE"),
                    Map.entry("REND", "ULTIMATE_REND"),
                    Map.entry("SOUL_EATER", "ULTIMATE_SOUL_EATER"),
                    Map.entry("SUNSET", "ULTIMATE_SUNSET"),
                    Map.entry("SWARM", "ULTIMATE_SWARM"),
                    Map.entry("THE_ONE", "ULTIMATE_THE_ONE"),
                    Map.entry("WISDOM", "ULTIMATE_WISDOM"));

    public static String enchantmentNeuId(String line) {
        if (line == null || line.isBlank()) return "";
        String clean = NeuData.stripFormatting(line).trim();
        var m = ENCHANT_BOOK_LINE.matcher(clean);
        if (!m.matches()) return "";
        int level = parseEnchantLevel(m.group(2).trim());
        if (level <= 0) return "";
        String rawKey =
                m.group(1)
                        .trim()
                        .toUpperCase(Locale.ROOT)
                        .replace("'", "")
                        .replace('-', '_')
                        .replaceAll("\\s+", "_");
        if (rawKey.isEmpty()) return "";
        String mapped = ENCHANT_ID_ALIASES.getOrDefault(rawKey, rawKey);
        return mapped + ";" + level;
    }

    static String resolveEnchantmentBookFromLore(String hoverName, List<String> cleanLore) {
        if (cleanLore != null) {
            for (String line : cleanLore) {
                if (line == null || line.isBlank()) continue;
                String trimmed = NeuData.stripFormatting(line).trim();
                if (trimmed.endsWith("!") || trimmed.endsWith(".") || trimmed.contains(":"))
                    continue;
                String id = enchantmentNeuId(trimmed);
                if (!id.isEmpty()) return id;
            }
        }
        String cleanHover = hoverName == null ? "" : NeuData.stripFormatting(hoverName).trim();
        if (!cleanHover.equalsIgnoreCase("Enchanted Book")) {
            return enchantmentNeuId(cleanHover);
        }
        return "";
    }

    private static int parseEnchantLevel(String token) {
        if (token == null || token.isEmpty()) return 0;
        if (token.chars().allMatch(Character::isDigit)) {
            try {
                return Integer.parseInt(token);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return switch (token.toUpperCase(Locale.ROOT)) {
            case "I" -> 1;
            case "II" -> 2;
            case "III" -> 3;
            case "IV" -> 4;
            case "V" -> 5;
            case "VI" -> 6;
            case "VII" -> 7;
            case "VIII" -> 8;
            case "IX" -> 9;
            case "X" -> 10;
            default -> 0;
        };
    }

    public static String priceId(ItemStack item, MarketPrices prices) {
        String base = neuId(item);
        if (base.isEmpty() || prices == null || !prices.hasData()) return base;
        var meta = priceMeta(item.get(DataComponents.CUSTOM_DATA));
        int petLevel =
                "PET".equals(meta.skyblockId())
                        ? parsePetLevel(
                                dev.sanctuaryorbs.customize.ItemCustomize.originalHoverName(item)
                                        .getString())
                        : 0;
        return resolvePriceId(
                base,
                meta.skyblockId(),
                meta.isShiny(),
                meta.winningBid(),
                meta.cakeYear(),
                petLevel,
                prices);
    }

    private static String numbered(CompoundTag tag, String suffix) {
        String key = tag.keySet().stream().sorted().findFirst().orElse("");
        return key.isEmpty()
                ? ""
                : key.toUpperCase(Locale.ROOT) + suffix + ";" + tag.getIntOr(key, 0);
    }
}

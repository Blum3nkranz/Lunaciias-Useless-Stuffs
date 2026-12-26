package dev.sanctuaryorbs.itemlist;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Gear detection and combined modifier valuation (enchantments, gemstones, scrolls, recombobulator,
 * reforge stone, master/essence stars, potato books, and extras). Evaluation and formatting are
 * pure so JUnit 5 tests run without Minecraft client state.
 */
public final class GearModifierValuation {
    public record BreakdownEntry(String label, double value) {}

    public record ParsedModifiers(
            String skyblockId,
            boolean hasUuid,
            int rarityUpgrades,
            int hotPotatoCount,
            Map<String, Integer> enchantments,
            String reforge,
            List<String> gemstones,
            List<String> abilityScrolls,
            int upgradeLevel,
            int artOfWar,
            int artOfPeace,
            int woodSingularity,
            int farmingForDummies,
            int polarvoid,
            int jalapeno,
            int manaDisintegrator,
            int tunedTransmission,
            boolean ethermerge,
            boolean divanPowderCoating,
            String powerScroll,
            String skin,
            String dye,
            List<String> drillParts,
            List<String> rodParts,
            Map<String, Integer> runes,
            String enrichment) {
        public static final ParsedModifiers EMPTY =
                new ParsedModifiers(
                        "", false, 0, 0, Map.of(), "", List.of(), List.of(), 0, 0, 0, 0, 0, 0, 0, 0,
                        0, false, false, "", "", "", List.of(), List.of(), Map.of(), "");
    }

    public record Result(
            double baseValue,
            double modifiersTotal,
            double totalValue,
            List<BreakdownEntry> breakdown) {}

    private static final int MAX_CACHE = 4096;
    private static final IdentityHashMap<CustomData, ParsedModifiers> PARSE_CACHE =
            new IdentityHashMap<>();

    private static final Pattern GEAR_LORE_PATTERN =
            Pattern.compile(
                    "(?i)\\b(?:COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|VERY"
                        + " SPECIAL)\\b.*\\b(?:SWORD|LONGSWORD|BOW|SHORTBOW|WAND|GAUNTLET|AXE|PICKAXE|DRILL|SHOVEL|HOE|FISHING"
                        + " ROD|FISHING"
                        + " WEAPON|HELMET|CHESTPLATE|LEGGINGS|BOOTS|NECKLACE|CLOAK|BELT|GLOVES|BRACELET|ACCESSORY|HATCESSORY|DEPLOYABLE|VACUUM|CHISEL|SHEARS|DUNGEON"
                        + " ITEM)\\b");

    private static final Set<String> STACKING_ENCHANTS =
            Set.of(
                    "COMPACT",
                    "CULTIVATING",
                    "EXPERTISE",
                    "HECATOMB",
                    "CHAMPION",
                    "TOXOPHILITE",
                    "ABSORBENT");

    private static final Set<String> UNIVERSAL_GEM_SLOTS =
            Set.of("UNIVERSAL", "COMBAT", "OFFENSIVE", "DEFENSIVE", "MINING", "CHISEL");

    private static final String[] MASTER_STAR_IDS = {
        "FIRST_MASTER_STAR",
        "SECOND_MASTER_STAR",
        "THIRD_MASTER_STAR",
        "FOURTH_MASTER_STAR",
        "FIFTH_MASTER_STAR"
    };

    private static final Map<String, String> REFORGE_STONES =
            Map.ofEntries(
                    Map.entry("withered", "WITHER_BLOOD"),
                    Map.entry("fabled", "DRAGON_CLAW"),
                    Map.entry("ancient", "PRECURSOR_GEAR"),
                    Map.entry("necrotic", "NECROMANCER_BROOCH"),
                    Map.entry("loving", "RED_SCARF"),
                    Map.entry("giant", "GIANT_TOOTH"),
                    Map.entry("renowned", "DRAGON_HORN"),
                    Map.entry("submerged", "DEEP_SEA_ORB"),
                    Map.entry("jaded", "JADERALD"),
                    Map.entry("auspicious", "ROCK_GEMSTONE"),
                    Map.entry("spiritual", "SPIRIT_DECOY"),
                    Map.entry("precise", "OPTICAL_LENS"),
                    Map.entry("waxed", "BLAZE_WAX"),
                    Map.entry("rooted", "BURROWING_SPORES"),
                    Map.entry("blooming", "FLOWERING_BOUQUET"),
                    Map.entry("glistening", "SHINY_PRISM"),
                    Map.entry("strengthened", "SEARING_STONE"),
                    Map.entry("festive", "FROZEN_BAUBLE"),
                    Map.entry("salty", "SALT_CUBE"),
                    Map.entry("treacherous", "RUSTY_ANCHOR"),
                    Map.entry("lucky", "LUCKY_DICE"),
                    Map.entry("pitchin", "PITCHIN_KOI"),
                    Map.entry("heated", "HOT_STUFF"),
                    Map.entry("ambered", "AMBER_MATERIAL"),
                    Map.entry("blessed", "BLESSED_FRUIT"),
                    Map.entry("bountiful", "GOLDEN_BALL"),
                    Map.entry("moil", "MOIL_LOG"),
                    Map.entry("toil", "TOIL_LOG"),
                    Map.entry("suspicious", "SUSPICIOUS_VIAL"),
                    Map.entry("dirty", "DIRT_BOTTLE"),
                    Map.entry("warped", "AOTE_STONE"),
                    Map.entry("bulky", "BULKY_STONE"),
                    Map.entry("reinforced", "RARE_DIAMOND"),
                    Map.entry("spiked", "DRAGON_SCALE"),
                    Map.entry("perfect", "DIAMOND_ATOM"),
                    Map.entry("empowered", "SADAN_BROOCH"),
                    Map.entry("hyper", "ENDSTONE_GEODE"),
                    Map.entry("ridiculous", "RED_NOSE"),
                    Map.entry("undead", "PREMIUM_FLESH"),
                    Map.entry("cubic", "MOLTEN_CUBE"),
                    Map.entry("headstrong", "SALMON_OPAL"),
                    Map.entry("mossy", "OVERGROWN_GRASS"),
                    Map.entry("bustling", "SKYMART_BROCHURE"),
                    Map.entry("fleet", "DIAMONITE"),
                    Map.entry("mithraic", "PURE_MITHRIL"),
                    Map.entry("glacial", "FRIGID_HUSK"),
                    Map.entry("snowy", "TERRY_SNOWGLOBE"),
                    Map.entry("chomp", "KUUDRA_MANDIBLE"),
                    Map.entry("royal", "DWARVEN_TREASURE"),
                    Map.entry("candied", "CANDY_CORN"),
                    Map.entry("stellar", "PETRIFIED_STARFALL"));

    private GearModifierValuation() {}

    public static ParsedModifiers parse(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ParsedModifiers.EMPTY;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null || cd.isEmpty()) return ParsedModifiers.EMPTY;
        synchronized (PARSE_CACHE) {
            var cached = PARSE_CACHE.get(cd);
            if (cached != null) return cached;
        }
        var parsed = parseTag(cd.copyTag());
        synchronized (PARSE_CACHE) {
            if (PARSE_CACHE.size() >= MAX_CACHE) PARSE_CACHE.clear();
            PARSE_CACHE.put(cd, parsed);
        }
        return parsed;
    }

    private static ParsedModifiers parseTag(CompoundTag tag) {
        String sbId = tag.getStringOr("id", "");
        boolean hasUuid = !tag.getStringOr("uuid", "").isEmpty();
        int recomb = tag.getIntOr("rarity_upgrades", 0);
        int hpb = tag.getIntOr("hot_potato_count", 0);

        Map<String, Integer> enchants = new LinkedHashMap<>();
        CompoundTag enchTag = tag.getCompoundOrEmpty("enchantments");
        for (String key : enchTag.keySet()) {
            int lvl = enchTag.getIntOr(key, 0);
            if (lvl > 0) enchants.put(key.toUpperCase(Locale.ROOT), lvl);
        }

        String reforge = tag.getStringOr("modifier", "").toLowerCase(Locale.ROOT);

        List<String> gems = new ArrayList<>();
        CompoundTag gemsTag = tag.getCompoundOrEmpty("gems");
        for (String key : gemsTag.keySet()) {
            if ("unlocked_slots".equals(key) || key.endsWith("_gem")) continue;
            String quality = gemsTag.getStringOr(key, "");
            if (quality.isEmpty()) {
                quality = gemsTag.getCompoundOrEmpty(key).getStringOr("quality", "");
            }
            if (quality.isEmpty()) continue;
            int us = key.lastIndexOf('_');
            String slotType = us > 0 ? key.substring(0, us) : key;
            String gemType;
            if (UNIVERSAL_GEM_SLOTS.contains(slotType.toUpperCase(Locale.ROOT))) {
                gemType = gemsTag.getStringOr(key + "_gem", "");
            } else {
                gemType = slotType;
            }
            if (!gemType.isEmpty()) {
                gems.add(
                        quality.toUpperCase(Locale.ROOT)
                                + "_"
                                + gemType.toUpperCase(Locale.ROOT)
                                + "_GEM");
            }
        }

        List<String> scrolls = new ArrayList<>();
        ListTag scrollList = tag.getListOrEmpty("ability_scroll");
        for (int i = 0; i < scrollList.size(); i++) {
            String s = scrollList.getStringOr(i, "");
            if (!s.isEmpty()) scrolls.add(s.toUpperCase(Locale.ROOT));
        }

        int upgradeLevel =
                Math.max(tag.getIntOr("upgrade_level", 0), tag.getIntOr("dungeon_item_level", 0));
        int artOfWar = tag.getIntOr("art_of_war_count", 0);
        int artOfPeace = tag.getIntOr("artOfPeaceApplied", 0);
        int woodSing = tag.getIntOr("wood_singularity_count", 0);
        int ffd = tag.getIntOr("farming_for_dummies_count", 0);
        int polarvoid = tag.getIntOr("polarvoid", 0);
        int jalapeno = tag.getIntOr("jalapeno_count", 0);
        int manaDis = tag.getIntOr("mana_disintegrator_count", 0);
        int tunedTrans = tag.getIntOr("tuned_transmission", 0);
        boolean ethermerge =
                tag.getBooleanOr("ethermerge", false) || tag.getByteOr("ethermerge", (byte) 0) != 0;
        boolean coating = tag.getIntOr("divan_powder_coating", 0) > 0;
        String powerScroll = tag.getStringOr("power_ability_scroll", "").toUpperCase(Locale.ROOT);
        String skin = tag.getStringOr("skin", "").toUpperCase(Locale.ROOT);
        String dye = tag.getStringOr("dye_item", "").toUpperCase(Locale.ROOT);

        List<String> drillParts = new ArrayList<>();
        for (String field :
                new String[] {
                    "drill_part_fuel_tank", "drill_part_engine", "drill_part_upgrade_module"
                }) {
            String part = tag.getStringOr(field, "");
            if (!part.isEmpty()) drillParts.add(part.toUpperCase(Locale.ROOT));
        }

        List<String> rodParts = new ArrayList<>();
        for (String field : new String[] {"hook", "line", "sinker"}) {
            String part = tag.getCompoundOrEmpty(field).getStringOr("part", "");
            if (!part.isEmpty()) rodParts.add(part.toUpperCase(Locale.ROOT));
        }

        Map<String, Integer> runes = new LinkedHashMap<>();
        CompoundTag runesTag = tag.getCompoundOrEmpty("runes");
        for (String key : runesTag.keySet()) {
            int lvl = runesTag.getIntOr(key, 0);
            if (lvl > 0) runes.put(key.toUpperCase(Locale.ROOT), lvl);
        }

        String enrichment = tag.getStringOr("talisman_enrichment", "").toUpperCase(Locale.ROOT);

        return new ParsedModifiers(
                sbId,
                hasUuid,
                recomb,
                hpb,
                enchants.isEmpty() ? Map.of() : Map.copyOf(enchants),
                reforge,
                gems.isEmpty() ? List.of() : List.copyOf(gems),
                scrolls.isEmpty() ? List.of() : List.copyOf(scrolls),
                upgradeLevel,
                artOfWar,
                artOfPeace,
                woodSing,
                ffd,
                polarvoid,
                jalapeno,
                manaDis,
                tunedTrans,
                ethermerge,
                coating,
                powerScroll,
                skin,
                dye,
                drillParts.isEmpty() ? List.of() : List.copyOf(drillParts),
                rodParts.isEmpty() ? List.of() : List.copyOf(rodParts),
                runes.isEmpty() ? Map.of() : Map.copyOf(runes),
                enrichment);
    }

    public static boolean isGear(
            ItemStack stack, List<String> cleanLore, String neuId, NeuData data) {
        if (stack == null || stack.isEmpty()) return false;
        var parsed = parse(stack);
        int maxStack = stack.getOrDefault(DataComponents.MAX_STACK_SIZE, 64);
        return isGear(parsed.hasUuid(), maxStack, cleanLore, neuId, data);
    }

    public static boolean isGear(
            boolean hasUuid, int maxStackSize, List<String> cleanLore, String neuId, NeuData data) {
        if (hasUuid || maxStackSize <= 1) return true;
        if (cleanLore != null) {
            for (String line : cleanLore) {
                if (line != null && GEAR_LORE_PATTERN.matcher(line).find()) return true;
            }
        }
        if (data != null && neuId != null && !neuId.isEmpty()) {
            var item = data.items.get(neuId);
            if (item != null
                    && (item.categoryMask()
                                    & (NeuCatalogFilter.CAT_TOOL
                                            | NeuCatalogFilter.CAT_ARMOR
                                            | NeuCatalogFilter.CAT_ACCESSORY))
                            != 0) {
                return true;
            }
        }
        return false;
    }

    public static Result evaluate(
            ItemStack stack, String basePriceId, NeuData data, MarketPrices prices) {
        return evaluate(parse(stack), basePriceId, data, prices);
    }

    public static Result evaluate(
            ParsedModifiers mods, String basePriceId, NeuData data, MarketPrices prices) {
        if (mods == null || prices == null || !prices.hasData()) {
            return new Result(0.0, 0.0, 0.0, List.of());
        }

        double baseValue = 0.0;
        if (basePriceId != null && !basePriceId.isEmpty()) {
            double v = prices.value(basePriceId);
            if (v > 0.0 && Double.isFinite(v)) {
                baseValue = v;
            } else if (data != null) {
                var cc = prices.craftCost(basePriceId, data);
                if (cc != null && cc.cost() > 0.0 && Double.isFinite(cc.cost())) {
                    baseValue = cc.cost();
                }
            }
        }

        List<BreakdownEntry> breakdown = new ArrayList<>();

        // 1. Enchantments
        if (!mods.enchantments().isEmpty()) {
            double enchSum = 0.0;
            int enchCount = 0;
            for (var e : mods.enchantments().entrySet()) {
                double ev = priceEnchantment(e.getKey(), e.getValue(), prices);
                if (ev > 0.0) {
                    enchSum += ev;
                    enchCount++;
                }
            }
            if (enchSum > 0.0)
                breakdown.add(new BreakdownEntry("Enchantments (" + enchCount + ")", enchSum));
        }

        // 2. Gemstones
        if (!mods.gemstones().isEmpty()) {
            double gemSum = sumIds(mods.gemstones(), prices);
            if (gemSum > 0.0)
                breakdown.add(
                        new BreakdownEntry("Gemstones (" + mods.gemstones().size() + ")", gemSum));
        }

        // 3. Ability Scrolls (Wither Blade)
        if (!mods.abilityScrolls().isEmpty()) {
            double scrollSum = sumIds(mods.abilityScrolls(), prices);
            if (scrollSum > 0.0)
                breakdown.add(
                        new BreakdownEntry(
                                "Scrolls (" + mods.abilityScrolls().size() + ")", scrollSum));
        }

        // 4. Recombobulator 3000
        if (mods.rarityUpgrades() >= 1) {
            addIfPositive(
                    breakdown, "Recombobulator", positivePrice(prices, "RECOMBOBULATOR_3000"));
        }

        // 5. Reforge Stone
        if (!mods.reforge().isEmpty()) {
            String stoneId = REFORGE_STONES.get(mods.reforge());
            if (stoneId != null) {
                addIfPositive(
                        breakdown,
                        "Reforge (" + capitalize(mods.reforge()) + ")",
                        positivePrice(prices, stoneId));
            }
        }

        // 6. Essence Stars (1..5) & Master Stars (6..10)
        if (mods.upgradeLevel() > 0) {
            int essenceStars = Math.min(5, mods.upgradeLevel());
            if (essenceStars > 0 && data != null) {
                double essCost =
                        priceEssenceStars(
                                mods.skyblockId(), basePriceId, essenceStars, data, prices);
                addIfPositive(breakdown, "Essence Stars (" + essenceStars + "★)", essCost);
            }
            if (mods.upgradeLevel() > 5) {
                int masterCount = Math.min(5, mods.upgradeLevel() - 5);
                double masterSum = 0.0;
                for (int i = 0; i < masterCount; i++) {
                    masterSum += positivePrice(prices, MASTER_STAR_IDS[i]);
                }
                addIfPositive(breakdown, "Master Stars (" + masterCount + "★)", masterSum);
            }
        }

        // 7. Hot & Fuming Potato Books
        if (mods.hotPotatoCount() > 0) {
            int hpb = Math.min(10, mods.hotPotatoCount());
            int fuming = Math.max(0, mods.hotPotatoCount() - 10);
            double bookSum =
                    hpb * positivePrice(prices, "HOT_POTATO_BOOK")
                            + fuming * positivePrice(prices, "FUMING_POTATO_BOOK");
            addIfPositive(breakdown, "Potato Books (" + mods.hotPotatoCount() + ")", bookSum);
        }

        // 8. Extras
        if (mods.artOfWar() > 0)
            addIfPositive(
                    breakdown,
                    "Art of War",
                    mods.artOfWar() * positivePrice(prices, "THE_ART_OF_WAR"));
        if (mods.artOfPeace() > 0)
            addIfPositive(
                    breakdown,
                    "Art of Peace",
                    mods.artOfPeace() * positivePrice(prices, "THE_ART_OF_PEACE"));
        if (mods.woodSingularity() > 0)
            addIfPositive(
                    breakdown,
                    "Wood Singularity",
                    mods.woodSingularity() * positivePrice(prices, "WOOD_SINGULARITY"));
        if (mods.farmingForDummies() > 0)
            addIfPositive(
                    breakdown,
                    "Farming for Dummies",
                    mods.farmingForDummies() * positivePrice(prices, "FARMING_FOR_DUMMIES"));
        if (mods.polarvoid() > 0)
            addIfPositive(
                    breakdown,
                    "Polarvoid",
                    mods.polarvoid() * positivePrice(prices, "POLARVOID_BOOK"));
        if (mods.jalapeno() > 0)
            addIfPositive(
                    breakdown,
                    "Jalapeno",
                    mods.jalapeno() * positivePrice(prices, "JALAPENO_BOOK"));
        if (mods.manaDisintegrator() > 0)
            addIfPositive(
                    breakdown,
                    "Mana Disintegrator",
                    mods.manaDisintegrator() * positivePrice(prices, "MANA_DISINTEGRATOR"));
        if (mods.tunedTransmission() > 0)
            addIfPositive(
                    breakdown,
                    "Transmission Tuners",
                    mods.tunedTransmission() * positivePrice(prices, "TRANSMISSION_TUNER"));
        if (mods.ethermerge()) {
            double ether =
                    positivePrice(prices, "ETHERWARP_MERGER")
                            + positivePrice(prices, "ETHERWARP_CONDUIT");
            addIfPositive(breakdown, "Etherwarp", ether);
        }
        if (mods.divanPowderCoating())
            addIfPositive(
                    breakdown, "Powder Coating", positivePrice(prices, "DIVAN_POWDER_COATING"));
        if (!mods.powerScroll().isEmpty())
            addIfPositive(breakdown, "Power Scroll", positivePrice(prices, mods.powerScroll()));
        if (!mods.skin().isEmpty())
            addIfPositive(breakdown, "Cosmetic Skin", positivePrice(prices, mods.skin()));
        if (!mods.dye().isEmpty())
            addIfPositive(breakdown, "Dye", positivePrice(prices, mods.dye()));
        if (!mods.drillParts().isEmpty())
            addIfPositive(breakdown, "Drill Parts", sumIds(mods.drillParts(), prices));
        if (!mods.rodParts().isEmpty())
            addIfPositive(breakdown, "Rod Parts", sumIds(mods.rodParts(), prices));
        if (!mods.runes().isEmpty()) {
            double runeSum = 0.0;
            for (var e : mods.runes().entrySet()) {
                runeSum += positivePrice(prices, e.getKey() + "_RUNE;" + e.getValue());
            }
            addIfPositive(breakdown, "Rune", runeSum);
        }
        if (!mods.enrichment().isEmpty()) {
            addIfPositive(
                    breakdown,
                    "Enrichment",
                    positivePrice(prices, "TALISMAN_ENRICHMENT_" + mods.enrichment()));
        }

        breakdown.sort(Comparator.comparingDouble(BreakdownEntry::value).reversed());
        double modTotal = 0.0;
        for (var entry : breakdown) modTotal += entry.value();
        return new Result(baseValue, modTotal, baseValue + modTotal, List.copyOf(breakdown));
    }

    private static double priceEnchantment(String upperKey, int level, MarketPrices prices) {
        if (level <= 0) return 0.0;
        if (STACKING_ENCHANTS.contains(upperKey)) {
            return positivePrice(prices, upperKey + ";1");
        }
        if ("EFFICIENCY".equals(upperKey) && level > 5) {
            double silex = (level - 5) * positivePrice(prices, "SIL_EX");
            double base5 = positivePrice(prices, "EFFICIENCY;5");
            return silex + base5;
        }
        String resolved =
                ItemIdentity.resolvePriceId(
                        upperKey + ";" + level, "ENCHANTED_BOOK", false, 0, 0, 0, prices);
        double direct = positivePrice(prices, resolved);
        if (direct > 0.0) return direct;

        if (level > 1) {
            String tier1Id =
                    ItemIdentity.resolvePriceId(
                            upperKey + ";1", "ENCHANTED_BOOK", false, 0, 0, 0, prices);
            double tier1 = positivePrice(prices, tier1Id);
            if (tier1 > 0.0 && tier1Id.startsWith("ULTIMATE_")) {
                return tier1 * (1 << Math.min(level - 1, 5));
            }
        }
        return 0.0;
    }

    private static double priceEssenceStars(
            String skyblockId,
            String basePriceId,
            int starCount,
            NeuData data,
            MarketPrices prices) {
        List<NeuData.Recipe> recipes = null;
        if (skyblockId != null && !skyblockId.isEmpty())
            recipes = data.recipesByOutput.get(skyblockId);
        if ((recipes == null || recipes.isEmpty())
                && basePriceId != null
                && !basePriceId.isEmpty()) {
            recipes = data.recipesByOutput.get(basePriceId);
        }
        if (recipes == null) return 0.0;
        for (var r : recipes) {
            if (r.kind() != NeuData.Kind.ESSENCE || r.essence() == null) continue;
            double unitEss = positivePrice(prices, r.essence().essenceItemId());
            if (unitEss <= 0.0) return 0.0;
            double sum = 0.0;
            int counted = 0;
            for (var tier : r.essence().tiers()) {
                String lbl =
                        tier.label() == null ? "" : tier.label().trim().toLowerCase(Locale.ROOT);
                if (lbl.contains("dungeon")) continue;
                if (counted >= starCount) break;
                if (tier.essenceCost() > 0) sum += tier.essenceCost() * unitEss;
                counted++;
            }
            return sum;
        }
        return 0.0;
    }

    private static double sumIds(List<String> ids, MarketPrices prices) {
        double sum = 0.0;
        for (String id : ids) sum += positivePrice(prices, id);
        return sum;
    }

    private static double positivePrice(MarketPrices prices, String id) {
        if (id == null || id.isEmpty()) return 0.0;
        double v = prices.value(id);
        return (v > 0.0 && Double.isFinite(v)) ? v : 0.0;
    }

    private static void addIfPositive(List<BreakdownEntry> list, String label, double value) {
        if (value > 0.0 && Double.isFinite(value)) list.add(new BreakdownEntry(label, value));
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static List<String> formatLines(
            Result result, boolean shiftHeld, boolean zh, boolean compact) {
        if (result == null || result.modifiersTotal() <= 0.0) return List.of();
        if (compact) {
            String line =
                    MarketPrices.formatNeuPrice(
                            zh ? "词条总价: " : "Modifiers: ", result.modifiersTotal());
            if (result.baseValue() > 0.0) {
                line +=
                        " §7| §e§l"
                                + (zh ? "总估值: " : "Total: ")
                                + "§6§l"
                                + MarketPrices.formatShort(result.totalValue());
            }
            return List.of(line);
        }

        List<String> out = new ArrayList<>();
        String header =
                MarketPrices.formatNeuPrice(zh ? "词条总价: " : "Modifiers: ", result.modifiersTotal());
        if (!shiftHeld && !result.breakdown().isEmpty()) {
            header += zh ? " §8[SHIFT 详情]" : " §8[SHIFT breakdown]";
        }
        out.add(header);

        if (shiftHeld) {
            int limit = Math.min(8, result.breakdown().size());
            for (int i = 0; i < limit; i++) {
                var e = result.breakdown().get(i);
                out.add("  §7• " + e.label() + ": §6" + MarketPrices.formatShort(e.value()));
            }
        }

        if (result.baseValue() > 0.0) {
            out.add(
                    MarketPrices.formatNeuPrice(
                            zh ? "装备总价: " : "Total Value: ", result.totalValue()));
        }
        return out;
    }
}

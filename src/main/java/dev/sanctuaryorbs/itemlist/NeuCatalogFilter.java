package dev.sanctuaryorbs.itemlist;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Pure NEU-style item list filtering, sorting, favourite pinning, and parent/child subgroup
 * collapsing. Adapted from NotEnoughUpdates NEUOverlay (LGPL-3.0-or-later).
 */
public final class NeuCatalogFilter {
    public enum SortMode {
        ALPHABETICAL,
        RARITY,
        VALUE;

        public static SortMode parse(String name) {
            if (name == null) return ALPHABETICAL;
            for (var m : values()) if (m.name().equalsIgnoreCase(name)) return m;
            return ALPHABETICAL;
        }
    }

    public enum FilterMode {
        ALL,
        MOB,
        PET,
        TOOL,
        ARMOR,
        ACCESSORY,
        SHARD;

        public static FilterMode parse(String name) {
            if (name == null) return ALL;
            for (var m : values()) if (m.name().equalsIgnoreCase(name)) return m;
            return ALL;
        }
    }

    public record Options(
            SortMode sortMode,
            boolean alphabeticalAsc,
            boolean rarityAsc,
            boolean valueAsc,
            FilterMode filterMode,
            boolean showVanillaItems,
            boolean alwaysShowMonsters,
            boolean collapseVariants,
            Set<String> favourites) {
        public boolean ascendingFor(SortMode mode) {
            return switch (mode) {
                case ALPHABETICAL -> alphabeticalAsc;
                case RARITY -> rarityAsc;
                case VALUE -> valueAsc;
            };
        }
    }

    public record CatalogResult(List<String> visibleIds, Map<String, List<String>> subgroups) {
        public static final CatalogResult EMPTY = new CatalogResult(List.of(), Map.of());
    }

    private static final Pattern MOB_PATTERN =
            Pattern.compile(".*?((_MONSTER)|(_NPC)|(_ANIMAL)|(_MINIBOSS)|(_BOSS)|(_SC))$");
    private static final Pattern PET_PATTERN = Pattern.compile(".*;[0-5]$");
    private static final String[] ARMOR_SET_ORDER = {
        "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS",
        "DUNGEON HELMET", "DUNGEON CHESTPLATE", "DUNGEON LEGGINGS", "DUNGEON BOOTS"
    };
    private static final String[] TOOL_TYPES = {
        "SWORD",
        "BOW",
        "AXE",
        "PICKAXE",
        "FISHING ROD",
        "WAND",
        "SHOVEL",
        "HOE",
        "DUNGEON SWORD",
        "DUNGEON BOW",
        "DRILL",
        "GAUNTLET",
        "LONGSWORD",
        "DUNGEON LONGSWORD",
        "DEPLOYABLE"
    };
    private static final String[] ARMOR_TYPES = {
        "HELMET",
        "CHESTPLATE",
        "LEGGINGS",
        "BOOTS",
        "DUNGEON HELMET",
        "DUNGEON CHESTPLATE",
        "DUNGEON LEGGINGS",
        "DUNGEON BOOTS",
        "BELT",
        "GLOVES",
        "CLOAK",
        "NECKLACE",
        "BRACELET",
        "DUNGEON BELT",
        "DUNGEON GLOVES",
        "DUNGEON CLOAK",
        "DUNGEON NECKLACE",
        "DUNGEON BRACELET",
        "CARNIVAL MASK"
    };
    private static final String[] ACCESSORY_TYPES = {
        "ACCESSORY", "HATCESSORY", "DUNGEON ACCESSORY"
    };

    static final int CAT_MOB = 1;
    static final int CAT_PET = 1 << 1;
    static final int CAT_TOOL = 1 << 2;
    static final int CAT_ARMOR = 1 << 3;
    static final int CAT_ACCESSORY = 1 << 4;
    static final int CAT_SHARD = 1 << 5;

    private NeuCatalogFilter() {}

    static int computeCategoryMask(String id, String displayName, List<String> lore) {
        int mask = 0;
        if (id != null && MOB_PATTERN.matcher(id).matches()) mask |= CAT_MOB;
        if (id != null
                && displayName != null
                && PET_PATTERN.matcher(id).matches()
                && displayName.contains("[")) mask |= CAT_PET;
        if (checkItemType(lore, TOOL_TYPES) >= 0) mask |= CAT_TOOL;
        if (checkItemType(lore, ARMOR_TYPES) >= 0) mask |= CAT_ARMOR;
        if (checkItemType(lore, ACCESSORY_TYPES) >= 0) mask |= CAT_ACCESSORY;
        if (id != null && id.startsWith("ATTRIBUTE_SHARD_")) mask |= CAT_SHARD;
        return mask;
    }

    static int computeArmorSlotOrder(List<String> lore) {
        int idx = checkItemType(lore, ARMOR_SET_ORDER);
        return idx >= 0 ? (idx % 4) : -1;
    }

    public static boolean matchesFilter(
            NeuData.Item item,
            FilterMode mode,
            boolean showVanillaItems,
            boolean alwaysShowMonsters) {
        if (item == null) return false;
        if (!showVanillaItems && item.vanilla()) return false;
        int mask = item.categoryMask();
        return switch (mode) {
            case ALL -> alwaysShowMonsters || (mask & CAT_MOB) == 0;
            case MOB -> (mask & CAT_MOB) != 0;
            case PET -> (mask & CAT_PET) != 0;
            case TOOL -> (mask & CAT_TOOL) != 0;
            case ARMOR -> (mask & CAT_ARMOR) != 0;
            case ACCESSORY -> (mask & CAT_ACCESSORY) != 0;
            case SHARD -> (mask & CAT_SHARD) != 0;
        };
    }

    public static int checkItemType(List<String> lore, String... typeMatches) {
        if (lore == null || lore.isEmpty()) return -1;
        for (int i = lore.size() - 1; i >= 0; i--) {
            String clean = NeuData.stripFormatting(lore.get(i)).trim().toUpperCase(Locale.ROOT);
            if (clean.isEmpty()) continue;
            // Strip optional recombobulated markers ("a " ... " a")
            String trimmed = clean.replaceFirst("^[A-Z]\\s+", "").replaceFirst("\\s+[A-Z]$", "");
            for (String rarity : NeuData.RARITY_NAMES) {
                for (int j = 0; j < typeMatches.length; j++) {
                    String expected = rarity + " " + typeMatches[j];
                    if (clean.equals(expected) || trimmed.equals(expected)) {
                        return j;
                    }
                }
            }
        }
        return -1;
    }

    public static CatalogResult compute(
            NeuData data,
            NeuSearchIndex index,
            String query,
            Options options,
            MarketPrices prices) {
        if (data == null || index == null || options == null) return CatalogResult.EMPTY;
        Set<String> matchedIds = index.search(query);
        Set<String> favs = options.favourites() == null ? Set.of() : options.favourites();

        var filtered = new HashSet<String>(matchedIds.size());
        for (String id : matchedIds) {
            var item = data.items.get(id);
            if (matchesFilter(
                    item,
                    options.filterMode(),
                    options.showVanillaItems(),
                    options.alwaysShowMonsters())) {
                filtered.add(id);
            }
        }

        var subgroups = new HashMap<String, List<String>>();
        var hiddenChildren = new HashSet<String>();
        if (options.collapseVariants() && data.parents != null) {
            for (String parentId : filtered) {
                if (!data.parents.has(parentId) || !data.parents.get(parentId).isJsonArray())
                    continue;
                var children = new ArrayList<String>();
                for (var el : data.parents.getAsJsonArray(parentId)) {
                    if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                        String childId = el.getAsString();
                        if (!childId.equals(parentId)
                                && filtered.contains(childId)
                                && data.items.containsKey(childId)) {
                            children.add(childId);
                        }
                    }
                }
                if (!children.isEmpty()) {
                    subgroups.put(parentId, List.copyOf(children));
                    hiddenChildren.addAll(children);
                }
            }
        }

        var visible = new ArrayList<NeuData.Item>(filtered.size());
        for (String id : filtered) {
            if (hiddenChildren.contains(id)) continue;
            var item = data.items.get(id);
            if (item != null) visible.add(item);
        }

        // Preserve children if their parent was itself collapsed under another parent
        for (var entry : subgroups.entrySet()) {
            if (hiddenChildren.contains(entry.getKey())) {
                for (String childId : entry.getValue()) {
                    var child = data.items.get(childId);
                    if (child != null && !visible.contains(child)) visible.add(child);
                }
            }
        }

        visible.sort(comparator(options, favs, prices == null ? MarketPrices.EMPTY : prices));
        var visibleIds = new ArrayList<String>(visible.size());
        for (var item : visible) visibleIds.add(item.id());

        var cleanSubgroups = new HashMap<String, List<String>>();
        for (String id : visibleIds) {
            var kids = subgroups.get(id);
            if (kids != null && !kids.isEmpty()) cleanSubgroups.put(id, kids);
        }
        return new CatalogResult(List.copyOf(visibleIds), Map.copyOf(cleanSubgroups));
    }

    public static Comparator<NeuData.Item> comparator(
            Options options, Set<String> favourites, MarketPrices prices) {
        return (a, b) -> {
            boolean fa = favourites.contains(a.id());
            boolean fb = favourites.contains(b.id());
            if (fa != fb) return fa ? -1 : 1;

            int mult = options.ascendingFor(options.sortMode()) ? 1 : -1;
            if (options.sortMode() == SortMode.RARITY) {
                int cmp = Integer.compare(a.rarity(), b.rarity());
                if (cmp != 0) return mult * cmp;
            } else if (options.sortMode() == SortMode.VALUE) {
                double va = prices.value(a.id());
                double vb = prices.value(b.id());
                // Items without price always go after priced items regardless of asc/desc
                boolean hasA = va > 0;
                boolean hasB = vb > 0;
                if (hasA != hasB) return hasA ? -1 : 1;
                if (hasA) {
                    int cmp = Double.compare(va, vb);
                    if (cmp != 0) return mult * cmp;
                }
            }

            int alphaMult = options.alphabeticalAsc() ? 1 : -1;
            String prefixA = armorPrefix(a.id());
            String prefixB = armorPrefix(b.id());
            if (!prefixA.isEmpty() && prefixA.equals(prefixB)) {
                int tA = a.armorSlotOrder();
                int tB = b.armorSlotOrder();
                if (tA >= 0 && tB >= 0 && tA != tB) return alphaMult * Integer.compare(tA, tB);
            }

            int nameCmp = a.cleanName().compareToIgnoreCase(b.cleanName());
            if (nameCmp != 0) return alphaMult * nameCmp;
            return alphaMult * a.id().compareTo(b.id());
        };
    }

    private static String armorPrefix(String id) {
        int us = id.lastIndexOf('_');
        return us > 0 ? id.substring(0, us) : "";
    }
}

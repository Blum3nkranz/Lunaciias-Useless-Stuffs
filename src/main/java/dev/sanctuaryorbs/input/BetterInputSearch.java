package dev.sanctuaryorbs.input;

import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.itemlist.NeuData;
import dev.sanctuaryorbs.itemlist.NeuSearchIndex;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure NEU-backed item suggestion matcher for Auction House and Bazaar search inputs. Zero
 * Minecraft client/screen imports so it can be unit-tested directly.
 */
public final class BetterInputSearch {
    public record Suggestion(
            String neuId, String displayName, String searchText, long price, boolean isBazaar) {}

    private static final Pattern MOB_PATTERN =
            Pattern.compile(".*?((_MONSTER)|(_NPC)|(_ANIMAL)|(_MINIBOSS)|(_BOSS)|(_SC))$");
    private static final Pattern PET_PREFIX = Pattern.compile("(?i)^\\[lvl\\s*\\{lvl\\}]\\s*");
    private static final Pattern PET_PREFIX_INLINE =
            Pattern.compile("(?i)\\[lvl\\s*\\{lvl\\}]\\s*");
    private static final Pattern DECOR_CHARS = Pattern.compile("[✪✦✿⚚◆◈⬚⛨]+");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private BetterInputSearch() {}

    public static String cleanSearchText(NeuData.Item item) {
        if (item == null) return "";
        String raw;
        if ("Enchanted Book".equalsIgnoreCase(item.cleanName()) && !item.lore().isEmpty()) {
            raw = SkyblockContext.stripFormatting(item.lore().get(0));
        } else {
            raw = SkyblockContext.stripFormatting(item.displayName());
            raw = PET_PREFIX.matcher(raw).replaceFirst("");
        }
        raw = DECOR_CHARS.matcher(raw).replaceAll("");
        raw = MULTI_SPACE.matcher(raw).replaceAll(" ").trim();
        return raw;
    }

    public static String displayLabel(NeuData.Item item) {
        if (item == null) return "";
        if ("Enchanted Book".equalsIgnoreCase(item.cleanName()) && !item.lore().isEmpty()) {
            return item.lore().get(0);
        }
        return PET_PREFIX_INLINE.matcher(item.displayName()).replaceFirst("");
    }

    public static List<Suggestion> match(
            BetterInputLogic.InputKind kind,
            String query,
            NeuData data,
            NeuSearchIndex index,
            MarketPrices prices,
            int limit) {
        if (kind != BetterInputLogic.InputKind.AUCTION_SEARCH
                && kind != BetterInputLogic.InputKind.BAZAAR_SEARCH) {
            return List.of();
        }
        if (query == null || query.isBlank() || data == null || index == null || limit <= 0) {
            return List.of();
        }

        boolean isBazaarSearch = kind == BetterInputLogic.InputKind.BAZAAR_SEARCH;
        boolean hasBazaarData = prices != null && !prices.bazaar.isEmpty();
        Set<String> matchedIds = index.search(query);
        if (matchedIds.isEmpty()) return List.of();

        var deduped = new LinkedHashMap<String, Suggestion>();
        for (String id : matchedIds) {
            NeuData.Item item = data.items.get(id);
            if (item == null || MOB_PATTERN.matcher(id).matches()) continue;
            String searchText = cleanSearchText(item);
            if (searchText.isEmpty()) continue;

            MarketPrices.BazaarEntry bz = null;
            long ahPrice = -1L;
            if (prices != null && prices.hasData()) {
                bz = prices.bazaar(id);
                if (bz == null) {
                    String alias = data.shardBazaarByNeuId.get(id);
                    if (alias != null) bz = prices.bazaar(alias);
                }
                long lbin = prices.lowestBin(id);
                var avg3d = prices.auctionAvg3d(id);
                ahPrice =
                        lbin > 0
                                ? lbin
                                : (avg3d != null && avg3d.price() > 0
                                        ? Math.round(avg3d.price())
                                        : -1L);
            }

            long p;
            if (isBazaarSearch) {
                if (hasBazaarData && bz == null) continue;
                p =
                        bz == null
                                ? -1L
                                : Math.round(bz.instaBuy() > 0 ? bz.instaBuy() : bz.buyPrice());
            } else {
                if (hasBazaarData && bz != null && ahPrice <= 0) continue;
                p = ahPrice;
            }

            String key = searchText.toLowerCase(Locale.ROOT);
            Suggestion candidate =
                    new Suggestion(id, displayLabel(item), searchText, p, isBazaarSearch);
            Suggestion existing = deduped.get(key);
            if (existing == null || shouldReplace(existing, candidate)) {
                deduped.put(key, candidate);
            }
        }

        if (deduped.isEmpty()) return List.of();

        String qTrim = query.trim();
        String qLower = qTrim.toLowerCase(Locale.ROOT);
        var sorted = new ArrayList<>(deduped.values());
        sorted.sort(
                Comparator.comparingInt((Suggestion s) -> matchRank(s.searchText(), qTrim, qLower))
                        .thenComparingInt(s -> s.price() > 0 ? 0 : 1)
                        .thenComparing(Comparator.comparingLong(Suggestion::price).reversed())
                        .thenComparingInt(s -> s.searchText().length())
                        .thenComparing(Suggestion::searchText, String.CASE_INSENSITIVE_ORDER));

        return sorted.size() > limit ? new ArrayList<>(sorted.subList(0, limit)) : sorted;
    }

    private static boolean shouldReplace(Suggestion existing, Suggestion candidate) {
        if (candidate.price() > existing.price()) return true;
        if (candidate.price() < existing.price()) return false;
        boolean existingPet = existing.neuId().contains(";");
        boolean candidatePet = candidate.neuId().contains(";");
        if (existingPet && !candidatePet) return true;
        if (!existingPet && candidatePet) return false;
        return candidate.neuId().length() < existing.neuId().length();
    }

    private static int matchRank(String searchText, String qTrim, String qLower) {
        if (searchText.equalsIgnoreCase(qTrim)) return 0;
        String lower = searchText.toLowerCase(Locale.ROOT);
        if (lower.startsWith(qLower)) return 1;
        if (lower.contains(qLower)) return 2;
        return 3;
    }
}

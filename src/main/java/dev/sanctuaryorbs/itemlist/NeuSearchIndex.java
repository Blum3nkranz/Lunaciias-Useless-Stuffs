package dev.sanctuaryorbs.itemlist;

import java.util.*;

/**
 * Pure NEU-style inverted prefix search index and single-item matcher. Adapted from
 * NotEnoughUpdates NEUManager search logic (LGPL-3.0-or-later). Supports & / | (and && / ||), !
 * negation, title:, desc:, id:, consecutive word prefix matching, and single-token acronym matching
 * (e.g. "aotd" -> "Aspect of the Dragons").
 */
public final class NeuSearchIndex {
    private final TreeMap<String, HashMap<String, int[]>> titleWordMap;
    private final TreeMap<String, HashMap<String, int[]>> loreWordMap;
    private final TreeMap<String, Set<String>> acronymMap;
    private final TreeMap<String, NeuData.Item> itemMap;

    private NeuSearchIndex(
            TreeMap<String, HashMap<String, int[]>> titleWordMap,
            TreeMap<String, HashMap<String, int[]>> loreWordMap,
            TreeMap<String, Set<String>> acronymMap,
            TreeMap<String, NeuData.Item> itemMap) {
        this.titleWordMap = titleWordMap;
        this.loreWordMap = loreWordMap;
        this.acronymMap = acronymMap;
        this.itemMap = itemMap;
    }

    public static NeuSearchIndex build(NeuData data) {
        var titleTemp = new HashMap<String, HashMap<String, ArrayList<Integer>>>();
        var loreTemp = new HashMap<String, HashMap<String, ArrayList<Integer>>>();
        var acronyms = new TreeMap<String, Set<String>>();
        var items = new TreeMap<String, NeuData.Item>();
        if (data != null) {
            for (var item : data.items.values()) {
                String id = item.id();
                items.put(id, item);
                indexText(titleTemp, id, item.displayName());
                indexAcronyms(acronyms, id, item.displayName());
                if (!item.lore().isEmpty()) {
                    var combined = new StringBuilder();
                    for (String line : item.lore()) {
                        if (!combined.isEmpty()) combined.append(' ');
                        combined.append(line);
                    }
                    indexText(loreTemp, id, combined.toString());
                }
            }
        }
        return new NeuSearchIndex(freeze(titleTemp), freeze(loreTemp), acronyms, items);
    }

    private static void indexAcronyms(TreeMap<String, Set<String>> map, String id, String raw) {
        String cleaned = clean(raw);
        if (cleaned.isEmpty()) return;
        String[] words = cleaned.split(" ");
        if (words.length < 2) return;
        var initials = new StringBuilder(words.length);
        for (String w : words) {
            if (!w.isEmpty()) initials.append(w.charAt(0));
        }
        String all = initials.toString();
        if (all.length() < 2) return;
        int len = Math.min(all.length(), 16);
        for (int start = 0; start <= all.length() - 2; start++) {
            int end = Math.min(all.length(), start + len);
            String key = all.substring(start, end);
            map.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(id);
        }
    }

    private static void indexText(
            HashMap<String, HashMap<String, ArrayList<Integer>>> map, String id, String raw) {
        String cleaned = clean(raw);
        if (cleaned.isEmpty()) return;
        String[] words = cleaned.split(" ");
        int idx = 0;
        for (String w : words) {
            if (w.isEmpty()) continue;
            map.computeIfAbsent(w, k -> new HashMap<>())
                    .computeIfAbsent(id, k -> new ArrayList<>(2))
                    .add(idx++);
        }
    }

    private static TreeMap<String, HashMap<String, int[]>> freeze(
            HashMap<String, HashMap<String, ArrayList<Integer>>> src) {
        var out = new TreeMap<String, HashMap<String, int[]>>();
        for (var e : src.entrySet()) {
            var inner = new HashMap<String, int[]>(e.getValue().size() * 2);
            for (var ie : e.getValue().entrySet()) {
                var list = ie.getValue();
                int[] arr = new int[list.size()];
                for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
                inner.put(ie.getKey(), arr);
            }
            out.put(e.getKey(), inner);
        }
        return out;
    }

    /** Matches NEU cleanForTitleMapSearch while preserving non-ASCII letters/digits (e.g. CJK). */
    public static String clean(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String stripped = NeuData.stripFormatting(raw).toLowerCase(Locale.ROOT);
        var sb = new StringBuilder(stripped.length());
        boolean lastSpace = true;
        for (int i = 0; i < stripped.length(); i++) {
            char c = stripped.charAt(i);
            if (c == '#' || Character.isLetterOrDigit(c)) {
                sb.append(c);
                lastSpace = false;
            } else if (c == ' ' || c == '\t' || c == '\n' || c == '_' || c == '-') {
                if (!lastSpace) {
                    sb.append(' ');
                    lastSpace = true;
                }
            }
        }
        int len = sb.length();
        while (len > 0 && sb.charAt(len - 1) == ' ') len--;
        return sb.substring(0, len);
    }

    /** Multi-clause search supporting | / & (and || / &&) left-to-right like NEU. */
    public Set<String> search(String query) {
        if (query == null || query.isBlank()) return new LinkedHashSet<>(itemMap.keySet());
        String normalized = normalizeOperators(query);
        Set<String> result = new LinkedHashSet<>();
        var part = new StringBuilder();
        char lastOp = '|';
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c == '|' || c == '&') {
                applyClause(result, part.toString(), lastOp);
                part.setLength(0);
                lastOp = c;
            } else {
                part.append(c);
            }
        }
        applyClause(result, part.toString(), lastOp);
        return result;
    }

    private void applyClause(Set<String> acc, String clause, char op) {
        if (clause.isBlank()) return;
        Set<String> matched = searchSingle(clause);
        if (op == '|') acc.addAll(matched);
        else acc.retainAll(matched);
    }

    public Set<String> searchSingle(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) return new LinkedHashSet<>(itemMap.keySet());
        boolean negate = query.startsWith("!");
        if (negate) query = query.substring(1).trim();

        var results = new LinkedHashSet<String>();
        String lower = query.toLowerCase(Locale.ROOT);
        if (lower.startsWith("title:")) {
            results.addAll(searchWordMap(query.substring(6), titleWordMap));
        } else if (lower.startsWith("desc:")) {
            results.addAll(searchWordMap(query.substring(5), loreWordMap));
        } else if (lower.startsWith("id:")) {
            String prefix = query.substring(3).trim().toUpperCase(Locale.ROOT);
            results.addAll(prefixSubMap(prefix, itemMap).keySet());
        } else {
            String trimmed = query.trim();
            if (!trimmed.isEmpty()
                    && !trimmed.contains(" ")
                    && trimmed.length() >= 2
                    && trimmed.length() <= 12) {
                String acKey = clean(trimmed);
                if (acKey.length() >= 2) {
                    for (var ids : prefixSubMap(acKey, acronymMap).values()) {
                        results.addAll(ids);
                    }
                }
            }
            results.addAll(searchWordMap(query, titleWordMap));
            results.addAll(searchWordMap(query, loreWordMap));
            // Also allow direct internal ID substring/prefix lookup if user types e.g. HYPERION
            String upper = trimmed.toUpperCase(Locale.ROOT);
            if (!upper.isEmpty() && upper.indexOf(' ') < 0) {
                results.addAll(prefixSubMap(upper, itemMap).keySet());
            }
        }
        if (!negate) return results;
        var negated = new LinkedHashSet<>(itemMap.keySet());
        negated.removeAll(results);
        return negated;
    }

    private static Set<String> searchWordMap(
            String raw, TreeMap<String, HashMap<String, int[]>> wordMap) {
        String cleaned = clean(raw);
        if (cleaned.isEmpty()) return Set.of();
        String[] queryWords = cleaned.split(" ");
        Map<String, List<Integer>> matches = null;

        for (String qw : queryWords) {
            if (qw.isEmpty()) continue;
            var next = new HashMap<String, List<Integer>>();
            for (var wordMatches : prefixSubMap(qw, wordMap).values()) {
                if (wordMatches == null || wordMatches.isEmpty()) continue;
                if (matches == null) {
                    for (var e : wordMatches.entrySet()) {
                        var list =
                                next.computeIfAbsent(
                                        e.getKey(), k -> new ArrayList<>(e.getValue().length));
                        for (int pos : e.getValue()) list.add(pos);
                    }
                } else {
                    for (var e : matches.entrySet()) {
                        int[] candidatePos = wordMatches.get(e.getKey());
                        if (candidatePos == null) continue;
                        var prevList = e.getValue();
                        for (int pos : candidatePos) {
                            if (prevList.contains(pos - 1)) {
                                next.computeIfAbsent(e.getKey(), k -> new ArrayList<>(2)).add(pos);
                            }
                        }
                    }
                }
            }
            if (next.isEmpty()) return Set.of();
            matches = next;
        }
        return matches == null ? Set.of() : matches.keySet();
    }

    public static <T> Map<String, T> prefixSubMap(String prefix, NavigableMap<String, T> map) {
        if (prefix == null || prefix.isEmpty()) return map;
        int last = prefix.length() - 1;
        char c = prefix.charAt(last);
        if (c == Character.MAX_VALUE) return map.tailMap(prefix, true);
        String end = prefix.substring(0, last) + (char) (c + 1);
        return map.subMap(prefix, true, end, false);
    }

    /**
     * Single-item matching for Inventory Search / Search Mode highlighting. Supports NEU syntax (&,
     * |, !, title:, desc:, id:, acronyms) as well as && / ||.
     */
    public static boolean matchesItem(
            String displayName, String loreCombined, String neuId, String query) {
        if (query == null || query.isBlank()) return false;
        String normalized = normalizeOperators(query);
        boolean total = false;
        boolean hasClause = false;
        var part = new StringBuilder();
        char lastOp = '|';
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c == '|' || c == '&') {
                String clause = part.toString().trim();
                if (!clause.isEmpty()) {
                    boolean m = matchesSingleItem(displayName, loreCombined, neuId, clause);
                    total = !hasClause ? m : (lastOp == '|' ? total || m : total && m);
                    hasClause = true;
                }
                part.setLength(0);
                lastOp = c;
            } else {
                part.append(c);
            }
        }
        String tail = part.toString().trim();
        if (!tail.isEmpty()) {
            boolean m = matchesSingleItem(displayName, loreCombined, neuId, tail);
            total = !hasClause ? m : (lastOp == '|' ? total || m : total && m);
        }
        return total;
    }

    private static boolean matchesSingleItem(
            String displayName, String loreCombined, String neuId, String clause) {
        boolean negate = clause.startsWith("!");
        if (negate) clause = clause.substring(1).trim();
        if (clause.isEmpty()) return false;
        String lower = clause.toLowerCase(Locale.ROOT);
        boolean matched;
        if (lower.startsWith("title:")) {
            matched = matchesText(displayName, clause.substring(6));
        } else if (lower.startsWith("desc:")) {
            matched = matchesText(loreCombined, clause.substring(5));
        } else if (lower.startsWith("id:")) {
            String target = clause.substring(3).trim();
            matched =
                    neuId != null
                            && !target.isEmpty()
                            && neuId.toUpperCase(Locale.ROOT)
                                    .startsWith(target.toUpperCase(Locale.ROOT));
        } else {
            matched = matchesText(displayName, clause) || matchesText(loreCombined, clause);
            if (!matched
                    && !clause.contains(" ")
                    && clause.length() >= 2
                    && clause.length() <= 12) {
                var acronym = new StringBuilder(clause.length() * 2);
                for (int i = 0; i < clause.length(); i++) {
                    if (i > 0) acronym.append(' ');
                    acronym.append(clause.charAt(i));
                }
                matched = matchesText(displayName, acronym.toString());
            }
            if (!matched && neuId != null && !neuId.isEmpty() && !clause.contains(" ")) {
                matched =
                        neuId.toUpperCase(Locale.ROOT).startsWith(clause.toUpperCase(Locale.ROOT));
            }
        }
        return negate != matched;
    }

    public static boolean matchesText(String haystack, String needle) {
        String cleanHay = clean(haystack);
        String cleanNeedle = clean(needle);
        if (cleanNeedle.isEmpty()) return false;
        if (cleanHay.isEmpty()) return false;
        if (cleanHay.contains(cleanNeedle)) return true;
        String[] hayWords = cleanHay.split(" ");
        String[] needleWords = cleanNeedle.split(" ");
        if (needleWords.length > hayWords.length) return false;
        for (int start = 0; start <= hayWords.length - needleWords.length; start++) {
            boolean ok = true;
            for (int j = 0; j < needleWords.length; j++) {
                if (!hayWords[start + j].startsWith(needleWords[j])) {
                    ok = false;
                    break;
                }
            }
            if (ok) return true;
        }
        return false;
    }

    private static String normalizeOperators(String query) {
        return query.replace("&&", "&").replace("||", "|");
    }
}

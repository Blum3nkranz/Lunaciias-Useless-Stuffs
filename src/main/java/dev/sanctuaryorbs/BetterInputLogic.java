package dev.sanctuaryorbs;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure logic for Better Input: sign classification, two-line search splitting,
 * compact number parsing, undercut price math, formatting, and independent per-kind history.
 */
public final class BetterInputLogic {
    public static final int MAX_HISTORY = 10;

    private static final Pattern NUMBER_PATTERN = Pattern.compile("^\\s*([0-9]+(?:\\.[0-9]+)?)\\s*([kmb])?\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ARROWS_PATTERN = Pattern.compile("^\\^{6,}$");
    private static final Pattern FORMATTING_CODES = Pattern.compile("(?i)§[0-9a-fk-or]");
    private static final Pattern GROUPED_COMMA = Pattern.compile("^\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?[kmb]?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECIMAL_COMMA = Pattern.compile("^\\d+,\\d+[kmb]?$", Pattern.CASE_INSENSITIVE);

    private static final ThreadLocal<DecimalFormat> INT_COMMA = ThreadLocal.withInitial(
        () -> new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US)));
    private static final ThreadLocal<DecimalFormat> DEC_COMMA = ThreadLocal.withInitial(
        () -> new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US)));
    private static final ThreadLocal<DecimalFormat> SHORT_FMT = ThreadLocal.withInitial(
        () -> new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US)));
    private static final ThreadLocal<DecimalFormat> SIGN_DEC_FMT = ThreadLocal.withInitial(() -> {
        var fmt = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US));
        fmt.setGroupingUsed(false);
        return fmt;
    });

    private BetterInputLogic() {}

    public record Classification(InputKind kind, boolean twoLineSearch) {}

    public enum InputMode {
        NORMAL,
        UNDERCUT
    }

    public enum InputKind {
        AUCTION_PRICE("auction_price", true, false, true, 32),
        AUCTION_SEARCH("auction_search", false, false, false, 30),
        AUCTION_AMOUNT("auction_amount", true, false, false, 16),
        BAZAAR_SEARCH("bazaar_search", false, false, false, 30),
        BAZAAR_AMOUNT("bazaar_amount", true, false, false, 16),
        BAZAAR_PRICE("bazaar_price", true, true, false, 32);

        public final String langId;
        public final boolean numeric;
        public final boolean allowDecimal;
        public final boolean supportsUndercut;
        public final int maxLength;

        InputKind(String langId, boolean numeric, boolean allowDecimal, boolean supportsUndercut, int maxLength) {
            this.langId = langId;
            this.numeric = numeric;
            this.allowDecimal = allowDecimal;
            this.supportsUndercut = supportsUndercut;
            this.maxLength = maxLength;
        }
    }

    public static String stripFormatting(String text) {
        if (text == null || text.isEmpty()) return "";
        return FORMATTING_CODES.matcher(text).replaceAll("").trim();
    }

    private static boolean isPromptArrowLine(String s) {
        return ARROWS_PATTERN.matcher(s).matches() || s.equalsIgnoreCase("^^Flipping^^");
    }

    public static boolean isAuctionCreateTitle(String title) {
        String clean = stripFormatting(title);
        return clean.equalsIgnoreCase("Create BIN Auction") || clean.equalsIgnoreCase("Create Auction");
    }

    public static boolean isAuctionContextTitle(String title) {
        String lower = stripFormatting(title).toLowerCase(Locale.ROOT);
        return lower.contains("auction") || lower.contains("bin") || lower.contains("your bids") || lower.contains("cosmetics");
    }

    public static boolean isBazaarContextTitle(String title) {
        String lower = stripFormatting(title).toLowerCase(Locale.ROOT);
        return lower.contains("bazaar");
    }

    /**
     * Classifies a Hypixel SkyBlock sign prompt into a {@link Classification} containing
     * the {@link InputKind} and whether search input spans two sign lines (lines 0 and 1).
     */
    public static Classification classifyDetailed(String[] lines, String lastContainerTitle) {
        if (lines == null || lines.length < 4) return null;
        String line1 = stripFormatting(lines[1]).toLowerCase(Locale.ROOT);
        String line2 = stripFormatting(lines[2]).toLowerCase(Locale.ROOT);
        String line3 = stripFormatting(lines[3]).toLowerCase(Locale.ROOT);
        String title = lastContainerTitle == null ? "" : lastContainerTitle;
        boolean inAuction = isAuctionContextTitle(title);
        boolean inBazaar = isBazaarContextTitle(title);

        // Hypixel AH/Bazaar two-line search sign: line 2 = arrows (or blank), line 3 = "Enter query"
        if ((isPromptArrowLine(line2) || line2.isEmpty()) && line3.equals("enter query")) {
            if (inBazaar && !inAuction) return new Classification(InputKind.BAZAAR_SEARCH, true);
            if (inAuction && !inBazaar) return new Classification(InputKind.AUCTION_SEARCH, true);
            return null;
        }

        // Single-line prompt signs: line 1 = arrows (6+ carets) or "^^Flipping^^"
        if (!isPromptArrowLine(line1)) return null;

        if (line2.contains("your auction") && line3.contains("starting bid")) {
            return new Classification(InputKind.AUCTION_PRICE, false);
        }
        if (line1.equals("^^flipping^^") || line2.startsWith("enter price")) {
            return new Classification(inAuction && !inBazaar ? InputKind.AUCTION_PRICE : InputKind.BAZAAR_PRICE, false);
        }
        if (line2.startsWith("enter amount")) {
            return new Classification(inAuction && !inBazaar ? InputKind.AUCTION_AMOUNT : InputKind.BAZAAR_AMOUNT, false);
        }
        if (line2.startsWith("enter query") || line2.endsWith("query")) {
            if (inBazaar && !inAuction) return new Classification(InputKind.BAZAAR_SEARCH, false);
            if (inAuction && !inBazaar) return new Classification(InputKind.AUCTION_SEARCH, false);
            return null;
        }
        if (line2.startsWith("your bid") || (line2.contains("enter bid") && inAuction)) {
            return new Classification(InputKind.AUCTION_PRICE, false);
        }
        return null;
    }

    /**
     * Classifies a Hypixel SkyBlock sign prompt into a {@link InputKind}, or returns null
     * when the sign does not belong to Auction House / Bazaar search, amount, or price inputs.
     */
    public static InputKind classify(String[] lines, String lastContainerTitle) {
        Classification cls = classifyDetailed(lines, lastContainerTitle);
        return cls == null ? null : cls.kind();
    }

    /**
     * Builds the 4 lines to send in {@code ServerboundSignUpdatePacket}.
     * For two-line search signs, splits {@code input} across lines 0 and 1 (up to 15 chars each)
     * at a space boundary when possible, matching Skyblocker's {@code SearchOverManager.splitString}.
     */
    public static List<String> buildSignLines(String[] originalLines, String input, boolean twoLineSearch) {
        String l1 = originalLines != null && originalLines.length > 1 && originalLines[1] != null ? originalLines[1] : "";
        String l2 = originalLines != null && originalLines.length > 2 && originalLines[2] != null ? originalLines[2] : "";
        String l3 = originalLines != null && originalLines.length > 3 && originalLines[3] != null ? originalLines[3] : "";
        String text = input == null ? "" : input;

        if (!twoLineSearch) {
            if (text.length() > 15) {
                text = text.substring(0, 15);
            }
            return List.of(text, l1, l2, l3);
        }

        String line0;
        String line1;
        if (text.length() <= 15) {
            line0 = text;
            line1 = "";
        } else {
            int split = text.lastIndexOf(' ', 15);
            if (split > 0) {
                line0 = text.substring(0, split);
                line1 = text.substring(split + 1).trim();
            } else {
                line0 = text.substring(0, 15);
                line1 = text.substring(15);
            }
            if (line1.length() > 15) {
                line1 = line1.substring(0, 15);
            }
        }
        return List.of(line0, line1, l2, l3);
    }

    /**
     * Normalizes a numeric input string before regex matching:
     * treats grouped commas (e.g. {@code 1,000,000}) as thousands separators,
     * and treats a single decimal comma (e.g. {@code 1,5m}) as a decimal point.
     */
    public static String normalizeNumberString(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replace("_", "").replace(" ", "");
        if (s.isEmpty()) return "";
        if (GROUPED_COMMA.matcher(s).matches()) {
            return s.replace(",", "");
        }
        if (DECIMAL_COMMA.matcher(s).matches()) {
            return s.replace(',', '.');
        }
        return s.replace(",", "");
    }

    /**
     * Parses a compact positive number (supports k/m/b suffixes and optional decimals).
     * Returns null when the input is blank, negative, malformed, or overflows.
     */
    public static BigDecimal parseNumber(String raw, boolean allowDecimal) {
        String normalized = normalizeNumberString(raw);
        if (normalized.isEmpty()) return null;
        var matcher = NUMBER_PATTERN.matcher(normalized);
        if (!matcher.matches()) return null;

        BigDecimal base;
        try {
            base = new BigDecimal(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }

        String suffix = matcher.group(2);
        BigDecimal multiplier = BigDecimal.ONE;
        if (suffix != null) {
            multiplier = switch (suffix.toLowerCase(Locale.ROOT)) {
                case "k" -> BigDecimal.valueOf(1_000L);
                case "m" -> BigDecimal.valueOf(1_000_000L);
                case "b" -> BigDecimal.valueOf(1_000_000_000L);
                default -> BigDecimal.ONE;
            };
        }

        BigDecimal result = base.multiply(multiplier);
        if (result.compareTo(BigDecimal.ZERO) < 0) return null;
        if (result.compareTo(BigDecimal.valueOf(999_999_999_999_999L)) > 0) return null;

        if (!allowDecimal) {
            return result.setScale(0, RoundingMode.DOWN);
        }
        return result.stripTrailingZeros();
    }

    public static BigDecimal resolveValue(String raw, InputKind kind, InputMode mode, long lowestBin) {
        if (kind == null || !kind.numeric) return null;
        BigDecimal parsed = parseNumber(raw, kind.allowDecimal);
        if (parsed == null) return null;
        if (kind.supportsUndercut && mode == InputMode.UNDERCUT) {
            if (lowestBin <= 0) return null;
            BigDecimal undercut = BigDecimal.valueOf(lowestBin).subtract(parsed);
            if (undercut.compareTo(BigDecimal.ZERO) < 0) undercut = BigDecimal.ZERO;
            return undercut.setScale(0, RoundingMode.DOWN);
        }
        return parsed;
    }

    public static String formatForSign(BigDecimal value, boolean allowDecimal) {
        if (value == null) return "";
        if (!allowDecimal) {
            return String.valueOf(value.setScale(0, RoundingMode.DOWN).longValue());
        }
        BigDecimal stripped = value.stripTrailingZeros();
        if (stripped.scale() <= 0) {
            return String.valueOf(stripped.longValue());
        }
        return SIGN_DEC_FMT.get().format(stripped);
    }

    public static String formatComma(BigDecimal value, boolean allowDecimal) {
        if (value == null) return "";
        if (!allowDecimal) {
            return INT_COMMA.get().format(value.setScale(0, RoundingMode.DOWN).longValue());
        }
        BigDecimal stripped = value.stripTrailingZeros();
        if (stripped.scale() <= 0) {
            return INT_COMMA.get().format(stripped.longValue());
        }
        return DEC_COMMA.get().format(stripped);
    }

    public static String formatCompact(long value) {
        if (value < 0) return "-";
        if (value >= 1_000_000_000L) return SHORT_FMT.get().format(value / 1_000_000_000.0) + "B";
        if (value >= 1_000_000L) return SHORT_FMT.get().format(value / 1_000_000.0) + "M";
        if (value >= 1_000L) return SHORT_FMT.get().format(value / 1_000.0) + "K";
        return String.valueOf(value);
    }

    /**
     * Inserts {@code entry} at the front of {@code history}, deduplicating existing matches
     * and capping size to {@code limit} (always clamped to 1..MAX_HISTORY).
     */
    public static List<String> recordHistory(List<String> history, String entry, int limit) {
        int cap = Math.clamp(limit, 1, MAX_HISTORY);
        var result = new ArrayList<String>();
        String cleaned = entry == null ? "" : entry.trim();
        if (!cleaned.isEmpty()) {
            result.add(cleaned);
        }
        if (history != null) {
            for (String existing : history) {
                if (existing == null) continue;
                String trimmed = existing.trim();
                if (trimmed.isEmpty() || trimmed.equals(cleaned) || result.contains(trimmed)) continue;
                result.add(trimmed);
                if (result.size() >= cap) break;
            }
        }
        if (result.size() > cap) {
            return new ArrayList<>(result.subList(0, cap));
        }
        return result;
    }

    public static List<String> normalizeHistory(List<String> history, int limit) {
        int cap = Math.clamp(limit, 1, MAX_HISTORY);
        var result = new ArrayList<String>();
        if (history == null) return result;
        for (String existing : history) {
            if (existing == null) continue;
            String trimmed = existing.trim();
            if (trimmed.isEmpty() || result.contains(trimmed)) continue;
            result.add(trimmed);
            if (result.size() >= cap) break;
        }
        return result;
    }

    public static List<String> removeHistory(List<String> history, int index) {
        var result = new ArrayList<String>();
        if (history != null) result.addAll(history);
        if (index >= 0 && index < result.size()) result.remove(index);
        return result;
    }
}

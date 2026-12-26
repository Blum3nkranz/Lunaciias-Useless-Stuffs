package dev.sanctuaryorbs.input;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import dev.sanctuaryorbs.core.SkyblockContext;

/**
 * Pure logic for Better Input: sign classification, two-line search splitting, compact number
 * parsing, undercut price math, formatting, and independent per-kind history.
 */
public final class BetterInputLogic {
    public static final int MAX_HISTORY = 10;
    public static final long KEEP_1B_RESERVE = 1_000_000_000L;
    public static final int[] BAZAAR_QUICK_AMOUNTS = {64, 160, 1024};

    private static final Pattern NUMBER_PATTERN =
            Pattern.compile(
                    "^\\s*([0-9]+(?:\\.[0-9]+)?)\\s*([kmb])?\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ARROWS_PATTERN = Pattern.compile("^\\^{6,}$");
    private static final Pattern GROUPED_COMMA =
            Pattern.compile("^\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?[kmb]?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECIMAL_COMMA =
            Pattern.compile("^\\d+,\\d+[kmb]?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PURSE_LINE_PATTERN =
            Pattern.compile("(?i)^(?:purse|piggy)\\s*:\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)");
    private static final List<String> NUMERIC_PROMPT_CUES =
            List.of(
                    "amount",
                    "coins",
                    "price",
                    "bid",
                    "number",
                    "level",
                    "limit",
                    "quantity",
                    "count",
                    "cost",
                    "value",
                    "budget",
                    "transfer",
                    "offer",
                    "purse",
                    "bits",
                    "motes",
                    "gems",
                    "powder",
                    "fee",
                    "tax",
                    "how many",
                    "how much");

    private static final ThreadLocal<DecimalFormat> INT_COMMA =
            ThreadLocal.withInitial(
                    () -> new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US)));
    private static final ThreadLocal<DecimalFormat> DEC_COMMA =
            ThreadLocal.withInitial(() ->
                    new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US)));
    private static final ThreadLocal<DecimalFormat> SHORT_FMT =
            ThreadLocal.withInitial(
                    () -> new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US)));
    private static final ThreadLocal<DecimalFormat> SIGN_DEC_FMT =
            ThreadLocal.withInitial(() -> {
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
        BAZAAR_PRICE("bazaar_price", true, true, false, 32),
        BANK_DEPOSIT("bank_deposit", true, false, false, 32),
        BANK_WITHDRAW("bank_withdraw", true, false, false, 32),
        GENERIC_NUMBER("generic_number", true, true, false, 32),
        GENERIC_TEXT("generic_text", false, false, false, 30);

        public final String langId;
        public final boolean numeric;
        public final boolean allowDecimal;
        public final boolean supportsUndercut;
        public final int maxLength;

        InputKind(
                String langId,
                boolean numeric,
                boolean allowDecimal,
                boolean supportsUndercut,
                int maxLength) {
            this.langId = langId;
            this.numeric = numeric;
            this.allowDecimal = allowDecimal;
            this.supportsUndercut = supportsUndercut;
            this.maxLength = maxLength;
        }
    }

    public static String stripFormatting(String text) {
        return SkyblockContext.stripFormatting(text).trim();
    }

    private static boolean isPromptArrowLine(String s) {
        return ARROWS_PATTERN.matcher(s).matches() || s.equalsIgnoreCase("^^Flipping^^");
    }

    public static boolean isAuctionCreateTitle(String title) {
        String clean = stripFormatting(title);
        return clean.equalsIgnoreCase("Create BIN Auction")
                || clean.equalsIgnoreCase("Create Auction");
    }

    public static boolean isAuctionContextTitle(String title) {
        String lower = stripFormatting(title).toLowerCase(Locale.ROOT);
        return lower.contains("auction")
                || lower.contains("bin")
                || lower.contains("your bids")
                || lower.contains("cosmetics");
    }

    public static boolean isBazaarContextTitle(String title) {
        String lower = stripFormatting(title).toLowerCase(Locale.ROOT);
        return lower.contains("bazaar");
    }

    public static boolean isBankContextTitle(String title) {
        String lower = stripFormatting(title).toLowerCase(Locale.ROOT);
        return lower.contains("bank");
    }

    private static boolean hasNumericCue(String text) {
        if (text == null || text.isEmpty()) return false;
        for (String cue : NUMERIC_PROMPT_CUES) {
            if (text.contains(cue)) return true;
        }
        return false;
    }

    /**
     * Classifies a Hypixel SkyBlock prompt sign into a {@link Classification} containing the {@link
     * InputKind} and whether input spans two sign lines (lines 0 and 1). Non-prompt vanilla signs
     * (no arrow prompt line) always return {@code null}.
     */
    public static Classification classifyDetailed(String[] lines, String lastContainerTitle) {
        if (lines == null || lines.length < 4) return null;
        String line1 = stripFormatting(lines[1]).toLowerCase(Locale.ROOT);
        String line2 = stripFormatting(lines[2]).toLowerCase(Locale.ROOT);
        String line3 = stripFormatting(lines[3]).toLowerCase(Locale.ROOT);
        String title = lastContainerTitle == null ? "" : lastContainerTitle;
        boolean inAuction = isAuctionContextTitle(title);
        boolean inBazaar = isBazaarContextTitle(title);
        boolean inBank = isBankContextTitle(title);

        // Two-line prompt signs: line 2 = arrows (or blank + "Enter query")
        if ((isPromptArrowLine(line2) || line2.isEmpty()) && line3.equals("enter query")) {
            if (inBazaar && !inAuction) return new Classification(InputKind.BAZAAR_SEARCH, true);
            if (inAuction && !inBazaar) return new Classification(InputKind.AUCTION_SEARCH, true);
            return new Classification(InputKind.GENERIC_TEXT, true);
        }
        if (isPromptArrowLine(line2)) {
            return new Classification(InputKind.GENERIC_TEXT, true);
        }

        // Single-line prompt signs: line 1 = arrows (6+ carets) or "^^Flipping^^"
        if (!isPromptArrowLine(line1)) return null;

        if (line2.contains("your auction") && line3.contains("starting bid")) {
            return new Classification(InputKind.AUCTION_PRICE, false);
        }
        if (line1.equals("^^flipping^^") || line2.startsWith("enter price")) {
            return new Classification(
                    inAuction && !inBazaar ? InputKind.AUCTION_PRICE : InputKind.BAZAAR_PRICE,
                    false);
        }
        if (line2.startsWith("enter amount")) {
            if (inBank && !inAuction && !inBazaar) {
                return new Classification(
                        line3.contains("withdraw")
                                ? InputKind.BANK_WITHDRAW
                                : InputKind.BANK_DEPOSIT,
                        false);
            }
            return new Classification(
                    inAuction && !inBazaar ? InputKind.AUCTION_AMOUNT : InputKind.BAZAAR_AMOUNT,
                    false);
        }
        if (line2.startsWith("enter query")
                || line2.endsWith("query")
                || line2.contains("search")) {
            if (inBazaar && !inAuction) return new Classification(InputKind.BAZAAR_SEARCH, false);
            if (inAuction && !inBazaar) return new Classification(InputKind.AUCTION_SEARCH, false);
            return new Classification(InputKind.GENERIC_TEXT, false);
        }
        if (line2.startsWith("your bid") || (line2.contains("enter bid") && inAuction)) {
            return new Classification(InputKind.AUCTION_PRICE, false);
        }

        String combined = (line2 + " " + line3).trim();
        if (combined.contains("deposit")
                || (inBank && combined.contains("amount") && !combined.contains("withdraw"))) {
            return new Classification(InputKind.BANK_DEPOSIT, false);
        }
        if (combined.contains("withdraw")) {
            return new Classification(InputKind.BANK_WITHDRAW, false);
        }
        if (hasNumericCue(combined)) {
            return new Classification(InputKind.GENERIC_NUMBER, false);
        }
        return new Classification(InputKind.GENERIC_TEXT, false);
    }

    /**
     * Extracts a human-readable prompt subtitle from the non-arrow lines of a SkyBlock prompt sign.
     */
    public static String extractPromptSubtitle(String[] lines, boolean twoLineSearch) {
        if (lines == null || lines.length < 4) return "";
        if (twoLineSearch) {
            String l3 = stripFormatting(lines[3]);
            return isPromptArrowLine(l3) ? "" : l3;
        }
        String l2 = stripFormatting(lines[2]);
        String l3 = stripFormatting(lines[3]);
        if (isPromptArrowLine(l2)) l2 = "";
        if (isPromptArrowLine(l3)) l3 = "";
        return (l2 + " " + l3).trim();
    }

    /**
     * Parses the player's current Purse/Piggy coin balance from formatted scoreboard lines, or -1
     * if absent.
     */
    public static long parsePurseFromScoreboardLines(List<String> rawLines) {
        if (rawLines == null || rawLines.isEmpty()) return -1L;
        for (String line : rawLines) {
            String clean = stripFormatting(line);
            if (clean.isEmpty()) continue;
            var matcher = PURSE_LINE_PATTERN.matcher(clean);
            if (!matcher.find()) continue;
            try {
                BigDecimal val = new BigDecimal(matcher.group(1).replace(",", ""));
                if (val.compareTo(BigDecimal.ZERO) < 0) continue;
                return val.setScale(0, RoundingMode.DOWN).longValue();
            } catch (NumberFormatException ignored) {
            }
        }
        return -1L;
    }

    /**
     * Returns how many coins to deposit to keep {@code reserveCoins} in the purse, or -1 if purse
     * <= reserve.
     */
    public static long computeKeepReserveDeposit(long purseCoins, long reserveCoins) {
        if (purseCoins < 0 || reserveCoins < 0 || purseCoins <= reserveCoins) return -1L;
        return purseCoins - reserveCoins;
    }

    /**
     * Classifies a Hypixel SkyBlock sign prompt into a {@link InputKind}, or returns null when the
     * sign does not belong to Auction House / Bazaar search, amount, or price inputs.
     */
    public static InputKind classify(String[] lines, String lastContainerTitle) {
        Classification cls = classifyDetailed(lines, lastContainerTitle);
        return cls == null ? null : cls.kind();
    }

    /**
     * Builds the 4 lines to send in {@code ServerboundSignUpdatePacket}. For two-line search signs,
     * splits {@code input} across lines 0 and 1 (up to 15 chars each) at a space boundary when
     * possible, matching Skyblocker's {@code SearchOverManager.splitString}.
     */
    public static List<String> buildSignLines(
            String[] originalLines, String input, boolean twoLineSearch) {
        String l1 =
                originalLines != null && originalLines.length > 1 && originalLines[1] != null
                        ? originalLines[1]
                        : "";
        String l2 =
                originalLines != null && originalLines.length > 2 && originalLines[2] != null
                        ? originalLines[2]
                        : "";
        String l3 =
                originalLines != null && originalLines.length > 3 && originalLines[3] != null
                        ? originalLines[3]
                        : "";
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
     * Normalizes a numeric input string before regex matching: treats grouped commas (e.g. {@code
     * 1,000,000}) as thousands separators, and treats a single decimal comma (e.g. {@code 1,5m}) as
     * a decimal point.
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
     * Parses a compact positive number (supports k/m/b suffixes and optional decimals). Returns
     * null when the input is blank, negative, malformed, or overflows.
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
            multiplier =
                    switch (suffix.toLowerCase(Locale.ROOT)) {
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

    public static BigDecimal resolveValue(
            String raw, InputKind kind, InputMode mode, long lowestBin) {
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
     * Inserts {@code entry} at the front of {@code history}, deduplicating existing matches and
     * capping size to {@code limit} (always clamped to 1..MAX_HISTORY).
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
                if (trimmed.isEmpty() || trimmed.equals(cleaned) || result.contains(trimmed))
                    continue;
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

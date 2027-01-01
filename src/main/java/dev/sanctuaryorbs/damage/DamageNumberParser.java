package dev.sanctuaryorbs.damage;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Pure parser, compactor, and styled component builder for Hypixel SkyBlock damage splash
 * ArmorStand nametags. Excludes healing splashes (+1,234❤), health bars, and slayer counters.
 */
public final class DamageNumberParser {
    private static final Pattern DAMAGE_PATTERN =
            Pattern.compile(
                    "^([\u2727\u272f]?)(\\d+(?:,\\d{3})*)([\u2727\u272f]?)([\\u2764\\u2694\\u2604\\u265e\\u2737\\u26a1\\u2620\\u2623\\ufb17+]*)$");

    private static final Pattern FORMATTING_CODE = Pattern.compile("\u00a7.");

    private static final int[] CRIT_GRADIENT = {0xFFFFFF, 0xFFFF55, 0xFFAA00, 0xFF5555};
    private static final int[] OVERLOAD_GRADIENT = {
        0x55FFFF, 0xFF55FF, 0xFFFFFF, 0xFFFF55, 0xFFAA00, 0xFF5555
    };

    private static final long[] UNIT_VALUES = {
        1_000_000_000_000L, 1_000_000_000L, 1_000_000L, 1_000L
    };
    private static final String[] UNIT_SUFFIXES = {"t", "b", "m", "k"};
    private static final long[] POW10 = {1L, 10L, 100L};

    public enum Kind {
        NORMAL,
        CRIT,
        OVERLOAD,
        LIGHTNING,
        FIRE,
        POISON,
        OTHER
    }

    public record ParsedDamage(
            long value,
            Kind kind,
            boolean crit,
            boolean overload,
            String leadingMarker,
            String trailingMarker,
            int primaryRgb) {}

    private DamageNumberParser() {}

    public static ParsedDamage parse(Component customName) {
        if (customName == null) return null;
        String raw = customName.getString();
        if (raw == null || raw.isEmpty()) return null;
        int firstDigitRgb = extractFirstDigitRgb(customName);
        return parseRaw(raw, firstDigitRgb);
    }

    public static ParsedDamage parseRaw(String rawText, int fallbackRgb) {
        if (rawText == null || rawText.isEmpty()) return null;

        int colorFromCodes = extractFirstDigitColorFromCodes(rawText);
        int primaryRgb = (colorFromCodes >= 0 ? colorFromCodes : fallbackRgb) & 0x00FFFFFF;

        String clean = FORMATTING_CODE.matcher(rawText).replaceAll("").trim();
        if (clean.isEmpty()) return null;

        // Exclude healing (+1,234❤), health bars, levels, ratios, and multi-token labels.
        if (clean.charAt(0) == '+') return null;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (c == ' ' || c == '/' || c == '%' || c == '[' || c == ']') return null;
        }

        Matcher matcher = DAMAGE_PATTERN.matcher(clean);
        if (!matcher.matches()) return null;

        String leading = matcher.group(1);
        String numberPart = matcher.group(2);
        String closingCrit = matcher.group(3);
        String trailingSymbols = matcher.group(4);

        long value;
        try {
            value = Long.parseLong(numberPart.replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
        if (value <= 0L) return null;

        boolean overload = "\u272f".equals(leading) || "\u272f".equals(closingCrit);
        boolean crit = overload || "\u2727".equals(leading) || "\u2727".equals(closingCrit);
        String trailing = closingCrit + trailingSymbols;

        Kind kind = classify(crit, overload, trailingSymbols, primaryRgb);
        return new ParsedDamage(value, kind, crit, overload, leading, trailing, primaryRgb);
    }

    private static Kind classify(
            boolean crit, boolean overload, String trailingSymbols, int rgb) {
        if (overload) return Kind.OVERLOAD;
        if (crit) return Kind.CRIT;
        if (trailingSymbols.indexOf('\u26a1') >= 0
                || trailingSymbols.indexOf('\u2737') >= 0
                || rgb == 0x00AAAA
                || rgb == 0x55FFFF
                || rgb == 0x5555FF
                || rgb == 0x0000AA) {
            return Kind.LIGHTNING;
        }
        if (trailingSymbols.indexOf('\u2604') >= 0 || rgb == 0xFFAA00) {
            return Kind.FIRE;
        }
        if (rgb == 0x00AA00 || rgb == 0x55FF55) {
            return Kind.POISON;
        }
        if (trailingSymbols.indexOf('\u2694') >= 0
                || trailingSymbols.indexOf('\u265e') >= 0
                || trailingSymbols.indexOf('\u2764') >= 0
                || rgb == 0xFF5555
                || rgb == 0xAA0000
                || rgb == 0xAA00AA
                || rgb == 0xFF55FF) {
            return Kind.OTHER;
        }
        return Kind.NORMAL;
    }

    private static int extractFirstDigitRgb(Component component) {
        int[] found = {-1};
        component.visit(
                (style, text) -> {
                    for (int i = 0; i < text.length(); i++) {
                        char c = text.charAt(i);
                        if (c == '\u00a7' && i + 1 < text.length()) {
                            i++;
                            continue;
                        }
                        if (c >= '0' && c <= '9') {
                            TextColor tc = style.getColor();
                            if (tc != null) {
                                found[0] = tc.getValue() & 0x00FFFFFF;
                            }
                            return Optional.of(Boolean.TRUE);
                        }
                    }
                    return Optional.empty();
                },
                Style.EMPTY);
        return found[0] >= 0 ? found[0] : 0xAAAAAA;
    }

    private static int extractFirstDigitColorFromCodes(String rawText) {
        int current = -1;
        for (int i = 0; i < rawText.length(); i++) {
            char c = rawText.charAt(i);
            if (c == '\u00a7' && i + 1 < rawText.length()) {
                char code = Character.toLowerCase(rawText.charAt(++i));
                if (code == 'r') {
                    current = -1;
                } else {
                    int mapped = legacyColorRgb(code);
                    if (mapped >= 0) {
                        current = mapped;
                    }
                }
                continue;
            }
            if (c >= '0' && c <= '9') {
                return current;
            }
        }
        return -1;
    }

    private static int legacyColorRgb(char code) {
        return switch (code) {
            case '0' -> 0x000000;
            case '1' -> 0x0000AA;
            case '2' -> 0x00AA00;
            case '3' -> 0x00AAAA;
            case '4' -> 0xAA0000;
            case '5' -> 0xAA00AA;
            case '6' -> 0xFFAA00;
            case '7' -> 0xAAAAAA;
            case '8' -> 0x555555;
            case '9' -> 0x5555FF;
            case 'a' -> 0x55FF55;
            case 'b' -> 0x55FFFF;
            case 'c' -> 0xFF5555;
            case 'd' -> 0xFF55FF;
            case 'e' -> 0xFFFF55;
            case 'f' -> 0xFFFFFF;
            default -> -1;
        };
    }

    /** Formats a damage value with optional compact suffixes (k/m/b/t) and half-up rounding. */
    public static String formatNumber(long value, boolean compact, int decimalPlaces) {
        if (!compact) {
            return formatWithCommas(value);
        }
        if (value == Long.MIN_VALUE) {
            return "-9.2t";
        }
        boolean negative = value < 0L;
        long abs = negative ? -value : value;
        if (abs < 1_000L) {
            return negative ? "-" + abs : Long.toString(abs);
        }
        int decimals = Math.clamp(decimalPlaces, 0, 2);
        long scale = POW10[decimals];

        int unitIdx = UNIT_VALUES.length - 1;
        for (int i = 0; i < UNIT_VALUES.length; i++) {
            if (abs >= UNIT_VALUES[i]) {
                unitIdx = i;
                break;
            }
        }

        double divided = (double) abs / UNIT_VALUES[unitIdx];
        long scaled = Math.round(divided * scale);

        // Carry up when rounding reaches the next unit threshold (e.g. 999,999 -> 1m).
        while (unitIdx > 0 && scaled >= 1_000L * scale) {
            unitIdx--;
            divided = (double) abs / UNIT_VALUES[unitIdx];
            scaled = Math.round(divided * scale);
        }

        long whole = scaled / scale;
        long frac = scaled % scale;
        StringBuilder sb = new StringBuilder(12);
        if (negative) sb.append('-');
        sb.append(whole);
        if (decimals > 0 && frac > 0) {
            sb.append('.');
            if (decimals == 2 && frac < 10) sb.append('0');
            String fracStr = Long.toString(frac);
            int end = fracStr.length();
            while (end > 0 && fracStr.charAt(end - 1) == '0') {
                end--;
            }
            sb.append(fracStr, 0, end);
        }
        sb.append(UNIT_SUFFIXES[unitIdx]);
        return sb.toString();
    }

    public static String formatWithCommas(long value) {
        String digits = Long.toString(value);
        boolean neg = digits.charAt(0) == '-';
        int start = neg ? 1 : 0;
        int len = digits.length() - start;
        if (len <= 3) return digits;
        StringBuilder sb = new StringBuilder(digits.length() + len / 3);
        if (neg) sb.append('-');
        int firstGroup = len % 3;
        if (firstGroup == 0) firstGroup = 3;
        sb.append(digits, start, start + firstGroup);
        for (int i = start + firstGroup; i < digits.length(); i += 3) {
            sb.append(',');
            sb.append(digits, i, i + 3);
        }
        return sb.toString();
    }

    /** Rebuilds a styled Component for Feature 1 (standalone compact damage numbers). */
    public static Component buildCompactComponent(ParsedDamage parsed, int decimalPlaces) {
        String formatted = formatNumber(parsed.value(), true, decimalPlaces);
        String full = parsed.leadingMarker() + formatted + parsed.trailingMarker();
        if (parsed.overload()) {
            return buildGradient(full, OVERLOAD_GRADIENT);
        }
        if (parsed.crit()) {
            return buildGradient(full, CRIT_GRADIENT);
        }
        return Component.literal(full).withColor(parsed.primaryRgb());
    }

    /** Builds a styled Component for Feature 2 (merged nametag mode). */
    public static Component buildMergedComponent(
            long total,
            boolean hasCrit,
            boolean hasOverload,
            int fallbackRgb,
            boolean compact,
            int decimalPlaces) {
        String formatted = formatNumber(total, compact, decimalPlaces);
        if (hasOverload) {
            return buildGradient("\u272f" + formatted + "\u272f", OVERLOAD_GRADIENT);
        }
        if (hasCrit) {
            return buildGradient("\u2727" + formatted + "\u2727", CRIT_GRADIENT);
        }
        return Component.literal(formatted).withColor(fallbackRgb & 0x00FFFFFF);
    }

    private static MutableComponent buildGradient(String text, int[] palette) {
        MutableComponent root = Component.empty();
        int len = text.length();
        for (int i = 0; i < len; i++) {
            int color = palette[i % palette.length];
            root.append(Component.literal(String.valueOf(text.charAt(i))).withColor(color));
        }
        return root;
    }
}

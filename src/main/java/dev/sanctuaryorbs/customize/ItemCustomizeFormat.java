package dev.sanctuaryorbs.customize;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Pure formatting, gradient, rainbow, symbol, star-preservation, hex dye, and skull-texture helpers
 * for LUS Item Customize. Zero client rendering state.
 */
public final class ItemCustomizeFormat {
    public record StyledSegment(
            String text,
            int rgb,
            boolean hasColor,
            boolean bold,
            boolean italic,
            boolean underlined,
            boolean strikethrough,
            boolean obfuscated) {}

    public record DyePreset(String id, String zh, String en, int rgb) {}

    public static final List<DyePreset> DYE_PRESETS =
            List.of(
                    new DyePreset("pure_white", "纯白", "Pure White", 0xFFFFFF),
                    new DyePreset("pure_black", "纯黑", "Pure Black", 0x0A0A0A),
                    new DyePreset("celeste", "天蓝", "Celeste", 0x7AE5FF),
                    new DyePreset("necron", "死灵红", "Necron", 0xE7413C),
                    new DyePreset("warden", "守卫青", "Warden", 0x115555),
                    new DyePreset("sakura", "樱花粉", "Sakura", 0xFF99CC),
                    new DyePreset("wild_strawberry", "野草莓", "Wild Strawberry", 0xFF4477),
                    new DyePreset("holly", "冬青绿", "Holly", 0x3C6746),
                    new DyePreset("nadeshiko", "抚子粉", "Nadeshiko", 0xF6ADC6),
                    new DyePreset("mango", "芒果橙", "Mango", 0xFFA333),
                    new DyePreset("aquamarine", "海蓝宝", "Aquamarine", 0x7FFFD4),
                    new DyePreset("carmine", "胭脂红", "Carmine", 0x960018),
                    new DyePreset("midnight", "午夜紫", "Midnight", 0x221144),
                    new DyePreset("gold", "流光金", "Gold", 0xFFD700));

    public static final Map<String, String> SYMBOLS;

    static {
        var map = new LinkedHashMap<String, String>();
        map.put(":star:", "✪");
        map.put(":heart:", "❤");
        map.put(":def:", "❈");
        map.put(":str:", "❁");
        map.put(":cc:", "☣");
        map.put(":cd:", "☠");
        map.put(":mf:", "✯");
        map.put(":speed:", "✦");
        map.put(":intel:", "✎");
        map.put(":scc:", "α");
        map.put(":m1:", "➊");
        map.put(":m2:", "➋");
        map.put(":m3:", "➌");
        map.put(":m4:", "➍");
        map.put(":m5:", "➎");
        map.put(":frag:", "⚚");
        SYMBOLS = Collections.unmodifiableMap(map);
    }

    private static final int[] LEGACY_COLORS = {
        0x000000, // 0
        0x0000AA, // 1
        0x00AA00, // 2
        0x00AAAA, // 3
        0xAA0000, // 4
        0xAA00AA, // 5
        0xFFAA00, // 6
        0xAAAAAA, // 7
        0x555555, // 8
        0x5555FF, // 9
        0x55FF55, // a
        0x55FFFF, // b
        0xFF5555, // c
        0xFF55FF, // d
        0xFFFF55, // e
        0xFFFFFF // f
    };

    private static final Pattern GRADIENT_PATTERN =
            Pattern.compile("<(#[0-9a-fA-F]{6}(?::#[0-9a-fA-F]{6})+)>(.*?)</>");
    private static final Pattern HEX_HASH_PATTERN = Pattern.compile("^#?([0-9a-fA-F]{6})$");
    private static final Pattern HEX_64_PATTERN = Pattern.compile("^[0-9a-fA-F]{64}$");
    private static final Pattern PLAYER_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{1,16}$");
    private static final Pattern TRAILING_STARS_PATTERN =
            Pattern.compile(
                    "((?:(?:§(?:#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR]))*[✪➊➋➌➍➎✦⚚])(?:(?:§(?:#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR]))*[✪➊➋➌➍➎✦⚚\\s])*)$");

    private ItemCustomizeFormat() {}

    public static String expandSymbols(String raw) {
        if (raw == null || raw.isEmpty() || raw.indexOf(':') < 0) return raw == null ? "" : raw;
        String out = raw;
        for (var e : SYMBOLS.entrySet()) {
            if (out.contains(e.getKey())) out = out.replace(e.getKey(), e.getValue());
        }
        return out;
    }

    public static boolean hasAnimation(String input, boolean forceRainbow) {
        if (forceRainbow) return true;
        if (input == null || input.length() < 2) return false;
        for (int i = 0; i < input.length() - 1; i++) {
            char c = input.charAt(i);
            char next = Character.toLowerCase(input.charAt(i + 1));
            if ((c == '&' || c == '§') && next == 'z') return true;
        }
        return false;
    }

    public static int parseHexRgb(String text) {
        if (text == null) return -1;
        String s = text.trim();
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        var m = HEX_HASH_PATTERN.matcher(s);
        if (!m.matches()) return -1;
        return Integer.parseInt(m.group(1), 16);
    }

    public static String formatHexRgb(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    public static DyePreset findDyePreset(String query) {
        if (query == null || query.isBlank()) return null;
        String q = query.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (var p : DYE_PRESETS) {
            if (p.id().equals(q)
                    || p.en().toLowerCase(Locale.ROOT).replace(' ', '_').equals(q)
                    || p.zh().equals(query.trim())) {
                return p;
            }
        }
        return null;
    }

    public static int rainbowRgb(long timeMs, float speed, int charIndex) {
        float clamped = Float.isFinite(speed) ? Math.clamp(speed, 0.2f, 3.0f) : 1.0f;
        float hue = ((timeMs * 0.00028f * clamped) - charIndex * 0.045f) % 1.0f;
        if (hue < 0f) hue += 1.0f;
        return hsvToRgb(hue, 0.82f, 1.0f);
    }

    private static int hsvToRgb(float h, float s, float v) {
        int i = (int) Math.floor(h * 6.0f);
        float f = h * 6.0f - i;
        float p = v * (1.0f - s);
        float q = v * (1.0f - f * s);
        float t = v * (1.0f - (1.0f - f) * s);
        float r, g, b;
        switch (i % 6) {
            case 0 -> {
                r = v;
                g = t;
                b = p;
            }
            case 1 -> {
                r = q;
                g = v;
                b = p;
            }
            case 2 -> {
                r = p;
                g = v;
                b = t;
            }
            case 3 -> {
                r = p;
                g = q;
                b = v;
            }
            case 4 -> {
                r = t;
                g = p;
                b = v;
            }
            default -> {
                r = v;
                g = p;
                b = q;
            }
        }
        return (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
    }

    private static int lerpRgb(int a, int b, float t) {
        t = Math.clamp(t, 0f, 1f);
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static int sampleGradient(int[] stops, float t) {
        if (stops.length == 0) return 0xFFFFFF;
        if (stops.length == 1) return stops[0];
        float clamped = Math.clamp(t, 0f, 1f);
        float scaled = clamped * (stops.length - 1);
        int idx = Math.min((int) Math.floor(scaled), stops.length - 2);
        return lerpRgb(stops[idx], stops[idx + 1], scaled - idx);
    }

    private static final class ParseState {
        int rgb = 0xFFFFFF;
        boolean hasColor = false;
        boolean bold, italic, underlined, strikethrough, obfuscated, rainbow;
        int charIndex = 0;

        void reset() {
            rgb = 0xFFFFFF;
            hasColor = false;
            bold = italic = underlined = strikethrough = obfuscated = rainbow = false;
        }
    }

    public static List<StyledSegment> parse(
            String input, boolean forceRainbow, long timeMs, float rainbowSpeed) {
        if (input == null || input.isEmpty()) return List.of();
        String expanded = expandSymbols(input);
        var out = new ArrayList<StyledSegment>();
        var state = new ParseState();
        int pos = 0;
        Matcher m = GRADIENT_PATTERN.matcher(expanded);
        while (m.find()) {
            if (m.start() > pos) {
                parseChunk(
                        expanded.substring(pos, m.start()),
                        null,
                        state,
                        forceRainbow,
                        timeMs,
                        rainbowSpeed,
                        out);
            }
            String[] stopTokens = m.group(1).split(":");
            int[] stops = new int[stopTokens.length];
            for (int i = 0; i < stopTokens.length; i++) {
                stops[i] = parseHexRgb(stopTokens[i]);
                if (stops[i] < 0) stops[i] = 0xFFFFFF;
            }
            parseChunk(m.group(2), stops, state, forceRainbow, timeMs, rainbowSpeed, out);
            pos = m.end();
        }
        if (pos < expanded.length()) {
            parseChunk(
                    expanded.substring(pos), null, state, forceRainbow, timeMs, rainbowSpeed, out);
        }
        return out;
    }

    private static void parseChunk(
            String chunk,
            int[] gradientStops,
            ParseState state,
            boolean forceRainbow,
            long timeMs,
            float rainbowSpeed,
            List<StyledSegment> out) {
        int visibleCount = gradientStops != null ? countVisibleChars(chunk) : 0;
        int visiblePos = 0;
        var buf = new StringBuilder();
        int i = 0;
        while (i < chunk.length()) {
            char c = chunk.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < chunk.length()) {
                char code = chunk.charAt(i + 1);
                if (code == '#' && i + 7 < chunk.length()) {
                    int hex = parseHexRgb(chunk.substring(i + 2, i + 8));
                    if (hex >= 0) {
                        flushBuffer(buf, state, forceRainbow, out);
                        state.rgb = hex;
                        state.hasColor = true;
                        state.rainbow = false;
                        state.bold =
                                state.italic =
                                        state.underlined =
                                                state.strikethrough = state.obfuscated = false;
                        i += 8;
                        continue;
                    }
                }
                if (Character.toLowerCase(code) == 'x' && i + 13 < chunk.length()) {
                    int hex = parseAmpersandXHex(chunk, i);
                    if (hex >= 0) {
                        flushBuffer(buf, state, forceRainbow, out);
                        state.rgb = hex;
                        state.hasColor = true;
                        state.rainbow = false;
                        state.bold =
                                state.italic =
                                        state.underlined =
                                                state.strikethrough = state.obfuscated = false;
                        i += 14;
                        continue;
                    }
                }
                char lower = Character.toLowerCase(code);
                int colorIdx = hexDigit(lower);
                if (colorIdx >= 0) {
                    flushBuffer(buf, state, forceRainbow, out);
                    state.rgb = LEGACY_COLORS[colorIdx];
                    state.hasColor = true;
                    state.rainbow = false;
                    state.bold =
                            state.italic =
                                    state.underlined =
                                            state.strikethrough = state.obfuscated = false;
                    i += 2;
                    continue;
                }
                boolean handled = true;
                switch (lower) {
                    case 'k' -> {
                        flushBuffer(buf, state, forceRainbow, out);
                        state.obfuscated = true;
                    }
                    case 'l' -> {
                        flushBuffer(buf, state, forceRainbow, out);
                        state.bold = true;
                    }
                    case 'm' -> {
                        flushBuffer(buf, state, forceRainbow, out);
                        state.strikethrough = true;
                    }
                    case 'n' -> {
                        flushBuffer(buf, state, forceRainbow, out);
                        state.underlined = true;
                    }
                    case 'o' -> {
                        flushBuffer(buf, state, forceRainbow, out);
                        state.italic = true;
                    }
                    case 'r' -> {
                        flushBuffer(buf, state, forceRainbow, out);
                        state.reset();
                    }
                    case 'z' -> {
                        flushBuffer(buf, state, forceRainbow, out);
                        state.rainbow = true;
                        state.hasColor = true;
                    }
                    default -> handled = false;
                }
                if (handled) {
                    i += 2;
                    continue;
                }
            }

            if (forceRainbow || state.rainbow) {
                flushBuffer(buf, state, forceRainbow, out);
                int rgb = rainbowRgb(timeMs, rainbowSpeed, state.charIndex);
                out.add(
                        new StyledSegment(
                                String.valueOf(c),
                                rgb,
                                true,
                                state.bold,
                                state.italic,
                                state.underlined,
                                state.strikethrough,
                                state.obfuscated));
                state.charIndex++;
            } else if (gradientStops != null) {
                flushBuffer(buf, state, false, out);
                float t = visibleCount <= 1 ? 0f : (float) visiblePos / (visibleCount - 1);
                int rgb = sampleGradient(gradientStops, t);
                out.add(
                        new StyledSegment(
                                String.valueOf(c),
                                rgb,
                                true,
                                state.bold,
                                state.italic,
                                state.underlined,
                                state.strikethrough,
                                state.obfuscated));
                visiblePos++;
                state.charIndex++;
            } else {
                buf.append(c);
                state.charIndex++;
            }
            i++;
        }
        flushBuffer(buf, state, forceRainbow, out);
    }

    private static void flushBuffer(
            StringBuilder buf, ParseState state, boolean forceRainbow, List<StyledSegment> out) {
        if (buf.isEmpty()) return;
        out.add(
                new StyledSegment(
                        buf.toString(),
                        state.rgb,
                        state.hasColor || forceRainbow,
                        state.bold,
                        state.italic,
                        state.underlined,
                        state.strikethrough,
                        state.obfuscated));
        buf.setLength(0);
    }

    private static int countVisibleChars(String chunk) {
        int count = 0;
        int i = 0;
        while (i < chunk.length()) {
            char c = chunk.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < chunk.length()) {
                char code = chunk.charAt(i + 1);
                if (code == '#'
                        && i + 7 < chunk.length()
                        && parseHexRgb(chunk.substring(i + 2, i + 8)) >= 0) {
                    i += 8;
                    continue;
                }
                if (Character.toLowerCase(code) == 'x'
                        && i + 13 < chunk.length()
                        && parseAmpersandXHex(chunk, i) >= 0) {
                    i += 14;
                    continue;
                }
                char lower = Character.toLowerCase(code);
                if (hexDigit(lower) >= 0 || "klmnorz".indexOf(lower) >= 0) {
                    i += 2;
                    continue;
                }
            }
            count++;
            i++;
        }
        return count;
    }

    private static int parseAmpersandXHex(String s, int start) {
        var digits = new StringBuilder(6);
        for (int k = 0; k < 6; k++) {
            int pos = start + 2 + k * 2;
            char p = s.charAt(pos);
            char d = s.charAt(pos + 1);
            if ((p != '&' && p != '§') || hexDigit(Character.toLowerCase(d)) < 0) return -1;
            digits.append(d);
        }
        return Integer.parseInt(digits.toString(), 16);
    }

    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return 10 + (c - 'a');
        return -1;
    }

    public static String extractTrailingStars(String originalRaw) {
        if (originalRaw == null || originalRaw.isEmpty()) return "";
        var m = TRAILING_STARS_PATTERN.matcher(originalRaw);
        if (!m.find()) return "";
        String suffix = m.group(1);
        if (!suffix.contains("✪")
                && !suffix.contains("➊")
                && !suffix.contains("➋")
                && !suffix.contains("➌")
                && !suffix.contains("➍")
                && !suffix.contains("➎")
                && !suffix.contains("✦")
                && !suffix.contains("⚚")) {
            return "";
        }
        // Strip leading spaces so caller decides spacing, preserve internal spacing & color codes
        int idx = 0;
        while (idx < suffix.length() && suffix.charAt(idx) == ' ') idx++;
        return idx < suffix.length() ? suffix.substring(idx) : "";
    }

    public static String normalizeSkullBase64(String input) {
        if (input == null) return "";
        String s = input.trim();
        if (s.isEmpty()) return "";
        if (HEX_64_PATTERN.matcher(s).matches()) {
            String json =
                    "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/"
                            + s.toLowerCase(Locale.ROOT)
                            + "\"}}}";
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(s);
            String text = new String(decoded, StandardCharsets.UTF_8);
            var el = JsonParser.parseString(text);
            if (el.isJsonObject() && el.getAsJsonObject().has("textures")) {
                return s;
            }
        } catch (RuntimeException ignored) {
        }
        return "";
    }

    public static String extractPlayerName(String input) {
        if (input == null) return "";
        String s = input.trim();
        if (s.startsWith("player:")) s = s.substring("player:".length()).trim();
        return PLAYER_NAME_PATTERN.matcher(s).matches() ? s : "";
    }

    public static MutableComponent toComponent(List<StyledSegment> segments) {
        var root = Component.empty();
        if (segments == null || segments.isEmpty()) return root;
        for (var seg : segments) {
            if (seg.text().isEmpty()) continue;
            Style style =
                    Style.EMPTY
                            .withItalic(seg.italic())
                            .withBold(seg.bold())
                            .withUnderlined(seg.underlined())
                            .withStrikethrough(seg.strikethrough())
                            .withObfuscated(seg.obfuscated());
            if (seg.hasColor()) {
                style = style.withColor(seg.rgb() & 0xFFFFFF);
            }
            root.append(Component.literal(seg.text()).setStyle(style));
        }
        return root;
    }
}

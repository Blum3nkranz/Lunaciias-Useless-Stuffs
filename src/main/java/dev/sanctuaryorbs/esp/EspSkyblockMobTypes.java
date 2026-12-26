package dev.sanctuaryorbs.esp;

import java.util.List;
import java.util.Locale;
import dev.sanctuaryorbs.OrbHudClient;

/**
 * Official Hypixel SkyBlock Mob Types catalog and matcher. Uses verified Hypixel official resource
 * pack PUA codepoints (U+E070..U+E088) plus safe non-star fallback Unicode symbols seen in
 * legacy/text nametags.
 */
public final class EspSkyblockMobTypes {
    public static final String ANY = "";

    public record Option(String id, String zh, String en, char puaSymbol, String fallbackSymbols) {
        public String[] lowerFallbacks() {
            if (fallbackSymbols == null || fallbackSymbols.isEmpty()) return new String[0];
            String lower = fallbackSymbols.toLowerCase(Locale.ROOT);
            int count = lower.codePointCount(0, lower.length());
            String[] out = new String[count];
            int idx = 0, pos = 0;
            while (pos < lower.length()) {
                int cp = lower.codePointAt(pos);
                out[idx++] = new String(Character.toChars(cp));
                pos += Character.charCount(cp);
            }
            return out;
        }
    }

    public static final List<Option> ALL =
            List.of(
                    new Option(ANY, "不限类型", "Any Mob Type", '\0', ""),
                    new Option("airborne", "飞行", "Airborne", '\uE070', "✈"),
                    new Option("animal", "动物", "Animal", '\uE071', "☮"),
                    new Option("aquatic", "水生", "Aquatic", '\uE072', "⚓"),
                    new Option("arcane", "奥术", "Arcane", '\uE073', "♃"),
                    new Option("arthropod", "节肢", "Arthropod", '\uE074', "Ж"),
                    new Option("construct", "构装", "Construct", '\uE075', "⚙"),
                    new Option("cubic", "方块", "Cubic", '\uE076', "⚂"),
                    new Option("elusive", "稀有", "Elusive", '\uE077', "♧"),
                    new Option("ender", "末影", "Ender", '\uE078', "⊙"),
                    new Option("frozen", "冰霜", "Frozen", '\uE079', "☃"),
                    new Option("glacial", "冰川", "Glacial", '\uE07A', "❄"),
                    new Option("humanoid", "人形", "Humanoid", '\uE07B', ""),
                    new Option("infernal", "炼狱", "Infernal", '\uE07C', "♨"),
                    new Option("magmatic", "熔岩", "Magmatic", '\uE07D', "♙"),
                    new Option("mythological", "神话", "Mythological", '\uE07E', "✿"),
                    new Option("pest", "害虫", "Pest", '\uE07F', "ൠ"),
                    new Option("shielded", "护盾", "Shielded", '\uE080', "⛨"),
                    new Option("skeletal", "骷髅", "Skeletal", '\uE081', "🦴"),
                    new Option("spooky", "诡异", "Spooky", '\uE082', "☽"),
                    new Option("subterranean", "地下", "Subterranean", '\uE083', "⸕"),
                    new Option("undead", "亡灵", "Undead", '\uE084', "༕"),
                    new Option("wither", "凋灵", "Wither", '\uE085', "☠"),
                    new Option("woodland", "林地", "Woodland", '\uE086', "⸙"),
                    new Option("critter", "小生物", "Critter", '\uE087', ""),
                    new Option("timid", "胆怯", "Timid", '\uE088', "⏳"));

    private static final java.util.Map<String, Option> BY_ID;
    private static final java.util.Map<String, String[]> FALLBACKS_BY_ID;

    static {
        var byId = new java.util.LinkedHashMap<String, Option>(ALL.size() * 2);
        var fb = new java.util.HashMap<String, String[]>(ALL.size() * 2);
        for (var opt : ALL) {
            byId.put(opt.id, opt);
            fb.put(opt.id, opt.lowerFallbacks());
        }
        BY_ID = java.util.Collections.unmodifiableMap(byId);
        FALLBACKS_BY_ID = java.util.Collections.unmodifiableMap(fb);
    }

    private EspSkyblockMobTypes() {}

    public static String normalize(String raw) {
        if (raw == null) return ANY;
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) return ANY;
        return BY_ID.containsKey(key) ? key : ANY;
    }

    public static boolean isValid(String raw) {
        return !normalize(raw).isEmpty();
    }

    public static boolean matches(String configuredId, List<String> normalizedNames) {
        String key = normalize(configuredId);
        if (key.isEmpty() || normalizedNames == null || normalizedNames.isEmpty()) return false;
        Option opt = BY_ID.get(key);
        if (opt == null) return false;
        char pua = opt.puaSymbol;
        String[] fallbacks = FALLBACKS_BY_ID.get(key);
        for (String name : normalizedNames) {
            if (name == null || name.isEmpty()) continue;
            if (pua != '\0' && name.indexOf(pua) >= 0) return true;
            if (fallbacks != null) {
                for (String sym : fallbacks) {
                    if (name.contains(sym)) return true;
                }
            }
        }
        return false;
    }

    public static String label(String raw) {
        String key = normalize(raw);
        Option opt = BY_ID.get(key);
        if (opt == null || key.isEmpty()) return isZh() ? "不限类型" : "Any Mob Type";
        return isZh() ? (opt.zh + " / " + opt.en) : opt.en;
    }

    private static boolean isZh() {
        try {
            var cfg = OrbHudClient.config;
            var mc = net.minecraft.client.Minecraft.getInstance();
            return cfg != null
                    && mc != null
                    && cfg.language.resolve(mc.options.languageCode).equals("zh_cn");
        } catch (Throwable ignored) {
            return false;
        }
    }
}

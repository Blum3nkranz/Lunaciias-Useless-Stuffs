package dev.sanctuaryorbs.customize;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import dev.sanctuaryorbs.core.ConfigShareCodec;
import dev.sanctuaryorbs.core.LocalWrites;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

/**
 * Pure client-side item customization config (custom names, gradients, rainbow, glint, leather dye,
 * custom item model, and custom skull texture). Zero server mutations.
 */
public final class ItemCustomizeConfig {
    public enum GlintMode {
        DEFAULT,
        FORCE_ON,
        FORCE_OFF;

        public GlintMode next() {
            return switch (this) {
                case DEFAULT -> FORCE_ON;
                case FORCE_ON -> FORCE_OFF;
                case FORCE_OFF -> DEFAULT;
            };
        }

        public static GlintMode parse(String raw) {
            if (raw == null) return null;
            return switch (raw.trim().toLowerCase(java.util.Locale.ROOT)) {
                case "default", "auto", "reset", "none" -> DEFAULT;
                case "on", "true", "force_on", "enable", "enabled" -> FORCE_ON;
                case "off", "false", "force_off", "disable", "disabled" -> FORCE_OFF;
                default -> null;
            };
        }
    }

    public enum DyeMode {
        DEFAULT,
        SOLID,
        RAINBOW;

        public DyeMode next() {
            return switch (this) {
                case DEFAULT -> SOLID;
                case SOLID -> RAINBOW;
                case RAINBOW -> DEFAULT;
            };
        }
    }

    public static final class Rule {
        public String customName = "";
        public boolean keepStars = false;
        public boolean animatedRainbowName = false;
        public float rainbowSpeed = 1.0f;
        public GlintMode glint = GlintMode.DEFAULT;
        public DyeMode dyeMode = DyeMode.DEFAULT;
        public int dyeColor = 0xA06540;
        public String customItem = "";
        public String customSkullTexture = "";
        public String bbmodel = "";
        public float bbmodelScale = 1.0f;
        public boolean bbmodelGui3d = true;
        public String bbmodelAnim = "";
        public float bbmodelAnimSpeed = 1.0f;
        public String lastOriginalName = "";
        public String lastItemId = "";

        public boolean isEmpty() {
            return (customName == null || customName.isBlank())
                    && !animatedRainbowName
                    && (glint == null || glint == GlintMode.DEFAULT)
                    && (dyeMode == null || dyeMode == DyeMode.DEFAULT)
                    && (customItem == null || customItem.isBlank())
                    && (customSkullTexture == null || customSkullTexture.isBlank())
                    && (bbmodel == null || bbmodel.isBlank());
        }

        public void normalize() {
            if (customName == null) customName = "";
            if (customName.length() > 512) customName = customName.substring(0, 512);
            if (!Float.isFinite(rainbowSpeed)) rainbowSpeed = 1.0f;
            rainbowSpeed = Math.clamp(rainbowSpeed, 0.2f, 3.0f);
            if (glint == null) glint = GlintMode.DEFAULT;
            if (dyeMode == null) dyeMode = DyeMode.DEFAULT;
            dyeColor &= 0xFFFFFF;
            if (customItem == null) customItem = "";
            customItem = customItem.trim();
            if (customItem.length() > 256) customItem = customItem.substring(0, 256);
            if (customSkullTexture == null) customSkullTexture = "";
            customSkullTexture = customSkullTexture.trim();
            if (customSkullTexture.length() > 4096)
                customSkullTexture = customSkullTexture.substring(0, 4096);
            bbmodel = sanitizeBbmodelPath(bbmodel);
            if (!Float.isFinite(bbmodelScale)) bbmodelScale = 1.0f;
            bbmodelScale = Math.clamp(bbmodelScale, 0.2f, 3.0f);
            if (bbmodelAnim == null) bbmodelAnim = "";
            bbmodelAnim = bbmodelAnim.trim();
            if (bbmodelAnim.length() > 128) bbmodelAnim = bbmodelAnim.substring(0, 128);
            if (!Float.isFinite(bbmodelAnimSpeed)) bbmodelAnimSpeed = 1.0f;
            bbmodelAnimSpeed = Math.clamp(bbmodelAnimSpeed, 0.1f, 3.0f);
            if (lastOriginalName == null) lastOriginalName = "";
            if (lastOriginalName.length() > 256)
                lastOriginalName = lastOriginalName.substring(0, 256);
            if (lastItemId == null) lastItemId = "";
            if (lastItemId.length() > 128) lastItemId = lastItemId.substring(0, 128);
        }

        public Rule copy() {
            var r = new Rule();
            r.customName = customName;
            r.keepStars = keepStars;
            r.animatedRainbowName = animatedRainbowName;
            r.rainbowSpeed = rainbowSpeed;
            r.glint = glint;
            r.dyeMode = dyeMode;
            r.dyeColor = dyeColor;
            r.customItem = customItem;
            r.customSkullTexture = customSkullTexture;
            r.bbmodel = bbmodel;
            r.bbmodelScale = bbmodelScale;
            r.bbmodelGui3d = bbmodelGui3d;
            r.bbmodelAnim = bbmodelAnim;
            r.bbmodelAnimSpeed = bbmodelAnimSpeed;
            r.lastOriginalName = lastOriginalName;
            r.lastItemId = lastItemId;
            return r;
        }
    }

    public static String sanitizeBbmodelPath(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replace('\\', '/');
        while (s.startsWith("/")) s = s.substring(1);
        if (s.isEmpty() || s.contains("\0") || s.contains(":")) return "";
        if (s.length() > 256) return "";
        for (String seg : s.split("/")) {
            if (seg.equals("..") || seg.equals(".")) return "";
        }
        return s;
    }

    public static final String SHARE_PREFIX = "LUS-IC1:";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Gson COMPACT_GSON = new GsonBuilder().create();

    public boolean enabled = true;
    public Map<String, Rule> items = new LinkedHashMap<>();
    public Map<String, Rule> byItemId = new LinkedHashMap<>();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("lus-item-customize.json");
    }

    public static ItemCustomizeConfig load() {
        return load(path());
    }

    public static ItemCustomizeConfig load(Path file) {
        try {
            if (Files.exists(file)) {
                var loaded = GSON.fromJson(Files.readString(file), ItemCustomizeConfig.class);
                if (loaded != null) {
                    loaded.normalize();
                    return loaded;
                }
            }
        } catch (Exception e) {
            LoggerFactory.getLogger("lus-customize")
                    .warn("Cannot read item customize config; using defaults", e);
        }
        return new ItemCustomizeConfig();
    }

    public void save() {
        normalize();
        LocalWrites.replace(path(), GSON.toJsonTree(this));
    }

    public void save(Path file) {
        normalize();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this));
        } catch (Exception e) {
            LoggerFactory.getLogger("lus-customize").warn("Cannot save item customize config", e);
        }
    }

    public void normalize() {
        if (items == null) items = new LinkedHashMap<>();
        if (byItemId == null) byItemId = new LinkedHashMap<>();
        cleanMap(items);
        cleanMap(byItemId);
    }

    private static void cleanMap(Map<String, Rule> map) {
        var it = map.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (e.getKey() == null || e.getKey().isBlank() || e.getValue() == null) {
                it.remove();
                continue;
            }
            e.getValue().normalize();
            if (e.getValue().isEmpty()) {
                it.remove();
            }
        }
    }

    public boolean isEmpty() {
        return (items == null || items.isEmpty()) && (byItemId == null || byItemId.isEmpty());
    }

    public int totalRules() {
        return (items == null ? 0 : items.size()) + (byItemId == null ? 0 : byItemId.size());
    }

    public static String exportRule(Rule rule) {
        if (rule == null) throw new IllegalArgumentException("Rule is null");
        var clean = rule.copy();
        clean.normalize();
        clean.lastOriginalName = "";
        clean.lastItemId = "";
        return ConfigShareCodec.compress(SHARE_PREFIX, COMPACT_GSON.toJson(clean));
    }

    public static Rule importRule(String code) {
        if (code == null) throw new IllegalArgumentException("Empty share code");
        String trimmed = code.strip();
        if (!trimmed.startsWith(SHARE_PREFIX))
            throw new IllegalArgumentException("Invalid share code prefix");
        String json =
                ConfigShareCodec.decompress(
                        SHARE_PREFIX, trimmed, ConfigShareCodec.MAX_DECOMPRESSED_BYTES);
        var obj = JsonParser.parseString(json).getAsJsonObject();
        var rule = COMPACT_GSON.fromJson(obj, Rule.class);
        if (rule == null) throw new IllegalArgumentException("Invalid rule payload");
        rule.normalize();
        rule.lastOriginalName = "";
        rule.lastItemId = "";
        return rule;
    }
}

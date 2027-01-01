package dev.sanctuaryorbs.esp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.DiscoveryConfig;

public final class EspConfig {
    public boolean enabled = false;
    public boolean depthCheck = true;
    public DiscoveryConfig discovery = new DiscoveryConfig();
    public List<Rule> rules = new ArrayList<>();

    public static final class Rule {
        public boolean simpleMode = true;
        public String name = "";
        public String group = "";
        public boolean enabled = true;
        public String color = "#55FFFF";
        public float width = 2;
        public boolean tracer = false;
        public boolean throughWalls = false;
        public EspCondition condition;
        public String nameContains = "";
        public String skyblockMobType = "";
        public String mobType = "";
        public String location = "";
        public double maxDistance = 40;
        public DiscoveryConfig discovery = new DiscoveryConfig();
        public boolean discoveryOverride = false;

        public DiscoveryConfig effectiveDiscovery(DiscoveryConfig defaults) {
            return discoveryOverride ? discovery : defaults;
        }

        public int argb() {
            return parseColor(color);
        }
    }

    /** Move the former global setting onto only those saved rules without a mode. */
    public static void migrate(com.google.gson.JsonObject json) {
        if (!json.has("esp") || !json.get("esp").isJsonObject()) return;
        var esp = json.getAsJsonObject("esp");
        if (!esp.has("rules") || !esp.get("rules").isJsonArray()) return;
        var rules = esp.getAsJsonArray("rules");
        boolean simple = true;
        if (esp.has("simpleMode") && !esp.get("simpleMode").isJsonNull())
            simple = esp.get("simpleMode").getAsBoolean();
        else
            for (var entry : rules)
                if (entry.isJsonObject()
                        && entry.getAsJsonObject().has("condition")
                        && !entry.getAsJsonObject().get("condition").isJsonNull()) {
                    simple = false;
                    break;
                }
        for (var entry : rules)
            if (entry.isJsonObject() && !entry.getAsJsonObject().has("simpleMode"))
                entry.getAsJsonObject().addProperty("simpleMode", simple);
        esp.remove("simpleMode");
    }

    public void normalize() {
        depthCheck = BuildEdition.espDepth(depthCheck);
        if (discovery == null) discovery = new DiscoveryConfig();
        discovery.normalize();
        if (rules == null) rules = new ArrayList<>();
        rules.removeIf(java.util.Objects::isNull);
        for (var rule : rules) {
            if (rule.name == null) rule.name = "";
            rule.group = normalizeGroup(rule.group);
            if (rule.nameContains == null) rule.nameContains = "";
            rule.skyblockMobType = EspSkyblockMobTypes.normalize(rule.skyblockMobType);
            rule.mobType = EspMobTypes.normalize(rule.mobType);
            rule.location = EspLocation.normalize(rule.location);
            rule.throughWalls = !BuildEdition.espDepth(!rule.throughWalls);
            if (!validColor(rule.color)) rule.color = "#55FFFF";
            if (!Float.isFinite(rule.width)) rule.width = 2;
            rule.width = Math.clamp(rule.width, 1, 10);
            rule.maxDistance =
                    Double.isFinite(rule.maxDistance) ? Math.clamp(rule.maxDistance, 1, 256) : 40;
            if (rule.discovery == null) rule.discovery = new DiscoveryConfig();
            rule.discovery.normalize();
        }
    }

    public static String normalizeGroup(String raw) {
        if (raw == null) return "";
        String collapsed = raw.trim().replaceAll("\\s+", " ");
        if (collapsed.isEmpty()) return "";
        return collapsed.length() > 32 ? collapsed.substring(0, 32).trim() : collapsed;
    }

    public static boolean validColor(String color) {
        return color != null && color.matches("#?[0-9a-fA-F]{6}");
    }

    public static int parseColor(String color) {
        return 0xff000000
                | Integer.parseInt((validColor(color) ? color : "55FFFF").replace("#", ""), 16);
    }

    public static String color(int argb) {
        return String.format(Locale.ROOT, "#%06X", argb & 0xffffff);
    }
}

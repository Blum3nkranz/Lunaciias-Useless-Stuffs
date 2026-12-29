package dev.sanctuaryorbs.mining;

/** Pure classification and MSB/Mineshaft-aware styling logic for Glacite Umber & Tungsten veins. */
public final class GlaciteVeinLogic {
    public enum Tier {
        UMBER_RED_SANDSTONE,
        UMBER_BROWN_TERRACOTTA,
        UMBER_LIGHT_TERRACOTTA,
        TUNGSTEN_CLAY,
        TUNGSTEN_COBBLESTONE
    }

    public record VisualStyle(int fillArgb, int outlineArgb, float lineWidth) {}

    private GlaciteVeinLogic() {}

    public static boolean isGlaciteContext(boolean skyblock, String locationMode) {
        return skyblock && ("mining_3".equals(locationMode) || "mineshaft".equals(locationMode));
    }

    public static Tier classifyBlockId(String blockId) {
        if (blockId == null || blockId.isEmpty()) return null;
        return switch (blockId) {
            case "minecraft:red_sandstone",
                    "minecraft:smooth_red_sandstone",
                    "minecraft:cut_red_sandstone",
                    "minecraft:chiseled_red_sandstone" ->
                    Tier.UMBER_RED_SANDSTONE;
            case "minecraft:brown_terracotta" -> Tier.UMBER_BROWN_TERRACOTTA;
            case "minecraft:terracotta" -> Tier.UMBER_LIGHT_TERRACOTTA;
            case "minecraft:clay" -> Tier.TUNGSTEN_CLAY;
            case "minecraft:cobblestone" -> Tier.TUNGSTEN_COBBLESTONE;
            default -> null;
        };
    }

    public static VisualStyle resolveStyle(
            Tier tier, boolean inMineshaft, boolean msbActive, GlaciteVeinConfig cfg) {
        if (tier == null || cfg == null) return null;
        boolean effectiveMsb = cfg.msbDynamic && msbActive;
        double baseAlpha =
                Math.clamp(Double.isFinite(cfg.fillAlpha) ? cfg.fillAlpha : 0.35, 0.05, 0.85);
        return switch (tier) {
            case UMBER_RED_SANDSTONE ->
                    cfg.umberEnabled ? style(cfg.redSandstoneColor, baseAlpha, 0.95, 2.2f) : null;
            case UMBER_BROWN_TERRACOTTA -> {
                if (!cfg.umberEnabled) yield null;
                yield effectiveMsb
                        ? style(cfg.brownTerracottaColor, baseAlpha, 0.95, 2.2f)
                        : style(cfg.brownTerracottaColor, baseAlpha * 0.72, 0.78, 1.6f);
            }
            case UMBER_LIGHT_TERRACOTTA -> {
                if (!cfg.umberEnabled) yield null;
                var mode = effectiveMsb ? cfg.lightDuringMsb : cfg.lightOutsideMsb;
                if (mode == null) mode = GlaciteVeinConfig.LightTerracottaMode.HIDDEN;
                yield switch (mode) {
                    case HIDDEN -> null;
                    case DIM -> style(cfg.lightTerracottaColor, baseAlpha * 0.30, 0.45, 1.0f);
                    case HIGHLIGHT -> style(cfg.lightTerracottaColor, baseAlpha * 0.85, 0.85, 1.8f);
                };
            }
            case TUNGSTEN_CLAY ->
                    cfg.tungstenEnabled ? style(cfg.clayColor, baseAlpha, 0.95, 2.2f) : null;
            case TUNGSTEN_COBBLESTONE ->
                    cfg.tungstenEnabled
                                    && cfg.tungstenCobbleInShaftMsb
                                    && inMineshaft
                                    && effectiveMsb
                            ? style(cfg.cobblestoneColor, baseAlpha * 0.90, 0.90, 2.0f)
                            : null;
        };
    }

    private static VisualStyle style(
            int rgb, double fillAlpha, double outlineAlpha, float lineWidth) {
        int colorRgb = rgb & 0x00ffffff;
        int fA = Math.clamp((int) Math.round(fillAlpha * 255.0), 0, 255);
        int oA = Math.clamp((int) Math.round(outlineAlpha * 255.0), 0, 255);
        return new VisualStyle((fA << 24) | colorRgb, (oA << 24) | colorRgb, lineWidth);
    }
}

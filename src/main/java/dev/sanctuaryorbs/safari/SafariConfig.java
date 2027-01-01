package dev.sanctuaryorbs.safari;

import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.esp.EspMatcher;

/** Configuration for the standalone Critter Safari helper page. */
public final class SafariConfig {
    public boolean enabled = false;
    public boolean throughWalls = true;
    public boolean uncaughtOnly = false;
    public boolean tracers = true;
    public int maxDistance = 128;
    public float lineWidth = 2.5f;

    public boolean showHidden = true;
    public int hiddenColor = 0xff55ffff;
    public boolean showSparkling = true;
    public int sparklingColor = 0xffff55ff;
    public boolean showLegendary = true;
    public int legendaryColor = 0xffffaa00;
    public boolean showEpic = true;
    public int epicColor = 0xffaa00aa;
    public boolean showRare = true;
    public int rareColor = 0xff5555ff;
    public boolean showUncommon = true;
    public int uncommonColor = 0xff55ff55;
    public boolean showCommon = false;
    public int commonColor = 0xffaaaaaa;

    public void normalize() {
        maxDistance = Math.clamp(maxDistance, 16, 256);
        lineWidth = Float.isFinite(lineWidth) ? Math.clamp(lineWidth, 1f, 6f) : 2.5f;
        throughWalls = !BuildEdition.espDepth(!throughWalls);
        hiddenColor = 0xff000000 | hiddenColor;
        sparklingColor = 0xff000000 | sparklingColor;
        legendaryColor = 0xff000000 | legendaryColor;
        epicColor = 0xff000000 | epicColor;
        rareColor = 0xff000000 | rareColor;
        uncommonColor = 0xff000000 | uncommonColor;
        commonColor = 0xff000000 | commonColor;
    }

    public EspMatcher.Style resolveStyle(
            SafariCritterCatalog.Critter critter,
            String hiddenKind,
            boolean sparkling,
            boolean uncaught) {
        boolean xray = !BuildEdition.espDepth(!throughWalls);
        if (sparkling && showSparkling) {
            return new EspMatcher.Style(
                    0xff000000 | sparklingColor, Math.min(6f, lineWidth + 0.5f), tracers, xray);
        }
        if (uncaughtOnly && !uncaught) return null;
        if (hiddenKind != null && !hiddenKind.isEmpty() && showHidden) {
            return new EspMatcher.Style(0xff000000 | hiddenColor, lineWidth, tracers, xray);
        }
        if (critter == null) return null;
        return switch (critter.tier()) {
            case LEGENDARY ->
                    showLegendary
                            ? new EspMatcher.Style(
                                    0xff000000 | legendaryColor,
                                    Math.min(6f, lineWidth + 0.5f),
                                    tracers,
                                    xray)
                            : null;
            case EPIC ->
                    showEpic
                            ? new EspMatcher.Style(0xff000000 | epicColor, lineWidth, tracers, xray)
                            : null;
            case RARE ->
                    showRare
                            ? new EspMatcher.Style(0xff000000 | rareColor, lineWidth, false, xray)
                            : null;
            case UNCOMMON ->
                    showUncommon
                            ? new EspMatcher.Style(
                                    0xff000000 | uncommonColor,
                                    Math.max(1f, lineWidth - 0.5f),
                                    false,
                                    xray)
                            : null;
            case COMMON ->
                    showCommon
                            ? new EspMatcher.Style(
                                    0xff000000 | commonColor,
                                    Math.max(1f, lineWidth - 0.5f),
                                    false,
                                    xray)
                            : null;
        };
    }
}

package dev.sanctuaryorbs.mining;

import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudEditorScreen;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

/**
 * Optional draggable HUD summarizing discovered Crystal Hollows structures (Cheat edition only).
 */
public final class HollowsSummaryHud {
    public static final int DEFAULT_WIDTH = 176;
    public static final int DEFAULT_HEIGHT = 96;

    private HollowsSummaryHud() {}

    public static String formatShareSummary(
            Map<HollowsPatterns.Type, HollowsPatterns.Pos> results, String grottoLabel) {
        return formatShareSummary(results, grottoLabel, type -> UiText.of(type.key()).getString());
    }

    public static String formatShareSummary(
            Map<HollowsPatterns.Type, HollowsPatterns.Pos> results,
            String grottoLabel,
            java.util.function.Function<HollowsPatterns.Type, String> nameFn) {
        if (results == null || results.isEmpty()) return "";
        var sb = new StringBuilder();
        results.forEach((type, pos) -> {
            if (!sb.isEmpty()) sb.append(" | ");
            sb.append(nameFn.apply(type))
                    .append(" [")
                    .append(pos.x())
                    .append(", ")
                    .append(pos.y())
                    .append(", ")
                    .append(pos.z())
                    .append("]");
            if (type == HollowsPatterns.Type.FAIRY_GROTTO
                    && grottoLabel != null
                    && !grottoLabel.isBlank()) {
                sb.append(" (").append(grottoLabel).append(")");
            }
        });
        return sb.toString();
    }

    public static void render(GuiGraphicsExtractor g, boolean preview) {
        if (OrbHudClient.config == null) return;
        var cfg = OrbHudClient.config.hollows;
        if (!cfg.enabled || !cfg.summaryHud) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        if (!preview
                && (mc.player == null
                        || !AdventureLocation.is("crystal_hollows")
                        || mc.gui.screen() instanceof HudEditorScreen)) {
            return;
        }
        var results = HollowsScanner.discovered();
        if (!preview && results.isEmpty()) return;

        UiTheme.apply();
        var layout = InventoryHudRenderer.layout(OrbHudClient.config, g.guiWidth(), g.guiHeight());
        var rect = layout.bounds(HudComponent.HOLLOWS_SUMMARY);
        int x = (int) Math.round(rect.x());
        int y = (int) Math.round(rect.y());
        int w = (int) Math.round(rect.width());
        int h = (int) Math.round(rect.height());

        NativeUi.rounded(g, x, y, w, h, 5, 0xc815171d, false);
        NativeUi.rounded(g, x, y, w, h, 5, UiTheme.BORDER, true);
        g.text(
                mc.font,
                UiText.of("hollows.summary_hud.title"),
                x + 6,
                y + 5,
                UiTheme.ACCENT,
                false);

        int rowY = y + 18;
        int lineH = 11;
        if (preview) {
            g.fill(x + 6, rowY + 2, x + 10, rowY + 6, 0xffff55ff);
            g.text(mc.font, "Fairy Grotto · 42m", x + 14, rowY, UiTheme.TEXT, false);
            rowY += lineH;
            g.fill(x + 6, rowY + 2, x + 10, rowY + 6, 0xff55ffff);
            g.text(mc.font, "Corleone · 88m", x + 14, rowY, UiTheme.TEXT, false);
            return;
        }

        String grottoInfo = HollowsScanner.grottoSummary();
        for (var entry : results.entrySet()) {
            if (rowY + lineH > y + h - 4) break;
            var type = entry.getKey();
            var pos = entry.getValue();
            var style = cfg.targets.get(type.name());
            if (style == null || !style.enabled) continue;
            double dist =
                    mc.player
                            .position()
                            .distanceTo(
                                    new net.minecraft.world.phys.Vec3(
                                            pos.x() + 0.5, pos.y(), pos.z() + 0.5));
            String line =
                    UiText.of(type.key()).getString()
                            + " · "
                            + Math.round(dist)
                            + "m"
                            + (type == HollowsPatterns.Type.FAIRY_GROTTO && !grottoInfo.isEmpty()
                                    ? " (" + grottoInfo + ")"
                                    : "");
            g.fill(x + 6, rowY + 2, x + 10, rowY + 6, style.color | 0xff000000);
            g.text(
                    mc.font,
                    mc.font.plainSubstrByWidth(line, w - 20),
                    x + 14,
                    rowY,
                    UiTheme.TEXT,
                    false);
            rowY += lineH;
        }
    }
}

package dev.sanctuaryorbs.mining;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudEditorScreen;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiTheme;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Draggable HUD progress bar displaying HOTM Pickaxe Ability duration, cooldown, and ready state. */
public final class MiningAbilityHud {
    public static final int DEFAULT_WIDTH = 148;
    public static final int DEFAULT_HEIGHT = 24;
    private static final int COOLDOWN_BAR_COLOR = 0xff8b93a1;
    private static final int COOLDOWN_TEXT_COLOR = 0xffc0c7d4;

    private MiningAbilityHud() {}

    public static void render(GuiGraphicsExtractor g, boolean preview) {
        if (OrbHudClient.config == null) return;
        var cfg = OrbHudClient.config.pickaxeAbility;
        if (!cfg.enabled) return;
        var mc = Minecraft.getInstance();
        if (mc == null) return;
        if (!preview
                && (mc.player == null
                        || mc.level == null
                        || mc.gui.hud.isHidden()
                        || mc.gui.screen() instanceof HudEditorScreen)) {
            return;
        }

        UiTheme.apply();
        int accent = cfg.barColor == 0 ? UiTheme.ACCENT : (cfg.barColor | 0xff000000);

        String name;
        String rightText;
        double progress;
        int rightColor;
        int barColor;
        if (preview) {
            name = "Mining Speed Boost";
            rightText = "Ready!";
            progress = 1.0;
            rightColor = accent;
            barColor = accent;
        } else {
            long now = System.currentTimeMillis();
            var state = PickaxeAbilityFeature.displayState(now);
            if (state == null) return;
            name = state.abilityName();
            progress = state.progress();
            switch (state.mode()) {
                case ACTIVE -> {
                    rightText = String.format(Locale.ROOT, "%.1fs", state.remainingMs() / 1000.0);
                    rightColor = accent;
                    barColor = accent;
                }
                case COOLDOWN -> {
                    rightText = String.format(Locale.ROOT, "%.1fs", state.remainingMs() / 1000.0);
                    rightColor = COOLDOWN_TEXT_COLOR;
                    barColor = COOLDOWN_BAR_COLOR;
                }
                case READY -> {
                    rightText = "Ready!";
                    rightColor = accent;
                    barColor = accent;
                }
                default -> {
                    return;
                }
            }
        }

        var layout = InventoryHudRenderer.layout(OrbHudClient.config, g.guiWidth(), g.guiHeight());
        var rect = layout.bounds(HudComponent.PICKAXE_ABILITY);
        int x = (int) Math.round(rect.x());
        int y = (int) Math.round(rect.y());
        int w = (int) Math.round(rect.width());
        int h = (int) Math.round(rect.height());

        double opacity = Math.clamp(cfg.bgOpacity, 0.0, 1.0);
        int bgAlpha = (int) Math.round(opacity * 255.0);
        if (bgAlpha > 0) {
            NativeUi.rounded(g, x, y, w, h, 4, (bgAlpha << 24) | 0x15171d, false);
        }
        int borderAlpha = (int) Math.round(((UiTheme.BORDER >>> 24) & 0xff) * opacity);
        if (borderAlpha > 0) {
            NativeUi.rounded(
                    g, x, y, w, h, 4, (borderAlpha << 24) | (UiTheme.BORDER & 0x00ffffff), true);
        }

        int timeW = mc.font.width(rightText);
        int maxNameW = Math.max(16, w - timeW - 18);
        g.text(mc.font, mc.font.plainSubstrByWidth(name, maxNameW), x + 6, y + 4, UiTheme.TEXT, false);
        g.text(mc.font, rightText, x + w - timeW - 6, y + 4, rightColor, false);

        int barX = x + 6;
        int barY = y + h - 7;
        int barW = Math.max(4, w - 12);
        int barH = 3;
        g.fill(barX, barY, barX + barW, barY + barH, 0x66000000);
        int fillW = (int) Math.round(barW * Math.clamp(progress, 0.0, 1.0));
        if (fillW > 0) {
            g.fill(barX, barY, barX + fillW, barY + barH, barColor);
        }
    }
}

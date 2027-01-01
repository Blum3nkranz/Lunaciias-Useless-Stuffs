package dev.sanctuaryorbs.slayer;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.slayer.BlazeDaggerHelper.HudMode;
import dev.sanctuaryorbs.slayer.BlazeDaggerHelper.HudSnapshot;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Lightweight centered Blaze Dagger status pill showing current Hellion Shield, hits remaining,
 * predicted next shield, and match/prediction state without touching HudComponent layout slots.
 */
public final class BlazeDaggerHud {
    private BlazeDaggerHud() {}

    public static void render(GuiGraphicsExtractor g) {
        if (OrbHudClient.config == null) return;
        var cfg = OrbHudClient.config.blazeDagger;
        if (!cfg.enabled || !cfg.showHud) return;
        var mc = Minecraft.getInstance();
        if (mc == null
                || mc.player == null
                || mc.level == null
                || mc.gui.hud.isHidden()
                || mc.gui.screen() != null) {
            return;
        }
        HudSnapshot snap = BlazeDaggerHelper.hudSnapshot();
        if (snap == null || snap.currentShield() == null) return;
        if (System.currentTimeMillis() - snap.updatedAtMs() > 600L) return;

        UiTheme.apply();
        boolean zh = UiText.isZh();
        var font = mc.font;

        var line = Component.empty();
        if (snap.hudMode() == HudMode.PREDICT) {
            line.append(Component.literal(zh ? "[预判] " : "[PREDICT] ").withColor(0xffffd859));
        } else if (snap.hudMode() == HudMode.PREP) {
            line.append(Component.literal(zh ? "[备刀] " : "[PREP] ").withColor(0xff7dd3fc));
        } else if (snap.hudMode() == HudMode.RESET) {
            line.append(Component.literal(zh ? "[复位] " : "[RESET] ").withColor(0xff86efac));
        }

        if (snap.hudMode() == HudMode.RESET) {
            line.append(Component.literal("ASHEN").withColor(BlazeDaggerLogic.HellionShield.ASHEN.argbColor()));
            line.append(Component.literal(" + ").withColor(0xff9aa3b2));
            line.append(Component.literal("SPIRIT").withColor(BlazeDaggerLogic.HellionShield.SPIRIT.argbColor()));
        } else {
            line.append(
                    Component.literal(snap.currentShield().displayName().toUpperCase())
                            .withColor(snap.currentShield().argbColor()));
            if (snap.hitsLeft() > 0) {
                int hitColor = snap.hitsLeft() == 1 ? 0xffff5f6d : 0xffe2e8f0;
                line.append(Component.literal(" " + snap.hitsLeft()).withColor(hitColor));
            }
            if (snap.nextShield() != null) {
                line.append(Component.literal(" → ").withColor(0xff7c8598));
                line.append(
                        Component.literal(snap.nextShield().displayName().toUpperCase())
                                .withColor(snap.nextShield().argbColor()));
            }
            line.append(
                    Component.literal(snap.matched() ? " ✓" : " ✗")
                            .withColor(snap.matched() ? 0xff4ade80 : 0xffff6b81));
        }

        int tw = font.width(line);
        int padX = 7;
        int w = tw + padX * 2;
        int h = 15;
        int x = (g.guiWidth() - w) / 2;
        int y = Math.clamp(g.guiHeight() / 2 + cfg.hudOffsetY, 4, g.guiHeight() - h - 4);
        int border =
                snap.hudMode() == HudMode.PREDICT
                        ? 0xffffd859
                        : (snap.matched() ? 0x884ade80 : UiTheme.BORDER);
        NativeUi.rounded(g, x, y, w, h, 4, 0xb810131a, false);
        NativeUi.rounded(g, x, y, w, h, 4, border, true);
        g.text(font, line, x + padX, y + 4, 0xffffffff, true);
    }
}

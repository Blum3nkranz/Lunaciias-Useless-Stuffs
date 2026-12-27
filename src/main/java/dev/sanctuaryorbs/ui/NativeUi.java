package dev.sanctuaryorbs.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

/**
 * Native atlas geometry with the original dropdown's matte appearance and independent window
 * layers.
 */
public final class NativeUi {
    private static final Identifier[] FILLS = new Identifier[11], BORDERS = new Identifier[11];

    static {
        for (int r = 1; r <= 10; r++) {
            FILLS[r] = Identifier.fromNamespaceAndPath("sanctuary_orbs", "glass/fill_" + r);
            BORDERS[r] = Identifier.fromNamespaceAndPath("sanctuary_orbs", "glass/border_" + r);
        }
    }

    private NativeUi() {}

    public static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    public static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return w > 0 && h > 0 && mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public static void playClick() {
        var mc = Minecraft.getInstance();
        if (mc != null && mc.getSoundManager() != null) {
            mc.getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    public static void pillButton(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            String label,
            int fill,
            int border,
            int textColor) {
        rounded(g, x, y, w, h, 3, fill, false);
        if ((border >>> 24) != 0) rounded(g, x, y, w, h, 3, border, true);
        g.centeredText(font, label, x + w / 2, y + (h - 8) / 2, textColor);
    }

    public static void rounded(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            int h,
            float radius,
            int color,
            boolean border) {
        if (w <= 0 || h <= 0) return;
        int r = Math.clamp(Math.round(Math.min(radius, Math.min(w, h) / 2f - 1)), 0, 10);
        if (r > 0) {
            g.blitSprite(
                    RenderPipelines.GUI_TEXTURED, (border ? BORDERS : FILLS)[r], x, y, w, h, color);
            return;
        }
        if (!border) g.fill(x, y, x + w, y + h, color);
        else border(g, x, y, w, h, color);
    }

    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
        panel(g, x, y, w, h, focused, 1, true);
    }

    private static int alpha(int color, double opacity) {
        return ((int) Math.round((color >>> 24) * opacity) << 24) | (color & 0xffffff);
    }

    public static void panel(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            int h,
            boolean focused,
            double opacity,
            boolean separator) {
        float radius = UiTheme.rounding;
        rounded(g, x, y, w, h, radius, alpha(UiTheme.BG, opacity), false);
        rounded(
                g,
                x,
                y,
                w,
                h,
                radius,
                alpha(
                        focused
                                ? UiTheme.mix(UiTheme.BORDER, UiTheme.ACCENT, .22f)
                                : UiTheme.BORDER,
                        opacity),
                true);
        if (separator) {
            int inset = Math.max(3, Math.round(radius));
            rounded(
                    g,
                    x + inset,
                    y + 1,
                    w - 2 * inset,
                    2,
                    1,
                    alpha(UiTheme.ACCENT, opacity),
                    false);
        }
    }

    public static void scrollbar(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int height,
            int thumbY,
            int thumbHeight,
            boolean hovered) {
        rounded(g, x + 1, y, 4, height, 2, 0x483f556c, false);
        rounded(
                g,
                x,
                thumbY,
                6,
                thumbHeight,
                3,
                UiTheme.mix(UiTheme.ACCENT, UiTheme.TEXT, hovered ? .4f : .05f),
                false);
    }
}

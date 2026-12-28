package dev.sanctuaryorbs.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.hud.numeric.NumericRenderer;
import dev.sanctuaryorbs.hud.numeric.NumericLayout;
import dev.sanctuaryorbs.ui.FontSizing;

public final class OrbRenderer {
    private static HudPainter.Fills previous;
    private static long last;
    private static HudOptions lastOptions;
    private static final HudTexture TEXTURE = new HudTexture();
    private static final FrameText FRAME_TEXT = new FrameText();

    private static final class FrameText implements HudPainter.Text {
        GuiGraphicsExtractor g;
        Font font;

        @Override
        public void draw(String str, double x, double y, double scale, double maxWidth, int color) {
            text(g, font, str, x, y, scale, maxWidth, color);
        }

        @Override
        public double width(String str) {
            return font.width(str);
        }

        @Override
        public double height() {
            return 9 * FontSizing.scale('0');
        }

        @Override
        public double centerOffset() {
            return FontSizing.baseline() - 2.5 * FontSizing.scale('0');
        }
    }

    public static void reset() {
        last = 0;
        previous = null;
        lastOptions = null;
        NumericRenderer.invalidate();
        TEXTURE.close();
    }

    public static void render(GuiGraphicsExtractor g, boolean demo) {
        var mc = Minecraft.getInstance();
        var cfg = OrbHudClient.config;
        var state = OrbHudClient.STATE;
        long nowMs = System.currentTimeMillis();
        boolean hasHealth = demo || state.hasFreshHealth(nowMs);
        boolean hasMana = demo || state.hasFreshMana(nowMs);
        boolean numeric = cfg.numericHud.enabled;
        if (numeric && demo) {
            NumericRenderer.render(g, cfg.numericHud, NumericLayout.demo(4680));
            return;
        }
        if (!numeric && !demo && !hasHealth && !hasMana && !cfg.experienceBar) return;
        ResourceMath.Health health =
                demo
                        ? new ResourceMath.Health(new ActionBarParser.Resource(5647, 5647), 1200)
                        : (!hasHealth
                                ? null
                                : (state.resolvedHealth != null
                                        ? state.resolvedHealth
                                        : ResourceMath.health(
                                                state.health,
                                                mc.player.getHealth(),
                                                mc.player.getMaxHealth())));
        var life = health == null ? null : health.life();
        double shield = health == null ? 0 : health.shield();
        var mana = demo ? new ActionBarParser.Resource(781, 781) : (hasMana ? state.mana : null);
        var d =
                new HudPainter.Data(
                        life,
                        shield,
                        mana,
                        demo ? 600 : (hasMana ? state.overflow : 0),
                        demo ? new ActionBarParser.Resource(124, 124) : state.freshVitality(nowMs),
                        demo ? 1047 : numeric ? state.freshDefense(nowMs) : state.defense,
                        demo ? 398 : mc.player.experienceLevel,
                        demo ? .67 : mc.player.experienceProgress);
        if (numeric) {
            NumericRenderer.render(g, cfg.numericHud, d);
            return;
        }
        var layoutOptions = HudOptions.of(cfg);
        var options =
                (layoutOptions.life() == (layoutOptions.life() && hasHealth)
                                && layoutOptions.mana() == (layoutOptions.mana() && hasMana))
                        ? layoutOptions
                        : new HudOptions(
                                layoutOptions.life() && hasHealth,
                                layoutOptions.mana() && hasMana,
                                layoutOptions.overflow(),
                                layoutOptions.vitality(),
                                layoutOptions.experience(),
                                layoutOptions.experienceColor(),
                                layoutOptions.colors(),
                                layoutOptions.frame(),
                                layoutOptions.layout());
        var target = HudPainter.Fills.of(d, options);
        long now = System.nanoTime();
        double dt = last == 0 ? 1 : Math.clamp((now - last) / 1e9, 0, 1);
        last = now;
        double k = cfg.animate ? 1 - Math.exp(-dt * 12) : 1;
        if (previous == null || !options.equals(lastOptions)) previous = target;
        lastOptions = options;
        var f =
                new HudPainter.Fills(
                        lerp(previous.life(), target.life(), k),
                        lerp(previous.lifeTotal(), target.lifeTotal(), k),
                        lerp(previous.mana(), target.mana(), k),
                        lerp(previous.manaTotal(), target.manaTotal(), k),
                        lerp(previous.vitality(), target.vitality(), k));
        previous = f;
        var layout = InventoryHudRenderer.layout(cfg, g.guiWidth(), g.guiHeight());
        TEXTURE.render(
                g,
                now,
                cfg.showNumbers,
                cfg.animate,
                d.xp(),
                f,
                cfg.style,
                options,
                layout,
                cfg.orbOpacity);
        FRAME_TEXT.g = g;
        FRAME_TEXT.font = mc.font;
        try {
            HudPainter.paintText(FRAME_TEXT, cfg.showNumbers, d, options, cfg.hudText, layout);
        } finally {
            FRAME_TEXT.g = null;
            FRAME_TEXT.font = null;
        }
    }

    private static double lerp(double a, double b, double k) {
        return a + (b - a) * k;
    }

    private static void text(
            GuiGraphicsExtractor g,
            Font font,
            String str,
            double x,
            double y,
            double size,
            double maxWidth,
            int color) {
        int width = font.width(str);
        float scale = (float) Math.min(size, maxWidth / Math.max(1, width));
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y);
        g.pose().scale(scale);
        g.text(font, str, -width / 2, 0, color, true);
        g.pose().popMatrix();
    }
}

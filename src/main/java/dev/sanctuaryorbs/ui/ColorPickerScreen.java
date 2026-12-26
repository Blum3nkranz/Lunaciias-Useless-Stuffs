package dev.sanctuaryorbs.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.system.MemoryUtil;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.hud.HudRaster;

/** HSV palette with a cached SV texture, presets, hex input and apply/cancel semantics. */
public final class ColorPickerScreen extends Screen {
    private static final Identifier TEXTURE = OrbHudClient.id("dynamic/color_palette");
    private final Screen parent;
    private final int originalColor;
    private final java.util.function.IntConsumer accept;
    private double hue, saturation, value;
    private int x, y, w, h;
    private EditBox hex;
    private UiTheme.FlatButton apply;
    private boolean syncing, dirty = true;
    private DynamicTexture texture;
    private final int[] pixels = new int[128 * 128];

    public ColorPickerScreen(Screen parent, EspConfig.Rule rule) {
        this(
                parent,
                rule.argb(),
                color -> {
                    rule.color = EspConfig.color(color);
                    CustomEsp.invalidate();
                });
    }

    public ColorPickerScreen(
            Screen parent, int originalColor, java.util.function.IntConsumer accept) {
        super(UiText.of("ui.palette"));
        this.parent = parent;
        this.originalColor = originalColor;
        this.accept = accept;
        setColor(originalColor);
    }

    @Override
    protected void init() {
        w = Math.min(340, width - 20);
        h = Math.min(296, height - 20);
        x = (width - w) / 2;
        y = (height - h) / 2;
        int fieldHeight = h - 137;
        addRenderableWidget(new Picker(x + 16, y + 32, w - 68, fieldHeight, false));
        addRenderableWidget(new Picker(x + w - 38, y + 32, 22, fieldHeight, true));
        int[] colors = {
            0xffff5555,
            0xffffa65a,
            0xffffff55,
            0xff55ff88,
            0xff55ffff,
            0xff5588ff,
            0xffbd88ff,
            0xffff88bb,
            0xffffffff,
            0xff000000
        };
        int cell = (w - 32) / colors.length;
        for (int i = 0; i < colors.length; i++) {
            final int color = colors[i];
            var button =
                    new UiTheme.FlatButton(
                            net.minecraft.network.chat.Component.empty(), () -> setColor(color));
            button.swatch = color;
            button.setRectangle(cell - 2, 22, x + 16 + i * cell, y + h - 97);
            addRenderableWidget(button);
        }
        hex =
                new UiTheme.RoundedEditBox(
                        font, x + 16, y + h - 65, w - 112, 20, UiText.of("esp.color"));
        hex.setMaxLength(7);
        hex.setValue(EspConfig.color(current()));
        hex.setResponder(s -> {
            if (syncing) return;
            boolean valid = EspConfig.validColor(s);
            hex.setTextColor(valid ? UiTheme.TEXT : 0xffff8888);
            if (apply != null) apply.active = valid;
            if (valid) {
                double[] hsv = ColorMath.hsv(EspConfig.parseColor(s));
                hue = hsv[0];
                saturation = hsv[1];
                value = hsv[2];
                dirty = true;
            }
        });
        addRenderableWidget(hex);
        apply =
                new UiTheme.FlatButton(
                        UiText.of("ui.apply"),
                        () -> {
                            accept.accept(current());
                            OrbHudClient.config.save();
                            onClose();
                        });
        apply.setRectangle((w - 36) / 2, 22, x + 16, y + h - 31);
        addRenderableWidget(apply);
        var cancel = new UiTheme.FlatButton(UiText.of("ui.cancel"), this::onClose);
        cancel.setRectangle((w - 36) / 2, 22, x + 20 + (w - 36) / 2, y + h - 31);
        addRenderableWidget(cancel);
    }

    private int current() {
        return ColorMath.rgb(hue, saturation, value);
    }

    private void setColor(int rgb) {
        double[] hsv = ColorMath.hsv(rgb);
        hue = hsv[0];
        saturation = hsv[1];
        value = hsv[2];
        dirty = true;
        syncHex();
    }

    private void syncHex() {
        if (hex == null) return;
        syncing = true;
        hex.setValue(EspConfig.color(current()));
        hex.setTextColor(UiTheme.TEXT);
        syncing = false;
        if (apply != null) apply.active = true;
    }

    private void texture() {
        if (texture == null) {
            texture = new DynamicTexture("LUS color palette", 128, 128, true);
            minecraft.getTextureManager().register(TEXTURE, texture);
            dirty = true;
        }
        if (dirty) {
            for (int yy = 0; yy < 128; yy++)
                for (int xx = 0; xx < 128; xx++)
                    pixels[yy * 128 + xx] =
                            HudRaster.swapRedBlue(ColorMath.rgb(hue, xx / 127d, 1 - yy / 127d));
            MemoryUtil.memIntBuffer(texture.getPixels().getPointer(), pixels.length).put(pixels);
            texture.upload();
            dirty = false;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        NvgUi.begin(g);
        try {
            NvgUi.rounded(g, 0, 0, width, height, 0, 0xe0080a0f);
            NvgUi.rect(g, x, y, x + w, y + h, UiTheme.BG);
            UiTheme.border(g, x, y, w, h, UiTheme.BORDER);
            g.text(font, title, x + 16, y + 13, UiTheme.TEXT, false);
            NvgUi.rect(g, x + w - 84, y + h - 65, x + w - 52, y + h - 45, originalColor);
            NvgUi.rect(g, x + w - 48, y + h - 65, x + w - 16, y + h - 45, current());
            for (var child : children())
                if (child instanceof net.minecraft.client.gui.components.Renderable r)
                    r.extractRenderState(g, mx, my, delta);
        } finally {
            NvgUi.end();
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        if (texture != null) {
            minecraft.getTextureManager().release(TEXTURE);
            texture = null;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private final class Picker extends AbstractWidget {
        private final boolean hueBar;

        Picker(int x, int y, int w, int h, boolean hueBar) {
            super(x, y, w, h, UiText.of(hueBar ? "ui.hue" : "ui.saturation"));
            this.hueBar = hueBar;
        }

        @Override
        protected void extractWidgetRenderState(
                GuiGraphicsExtractor g, int mx, int my, float delta) {
            if (hueBar) {
                if (NvgUi.active()) NvgUi.hue(g, getX(), getY(), getWidth(), getHeight());
                else
                    for (int i = 0; i < getHeight(); i++)
                        NvgUi.rect(
                                g,
                                getX(),
                                getY() + i,
                                getRight(),
                                getY() + i + 1,
                                ColorMath.rgb(i / (double) Math.max(1, getHeight() - 1), 1, 1));
                int yy = getY() + (int) (hue * (getHeight() - 1));
                NvgUi.rect(g, getX() - 2, yy - 1, getRight() + 2, yy + 2, 0xffffffff);
            } else {
                if (NvgUi.active()) NvgUi.palette(g, getX(), getY(), getWidth(), getHeight(), hue);
                else {
                    texture();
                    g.blit(
                            RenderPipelines.GUI_TEXTURED,
                            TEXTURE,
                            getX(),
                            getY(),
                            0,
                            0,
                            getWidth(),
                            getHeight(),
                            128,
                            128,
                            128,
                            128);
                }
                int xx = getX() + (int) (saturation * (getWidth() - 1)),
                        yy = getY() + (int) ((1 - value) * (getHeight() - 1));
                UiTheme.border(g, xx - 3, yy - 3, 7, 7, 0xff000000);
                UiTheme.border(g, xx - 2, yy - 2, 5, 5, 0xffffffff);
            }
            if (isFocused())
                UiTheme.border(
                        g, getX() - 1, getY() - 1, getWidth() + 2, getHeight() + 2, UiTheme.ACCENT);
        }

        private void pick(double mx, double my) {
            if (hueBar) {
                hue = Math.clamp((my - getY()) / Math.max(1, getHeight() - 1), 0, .999999);
                dirty = true;
            } else {
                saturation = Math.clamp((mx - getX()) / Math.max(1, getWidth() - 1), 0, 1);
                value = 1 - Math.clamp((my - getY()) / Math.max(1, getHeight() - 1), 0, 1);
            }
            syncHex();
        }

        @Override
        public void onClick(MouseButtonEvent e, boolean dbl) {
            pick(e.x(), e.y());
        }

        @Override
        protected void onDrag(MouseButtonEvent e, double dx, double dy) {
            pick(e.x(), e.y());
        }

        @Override
        public boolean keyPressed(KeyEvent e) {
            if (!isFocused()) return false;
            double step = e.hasShiftDown() ? .1 : .01;
            if (e.key() != InputConstants.KEY_LEFT
                    && e.key() != InputConstants.KEY_RIGHT
                    && e.key() != InputConstants.KEY_UP
                    && e.key() != InputConstants.KEY_DOWN) return false;
            if (hueBar) {
                hue =
                        (hue
                                        + ((e.key() == InputConstants.KEY_UP
                                                        || e.key() == InputConstants.KEY_LEFT)
                                                ? -step
                                                : step)
                                        + 1)
                                % 1;
                dirty = true;
            } else if (e.key() == InputConstants.KEY_LEFT || e.key() == InputConstants.KEY_RIGHT)
                saturation =
                        Math.clamp(
                                saturation + (e.key() == InputConstants.KEY_LEFT ? -step : step),
                                0,
                                1);
            else
                value = Math.clamp(value + (e.key() == InputConstants.KEY_UP ? step : -step), 0, 1);
            syncHex();
            return true;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}

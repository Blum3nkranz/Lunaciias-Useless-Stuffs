package dev.sanctuaryorbs.hud.numeric;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.hud.OrbRenderer;
import dev.sanctuaryorbs.hud.numeric.NumericConfig.*;
import dev.sanctuaryorbs.hud.numeric.NumericLayout.Box;
import dev.sanctuaryorbs.ui.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * Both views edit a private draft until Save. Positions are relative to each box's available
 * travel.
 */
public final class NumericScreen extends Screen {
    private final Screen parent;
    private NumericConfig draft;
    private int selected, x, y, w, row, right, rw, buttonH, health = 4680;
    private boolean positioning, bottom, appearance;
    private int lastOpacity = 85;
    private List<Box> boxes = List.of();
    private Box dragging;
    private int moving = -1, over = -1;
    private double pressX, pressY, startX, startY;
    private UiTheme.FlatButton save, place, appearanceBtn;
    private UiTheme.RoundedEditBox warn, low;

    public NumericScreen(Screen parent) {
        super(UiText.of("num.title"));
        this.parent = parent;
        draft = copy(OrbHudClient.config.numericHud);
        draft.normalize();
    }

    private static final Gson GSON = new Gson();

    private static NumericConfig copy(NumericConfig config) {
        return GSON.fromJson(GSON.toJsonTree(config), NumericConfig.class);
    }

    private static String tr(String key, Object... args) {
        return UiText.of("num." + key, args).getString();
    }

    private static String name(Enum<?> v) {
        return tr(v.name().toLowerCase(Locale.ROOT));
    }

    private int top(int i) {
        return y + i * row;
    }

    private int line(int i) {
        return top(i) + (buttonH - 8) / 2;
    }

    private UiTheme.FlatButton button(String label, int left, int top, int width, Runnable action) {
        var b = new UiTheme.FlatButton(Component.literal(label), action);
        b.setRectangle(width, buttonH, left, top);
        if (font.width(label) > width - 10) b.setTooltip(Tooltip.create(Component.literal(label)));
        return addRenderableWidget(b);
    }

    private void refresh() {
        setFocused(null);
        rebuildWidgets();
    }

    private void sample() {
        health =
                switch (health) {
                    case 4680 -> 2400;
                    case 2400 -> 1080;
                    case 1080 -> 6000;
                    default -> 4680;
                };
        refresh();
    }

    @Override
    protected void init() {
        UiTheme.apply();
        dragging = null;
        moving = over = -1;
        warn = low = null;
        row = Math.clamp((height - 16) / 12, 18, 26);
        buttonH = row - 3;
        w = Math.min(496, width - 30);
        x = (width - w) / 2;
        y = (height - row * 12) / 2;
        right = x + w * 44 / 100 + 6;
        rw = x + w - right;
        if (positioning) {
            placement();
            return;
        }
        if (appearance) {
            appearanceControls();
            return;
        }
        int panelStart = x + font.width(getTitle()) + 5;
        appearanceBtn =
                button(
                        tr("appearance"),
                        panelStart,
                        top(0),
                        right - panelStart - 4,
                        () -> {
                            appearance = true;
                            refresh();
                        });
        int half = rw / 2;
        button(tr("sample", Math.round(health / 60f)), right, top(0), half - 2, this::sample);
        place =
                button(
                        tr("place"),
                        right + half + 1,
                        top(0),
                        rw - half - 1,
                        () -> {
                            positioning = true;
                            refresh();
                        });
        for (Layout l : Layout.values()) {
            button(
                                    name(l),
                                    x + l.ordinal() * w / 4,
                                    top(1),
                                    w / 4 - 2,
                                    () -> {
                                        draft.layout = l;
                                        refresh();
                                    })
                            .selected =
                    draft.layout == l;
        }
        for (int i = 0; i < draft.entries.size(); i++) entryRow(i);
        var e = draft.entries.get(selected);
        button(
                                name(e.format),
                                right + rw / 3,
                                top(2),
                                rw - rw / 3,
                                () -> {
                                    e.format =
                                            e.stat.formats.get(
                                                    (e.stat.formats.indexOf(e.format) + 1)
                                                            % e.stat.formats.size());
                                    refresh();
                                })
                        .active =
                e.stat.formats.size() > 1;
        var adaptive =
                button(
                        tr(e.stat.percent ? "adaptive" : "absolute"),
                        right,
                        top(3),
                        rw,
                        () -> {
                            e.adaptive = !e.adaptive;
                            refresh();
                        });
        adaptive.selected = e.adaptive;
        color(4, "normal", e.normal, c -> e.normal = c, true);
        color(5, "warning", e.warning, c -> e.warning = c, e.adaptive);
        color(6, "danger", e.danger, c -> e.danger = c, e.adaptive);
        if (e.adaptive) {
            warn = threshold(5, e.warn);
            low = threshold(6, e.low);
        }
        amount(7, draft.zoom, 60, 160, 5, n -> draft.zoom = n);
        amount(8, draft.opacity, 0, 100, 5, n -> draft.opacity = n);
        int unit = rw / 3;
        button(
                                tr("icons"),
                                right,
                                top(9),
                                unit - 2,
                                () -> {
                                    draft.icons = !draft.icons;
                                    refresh();
                                })
                        .selected =
                draft.icons;
        button(
                                tr("labels"),
                                right + unit,
                                top(9),
                                unit - 2,
                                () -> {
                                    draft.labels = !draft.labels;
                                    refresh();
                                })
                        .selected =
                draft.labels;
        button(
                                tr("bars"),
                                right + 2 * unit,
                                top(9),
                                rw - 2 * unit,
                                () -> {
                                    draft.bars = !draft.bars;
                                    refresh();
                                })
                        .selected =
                draft.bars;
        button(
                tr("default"),
                x,
                top(11),
                w / 4 - 2,
                () -> {
                    draft = new NumericConfig();
                    selected = 0;
                    refresh();
                });
        button(UiText.of("ui.cancel").getString(), x + w / 4, top(11), w / 4 - 2, this::onClose);
        save =
                button(
                        tr("save"),
                        x + w / 2,
                        top(11),
                        w - w / 2,
                        () -> {
                            if (!valid()) return;
                            draft.enabled = true;
                            OrbHudClient.config.numericHud = draft;
                            OrbRenderer.reset();
                            OrbHudClient.config.save();
                            minecraft.gui.setScreen(parent);
                        });
        save.selected = true;
        validateFields();
    }

    private void entryRow(int i) {
        var e = draft.entries.get(i);
        int t = top(i + 2), b = buttonH + 1;
        int tools = right - 12 - 2 * b;
        button(
                                e.visible ? "✓" : "–",
                                x + 10,
                                t,
                                b - 1,
                                () -> {
                                    e.visible = !e.visible;
                                    refresh();
                                })
                        .selected =
                e.visible;
        var pick =
                button(
                        name(e.stat),
                        x + 10 + b,
                        t,
                        tools - x - b - 12,
                        () -> {
                            selected = i;
                            refresh();
                        });
        pick.selected = i == selected;
        button("↑", tools, t, b - 1, () -> move(i, i - 1)).active = i > 0;
        button("↓", tools + b, t, b - 1, () -> move(i, i + 1)).active = i < 7;
    }

    private void move(int from, int to) {
        draft.move(from, to);
        selected = to;
        refresh();
    }

    private void amount(int i, int n, int min, int max, int step, IntConsumer update) {
        int b = buttonH + 4;
        button(
                                "−",
                                right + rw - 2 * b,
                                top(i),
                                b - 2,
                                () -> {
                                    update.accept(Math.max(min, n - step));
                                    refresh();
                                })
                        .active =
                n > min;
        button(
                                "+",
                                right + rw - b,
                                top(i),
                                b,
                                () -> {
                                    update.accept(Math.min(max, n + step));
                                    refresh();
                                })
                        .active =
                n < max;
    }

    private void color(int i, String key, int color, IntConsumer setter, boolean active) {
        var b =
                button(
                        tr(key),
                        right,
                        top(i),
                        i == 4 ? rw : rw / 2 - 1,
                        () -> minecraft.gui.setScreen(new ColorPickerScreen(this, color, setter)));
        b.swatch = color;
        b.active = active;
    }

    private UiTheme.RoundedEditBox threshold(int i, int value) {
        var f =
                new UiTheme.RoundedEditBox(
                        font,
                        right + rw / 2 + 12,
                        top(i),
                        rw - rw / 2 - 24,
                        buttonH,
                        Component.literal(tr("limits")));
        f.setMaxLength(8);
        f.setValue(Integer.toString(value));
        f.setResponder(v -> validateFields());
        return addRenderableWidget(f);
    }

    private boolean valid() {
        if (warn == null || low == null) return true;
        if (!warn.getValue().matches("[0-9]{1,8}") || !low.getValue().matches("[0-9]{1,8}"))
            return false;
        int a = Integer.parseInt(warn.getValue()), b = Integer.parseInt(low.getValue());
        return b < a && a <= draft.entries.get(selected).stat.ceiling();
    }

    private void validateFields() {
        boolean ok = valid();
        if (warn != null && low != null) {
            warn.setTextColor(ok ? UiTheme.TEXT : 0xffff6666);
            low.setTextColor(ok ? UiTheme.TEXT : 0xffff6666);
            if (ok) {
                var e = draft.entries.get(selected);
                e.warn = Integer.parseInt(warn.getValue());
                e.low = Integer.parseInt(low.getValue());
            }
        }
        save.active = ok;
        place.active = ok;
        if (appearanceBtn != null) appearanceBtn.active = ok;
    }

    private void appearanceControls() {
        var e = draft.entries.get(selected);
        // Sample the chosen item next to one other visible item to make spacing visible.
        var sample = copy(draft);
        var chosen = sample.entries.remove(selected);
        sample.entries.removeIf(item -> !item.visible);
        sample.entries.addFirst(chosen);
        sample.entries = sample.entries.subList(0, Math.min(2, sample.entries.size()));
        sample.layout = Layout.ROW;
        sample.x = sample.y = .5;
        boxes =
                NumericLayout.arrange(
                        sample, NumericLayout.demo(health), w, 3 * row - 3, font::width);
        button(
                tr("sample", Math.round(health / 60f)),
                right + rw / 2,
                top(0),
                rw - rw / 2,
                this::sample);
        button(
                                tr(draft.opacity == 0 ? "restore" : "transparent"),
                                right,
                                top(4),
                                rw - 2 * (buttonH + 4) - 4,
                                () -> {
                                    if (draft.opacity == 0) draft.opacity = lastOpacity;
                                    else {
                                        lastOpacity = draft.opacity;
                                        draft.opacity = 0;
                                    }
                                    refresh();
                                })
                        .selected =
                draft.opacity == 0;
        amount(4, draft.opacity, 0, 100, 5, v -> draft.opacity = v);
        amount(5, draft.padX, 0, 32, 1, v -> draft.padX = v);
        amount(6, draft.padY, 0, 16, 1, v -> draft.padY = v);
        amount(7, draft.gap, 0, 20, 1, v -> draft.gap = v);
        int half = rw / 2;
        button(
                                tr("icons"),
                                right,
                                top(8),
                                half - 2,
                                () -> {
                                    draft.icons = !draft.icons;
                                    refresh();
                                })
                        .selected =
                draft.icons;
        button(
                                tr("bars"),
                                right + half,
                                top(8),
                                rw - half,
                                () -> {
                                    draft.bars = !draft.bars;
                                    refresh();
                                })
                        .selected =
                draft.bars;
        var icon =
                button(
                        tr("icons"),
                        right,
                        top(9),
                        half - 2,
                        () -> {
                            e.icon = !e.icon;
                            refresh();
                        });
        icon.active = draft.icons;
        icon.selected = draft.showIcon(e);
        var bar =
                button(
                        tr("bars"),
                        right + half,
                        top(9),
                        rw - half,
                        () -> {
                            e.bar = !e.bar;
                            refresh();
                        });
        bar.active = draft.bars && e.stat.percent;
        bar.selected = draft.showBar(e);
        button(
                tr("frameReset"),
                x,
                top(11),
                w / 2 - 2,
                () -> {
                    draft.padX = 5;
                    draft.padY = 4;
                    draft.gap = 2;
                    refresh();
                });
        button(tr("back"), x + w / 2, top(11), w - w / 2, this::onClose).selected = true;
    }

    private void drawAppearance(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0xc0080a0f);
        NativeUi.panel(g, x - 9, y - 6, w + 18, 12 * row + 9, false, 1, false);
        g.text(font, tr("frameTitle"), x, line(0), UiTheme.TEXT, false);
        var e = draft.entries.get(selected);
        int areaH = 3 * row - 3;
        g.fill(x, top(1), x + w, top(1) + areaH, 0xff445465);
        if (e.visible) {
            g.pose().pushMatrix();
            g.pose().translate((float) x, (float) top(1));
            NumericRenderer.draw(g, draft, boxes);
            g.pose().popMatrix();
        } else g.text(font, tr("hidden"), x + 8, line(2), UiTheme.TEXT, false);
        String[] labels = {
            tr("opacity") + "  " + draft.opacity + "%",
            tr("padX") + "  " + draft.padX,
            tr("padY") + "  " + draft.padY,
            tr("gap") + "  " + draft.gap,
            tr("global"),
            name(e.stat)
        };
        for (int i = 0; i < labels.length; i++)
            g.text(font, labels[i], x, line(i + 4), i == 5 ? UiTheme.ACCENT : UiTheme.TEXT, false);
        g.text(font, tr(e.stat.percent ? "localHint" : "noBar"), x, line(10), UiTheme.MUTED, false);
    }

    private void placement() {
        int t = bottom ? height - row - 4 : 5;
        int cell = w / 4;
        button(
                tr("back"),
                x,
                t,
                cell - 2,
                () -> {
                    positioning = false;
                    refresh();
                });
        button(
                tr("reset"),
                x + cell,
                t,
                cell - 2,
                () -> {
                    draft.resetPosition();
                    refresh();
                });
        button(tr("sample", Math.round(health / 60f)), x + cell * 2, t, cell - 2, this::sample);
        button(
                tr("toolbar"),
                x + cell * 3,
                t,
                cell - 2,
                () -> {
                    bottom = !bottom;
                    refresh();
                });
    }

    private void preview(GuiGraphicsExtractor g, int mx, int my) {
        g.fill(0, 0, width, height, 0x5610151d);
        InventoryHudRenderer.render(g, true);
        boxes =
                NumericLayout.arrange(
                        draft, NumericLayout.demo(health), width, height, font::width);
        NumericRenderer.draw(g, draft, boxes);
        for (var b : boxes)
            if (dragging != null
                    ? (draft.layout != Layout.FREE || b.entry() == dragging.entry())
                    : b.contains(mx, my)) {
                int left = (int) b.x(), t = (int) b.y();
                NativeUi.rounded(
                        g,
                        left - 1,
                        t - 1,
                        (int) Math.ceil(b.width() * b.scale()) + 2,
                        (int) Math.ceil(b.height() * b.scale()) + 2,
                        0,
                        UiTheme.ACCENT,
                        true);
            }
        String hint =
                tr(
                        boxes.isEmpty()
                                ? "empty"
                                : draft.layout == Layout.FREE ? "freeHint" : "groupHint");
        g.text(
                font,
                hint,
                Math.max(2, (width - font.width(hint)) / 2),
                bottom ? height - row - 17 : row + 8,
                UiTheme.TEXT,
                true);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        UiTheme.apply();
        if (appearance) drawAppearance(g);
        else if (positioning) preview(g, mx, my);
        else {
            g.fill(0, 0, width, height, 0xc0080a0f);
            NativeUi.panel(g, x - 9, y - 6, w + 18, 12 * row + 9, false, 1, false);
            g.text(font, getTitle(), x, line(0), UiTheme.TEXT, false);
            for (int i = 0; i < 8; i++) {
                int t = line(2 + i);
                int color = i == moving ? UiTheme.ACCENT : UiTheme.MUTED;
                for (int j = 0; j < 3; j++) g.fill(x + 1, t + 3 * j, x + 7, t + 1 + 3 * j, color);
                if (i == over) g.fill(x, top(i + 2) - 2, right - 12, top(i + 2), UiTheme.ACCENT);
            }
            g.text(font, tr("format"), right, line(2), UiTheme.TEXT, false);
            var e = draft.entries.get(selected);
            if (e.adaptive)
                for (int i = 5; i <= 6; i++) {
                    g.text(font, "≤", right + rw / 2 + 2, line(i), UiTheme.MUTED, false);
                    if (e.stat.percent)
                        g.text(font, "%", right + rw - 8, line(i), UiTheme.MUTED, false);
                }
            g.text(font, tr("zoom") + "  " + draft.zoom + "%", right, line(7), UiTheme.TEXT, false);
            g.text(
                    font,
                    tr("opacity") + "  " + draft.opacity + "%",
                    right,
                    line(8),
                    UiTheme.TEXT,
                    false);
            var reading = NumericLayout.read(e, NumericLayout.demo(health));
            String sample = name(e.stat) + "   " + reading.text();
            if (!valid())
                g.text(
                        font,
                        font.plainSubstrByWidth(tr("limits"), w),
                        x,
                        line(10),
                        0xffff8888,
                        false);
            else {
                g.text(font, sample, x, line(10), e.tint(reading.band()), true);
                String tip = tr("hint");
                if (font.width(tip) < rw) g.text(font, tip, right, line(10), UiTheme.MUTED, false);
            }
        }
        super.extractRenderState(g, mx, my, dt);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (super.mouseClicked(e, twice)) return true;
        if (appearance || e.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (!positioning) {
            if (e.x() >= x && e.x() < x + 10 && e.y() >= top(2) && e.y() < top(10)) {
                moving = over = (int) ((e.y() - top(2)) / row);
                return true;
            }
            return false;
        }
        for (var b : boxes.reversed())
            if (b.contains(e.x(), e.y())) {
                dragging = b;
                pressX = e.x();
                pressY = e.y();
                boolean free = draft.layout == Layout.FREE;
                startX = free ? b.entry().x : draft.x;
                startY = free ? b.entry().y : draft.y;
                return true;
            }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (moving >= 0) {
            over = Math.clamp((int) ((e.y() - top(2)) / row), 0, 7);
            return true;
        }
        if (dragging == null) return super.mouseDragged(e, dx, dy);
        dragging.drag(draft, startX, startY, e.x() - pressX, e.y() - pressY);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (moving >= 0) {
            move(moving, over);
            return true;
        }
        if (dragging != null) {
            selected = draft.entries.indexOf(dragging.entry());
            dragging = null;
            return true;
        }
        return super.mouseReleased(e);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (positioning || appearance) {
            appearance = false;
            positioning = false;
            refresh();
        } else minecraft.gui.setScreen(parent);
    }
}

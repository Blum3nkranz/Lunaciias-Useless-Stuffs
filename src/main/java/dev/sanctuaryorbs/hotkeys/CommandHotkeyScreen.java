package dev.sanctuaryorbs.hotkeys;

import com.mojang.blaze3d.platform.InputConstants;

import dev.sanctuaryorbs.hotkeys.CommandBindings.Binding;
import dev.sanctuaryorbs.hotkeys.CommandBindings.Chord;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** All edits stay in a local draft until Save. No command preview is ever executed. */
public final class CommandHotkeyScreen extends Screen {
    private final Screen parent;
    private final List<Binding> rows = new ArrayList<>(CommandHotkeys.current().rows());
    private boolean enabled = CommandHotkeys.current().enabled();
    private int x, y, w, h, bh, step, first, capacity, page, commandX, scopeX, deleteX;
    private int capture = -1, deleting = -1;
    private String error = "", warning = "";
    private String scope;

    public CommandHotkeyScreen(Screen parent) {
        super(UiText.of("hotkeys.title"));
        this.parent = parent;
    }

    private static String tr(String id, Object... args) {
        return UiText.of("hotkeys." + id, args).getString();
    }

    private UiTheme.FlatButton button(String label, int left, int top, int width, Runnable action) {
        var b = new UiTheme.FlatButton(Component.literal(label), action);
        b.setRectangle(width, bh, left, top);
        if (font.width(label) > width - 10) b.setTooltip(Tooltip.create(Component.literal(label)));
        return addRenderableWidget(b);
    }

    private void refresh() {
        error = "";
        setFocused(null);
        rebuildWidgets();
    }

    private int lastPage() {
        return Math.max(0, rows.size() - 1) / capacity;
    }

    @Override
    protected void init() {
        UiTheme.apply();
        scope = CommandHotkeys.scope(minecraft);
        w = Math.min(width - 34, 536);
        h = Math.min(height - 34, 294);
        x = (width - w) / 2;
        y = (height - h) / 2;
        bh = h < 232 ? 18 : 21;
        step = bh + 6;
        first = y + bh + 42;
        capacity = Math.max(1, (h - bh - 37 - (first - y)) / step);
        page = Math.clamp(page, 0, lastPage());
        if (capture >= 0) page = capture / capacity;
        warning = "";
        button(
                                tr(enabled ? "enabled" : "disabled"),
                                x + w - 88,
                                y,
                                88,
                                () -> {
                                    enabled = !enabled;
                                    refresh();
                                })
                        .selected =
                enabled;
        int nav = y + h - bh;
        var add =
                button(
                        tr("add"),
                        x,
                        nav,
                        Math.min(w / 4, 95),
                        () -> {
                            rows.add(new Binding(null, "", scope, true));
                            capture = rows.size() - 1;
                            deleting = -1;
                            refresh();
                        });
        add.active = rows.size() < CommandBindings.LIMIT && !CommandHotkeys.unreadable();
        int left = x + Math.min(w / 4, 95) + 5;
        button(
                                "<",
                                left,
                                nav,
                                21,
                                () -> {
                                    page--;
                                    refresh();
                                })
                        .active =
                page > 0;
        button(
                                ">",
                                left + 65,
                                nav,
                                21,
                                () -> {
                                    page++;
                                    refresh();
                                })
                        .active =
                page < lastPage();
        int bw = Math.min(82, (x + w - left - 96) / 2);
        button(tr("cancel"), x + w - 2 * bw - 4, nav, bw, this::onClose);
        var save = button(tr("save"), x + w - bw, nav, bw, this::save);
        save.active = !CommandHotkeys.unreadable();
        save.selected = true;
        deleteX = x + w - 36;
        scopeX = deleteX - (w < 370 ? 53 : 73);
        commandX = x + 38 + Math.min(115, w / 4);
        for (int i = page * capacity; i < Math.min(rows.size(), (page + 1) * capacity); i++) row(i);
    }

    private static InputConstants.Key input(Chord k) {
        return (k.mouse() ? InputConstants.Type.MOUSE : InputConstants.Type.KEYBOARD)
                .getOrCreate(k.code());
    }

    private String label(Chord k) {
        if (k == null) return tr("bind");
        return ((k.mods() & 1) != 0 ? "Ctrl+" : "")
                + ((k.mods() & 2) != 0 ? "Shift+" : "")
                + ((k.mods() & 4) != 0 ? "Alt+" : "")
                + ((k.mods() & 8) != 0 ? "Super+" : "")
                + (k.mouse() ? tr("mouse", k.code()) : input(k).getDisplayName().getString());
    }

    private void row(int i) {
        var b = rows.get(i);
        int top = first + (i % capacity) * step;
        button(
                                tr(b.enabled() ? "on" : "off"),
                                x,
                                top,
                                30,
                                () -> {
                                    var r = rows.get(i);
                                    rows.set(
                                            i,
                                            new Binding(
                                                    r.key(), r.command(), r.scope(), !r.enabled()));
                                    refresh();
                                })
                        .selected =
                b.enabled();
        String key = label(b.key());
        String conflict = "";
        if (b.key() != null && b.key().mods() == 0 && b.enabled() && b.applies(scope)) {
            for (var mapping : minecraft.options.keyMappings)
                if (mapping.matches(input(b.key()))) {
                    conflict =
                            tr(
                                    "conflict",
                                    key,
                                    Component.translatable(mapping.getName()).getString());
                    warning = conflict;
                    break;
                }
        }
        var bind =
                button(
                        capture == i ? tr("waiting") : (conflict.isEmpty() ? "" : "! ") + key,
                        x + 34,
                        top,
                        commandX - x - 38,
                        () -> {
                            capture = i;
                            deleting = -1;
                            refresh();
                        });
        bind.selected = capture == i;
        bind.setTooltip(
                Tooltip.create(Component.literal(conflict.isEmpty() ? tr("capture") : conflict)));
        var box =
                new UiTheme.RoundedEditBox(
                        font,
                        commandX,
                        top,
                        scopeX - commandX - 4,
                        bh,
                        UiText.of("hotkeys.command"));
        box.setMaxLength(256);
        box.setHint(Component.literal("/warp hub"));
        box.setValue(b.command());
        box.setResponder(
                s -> {
                    var r = rows.get(i);
                    rows.set(i, new Binding(r.key(), s, r.scope(), r.enabled()));
                    error = "";
                });
        addRenderableWidget(box);
        boolean all = CommandBindings.ALL.equals(b.scope());
        var target =
                button(
                        tr(
                                all
                                        ? "all"
                                        : CommandBindings.LOCAL.equals(b.scope())
                                                ? "local"
                                                : b.scope().equals(scope) ? "here" : "other"),
                        scopeX,
                        top,
                        deleteX - scopeX - 4,
                        () -> {
                            var r = rows.get(i);
                            rows.set(
                                    i,
                                    new Binding(
                                            r.key(),
                                            r.command(),
                                            all ? scope : CommandBindings.ALL,
                                            r.enabled()));
                            refresh();
                        });
        target.setTooltip(
                Tooltip.create(
                        Component.literal(
                                all
                                        ? tr("allTip")
                                        : b.scope().startsWith("server:")
                                                ? b.scope().substring(7)
                                                : tr("localTip"))));
        button(
                                tr(deleting == i ? "sure" : "delete"),
                                deleteX,
                                top,
                                36,
                                () -> {
                                    if (deleting == i) {
                                        rows.remove(i);
                                        deleting = -1;
                                    } else deleting = i;
                                    refresh();
                                })
                        .selected =
                deleting == i;
    }

    private void save() {
        for (int i = 0; i < rows.size(); i++) {
            String issue = CommandBindings.issue(rows, i);
            if (issue != null) {
                page = i / capacity;
                refresh();
                error = tr("row", i + 1, tr(issue));
                return;
            }
        }
        try {
            CommandHotkeys.save(new CommandBindings(enabled, rows));
            onClose();
        } catch (IOException e) {
            error = tr("failed");
        }
    }

    private void accept(Chord k) {
        if (!k.valid()) {
            error = tr("reserved");
            return;
        }
        var r = rows.get(capture);
        rows.set(capture, new Binding(k, r.command(), r.scope(), r.enabled()));
        capture = -1;
        refresh();
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (capture < 0) return super.keyPressed(e);
        if (e.isEscape()) {
            capture = -1;
            refresh();
        } else if (e.key() < 224 || e.key() > 231) accept(Chord.of(false, e.key(), e.modifiers()));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (capture < 0) return super.mouseClicked(e, twice);
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT
                || e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            capture = -1;
            refresh();
        } else accept(Chord.of(true, e.button(), e.modifiers()));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        g.fill(0, 0, width, height, 0xb3080a0f);
        NativeUi.panel(g, x - 10, y - 10, w + 20, h + 20, false);
        g.text(font, getTitle(), x, y + (bh - 8) / 2, UiTheme.TEXT, false);
        g.text(font, font.plainSubstrByWidth(tr("hint"), w), x, y + bh + 6, UiTheme.MUTED, false);
        g.text(font, tr("key"), x + 36, first - 14, UiTheme.ACCENT, false);
        g.text(font, tr("command"), commandX, first - 14, UiTheme.ACCENT, false);
        g.text(font, tr("scope"), scopeX, first - 14, UiTheme.ACCENT, false);
        if (rows.isEmpty()) {
            var t = tr("empty");
            g.text(font, t, x + (w - font.width(t)) / 2, first + 18, UiTheme.TEXT, false);
        }
        String status =
                CommandHotkeys.unreadable()
                        ? tr("broken")
                        : !error.isEmpty()
                                ? error
                                : capture >= 0
                                        ? tr("capture")
                                        : deleting >= 0
                                                ? tr("confirm")
                                                : !warning.isEmpty() ? warning : tr("tip");
        int color =
                CommandHotkeys.unreadable() || !error.isEmpty()
                        ? 0xffff8484
                        : capture >= 0
                                ? UiTheme.ACCENT
                                : deleting >= 0 || !warning.isEmpty() ? 0xffffca76 : UiTheme.MUTED;
        g.text(font, font.plainSubstrByWidth(status, w), x, y + h - bh - 17, color, false);
        var count = (page + 1) + "/" + (lastPage() + 1);
        g.text(
                font,
                count,
                x + Math.min(w / 4, 95) + 48 - font.width(count) / 2,
                y + h - bh + (bh - 8) / 2,
                UiTheme.TEXT,
                false);
        super.extractRenderState(g, mx, my, dt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}

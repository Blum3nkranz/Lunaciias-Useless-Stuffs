package dev.sanctuaryorbs.fishing;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.fishing.ReelPlan.Action;
import dev.sanctuaryorbs.fishing.ReelPlan.Step;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.IntConsumer;

/** Edits a draft. Neither previewing a slot nor changing a step performs a game action. */
public final class ReelPlanScreen extends Screen {
    private final Screen parent;
    private ReelPlan draft;
    private final Set<Integer> invalid = new HashSet<>();
    private int x, y, w, h, right, rowH, bh, firstY, addY, navY, actionX, targetX, toolsX;
    private int offset, capacity, picking = -1;
    private UiTheme.FlatButton save;

    public ReelPlanScreen(Screen parent) {
        super(UiText.of("fishing.plan"));
        this.parent = parent;
        draft = OrbHudClient.config.fishing.afterReel.copy();
    }

    private static String tr(String suffix, Object... args) {
        return UiText.of("fishing.plan." + suffix, args).getString();
    }

    private UiTheme.FlatButton button(
            String label, int left, int top, int width, String tip, Runnable action) {
        var button = new UiTheme.FlatButton(Component.literal(label), action);
        button.setRectangle(width, bh, left, top);
        if (tip != null) button.setTooltip(Tooltip.create(Component.literal(tip)));
        return addRenderableWidget(button);
    }

    @Override
    protected void init() {
        UiTheme.apply();
        invalid.clear();
        w = Math.min(520, width - 30);
        h = Math.min(332, height - 12);
        x = (width - w) / 2;
        y = (height - h) / 2;
        right = x + w;
        bh = Math.clamp(h / 14, 16, 21);
        rowH = bh + 4;
        firstY = y + bh + 43;
        navY = y + h - 9 - bh;
        addY = navY - 3 * rowH - 25;
        capacity = Math.max(1, (addY - firstY) / rowH);
        offset = Math.clamp(offset, 0, Math.max(0, draft.steps.size() - capacity));
        actionX = x + 68;
        toolsX = right - 3 * (bh + 2);
        targetX = actionX + Math.min(122, (toolsX - actionX) * 43 / 100);
        if (picking >= 0) {
            picker();
            return;
        }
        int headY = y + 9;
        int toggleW = w < 350 ? 61 : 78;
        int presetW = w < 350 ? 74 : 100;
        button(
                tr("preset"),
                right - toggleW - presetW - 5,
                headY,
                presetW,
                tr("auto_hint"),
                () -> {
                    boolean enabled = draft.enabled;
                    draft = new ReelPlan();
                    draft.enabled = enabled;
                    offset = 0;
                    rebuildWidgets();
                });
        button(
                                tr(draft.enabled ? "enabled" : "disabled"),
                                right - toggleW,
                                headY,
                                toggleW,
                                tr("warning"),
                                () -> {
                                    draft.enabled = !draft.enabled;
                                    rebuildWidgets();
                                })
                        .selected =
                draft.enabled;
        for (int i = offset; i < Math.min(offset + capacity, draft.steps.size()); i++) {
            row(i, firstY + (i - offset) * rowH);
        }
        int page = bh + 4;
        button(
                                tr("add"),
                                x,
                                addY,
                                w - page * 2 - 6,
                                null,
                                () -> {
                                    draft.steps.add(Step.whip(100));
                                    offset = Math.max(0, draft.steps.size() - capacity);
                                    rebuildWidgets();
                                })
                        .active =
                draft.steps.size() < ReelPlan.MAX_STEPS;
        button("▲", right - page * 2, addY, page - 2, null, () -> scroll(-1)).active = offset > 0;
        button("▼", right - page, addY, page, null, () -> scroll(1)).active =
                offset + capacity < draft.steps.size();
        delay(-1, addY + rowH + 4, draft.returnMs, v -> draft.returnMs = v);
        delay(-2, addY + rowH * 2 + 4, draft.castMs, v -> draft.castMs = v);
        button(tr("cancel"), x, navY, (w - 6) / 2, null, this::onClose);
        save =
                button(
                        tr("saved"),
                        x + (w + 6) / 2,
                        navY,
                        (w - 6) / 2,
                        tr("warning"),
                        () -> {
                            if (!invalid.isEmpty() || !draft.valid()) return;
                            AutoFishing.pause();
                            OrbHudClient.config.fishing.afterReel = draft.copy();
                            OrbHudClient.config.save();
                            onClose();
                        });
        save.selected = true;
        save.active = invalid.isEmpty() && draft.valid();
    }

    private void delay(int index, int top, int current, IntConsumer setter) {
        var field =
                new UiTheme.RoundedEditBox(
                        font, x + 17, top, 46, bh, Component.literal(tr("delay")));
        field.setMaxLength(5);
        field.setValue(Integer.toString(current));
        field.setTooltip(Tooltip.create(Component.literal(tr("delay_hint"))));
        field.setResponder(
                value -> {
                    int ms = value.matches("[0-9]{1,4}") ? Integer.parseInt(value) : -1;
                    if (ReelPlan.delay(ms)) {
                        setter.accept(ms);
                        invalid.remove(index);
                        field.setTextColor(UiTheme.TEXT);
                    } else {
                        invalid.add(index);
                        field.setTextColor(0xffff8888);
                    }
                    save.active = invalid.isEmpty() && draft.valid();
                });
        addRenderableWidget(field);
    }

    private void row(int index, int top) {
        Step step = draft.steps.get(index);
        delay(
                index,
                top,
                step.delayMs(),
                ms -> draft.steps.set(index, draft.steps.get(index).withDelay(ms)));
        String type = tr(step.action().name().toLowerCase(Locale.ROOT));
        button(
                type,
                actionX,
                top,
                targetX - actionX - 4,
                tr("change"),
                () -> {
                    Action[] all = Action.values();
                    Action next = all[(step.action().ordinal() + 1) % all.length];
                    int ms = draft.steps.get(index).delayMs();
                    draft.steps.set(
                            index, next == Action.SELECT ? Step.whip(ms) : Step.of(next, ms));
                    rebuildWidgets();
                });
        if (step.action() == Action.SELECT) {
            String label = step.autoWhip() ? tr("auto") : step.slot() + " · " + step.label();
            button(
                                    label,
                                    targetX,
                                    top,
                                    toolsX - targetX - 4,
                                    label
                                            + "\n"
                                            + (step.autoWhip() ? tr("auto_hint") + "\n" : "")
                                            + tr("bind"),
                                    () -> {
                                        picking = index;
                                        rebuildWidgets();
                                    })
                            .selected =
                    true;
        }
        button("↑", toolsX, top, bh, tr("up"), () -> move(index, index - 1)).active = index > 0;
        button("↓", toolsX + bh + 2, top, bh, tr("down"), () -> move(index, index + 1)).active =
                index + 1 < draft.steps.size();
        button(
                "×",
                toolsX + 2 * (bh + 2),
                top,
                bh,
                tr("remove"),
                () -> {
                    draft.steps.remove(index);
                    rebuildWidgets();
                });
    }

    private void move(int from, int to) {
        Collections.swap(draft.steps, from, to);
        if (to < offset) offset = to;
        if (to >= offset + capacity) offset = to - capacity + 1;
        rebuildWidgets();
    }

    private void scroll(int delta) {
        int next = Math.clamp(offset + delta, 0, Math.max(0, draft.steps.size() - capacity));
        if (next != offset) {
            offset = next;
            rebuildWidgets();
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (picking < 0 && vertical != 0) {
            scroll(-(int) Math.signum(vertical));
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    private void bind(Step step) {
        draft.steps.set(picking, step);
        picking = -1;
        rebuildWidgets();
    }

    private void picker() {
        Step step = draft.steps.get(picking);
        button(
                                tr("auto"),
                                x,
                                firstY - 10,
                                w,
                                tr("auto_hint"),
                                () -> bind(Step.whip(step.delayMs())))
                        .selected =
                step.autoWhip();
        int col = (w + 5) / 3;
        for (int i = 0; i < 9; i++) {
            int slot = i + 1;
            var item =
                    minecraft.player == null
                            ? null
                            : FishingHotbar.describe(minecraft.player.getInventory().getItem(i));
            boolean rod = item != null && item.type() == ReelSequence.Type.ROD;
            String name = item == null ? tr("empty") : rod ? tr("rod") : item.name();
            int left = x + i % 3 * col;
            int top = firstY + rowH + (navY - firstY - rowH - 3) * (i / 3) / 3;
            var button =
                    button(
                            slot + " · " + name,
                            left,
                            top,
                            col - 5,
                            name,
                            () -> {
                                if (item != null && !rod)
                                    bind(
                                            new Step(
                                                    Action.SELECT,
                                                    step.delayMs(),
                                                    slot,
                                                    item.key(),
                                                    item.name()));
                            });
            button.active = item != null && !rod;
            button.selected =
                    button.active && step.slot() == slot && step.itemKey().equals(item.key());
        }
        button(tr("cancel"), x, navY, w, null, this::onClose);
    }

    private void text(
            GuiGraphicsExtractor g,
            String label,
            int left,
            int top,
            int limit,
            int color,
            int mx,
            int my) {
        String display = label;
        if (font.width(label) > limit) {
            display = font.plainSubstrByWidth(label, Math.max(0, limit - font.width("…"))) + "…";
            if (mx >= left && mx < left + limit && my >= top && my <= top + 11)
                g.setTooltipForNextFrame(font, Component.literal(label), mx, my);
        }
        g.text(font, display, left, top, color, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        UiTheme.apply();
        g.fill(0, 0, width, height, 0xc0080a0f);
        NativeUi.panel(g, x - 9, y, w + 18, h, false);
        int mid = (bh - 8) / 2;
        text(
                g,
                picking < 0 ? getTitle().getString() : tr("pick"),
                x,
                y + 9 + mid,
                picking >= 0 ? w : w - (w < 350 ? 144 : 188),
                UiTheme.TEXT,
                mx,
                my);
        text(g, tr(picking < 0 ? "hint" : "pick_hint"), x, y + bh + 15, w, UiTheme.MUTED, mx, my);
        if (picking < 0) {
            int title = firstY - 13;
            text(g, tr("delay"), x + 17, title, 50, UiTheme.ACCENT, mx, my);
            text(g, tr("action"), actionX, title, targetX - actionX - 3, UiTheme.ACCENT, mx, my);
            text(g, tr("item"), targetX, title, toolsX - targetX - 3, UiTheme.ACCENT, mx, my);
            text(
                    g,
                    draft.steps.size() + " / " + ReelPlan.MAX_STEPS,
                    toolsX,
                    title,
                    right - toolsX,
                    UiTheme.MUTED,
                    mx,
                    my);
            for (int i = offset; i < Math.min(offset + capacity, draft.steps.size()); i++) {
                int top = firstY + (i - offset) * rowH + mid;
                g.text(font, Integer.toString(i + 1), x, top, UiTheme.ACCENT, false);
                var kind = draft.steps.get(i).action();
                if (kind != Action.SELECT)
                    text(
                            g,
                            kind == Action.WAIT ? "—" : tr("target"),
                            targetX,
                            top,
                            toolsX - targetX - 4,
                            UiTheme.MUTED,
                            mx,
                            my);
            }
            for (int i = 1; i <= 2; i++) {
                int top = addY + i * rowH + 4 + mid;
                g.text(
                        font,
                        Integer.toString(draft.steps.size() + i),
                        x,
                        top,
                        UiTheme.ACCENT,
                        false);
                text(
                        g,
                        tr(i == 1 ? "back" : "cast"),
                        actionX,
                        top,
                        toolsX - actionX - 5,
                        UiTheme.TEXT,
                        mx,
                        my);
                text(g, tr("fixed"), toolsX, top, right - toolsX, UiTheme.MUTED, mx, my);
            }
            int sum = draft.returnMs + draft.castMs;
            for (Step s : draft.steps) sum += s.delayMs();
            String status =
                    !invalid.isEmpty()
                            ? tr("bad_delay")
                            : !draft.valid() ? tr("invalid") : tr("total", sum);
            text(g, status, x, navY - 15, w, save.active ? UiTheme.ACCENT : 0xffff9988, mx, my);
        }
        super.extractRenderState(g, mx, my, dt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (picking >= 0) {
            picking = -1;
            rebuildWidgets();
        } else minecraft.gui.setScreen(parent);
    }
}

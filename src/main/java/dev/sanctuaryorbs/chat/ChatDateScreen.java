package dev.sanctuaryorbs.chat;

import java.time.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.NvgUi;
import dev.sanctuaryorbs.ui.UiTheme;

/** Local calendar picker. Selecting/clearing a date returns to the existing history page. */
public final class ChatDateScreen extends Screen {
    private final Screen parent;
    private final Consumer<LocalDate> choose;
    private final LocalDate selected;
    private YearMonth month;
    private int left, top, panelWidth, rowHeight;

    public ChatDateScreen(
            Screen parent, Component title, LocalDate selected, Consumer<LocalDate> choose) {
        super(title);
        this.parent = parent;
        this.choose = choose;
        this.selected = selected;
        month = YearMonth.from(selected == null ? LocalDate.now() : selected);
    }

    private String tr(String zh, String en) {
        return OrbHudClient.config.language.resolve(minecraft.options.languageCode).equals("zh_cn")
                ? zh
                : en;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(252, width - 16);
        rowHeight = Math.max(18, Math.min(FontSizing.height(22), (height - 48) / 10));
        left = (width - panelWidth) / 2;
        top = Math.max(8, (height - rowHeight * 10 - 24) / 2);
        int unit = (panelWidth - 14) / 7;
        int yy = top + 25;
        button("‹", left + 7, yy, unit, () -> move(-12));
        button(month.getYear() + tr(" 年", ""), left + 7 + unit, yy, unit * 2, () -> {});
        button("›", left + 7 + unit * 3, yy, unit, () -> move(12));
        button("‹", left + 7 + unit * 4, yy, unit, () -> move(-1));
        button(month.getMonthValue() + tr(" 月", ""), left + 7 + unit * 5, yy, unit, () -> {});
        button("›", left + 7 + unit * 6, yy, unit, () -> move(1));
        yy += rowHeight * 2;
        int offset = month.atDay(1).getDayOfWeek().getValue() - 1;
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            LocalDate date = month.atDay(day);
            int index = offset + day - 1;
            var b =
                    button(
                            "" + day,
                            left + 7 + (index % 7) * unit,
                            yy + (index / 7) * rowHeight,
                            unit,
                            () -> select(date));
            b.selected = date.equals(selected);
        }
        int bottom = top + 25 + rowHeight * 8;
        button(
                tr("今天", "Today"),
                left + 7,
                bottom,
                unit * 2,
                () -> {
                    month = YearMonth.now();
                    rebuildWidgets();
                });
        button(tr("不限日期", "Any date"), left + 7 + unit * 2, bottom, unit * 3, () -> select(null));
        button(tr("取消", "Cancel"), left + 7 + unit * 5, bottom, unit * 2, this::onClose);
    }

    private UiTheme.FlatButton button(String text, int x, int y, int width, Runnable action) {
        var b = new UiTheme.FlatButton(Component.literal(text), action);
        b.setRectangle(width - 2, rowHeight - 2, x, y);
        return addRenderableWidget(b);
    }

    private void move(int months) {
        var next = month.plusMonths(months);
        if (next.getYear() >= 1970 && next.getYear() <= 9999) {
            month = next;
            rebuildWidgets();
        }
    }

    private void select(LocalDate date) {
        choose.accept(date);
        onClose();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        UiTheme.apply();
        NvgUi.begin(g);
        try {
            g.fill(0, 0, width, height, 0xd0080a0f);
            NativeUi.panel(g, left, top, panelWidth, rowHeight * 9 + 30, false);
            g.centeredText(font, title, width / 2, top + 8, UiTheme.TEXT);
            String[] weekdays = tr("一 二 三 四 五 六 日", "M T W T F S S").split(" ");
            int unit = (panelWidth - 14) / 7;
            for (int i = 0; i < 7; i++)
                g.centeredText(
                        font,
                        Component.literal(weekdays[i]),
                        left + 7 + i * unit + unit / 2,
                        top + 25 + rowHeight + 4,
                        UiTheme.MUTED);
            super.extractRenderState(g, mx, my, delta);
        } finally {
            NvgUi.end();
        }
    }
}

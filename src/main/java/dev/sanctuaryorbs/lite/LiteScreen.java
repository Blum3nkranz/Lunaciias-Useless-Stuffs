package dev.sanctuaryorbs.lite;

import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiTheme;
import dev.sanctuaryorbs.ui.UiTheme.FlatButton;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static dev.sanctuaryorbs.lite.LiteProjection.tr;

/** The file list is a snapshot. Scrolling and drawing never scan the schematics directory. */
public final class LiteScreen extends Screen {
    private final Screen parent;
    private final List<FlatButton> rows = new ArrayList<>();
    private final List<FlatButton> controls = new ArrayList<>();
    private final int[] y = new int[5];
    private List<String> files = List.of();
    private FlatButton toggle, all;
    private int fx, fy, fw, fh, pad, buttonH, header, body, bottom, statusY;
    private int lx, lw, rx, rw, listY, capacity, pitch, scroll, stepX, stepW, centerW;
    private int line;

    public LiteScreen(Screen parent) {
        super(Component.literal(tr("建筑投影", "Build projection")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        UiTheme.apply();
        controls.clear();
        rows.clear();
        fw = Math.min(600, width - 12);
        fh = Math.min(320, height - 10);
        fx = (width - fw) / 2;
        fy = (height - fh) / 2;
        pad = Math.clamp(Math.min(fw / 36, fh / 24), 7, 12);
        buttonH = Math.clamp(fh / 12, 16, 23);
        header = fy + Math.clamp(fh / 9, 22, 32);
        body = header + pad - 2;
        int navY = fy + fh - pad - buttonH;
        statusY = navY - Math.max(15, pad + 6);
        bottom = statusY - 7;

        lx = fx + pad;
        int gap = pad * 2;
        int inner = fw - 2 * pad;
        lw = (inner - gap) * 37 / 100;
        rx = lx + lw + gap;
        rw = inner - lw - gap;
        listY = body + pad + 6;
        pitch = buttonH + 3;
        capacity = Math.max(1, (bottom - buttonH - 4 - listY + 3) / pitch);
        int half = (lw - 4) / 2;
        button(tr("目录", "Folder"), lx, bottom - buttonH, half, LiteProjection::openFolder)
                .setTooltip(tip(tr("打开投影文件夹", "Open the schematic folder")));
        button(tr("刷新", "Refresh"), lx + half + 4, bottom - buttonH, lw - half - 4, this::refresh);
        button(tr("返回", "Back"), lx, navY, lw, this::onClose);
        button(tr("回到游戏", "Back to game"), rx, navY, rw, () -> minecraft.gui.setScreen(null))
                        .selected =
                true;

        // Five rows stay aligned even at a 320 x 240 scaled resolution.
        line = Math.clamp((bottom - body - buttonH * 5) / 5, 11, 16);
        int first = body + line * 3;
        for (int i = 0; i < 5; i++) y[i] = first + i * (bottom - buttonH - first) / 4;
        for (int axis = 0; axis < 3; axis++) {
            int start = rx + (rw + 5) * axis / 3;
            int end = rx + (rw + 5) * (axis + 1) / 3 - 5;
            int mid = (end + start) / 2;
            int dx = axis == 0 ? 1 : 0, dy = axis == 1 ? 1 : 0, dz = axis == 2 ? 1 : 0;
            String a = "XYZ".substring(axis, axis + 1);
            control(a + "-", start, y[0], mid - start - 1, () -> LiteProjection.move(-dx, -dy, -dz))
                    .setTooltip(tip(a + " -1"));
            control(a + "+", mid + 1, y[0], end - mid - 1, () -> LiteProjection.move(dx, dy, dz))
                    .setTooltip(tip(a + " +1"));
        }
        int unit = (rw - 8) * 30 / 100;
        control(tr("脚下", "Here"), rx, y[1], unit, LiteProjection::here)
                .setTooltip(tip(tr("将投影原点移到脚下", "Move the origin to your feet")));
        control(tr("准星", "Aim"), rx + unit + 4, y[1], unit, LiteProjection::aim)
                .setTooltip(tip(tr("将投影原点移到准星处", "Move the origin to your crosshair")));
        control(
                tr("旋转 90°", "Turn 90°"),
                rx + 2 * unit + 8,
                y[1],
                rw - 2 * unit - 8,
                LiteProjection::rotate);
        stepW = Math.clamp(rw / 8, 21, 36);
        centerW = Math.clamp(rw / 4, 44, 72);
        stepX = rx + rw - 2 * stepW - centerW - 6;
        control("-", stepX, y[2], stepW, () -> LiteProjection.layerStep(-1))
                .setTooltip(tip(tr("上一层", "Previous layer")));
        all = control(tr("全部", "All"), stepX + stepW + 3, y[2], centerW, LiteProjection::all);
        all.setTooltip(tip(tr("显示全部层", "Show all layers")));
        control("+", rx + rw - stepW, y[2], stepW, () -> LiteProjection.layerStep(1))
                .setTooltip(tip(tr("下一层", "Next layer")));
        control("-", stepX, y[3], stepW, () -> LiteProjection.opacityStep(-1))
                .setTooltip(tip(tr("降低不透明度", "Decrease opacity")));
        control("+", rx + rw - stepW, y[3], stepW, () -> LiteProjection.opacityStep(1))
                .setTooltip(tip(tr("提高不透明度", "Increase opacity")));
        half = (rw - 4) / 2;
        toggle = control("", rx, y[4], half, LiteProjection::toggle);
        control(tr("停止", "Stop"), rx + half + 4, y[4], rw - half - 4, LiteProjection::stop);
        refresh();
    }

    private static Tooltip tip(String text) {
        return Tooltip.create(Component.literal(text));
    }

    private FlatButton button(String text, int x, int top, int w, Runnable action) {
        var b = new FlatButton(Component.literal(text), action);
        b.setRectangle(w, buttonH, x, top);
        return addRenderableWidget(b);
    }

    private FlatButton control(String text, int x, int top, int w, Runnable action) {
        var b = button(text, x, top, w, action);
        controls.add(b);
        return b;
    }

    private void refresh() {
        files = LiteProjection.files();
        rebuildRows();
    }

    private static String stem(String file) {
        return file.regionMatches(true, file.length() - 10, ".litematic", 0, 10)
                ? file.substring(0, file.length() - 10)
                : file;
    }

    private void rebuildRows() {
        rows.forEach(this::removeWidget);
        rows.clear();
        scroll = Math.clamp(scroll, 0, Math.max(0, files.size() - capacity));
        int rowWidth = lw - (files.size() > capacity ? 9 : 0);
        for (int i = scroll; i < files.size() && rows.size() < capacity; i++) {
            String file = files.get(i);
            String title = i == 0 ? tr("示例 · 小屋", "Cabin · Demo") : stem(file);
            FlatButton b =
                    button(
                            title,
                            lx,
                            listY + rows.size() * pitch,
                            rowWidth,
                            () -> LiteProjection.load(file));
            b.setTooltip(tip(i == 0 ? tr("加载内置小屋示例", "Load the built-in cabin") : file));
            rows.add(b);
        }
        updateButtons();
    }

    private void updateButtons() {
        boolean active = LiteProjection.active(), busy = LiteProjection.busy();
        String current = active ? LiteProjection.name() : "";
        boolean demo = active && !files.isEmpty() && current.equals(files.getFirst());
        for (int i = 0; i < rows.size(); i++) {
            FlatButton row = rows.get(i);
            row.active = !busy;
            int index = scroll + i;
            row.selected =
                    active
                            && (index == 0
                                    ? demo
                                    : !demo && stem(current).equals(stem(files.get(index))));
        }
        for (FlatButton b : controls) b.active = active && !busy;
        toggle.selected = active && LiteProjection.visible();
        String label = toggle.selected ? tr("隐藏", "Hide") : tr("显示", "Show");
        if (!label.equals(toggle.getMessage().getString()))
            toggle.setMessage(Component.literal(label));
        all.selected = active && LiteProjection.layer() == 0;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        if (x >= lx && x < lx + lw && y >= body && y < bottom - buttonH && v != 0) {
            int next =
                    Math.clamp(
                            scroll - (int) Math.signum(v), 0, Math.max(0, files.size() - capacity));
            if (next != scroll) {
                scroll = next;
                rebuildRows();
            }
            return true;
        }
        return super.mouseScrolled(x, y, h, v);
    }

    private void text(
            GuiGraphicsExtractor g,
            String text,
            int x,
            int top,
            int limit,
            int color,
            int mx,
            int my) {
        String display = text;
        if (font.width(text) > limit) {
            display = font.plainSubstrByWidth(text, Math.max(0, limit - font.width("…"))) + "…";
            if (mx >= x && mx < x + limit && my >= top && my < top + 11)
                g.setTooltipForNextFrame(font, Component.literal(text), mx, my);
        }
        g.text(font, display, x, top, color, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        UiTheme.apply();
        updateButtons();
        g.fill(0, 0, width, height, 0xbf080a0f);
        NativeUi.panel(g, fx, fy, fw, fh, false);
        int right = rx + rw;
        int titleY = fy + (header - fy - 8) / 2 + 1;
        boolean active = LiteProjection.active(), busy = LiteProjection.busy();
        String state =
                busy
                        ? tr("加载中…", "Loading…")
                        : !active
                                ? tr("未加载", "No file loaded")
                                : LiteProjection.visible()
                                        ? tr("显示中", "Visible")
                                        : tr("已隐藏", "Hidden");
        int color = busy || toggle.selected ? UiTheme.ACCENT : UiTheme.MUTED;
        int stateX = right - font.width(state);
        g.text(font, getTitle(), lx, titleY, UiTheme.TEXT, false);
        NativeUi.rounded(g, stateX - 10, titleY + 1, 5, 5, 2, color, false);
        g.text(font, state, stateX, titleY, color, false);
        g.fill(lx, header, right, header + 1, UiTheme.BORDER);
        g.fill(rx - pad, body, rx - pad + 1, bottom, UiTheme.BORDER);
        String count = Integer.toString(files.size());
        int countX = lx + lw - font.width(count);
        text(g, tr("投影文件", "Files"), lx, body, countX - lx - 3, UiTheme.MUTED, mx, my);
        g.text(font, count, countX, body, UiTheme.ACCENT, false);
        if (files.size() > capacity) {
            int track = capacity * pitch - 3;
            int thumb = Math.max(10, track * capacity / files.size());
            int offset = (int) ((long) (track - thumb) * scroll / (files.size() - capacity));
            NativeUi.scrollbar(
                    g,
                    lx + lw - 6,
                    listY,
                    track,
                    listY + offset,
                    thumb,
                    mx >= lx && mx < lx + lw && my >= listY && my < listY + track);
        }

        String name = active ? LiteProjection.name() : tr("本地蓝图", "Local schematics");
        if (active && !files.isEmpty() && name.equals(files.getFirst()))
            name = tr("示例 · 小屋", "Cabin · Demo");
        text(g, name, rx, body, rw, UiTheme.ACCENT, mx, my);
        if (active) {
            String angle = LiteProjection.angle() + "°";
            int angleX = right - font.width(angle);
            text(
                    g,
                    LiteProjection.dimensions(),
                    rx,
                    body + line,
                    angleX - rx - 5,
                    UiTheme.TEXT,
                    mx,
                    my);
            g.text(font, angle, angleX, body + line, UiTheme.MUTED, false);
            text(
                    g,
                    "XYZ  " + LiteProjection.position(),
                    rx,
                    body + 2 * line,
                    rw,
                    UiTheme.MUTED,
                    mx,
                    my);
        } else {
            text(
                    g,
                    tr("在目录中放入 .litematic 后刷新", "Add .litematic files, then refresh"),
                    rx,
                    body + line,
                    rw,
                    UiTheme.TEXT,
                    mx,
                    my);
            text(
                    g,
                    tr("可先试用内置小屋", "Try the built-in cabin"),
                    rx,
                    body + 2 * line,
                    rw,
                    UiTheme.MUTED,
                    mx,
                    my);
        }

        int center = (buttonH - 8) / 2;
        String layers =
                !active
                        ? "—"
                        : LiteProjection.layer() == 0
                                ? tr("全部", "All")
                                : LiteProjection.layer() + "/" + LiteProjection.height();
        text(
                g,
                tr("层 ", "Layer ") + layers,
                rx,
                y[2] + center,
                stepX - rx - 4,
                UiTheme.TEXT,
                mx,
                my);
        text(g, tr("不透明度", "Opacity"), rx, y[3] + center, stepX - rx - 4, UiTheme.TEXT, mx, my);
        String percent = LiteProjection.opacity() + "%";
        g.text(
                font,
                percent,
                stepX + stepW + 3 + (centerW - font.width(percent)) / 2,
                y[3] + center,
                UiTheme.TEXT,
                false);
        String status = LiteProjection.status();
        if (status.isBlank())
            status =
                    active
                            ? tr("正在更新投影…", "Updating preview…")
                            : tr("点击文件名加载投影", "Click a name to load a schematic");
        text(g, status, lx, statusY, right - lx, busy ? UiTheme.ACCENT : UiTheme.MUTED, mx, my);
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

package dev.sanctuaryorbs.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Reusable centered modal picker with live search filtering, grouped headers, clipped scrolling,
 * and selection highlight.
 */
public abstract class SearchablePickerScreen extends Screen {
    public record Entry(String id, String label, boolean header, int selectedBg) {
        public static Entry header(String label) {
            return new Entry("", label, true, 0);
        }

        public static Entry item(String id, String label, int selectedBg) {
            return new Entry(id, label, false, selectedBg);
        }
    }

    private record Hit(int x, int y, int w, int h, String id) {}

    private final Screen parent;
    private final String selectedId;
    private final Consumer<String> onPick;
    private int x, y, w, h, listTop, listBottom;
    private EditBox search;
    private double scroll;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();

    protected SearchablePickerScreen(
            Component title, Screen parent, String selectedId, Consumer<String> onPick) {
        super(title);
        this.parent = parent;
        this.selectedId = selectedId == null ? "" : selectedId;
        this.onPick = onPick;
    }

    protected abstract List<Entry> buildEntries(String lowerQuery);

    @Override
    protected void init() {
        w = Math.min(400, width - 20);
        h = Math.min(360, height - 20);
        x = (width - w) / 2;
        y = (height - h) / 2;
        search =
                new UiTheme.RoundedEditBox(
                        font, x + 14, y + 32, w - 28, 20, UiText.of("ui.search"));
        search.setMaxLength(64);
        search.setHint(UiText.of("ui.search"));
        search.setResponder(s -> {
            scroll = 0;
            rebuild();
        });
        addRenderableWidget(search);
        listTop = y + 58;
        listBottom = y + h - 38;
        var cancel = new UiTheme.FlatButton(UiText.of("ui.cancel"), this::onClose);
        cancel.setRectangle(w - 28, 22, x + 14, y + h - 30);
        addRenderableWidget(cancel);
        rebuild();
    }

    private void rebuild() {
        entries.clear();
        String query = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        entries.addAll(buildEntries(query));
    }

    private static int rowHeight(Entry entry) {
        return entry.header ? 18 : 22;
    }

    private double totalHeight() {
        double sum = 0;
        for (var e : entries) sum += rowHeight(e) + 2;
        return sum;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (NativeUi.hit(mx, my, x, listTop, w, listBottom - listTop)) {
            double max = Math.max(0, totalHeight() - (listBottom - listTop));
            scroll = Math.clamp(scroll - sy * 22, 0, max);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT
                && e.y() >= listTop
                && e.y() < listBottom) {
            for (var hit : hits) {
                if (NativeUi.hit(e.x(), e.y(), hit.x, hit.y, hit.w, hit.h)) {
                    onPick.accept(hit.id);
                    onClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        hits.clear();
        NvgUi.begin(g);
        try {
            NvgUi.rounded(g, 0, 0, width, height, 0, 0xe0080a0f);
            NvgUi.rect(g, x, y, x + w, y + h, UiTheme.BG);
            UiTheme.border(g, x, y, w, h, UiTheme.BORDER);
            g.text(font, title, x + 14, y + 13, UiTheme.TEXT, false);
            g.enableScissor(x + 12, listTop, x + w - 12, listBottom);
            double max = Math.max(0, totalHeight() - (listBottom - listTop));
            scroll = Math.clamp(scroll, 0, max);
            int curY = (int) Math.round(listTop - scroll);
            int rowW = w - 28;
            for (var entry : entries) {
                int rh = rowHeight(entry);
                if (curY + rh >= listTop && curY <= listBottom) {
                    if (entry.header) {
                        g.text(font, entry.label, x + 16, curY + 5, UiTheme.MUTED, false);
                    } else {
                        boolean selected = selectedId.equals(entry.id);
                        int hitTop = Math.max(curY, listTop);
                        int hitBottom = Math.min(curY + rh, listBottom);
                        int hitH = hitBottom - hitTop;
                        boolean hovered = NativeUi.hit(mx, my, x + 14, hitTop, rowW, hitH);
                        int bg =
                                selected
                                        ? entry.selectedBg
                                        : (hovered ? 0xff252b38 : 0xff191d26);
                        NvgUi.rect(g, x + 14, curY, x + 14 + rowW, curY + rh, bg);
                        if (selected) UiTheme.border(g, x + 14, curY, rowW, rh, UiTheme.ACCENT);
                        g.text(
                                font,
                                font.plainSubstrByWidth(entry.label, rowW - 14),
                                x + 22,
                                curY + 7,
                                UiTheme.TEXT,
                                false);
                        hits.add(new Hit(x + 14, hitTop, rowW, hitH, entry.id));
                    }
                }
                curY += rh + 2;
            }
            g.disableScissor();
            for (var child : children())
                if (child instanceof Renderable r) r.extractRenderState(g, mx, my, delta);
        } finally {
            NvgUi.end();
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

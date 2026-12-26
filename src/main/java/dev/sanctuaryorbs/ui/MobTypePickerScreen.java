package dev.sanctuaryorbs.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import dev.sanctuaryorbs.esp.EspMobTypes;

/** Searchable scrollable picker for Custom ESP mobtype matching. */
public final class MobTypePickerScreen extends Screen {
    private final Screen parent;
    private final boolean includeAny;
    private final String selectedId;
    private final Consumer<String> onPick;
    private int x, y, w, h, listTop, listBottom;
    private EditBox search;
    private double scroll;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();

    private record Entry(String id, String label, boolean header, boolean common) {}

    private record Hit(int x, int y, int w, int h, String id) {}

    public MobTypePickerScreen(
            Screen parent, boolean includeAny, String selectedId, Consumer<String> onPick) {
        super(UiText.of("esp.mob_type.picker"));
        this.parent = parent;
        this.includeAny = includeAny;
        this.selectedId =
                EspMobTypes.normalize(selectedId).isEmpty()
                        ? (includeAny ? EspMobTypes.ANY : "minecraft:zombie")
                        : EspMobTypes.normalize(selectedId);
        this.onPick = onPick;
    }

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
        var commonList = new ArrayList<Entry>();
        var commonIds = new HashSet<String>();
        for (var opt : EspMobTypes.COMMON) {
            if (!includeAny && opt.id().isEmpty()) continue;
            commonIds.add(opt.id());
            String label = EspMobTypes.label(opt.id());
            if (!query.isEmpty()
                    && !label.toLowerCase(Locale.ROOT).contains(query)
                    && !opt.id().contains(query)) continue;
            commonList.add(new Entry(opt.id(), label, false, true));
        }

        var allOthers = new ArrayList<Entry>();
        var regKeys = new TreeSet<String>();
        for (Identifier key : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            regKeys.add(key.toString());
        }
        for (String id : regKeys) {
            if (commonIds.contains(id)) continue;
            if (!query.isEmpty() && !id.toLowerCase(Locale.ROOT).contains(query)) continue;
            allOthers.add(new Entry(id, id, false, false));
        }

        if (!commonList.isEmpty()) {
            entries.add(
                    new Entry("", UiText.of("esp.mob_type.group.common").getString(), true, true));
            entries.addAll(commonList);
        }
        if (!allOthers.isEmpty()) {
            entries.add(
                    new Entry("", UiText.of("esp.mob_type.group.all").getString(), true, false));
            entries.addAll(allOthers);
        }
    }

    private int rowHeight(Entry entry) {
        return entry.header ? 18 : 22;
    }

    private double totalHeight() {
        double sum = 0;
        for (var e : entries) sum += rowHeight(e) + 2;
        return sum;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= x && mx < x + w && my >= listTop && my < listBottom) {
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
                if (e.x() >= hit.x
                        && e.x() < hit.x + hit.w
                        && e.y() >= hit.y
                        && e.y() < hit.y + hit.h) {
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
                        boolean hovered =
                                mx >= x + 14
                                        && mx < x + 14 + rowW
                                        && my >= Math.max(curY, listTop)
                                        && my < Math.min(curY + rh, listBottom);
                        int bg =
                                selected
                                        ? (entry.common ? 0xff2b5946 : 0xff2d4e66)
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
                        hits.add(
                                new Hit(
                                        x + 14,
                                        Math.max(curY, listTop),
                                        rowW,
                                        Math.min(curY + rh, listBottom) - Math.max(curY, listTop),
                                        entry.id));
                    }
                }
                curY += rh + 2;
            }
            g.disableScissor();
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
    public boolean isPauseScreen() {
        return false;
    }
}

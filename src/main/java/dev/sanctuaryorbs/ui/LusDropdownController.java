package dev.sanctuaryorbs.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.core.BuildEdition;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Dropdown ClickGUI category panels, floating windows, dragging/resizing, and rendering. */
final class LusDropdownController {
    static final class CategoryPanel {
        final String key;
        final List<String> features;
        int x, y, w = 132;
        boolean folded;

        CategoryPanel(String key, List<String> features, int x, int y) {
            this.key = key;
            this.features = features;
            this.x = x;
            this.y = y;
        }
    }

    static final class FloatingWindow {
        final UiMotion motion = new UiMotion(System.nanoTime());
        final String section;
        int x, y, w, h;
        LusSettingsList list;
        double scroll;
        final SectionViewState viewState = new SectionViewState();

        FloatingWindow(String section, int screenWidth, int screenHeight, int index) {
            this.section =
                    !BuildEdition.feature(section)
                            ? "hud"
                            : section.equals("general") ? "clickgui" : section;
            w = Math.min(300, screenWidth - 16);
            h = Math.min(290, screenHeight - 56);
            x = (screenWidth - w) / 2 + index * 12;
            y = 40 + index * 12;
            clamp(screenWidth, screenHeight);
        }

        void clamp(int screenWidth, int screenHeight) {
            w = Math.min(w, screenWidth - 16);
            h = Math.min(h, screenHeight - 56);
            x = Math.clamp(x, 4, Math.max(4, screenWidth - w - 4));
            y = Math.clamp(y, 4, Math.max(4, screenHeight - h - 40));
        }

        void reposition() {
            int oldX = list.getX(), oldY = list.getY();
            double prevScroll = list.scrollAmount();
            // Entry coordinates are cached by the native list; changing its bounds alone
            // only moves the viewport. Keep the current scroll instead of revealing focus.
            list.updateSizeAndPosition(w - 10, h - 33, x + 5, y + 27);
            list.setScrollAmount(prevScroll);
            int dx = list.getX() - oldX,
                    dy = list.getY() - oldY + (int) prevScroll - (int) list.scrollAmount();
            for (var row : list.children())
                for (var widget : row.widgets) {
                    widget.setX(widget.getX() + dx);
                    widget.setY(widget.getY() + dy);
                }
        }
    }

    interface Host {
        <T extends AbstractWidget> T addWidget(T widget);

        void rebuild();

        void setFocusedWidget(AbstractWidget widget);

        void setDraggingState(boolean dragging);

        void openDirect(String id);

        boolean tryOpenDirect(String id);

        void buildWindowSection(FloatingWindow window);

        void populateAll();

        void closeScreen();

        boolean isScreenClosing();

        boolean isMotionInteractive();
    }

    final List<CategoryPanel> categories = new ArrayList<>();
    final List<FloatingWindow> windows = new ArrayList<>();
    FloatingWindow movingWindow;
    CategoryPanel movingCategory;
    FloatingWindow buildingWindow;
    boolean resizingWindow;
    boolean initialized;
    private double dragOffsetX, dragOffsetY;
    UiTheme.FlatButton doneButton;

    static int categoryRowHeight() {
        return FontSizing.height(23);
    }

    void clampCategory(CategoryPanel c, int width, int height) {
        c.x = Math.clamp(c.x, 4, Math.max(4, width - c.w - 4));
        c.y =
                Math.clamp(
                        c.y,
                        4,
                        Math.max(4, height - 64 - c.features.size() * categoryRowHeight()));
    }

    void rememberWindows() {
        for (var w : windows) if (w.list != null) w.scroll = w.list.scrollAmount();
    }

    boolean tickWindows(long now) {
        if (windows.stream().anyMatch(w -> w.motion.frame(now).finished())) {
            rememberWindows();
            windows.removeIf(w -> w.motion.frame(now).finished());
            return true;
        }
        return false;
    }

    void init(
            Minecraft mc,
            Font font,
            int width,
            int height,
            String section,
            String focusKey,
            boolean focusRevealed,
            String restoredSearch,
            boolean dropdownHome,
            Consumer<EditBox> onSearchCreated,
            BiConsumer<Integer, Integer> onEditorButton,
            Consumer<LusSettingsList> onRowsCreated,
            Host host) {
        int contentWidth = Math.min(420, width - 16);
        int contentX = (width - contentWidth) / 2;
        int searchWidth = Math.min(250, width - 120);
        int searchX = (width - searchWidth - 92) / 2 + 28;
        onEditorButton.accept(searchX - 28, height - 30);
        var search =
                new UiTheme.RoundedEditBox(
                        font, searchX, height - 30, searchWidth, 22, UiText.of("ui.search"));
        search.setHint(UiText.of("ui.search"));
        search.setMaxLength(120);
        search.setValue(restoredSearch);
        host.addWidget(search);
        onSearchCreated.accept(search);
        doneButton = LusSectionContext.flat("lus.done", host::closeScreen);
        doneButton.setRectangle(58, 22, search.getRight() + 6, height - 30);
        host.addWidget(doneButton);
        var resultsList =
                host.addWidget(new LusSettingsList(mc, font, contentX, 16, contentWidth, height - 56, null));
        onRowsCreated.accept(resultsList);

        if (categories.isEmpty()) {
            var keys = LusSectionRegistry.CATEGORY_KEYS;
            var feats = LusSectionRegistry.CATEGORY_FEATURES;
            for (int i = 0; i < keys.size(); i++)
                if (!feats.get(i).isEmpty())
                    categories.add(
                            new CategoryPanel(
                                    keys.get(i), feats.get(i), 12 + categories.size() * 142, 16));
        }
        int[] desired = new int[categories.size()];
        for (int i = 0; i < categories.size(); i++) {
            var c = categories.get(i);
            int preferred = Math.max(132, font.width(UiText.of(c.key)) + 34);
            for (String id : c.features)
                preferred =
                        Math.max(
                                preferred,
                                font.width(UiText.of(LusSectionRegistry.sectionKey(id)))
                                        + LusSectionRegistry.featureReserve(id));
            desired[i] = preferred;
        }
        int nextX = 12, nextY = 16, rowHeight = 0;
        for (int i = 0; i < categories.size(); i++) {
            var c = categories.get(i);
            c.w = Math.max(1, Math.min(desired[i], width - 24));
            if (!initialized) {
                if (nextX > 12 && nextX + c.w > width - 12) {
                    nextX = 12;
                    nextY += rowHeight + 8;
                    rowHeight = 0;
                }
                c.x = nextX;
                c.y = nextY;
                nextX += c.w + 4;
                rowHeight = Math.max(rowHeight, 24 + c.features.size() * categoryRowHeight());
            }
            clampCategory(c, width, height);
        }
        if (!initialized && !dropdownHome)
            windows.add(new FloatingWindow(section, width, height, windows.size()));
        initialized = true;
        for (var w : windows) {
            w.clamp(width, height);
            w.list =
                    host.addWidget(
                            new LusSettingsList(mc, font, w.x + 5, w.y + 27, w.w - 10, w.h - 33, null));
        }
        if (!focusRevealed && !focusKey.isEmpty()) {
            for (var w : windows)
                if (w.section.equals(section)) w.viewState.applyFocus(section, focusKey);
        }
        if (!search.getValue().isBlank()) {
            for (var w : windows) {
                buildingWindow = w;
                try {
                    host.buildWindowSection(w);
                } finally {
                    buildingWindow = null;
                }
                w.list.setScrollAmount(w.scroll);
            }
        }
    }

    boolean populate(LusSettingsList searchRows, boolean searching, Host host) {
        searchRows.visible = searching;
        searchRows.active = searching;
        for (var w : windows) {
            w.list.visible = !searching;
            w.list.active = !searching;
            if (!searching) {
                buildingWindow = w;
                try {
                    host.buildWindowSection(w);
                } finally {
                    buildingWindow = null;
                }
                w.list.setScrollAmount(w.scroll);
            }
        }
        return !searching;
    }

    void openWindow(String id, int width, int height, Host host) {
        if (host.tryOpenDirect(id)) return;
        rememberWindows();
        var existing = windows.stream().filter(w -> w.section.equals(id)).findFirst().orElse(null);
        if (existing != null) {
            windows.remove(existing);
            windows.add(existing);
            return;
        }
        windows.add(new FloatingWindow(id, width, height, windows.size()));
        host.rebuild();
    }

    boolean handleClick(
            MouseButtonEvent e,
            boolean doubleClick,
            EditBox search,
            UiTheme.FlatButton hudEditorButton,
            int width,
            int height,
            Host host,
            Predicate<MouseButtonEvent> fallback) {
        if (!search.getValue().isBlank()) return fallback.test(e);
        if (search.isMouseOver(e.x(), e.y())) {
            host.setFocusedWidget(search);
            return search.mouseClicked(e, doubleClick);
        }
        if (doneButton.isMouseOver(e.x(), e.y()))
            return doneButton.mouseClicked(e, doubleClick);
        if (hudEditorButton.isMouseOver(e.x(), e.y()))
            return hudEditorButton.mouseClicked(e, doubleClick);
        for (int i = windows.size() - 1; i >= 0; i--) {
            var w = windows.get(i);
            if (!NativeUi.hit(e.x(), e.y(), w.x, w.y, w.w, w.h)) continue;
            if (!w.motion.interactive(System.nanoTime())) return true;
            windows.remove(w);
            windows.add(w);
            host.setFocusedWidget(w.list);
            if (e.button() == InputConstants.MOUSE_BUTTON_LEFT
                    && NativeUi.hit(e.x(), e.y(), w.x + w.w - 22, w.y, 22, 24)) {
                w.motion.close(System.nanoTime());
                return true;
            }
            if (e.button() == InputConstants.MOUSE_BUTTON_LEFT
                    && (e.y() < w.y + 24
                            || NativeUi.hit(e.x(), e.y(), w.x + w.w - 10, w.y + w.h - 10, 10, 10))) {
                movingWindow = w;
                resizingWindow = e.y() >= w.y + w.h - 10;
                dragOffsetX = e.x() - w.x;
                dragOffsetY = e.y() - w.y;
                return true;
            }
            if (w.list.mouseClicked(e, doubleClick)
                    && e.button() == InputConstants.MOUSE_BUTTON_LEFT)
                host.setDraggingState(true);
            return true;
        }
        for (int i = categories.size() - 1; i >= 0; i--) {
            var c = categories.get(i);
            if (!NativeUi.hit(
                    e.x(),
                    e.y(),
                    c.x,
                    c.y,
                    c.w,
                    24 + (c.folded ? 0 : c.features.size() * categoryRowHeight()))) continue;
            if (e.y() < c.y + 24) {
                if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) c.folded = !c.folded;
                else if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                    movingCategory = c;
                    dragOffsetX = e.x() - c.x;
                    dragOffsetY = e.y() - c.y;
                }
            } else {
                String id = c.features.get((int) (e.y() - c.y - 24) / categoryRowHeight());
                if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT || e.x() > c.x + c.w - 18)
                    openWindow(id, width, height, host);
                else if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                    if (!LusSectionRegistry.toggleFeature(id))
                        openWindow(id, width, height, host);
                }
            }
            return true;
        }
        host.setFocusedWidget(null);
        return false;
    }

    boolean handleDrag(MouseButtonEvent e, int width, int height) {
        if (movingWindow == null && movingCategory == null) return false;
        if (movingCategory != null) {
            movingCategory.x = (int) (e.x() - dragOffsetX);
            movingCategory.y = (int) (e.y() - dragOffsetY);
            clampCategory(movingCategory, width, height);
        } else if (resizingWindow) {
            movingWindow.w =
                    Math.clamp(
                            (int) (e.x() - movingWindow.x),
                            Math.min(190, width - 16),
                            width - movingWindow.x - 4);
            movingWindow.h =
                    Math.clamp(
                            (int) (e.y() - movingWindow.y),
                            Math.min(110, height - 52),
                            height - movingWindow.y - 40);
            movingWindow.reposition();
        } else {
            movingWindow.x = (int) (e.x() - dragOffsetX);
            movingWindow.y = (int) (e.y() - dragOffsetY);
            movingWindow.clamp(width, height);
            movingWindow.reposition();
        }
        return true;
    }

    boolean handleRelease(Host host) {
        if (movingWindow == null && movingCategory == null) return false;
        if (resizingWindow) {
            rememberWindows();
            host.populateAll();
        }
        movingWindow = null;
        movingCategory = null;
        resizingWindow = false;
        return true;
    }

    boolean handleScroll(double x, double y, double horizontal, double vertical) {
        for (int i = windows.size() - 1; i >= 0; i--) {
            var w = windows.get(i);
            if (NativeUi.hit(x, y, w.x, w.y, w.w, w.h))
                return !w.motion.interactive(System.nanoTime())
                        || w.list.mouseScrolled(x, y, horizontal, vertical);
        }
        return false;
    }

    boolean closeTopWindow() {
        if (windows.isEmpty()) return false;
        windows.getLast().motion.close(System.nanoTime());
        return true;
    }

    void render(
            GuiGraphicsExtractor g,
            Font font,
            EditBox search,
            UiTheme.FlatButton hudEditorButton,
            LusSettingsList rows,
            int mx,
            int my,
            float delta,
            boolean parentInteractive) {
        Component tooltip = null;
        // Each window stays in one native stratum, above every part of the preceding window.
        NvgUi.end();
        g.nextStratum();
        if (!search.getValue().isBlank()) {
            NativeUi.panel(
                    g,
                    rows.getX() - 4,
                    rows.getY() - 4,
                    rows.getWidth() + 8,
                    rows.getHeight() + 8,
                    false);
            rows.extractRenderState(g, mx, my, delta);
        } else {
            for (var c : categories) {
                int rh = categoryRowHeight();
                NativeUi.panel(
                        g,
                        c.x,
                        c.y,
                        c.w,
                        24 + (c.folded ? 0 : c.features.size() * rh),
                        movingCategory == c);
                NvgUi.rounded(g, c.x + 8, c.y + 9, 3, 6, 1, UiTheme.ACCENT);
                String heading = UiText.of(c.key).getString(),
                        shortHeading = LusSettingsList.fitLabel(font, heading, c.w - 34);
                NvgUi.rect(g, c.x + 6, c.y + 23, c.x + c.w - 6, c.y + 24, UiTheme.BORDER);
                g.text(
                        font,
                        Component.literal(shortHeading).withStyle(ChatFormatting.BOLD),
                        c.x + 17,
                        FontSizing.centeredY(c.y, 24),
                        UiTheme.TEXT,
                        false);
                if (NativeUi.hit(mx, my, c.x, c.y, c.w, 24))
                    tooltip = heading.equals(shortHeading) ? null : Component.literal(heading);
                g.text(
                        font,
                        c.folded ? "+" : "−",
                        c.x + c.w - 14,
                        FontSizing.centeredY(c.y, 24),
                        UiTheme.MUTED,
                        false);
                if (c.folded) continue;
                for (int i = 0; i < c.features.size(); i++) {
                    String id = c.features.get(i);
                    int y = c.y + 24 + i * rh;
                    boolean on = LusSectionRegistry.isFeatureOn(id),
                            hover = NativeUi.hit(mx, my, c.x, y, c.w, rh),
                            toggle = LusSectionRegistry.toggleable(id);
                    NvgUi.rounded(
                            g,
                            c.x + 4,
                            y + 2,
                            c.w - 8,
                            rh - 4,
                            UiTheme.rounding,
                            UiTheme.mix(
                                    UiTheme.CARD, UiTheme.ACCENT, hover ? .25f : on ? .18f : 0));
                    if (on) NvgUi.rect(g, c.x + 5, y + 5, c.x + 7, y + rh - 5, UiTheme.ACCENT);
                    String full = UiText.of(LusSectionRegistry.sectionKey(id)).getString(),
                            label =
                                    LusSettingsList.fitLabel(
                                            font, full, c.w - LusSectionRegistry.featureReserve(id));
                    if (hover) tooltip = full.equals(label) ? null : Component.literal(full);
                    g.text(font, label, c.x + 9, FontSizing.centeredY(y, rh), UiTheme.TEXT, false);
                    if (toggle) {
                        int tx = c.x + c.w - 37, ty = y + (rh - 10) / 2;
                        NvgUi.rounded(g, tx, ty, 18, 10, 5, on ? UiTheme.ACCENT : UiTheme.BORDER);
                        NvgUi.rounded(
                                g,
                                tx + (on ? 10 : 2),
                                ty + 2,
                                6,
                                6,
                                3,
                                on ? 0xff263344 : UiTheme.MUTED);
                    }
                    g.text(
                            font,
                            "›",
                            c.x + c.w - 12,
                            FontSizing.centeredY(y, rh),
                            UiTheme.ACCENT,
                            false);
                }
            }
            for (var w : windows) {
                var animation = w.motion.frame(System.nanoTime());
                if (!UiOpacity.visible(animation.alpha())) continue;
                double alpha = UiOpacity.multiply(animation.alpha());
                g.pose().pushMatrix();
                g.pose().translate(0, (float) animation.y());
                int localY = my - (int) Math.round(animation.y());
                if (NativeUi.hit(mx, localY, w.x, w.y, w.w, w.h)) tooltip = null;
                try {
                    g.nextStratum();
                    NativeUi.panel(g, w.x, w.y, w.w, w.h, w == windows.getLast());
                    String full = UiText.of(LusSectionRegistry.sectionKey(w.section)).getString(),
                            label = LusSettingsList.fitLabel(font, full, w.w - 40);
                    g.text(
                            font,
                            label,
                            w.x + 11,
                            FontSizing.centeredY(w.y, 24),
                            UiTheme.TEXT,
                            false);
                    if (w.motion.interactive(System.nanoTime())
                            && !full.equals(label)
                            && NativeUi.hit(mx, localY, w.x, w.y, w.w - 22, 24))
                        tooltip = Component.literal(full);
                    if (NativeUi.hit(mx, localY, w.x + w.w - 22, w.y, 22, 24))
                        NvgUi.rounded(g, w.x + w.w - 22, w.y + 3, 18, 18, 4, UiTheme.CARD);
                    g.text(
                            font,
                            "×",
                            w.x + w.w - 15,
                            FontSizing.centeredY(w.y, 24),
                            UiTheme.TEXT,
                            false);
                    w.list.extractRenderState(g, mx, localY, delta);
                    g.text(font, "◢", w.x + w.w - 9, w.y + w.h - 10, UiTheme.MUTED, false);
                } finally {
                    g.pose().popMatrix();
                    UiOpacity.restore(alpha);
                }
            }
        }
        g.nextStratum();
        hudEditorButton.extractRenderState(g, mx, my, delta);
        search.extractRenderState(g, mx, my, delta);
        doneButton.extractRenderState(g, mx, my, delta);
        if (tooltip != null && parentInteractive)
            g.setTooltipForNextFrame(font, tooltip, mx, my);
    }
}

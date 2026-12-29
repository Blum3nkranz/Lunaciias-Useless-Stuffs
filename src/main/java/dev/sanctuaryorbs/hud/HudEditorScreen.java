package dev.sanctuaryorbs.hud;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.hud.numeric.NumericPlacement;
import dev.sanctuaryorbs.hud.numeric.NumericLayout;
import dev.sanctuaryorbs.hud.numeric.NumericRenderer;
import dev.sanctuaryorbs.slayer.WolfSlayerRenderer;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;
// #if CHEAT
import dev.sanctuaryorbs.mining.HollowsSummaryHud;
import dev.sanctuaryorbs.mining.MiningAbilityHud;

// #endif

/**
 * In-world placement editor. Interaction inspired by NoammAddons; multi-selection, snap guides &
 * undo are LUS-owned.
 */
public final class HudEditorScreen extends Screen {
    private final Screen parent;
    private final HudPlacementConfig positions = NumericPlacement.begin(OrbHudClient.config);
    private final HudSelection selection = new HudSelection();
    private final HudUndoStack undo = new HudUndoStack();
    private HudLayout dragStart;
    private Map<HudComponent, HudPlacementConfig.Placement> dragSnapshot;
    private List<HudSnap.Guide> activeGuides = List.of();
    private UiTheme.FlatButton undoButton, redoButton;
    private double pressX, pressY, mouseX, mouseY;
    private boolean dragging, marquee, append;
    private Set<HudComponent> original = Set.of();

    public HudEditorScreen(Screen parent) {
        super(UiText.of("hud.editor.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        UiTheme.apply();
        int y = 30 + FontSizing.extraHeight(), x = Math.max(4, (width - 390) / 2);
        undoButton =
                button(
                        "hud.editor.undo",
                        x,
                        y,
                        52,
                        () -> {
                            if (undo.undo(positions)) updateHistoryButtons();
                        });
        redoButton =
                button(
                        "hud.editor.redo",
                        x + 56,
                        y,
                        52,
                        () -> {
                            if (undo.redo(positions)) updateHistoryButtons();
                        });
        button(
                "hud.editor.reset",
                x + 112,
                y,
                102,
                () -> {
                    var before = HudUndoStack.snapshot(positions);
                    for (var c : selection.selected()) positions.reset(c);
                    undo.pushIfChanged(before, positions);
                    updateHistoryButtons();
                });
        button(
                "hud.editor.reset_all",
                x + 218,
                y,
                102,
                () -> {
                    var before = HudUndoStack.snapshot(positions);
                    positions.resetAll();
                    undo.pushIfChanged(before, positions);
                    updateHistoryButtons();
                });
        button("hud.editor.done", x + 324, y, 62, this::onClose);
        updateHistoryButtons();
    }

    private void applyPositions() {
        if (positions == OrbHudClient.config.hudPositions) return;
        NumericPlacement.apply(OrbHudClient.config, positions);
        NumericRenderer.invalidate();
    }

    private void updateHistoryButtons() {
        applyPositions();
        if (undoButton != null) undoButton.active = undo.canUndo();
        if (redoButton != null) redoButton.active = undo.canRedo();
    }

    private UiTheme.FlatButton button(String key, int x, int y, int w, Runnable action) {
        var b = new UiTheme.FlatButton(UiText.of(key), action);
        b.setRectangle(w, 20, x, y);
        return addRenderableWidget(b);
    }

    private HudLayout layout() {
        var cfg = OrbHudClient.config;
        var base = InventoryHudRenderer.layout(cfg, width, height);
        if (!cfg.numericHud.enabled) return base;
        return base.withNumbers(NumericPlacement.bounds(cfg.numericHud,
                NumericRenderer.layout(cfg.numericHud, NumericLayout.demo(4680), width, height)));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        mouseX = mx;
        mouseY = my;
        UiTheme.apply();
        g.fill(0, 0, width, height, 0x5510151d);
        OrbRenderer.render(g, true);
        InventoryHudRenderer.render(g, true);
        NotificationHud.renderEditor(g);
        InventorySearch.renderEditor(g);
        WolfSlayerRenderer.renderHud(g, true);
        // #if CHEAT
        HollowsSummaryHud.render(g, true);
        MiningAbilityHud.render(g, true);
        // #endif
        var layout = layout();
        for (var component : HudComponent.values())
            if (layout.enabled(component)) {
                var r = layout.hitBounds(component);
                boolean selected = selection.selected().contains(component),
                        hover = r.contains(mx, my);
                int color = selected ? UiTheme.ACCENT : hover ? UiTheme.TEXT : 0x889ba4b4;
                outline(g, r, color);
                if (selected || hover) {
                    String label =
                            UiText.of(component.key()).getString()
                                    + " ("
                                    + (int) Math.round(r.x())
                                    + ", "
                                    + (int) Math.round(r.y())
                                    + ")";
                    int labelX =
                            (int)
                                    Math.clamp(
                                            r.x() + 3,
                                            2,
                                            Math.max(2, width - font.width(label) - 2));
                    int labelY =
                            (int) (r.y() < 64 ? r.bottom() + 2 : r.y() - FontSizing.height(10));
                    g.text(
                            font,
                            label,
                            labelX,
                            Math.min(height - FontSizing.height(10), labelY),
                            color,
                            true);
                }
            }
        for (var guide : activeGuides) {
            int color = guide.center() ? 0xccffd54f : 0xcc38bdf8;
            if (guide.vertical()) {
                int gx = (int) Math.round(guide.coord());
                g.fill(
                        gx,
                        (int) Math.floor(guide.start()),
                        gx + 1,
                        (int) Math.ceil(guide.end()),
                        color);
            } else {
                int gy = (int) Math.round(guide.coord());
                g.fill(
                        (int) Math.floor(guide.start()),
                        gy,
                        (int) Math.ceil(guide.end()),
                        gy + 1,
                        color);
            }
        }
        if (marquee) {
            var r = HudLayout.Rect.between(pressX, pressY, mx, my);
            g.fill((int) r.x(), (int) r.y(), (int) r.right(), (int) r.bottom(), 0x303d9de5);
            outline(g, r, UiTheme.ACCENT);
        }
        g.text(
                font,
                getTitle(),
                Math.max(4, (width - font.width(getTitle())) / 2),
                4,
                UiTheme.TEXT,
                true);
        var hint = UiText.of("hud.editor.hint");
        double fit = Math.min(1, (width - 8d) / Math.max(1, font.width(hint)));
        g.pose().pushMatrix();
        g.pose().translate((float) (width - font.width(hint) * fit) / 2, 16);
        g.pose().scale((float) fit);
        g.text(font, hint, 0, 0, UiTheme.TEXT, true);
        g.pose().popMatrix();
        super.extractRenderState(g, mx, my, delta);
        InventoryHudRenderer.renderEditorTooltip(g, mx, my);
    }

    private static void outline(GuiGraphicsExtractor g, HudLayout.Rect r, int color) {
        int x = (int) Math.floor(r.x()),
                y = (int) Math.floor(r.y()),
                right = (int) Math.ceil(r.right()),
                bottom = (int) Math.ceil(r.bottom());
        g.fill(x, y, right, y + 1, color);
        g.fill(x, bottom - 1, right, bottom, color);
        g.fill(x, y, x + 1, bottom, color);
        g.fill(right - 1, y, right, bottom, color);
    }

    private HudComponent hit(HudLayout layout, double x, double y) {
        var values = HudComponent.values();
        for (int i = values.length - 1; i >= 0; i--) {
            var c = values[i];
            if (layout.enabled(c) && layout.hitBounds(c).contains(x, y)) return c;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        // Alt also lets users recover an item behind the toolbar.
        if (!minecraft.hasAltDown() && super.mouseClicked(e, doubleClick)) return true;
        if (e.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT)
            return false;
        dragStart = layout();
        pressX = mouseX = e.x();
        pressY = mouseY = e.y();
        append = e.hasControlDown();
        original = Set.copyOf(selection.selected());
        var component = hit(dragStart, e.x(), e.y());
        selection.click(component, append);
        marquee = component == null;
        dragging = component != null && selection.selected().contains(component);
        dragSnapshot = dragging ? HudUndoStack.snapshot(positions) : null;
        activeGuides = List.of();
        setFocused(null);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (e.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
                || dragStart == null) return super.mouseDragged(e, dx, dy);
        mouseX = e.x();
        mouseY = e.y();
        if (dragging) {
            double rawDx = e.x() - pressX, rawDy = e.y() - pressY;
            if (!Minecraft.getInstance().hasAltDown()) {
                var snapped =
                        HudSnap.snap(
                                dragStart,
                                selection.selected(),
                                rawDx,
                                rawDy,
                                width,
                                height,
                                HudSnap.DEFAULT_THRESHOLD);
                selection.move(
                        positions,
                        dragStart,
                        snapped.dx(),
                        snapped.dy(),
                        width,
                        height);
                activeGuides = snapped.guides();
            } else {
                selection.move(
                        positions, dragStart, rawDx, rawDy, width, height);
                activeGuides = List.of();
            }
            applyPositions();
        } else if (marquee)
            selection.marquee(
                    dragStart,
                    HudLayout.Rect.between(pressX, pressY, e.x(), e.y()),
                    append,
                    original);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        boolean active = dragStart != null;
        if (dragSnapshot != null) {
            undo.pushIfChanged(dragSnapshot, positions);
            updateHistoryButtons();
        }
        dragging = marquee = false;
        dragStart = null;
        dragSnapshot = null;
        activeGuides = List.of();
        return super.mouseReleased(e) || active;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (e.hasControlDown() && e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_Z) {
            if (e.hasShiftDown()) {
                if (undo.redo(positions)) updateHistoryButtons();
            } else {
                if (undo.undo(positions)) updateHistoryButtons();
            }
            return true;
        }
        if (e.hasControlDown() && e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_Y) {
            if (undo.redo(positions)) updateHistoryButtons();
            return true;
        }
        int
                dx =
                        e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT
                                ? -1
                                : e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT
                                        ? 1
                                        : 0,
                dy =
                        e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_UP
                                ? -1
                                : e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN
                                        ? 1
                                        : 0;
        if (dx != 0 || dy != 0) {
            int step = e.hasShiftDown() ? 10 : 1;
            var before = HudUndoStack.snapshot(positions);
            selection.move(
                    positions,
                    layout(),
                    dx * step,
                    dy * step,
                    width,
                    height);
            undo.pushIfChanged(before, positions);
            updateHistoryButtons();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public void onClose() {
        OrbHudClient.config.save();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        OrbHudClient.config.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

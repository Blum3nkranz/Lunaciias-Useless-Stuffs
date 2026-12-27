package dev.sanctuaryorbs.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.chat.ChatHistoryScreen;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.greenhouse.GreenhouseScreen;
import dev.sanctuaryorbs.hud.HudEditorScreen;
import dev.sanctuaryorbs.lite.LiteScreen;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Shared sidebar shell, global search, and coordinator for modular LUS settings screens. */
public class LusScreen extends Screen implements LusDropdownController.Host {
    private final String section;
    private final EspConfig.Rule rule;
    private final String focusKey;
    private final LusEspWorkspace espWorkspace;
    private final LusDropdownController dropdown = new LusDropdownController();
    private final SectionViewState viewState = new SectionViewState();
    private LusSectionContext ctx;
    private LusSettingsList rows;
    private EditBox search;
    private int left, top, panelWidth, panelHeight, side, contentX, contentWidth, navHeight = 22;
    private double savedScroll;
    private final List<SidebarGroup> sidebarGroups = new ArrayList<>();
    private final Set<GuiEventListener> sidebarButtons =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<String> foldedSidebar = new HashSet<>();
    private double sidebarScroll;
    private boolean dropdownLayout, dropdownHome;
    private UiMotion motion;
    private UiTheme.FlatButton hudEditorButton;
    private String restoredSearch = "";
    private String confirmResetSection = "";
    private boolean focusRevealed;
    private KeyMapping captureKey;
    private UiTheme.FlatButton captureButton;

    public LusScreen() {
        this("hud", null, false, "");
        dropdownHome = true;
    }

    public LusScreen(String section, EspConfig.Rule rule, boolean blocks, String focusKey) {
        super(Component.literal("Lunaciia's Useless Stuffs · " + BuildEdition.NAME));
        this.section = LusSectionRegistry.normalizeSection(section);
        this.rule = rule;
        this.espWorkspace = new LusEspWorkspace(rule, blocks);
        this.focusKey = focusKey;
    }

    static String sectionKey(String section) {
        return LusSectionRegistry.sectionKey(section);
    }

    @Override
    protected void init() {
        if (motion == null) motion = new UiMotion(System.nanoTime());
        finishBinding(null);
        UiTheme.apply();
        ctx =
                new LusSectionContext(
                        this,
                        minecraft,
                        font,
                        rule,
                        this::activeRows,
                        this::activeViewState,
                        this::changed,
                        this::refresh,
                        this::navigate,
                        this::openSubScreen,
                        this::openHudEditor,
                        this::beginBinding);
        dropdownLayout =
                rule == null && OrbHudClient.config.clickGui.style == ClickGuiConfig.Style.DROPDOWN;
        if (dropdownLayout) {
            dropdown.init(
                    minecraft,
                    font,
                    width,
                    height,
                    section,
                    focusKey,
                    focusRevealed,
                    restoredSearch,
                    dropdownHome,
                    s -> search = s,
                    (x, y) -> initEditorButton(x, y, 22),
                    r -> rows = r,
                    this);
            search.setResponder(s -> {
                dropdown.rememberWindows();
                populate();
            });
            populate();
            rows.setScrollAmount(savedScroll);
            if (!focusRevealed && !focusKey.isEmpty())
                for (var w : dropdown.windows)
                    if (w.section.equals(section))
                        w.list.reveal(SectionViewState.revealKey(section, focusKey));
            focusRevealed = true;
            return;
        }
        panelWidth = Math.min(780, width - 16);
        panelHeight = Math.min(480, height - 16);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        side = panelWidth < 440 ? 88 : 116;
        contentX = left + side + 12;
        contentWidth = panelWidth - side - 24;
        navHeight = FontSizing.height(20);
        initSidebar();
        int searchY = top + 32 + FontSizing.extraHeight() / 2;
        initEditorButton(contentX, searchY, FontSizing.height(20));
        search =
                new UiTheme.RoundedEditBox(
                        font,
                        contentX + 28,
                        searchY,
                        contentWidth - 28,
                        FontSizing.height(20),
                        UiText.of("ui.search"));
        search.setMaxLength(120);
        search.setHint(UiText.of("ui.search"));
        search.setValue(restoredSearch);
        addRenderableWidget(search);
        int extra = espWorkspace.blocks ? 80 : 0;
        rows =
                addRenderableWidget(
                        new LusSettingsList(
                                minecraft,
                                font,
                                contentX,
                                top + 60 + FontSizing.extraHeight() * 2 + extra,
                                contentWidth,
                                panelHeight - 72 - FontSizing.extraHeight() * 2 - extra,
                                espWorkspace));
        search.setResponder(s -> {
            espWorkspace.cancelDrag();
            populate();
        });
        espWorkspace.initBlocks();
        if (!focusRevealed && !focusKey.isEmpty()) viewState.applyFocus(section, focusKey);
        populate();
        rows.setScrollAmount(savedScroll);
        if (!focusRevealed && !focusKey.isEmpty())
            rows.reveal(SectionViewState.revealKey(section, focusKey));
        focusRevealed = true;
    }

    private LusSettingsList activeRows() {
        return dropdown.buildingWindow != null ? dropdown.buildingWindow.list : rows;
    }

    private SectionViewState activeViewState() {
        return dropdown.buildingWindow != null ? dropdown.buildingWindow.viewState : viewState;
    }

    void rebuildAfterLanguageChange() {
        rebuildWidgets();
    }

    private final class SidebarGroup {
        final String key;
        final List<UiTheme.FlatButton> items = new ArrayList<>();
        UiTheme.FlatButton header;
        double from, target;
        long started;
        int bodyTop, bodyBottom;

        SidebarGroup(String key) {
            this.key = key;
            from = target = foldedSidebar.contains(key) ? 0 : 1;
        }

        double amount(long now) {
            double t = Math.clamp((now - started) / 160_000_000d, 0, 1);
            return from + (target - from) * (1 - Math.pow(1 - t, 3));
        }

        void toggle() {
            long now = System.nanoTime();
            from = amount(now);
            target = target == 0 ? 1 : 0;
            started = now;
            if (target == 0) foldedSidebar.add(key);
            else foldedSidebar.remove(key);
            layoutSidebar(now);
        }
    }

    private void initSidebar() {
        sidebarGroups.clear();
        sidebarButtons.clear();
        var keys = LusSectionRegistry.CATEGORY_KEYS;
        var feats = LusSectionRegistry.CATEGORY_FEATURES;
        for (int i = 0; i < keys.size(); i++) {
            if (feats.get(i).isEmpty()) continue;
            var group = new SidebarGroup(keys.get(i));
            group.header = LusSectionContext.flat(group.key, group::toggle);
            group.header.hierarchyHeader = true;
            sidebarButtons.add(group.header);
            addRenderableWidget(group.header);
            for (String id : feats.get(i)) {
                var button =
                        LusSectionContext.flat(
                                sectionKey(id), () -> navigateFeature(id, null, ""));
                button.selected = section.equals(id);
                button.setTooltip(Tooltip.create(UiText.of(sectionKey(id))));
                group.items.add(button);
                sidebarButtons.add(button);
                addRenderableWidget(button);
            }
            sidebarGroups.add(group);
        }
        layoutSidebar(System.nanoTime());
    }

    private int sidebarTop() {
        return top + Math.max(53, 34 + FontSizing.height(14));
    }

    private int sidebarBottom() {
        return top + panelHeight - 12;
    }

    private double sidebarHeight(long now) {
        double h = 0;
        for (var group : sidebarGroups)
            h += navHeight + 4 + group.items.size() * (navHeight + 2) * group.amount(now);
        return h;
    }

    private void sidebarButton(
            UiTheme.FlatButton b,
            int x,
            int y,
            int w,
            int clipTop,
            int clipBottom,
            boolean interactive) {
        b.setRectangle(w, navHeight, x, y);
        b.visible = y + navHeight > clipTop && y < clipBottom;
        b.active = b.visible && y >= clipTop && y + navHeight <= clipBottom && interactive;
    }

    private void layoutSidebar(long now) {
        int first = sidebarTop(), last = sidebarBottom();
        sidebarScroll =
                Math.clamp(sidebarScroll, 0, Math.max(0, sidebarHeight(now) - (last - first)));
        double y = first - sidebarScroll;
        for (var group : sidebarGroups) {
            sidebarButton(
                    group.header, left + 8, (int) Math.round(y), side - 16, first, last, true);
            y += navHeight + 2;
            group.bodyTop = Math.max(first, (int) Math.round(y));
            double amount = group.amount(now),
                    bodyHeight = group.items.size() * (navHeight + 2) * amount;
            group.bodyBottom = Math.min(last, (int) Math.round(y + bodyHeight));
            for (int i = 0; i < group.items.size(); i++)
                sidebarButton(
                        group.items.get(i),
                        left + 16,
                        (int) Math.round(y + i * (navHeight + 2)),
                        side - 24,
                        group.bodyTop,
                        group.bodyBottom,
                        amount > .999);
            y += bodyHeight + 2;
        }
    }

    private void renderSidebar(GuiGraphicsExtractor g, int mx, int my, float delta) {
        long now = System.nanoTime();
        layoutSidebar(now);
        g.enableScissor(left + 6, sidebarTop(), left + side - 4, sidebarBottom());
        for (var group : sidebarGroups) {
            group.header.extractRenderState(g, mx, my, delta);
            if (group.header.visible)
                g.text(
                        font,
                        group.target == 0 ? "+" : "−",
                        left + side - 17,
                        FontSizing.centeredY(group.header.getY(), navHeight),
                        UiTheme.MUTED,
                        false);
            if (group.bodyBottom > group.bodyTop) {
                g.enableScissor(left + 6, group.bodyTop, left + side - 4, group.bodyBottom);
                double previous = UiOpacity.multiply(group.amount(now));
                try {
                    for (var button : group.items) button.extractRenderState(g, mx, my, delta);
                } finally {
                    UiOpacity.restore(previous);
                    g.disableScissor();
                }
            }
        }
        g.disableScissor();
        double total = sidebarHeight(now), available = sidebarBottom() - sidebarTop();
        if (total > available && available > 0) {
            int h = Math.max(12, (int) (available * available / total));
            int y = sidebarTop() + (int) (sidebarScroll / (total - available) * (available - h));
            NvgUi.rect(g, left + side - 4, y, left + side - 2, y + h, UiTheme.MUTED);
        }
    }

    private void navigate(Screen screen) {
        restoredSearch = search.getValue();
        savedScroll = rows.scrollAmount();
        OrbHudClient.config.save();
        if (!dropdownLayout
                && OrbHudClient.config.clickGui.style == ClickGuiConfig.Style.SIDEBAR
                && screen instanceof LusScreen next) {
            next.motion = new UiMotion(System.nanoTime() - UiMotion.OPEN);
            next.foldedSidebar.addAll(foldedSidebar);
            next.sidebarScroll = sidebarScroll;
            var keys = LusSectionRegistry.CATEGORY_KEYS;
            var feats = LusSectionRegistry.CATEGORY_FEATURES;
            for (int i = 0; i < keys.size(); i++)
                if (feats.get(i).contains(next.section)) next.foldedSidebar.remove(keys.get(i));
        }
        minecraft.gui.setScreen(screen);
    }

    private void initEditorButton(int x, int y, int height) {
        hudEditorButton = new UiTheme.FlatButton(Component.literal("↔"), this::openHudEditor);
        hudEditorButton.setRectangle(22, height, x, y);
        hudEditorButton.setTooltip(Tooltip.create(UiText.of("hud.editor")));
        addRenderableWidget(hudEditorButton);
    }

    private void openHudEditor() {
        restoredSearch = search.getValue();
        savedScroll = rows.scrollAmount();
        dropdown.rememberWindows();
        OrbHudClient.config.save();
        minecraft.gui.setScreen(new HudEditorScreen(this));
    }

    private void openSubScreen(Screen screen) {
        restoredSearch = search.getValue();
        savedScroll = rows.scrollAmount();
        dropdown.rememberWindows();
        OrbHudClient.config.save();
        minecraft.gui.setScreen(screen);
    }

    private boolean openDirectFeature(String id) {
        if (!id.equals("chathistory") && !id.equals("greenhouse") && !id.equals("blueprint"))
            return false;
        restoredSearch = search.getValue();
        savedScroll = rows.scrollAmount();
        dropdown.rememberWindows();
        OrbHudClient.config.save();
        minecraft.gui.setScreen(
                switch (id) {
                    case "blueprint" -> new LiteScreen(this);
                    case "greenhouse" -> new GreenhouseScreen(this);
                    default -> new ChatHistoryScreen(this);
                });
        return true;
    }

    private void navigateFeature(String id, EspConfig.Rule targetRule, String key) {
        if (!openDirectFeature(id))
            navigate(new LusScreen(id, targetRule, key.equals("esp.edit_conditions"), key));
    }

    private void changed() {
        CustomEsp.invalidate();
    }

    private void refresh() {
        savedScroll = rows.scrollAmount();
        dropdown.rememberWindows();
        populate();
        rows.setScrollAmount(savedScroll);
    }

    void populate() {
        rows.clear();
        espWorkspace.clearHits();
        if (dropdownLayout && dropdown.populate(rows, !search.getValue().isBlank(), this)) return;
        boolean showBlocks = espWorkspace.blocks && search.getValue().isBlank();
        if (!dropdownLayout) {
            rows.setY(top + 60 + FontSizing.extraHeight() * 2 + (showBlocks ? 80 : 0));
            rows.setHeight(panelHeight - 72 - FontSizing.extraHeight() * 2 - (showBlocks ? 80 : 0));
        }
        if (!search.getValue().isBlank()) {
            for (var entry : SettingsSearch.find(OrbHudClient.config, search.getValue())) {
                String label = UiText.of(entry.key()).getString();
                if (entry.rule() != null) label = entry.rule().name + " / " + label;
                var result =
                        new UiTheme.FlatButton(
                                Component.literal(label),
                                () -> navigateFeature(entry.section(), entry.rule(), entry.key()));
                result.searchTerms = search.getValue();
                result.setTooltip(Tooltip.create(UiText.of(sectionKey(entry.section()))));
                rows.add("", null, List.of(result));
            }
            if (rows.children().isEmpty()) rows.note("ui.no_results");
            return;
        }
        if (espWorkspace.blocks) {
            espWorkspace.populateBlocks(ctx, contentWidth);
            return;
        }
        LusSectionRegistry.buildSection(section, ctx, espWorkspace);
        appendResetRow(section);
    }

    private void appendResetRow(String id) {
        if (rule != null || espWorkspace.blocks || !LusSectionRegistry.canReset(id)) return;
        boolean armed = id.equals(confirmResetSection);
        var btn =
                new UiTheme.FlatButton(
                        UiText.of(armed ? "ui.reset_section.confirm" : "ui.reset_section"),
                        () -> {
                            if (!id.equals(confirmResetSection)) {
                                confirmResetSection = id;
                                refresh();
                                return;
                            }
                            confirmResetSection = "";
                            LusSectionRegistry.resetSection(id, this::changed);
                            refresh();
                        });
        rows.add("ui.reset_section", null, List.of(btn));
    }

    private void beginBinding(KeyMapping key, UiTheme.FlatButton button) {
        finishBinding(null);
        captureKey = key;
        captureButton = button;
        setFocused(null);
        captureButton.setMessage(UiText.of("ui.bind.wait"));
        captureButton.selected = true;
    }

    private void finishBinding(InputConstants.Key key) {
        if (captureKey == null) return;
        if (key != null) {
            captureKey.setKey(key);
            KeyMapping.resetMapping();
            minecraft.options.save();
        }
        if (captureButton != null) {
            captureButton.setMessage(captureKey.getTranslatedKeyMessage());
            captureButton.selected = false;
        }
        captureKey = null;
        captureButton = null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (!motion.interactive(System.nanoTime())) return true;
        if (captureKey != null) {
            finishBinding(InputConstants.Type.MOUSE.getOrCreate(e.button()));
            return true;
        }
        if (dropdownLayout)
            return dropdown.handleClick(
                    e,
                    doubleClick,
                    search,
                    hudEditorButton,
                    width,
                    height,
                    this,
                    ev -> super.mouseClicked(ev, doubleClick));
        layoutSidebar(System.nanoTime());
        if (espWorkspace.mouseClicked(e, search.getValue().isBlank(), this::refresh)) return true;
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (motion.closing()) return true;
        if (dropdownLayout && dropdown.handleDrag(e, width, height)) return true;
        if (espWorkspace.mouseDragged(e, rows)) return true;
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (dropdownLayout && dropdown.handleRelease(this)) return true;
        if (espWorkspace.mouseReleased(e, rows, this::changed, this::refresh)) return true;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!motion.interactive(System.nanoTime())) return true;
        if (!dropdownLayout
                && NativeUi.hit(x, y, left, sidebarTop(), side, sidebarBottom() - sidebarTop())) {
            sidebarScroll -= vertical * (navHeight + 2) * 2;
            layoutSidebar(System.nanoTime());
            return true;
        }
        if (dropdownLayout && search.getValue().isBlank())
            return dropdown.handleScroll(x, y, horizontal, vertical);
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent key) {
        if (motion.closing()) return true;
        if (captureKey != null) {
            if (key.key() == InputConstants.KEY_ESCAPE) finishBinding(null);
            else
                finishBinding(
                        key.key() == InputConstants.KEY_BACKSPACE
                                        || key.key() == InputConstants.KEY_DELETE
                                ? InputConstants.UNKNOWN
                                : InputConstants.getKey(key));
            return true;
        }
        if (dropdownLayout && key.hasControlDown() && key.key() == InputConstants.KEY_F) {
            setFocused(search);
            return true;
        }
        if (dropdownLayout
                && key.key() == InputConstants.KEY_ESCAPE
                && search.getValue().isBlank()
                && dropdown.closeTopWindow()) {
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return motion.closing() || captureKey != null || super.charTyped(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        var animation = motion.frame(System.nanoTime());
        if (animation.alpha() < .02) return;
        double alpha = UiOpacity.multiply(animation.alpha());
        g.pose().pushMatrix();
        espWorkspace.clearHits();
        NvgUi.begin(g);
        try {
            NvgUi.rounded(g, 0, 0, width, height, 0, 0xc0080a0f);
            g.pose().translate(0, (float) animation.y());
            my -= (int) Math.round(animation.y());
            if (dropdownLayout) {
                dropdown.render(
                        g,
                        font,
                        search,
                        hudEditorButton,
                        rows,
                        mx,
                        my,
                        delta,
                        motion.interactive(System.nanoTime()));
                return;
            }
            NvgUi.rect(g, left, top, left + panelWidth, top + panelHeight, UiTheme.BG);
            NvgUi.rect(g, left, top, left + side, top + panelHeight, UiTheme.SIDE);
            UiTheme.border(g, left, top, panelWidth, panelHeight, UiTheme.BORDER);
            g.text(
                    font,
                    font.plainSubstrByWidth("LUNACIIA", side - 24),
                    left + 12,
                    top + 16,
                    UiTheme.TEXT,
                    false);
            g.text(
                    font,
                    font.plainSubstrByWidth("Useless Stuffs", side - 24),
                    left + 12,
                    top + 16 + FontSizing.height(14),
                    UiTheme.MUTED,
                    false);
            String heading = UiText.of(sectionKey(section)).getString();
            if (rule != null) heading += " / " + rule.name;
            g.text(
                    font,
                    font.plainSubstrByWidth(heading, contentWidth),
                    contentX,
                    top + 14,
                    UiTheme.TEXT,
                    false);
            if (espWorkspace.blocks && search.getValue().isBlank())
                espWorkspace.renderPalette(g, font, contentX, contentWidth, top);
            renderSidebar(g, mx, my, delta);
            for (var child : children())
                if (!sidebarButtons.contains(child) && child instanceof Renderable r)
                    r.extractRenderState(g, mx, my, delta);
            if (search.getValue().isBlank())
                espWorkspace.renderDragOverlay(
                        g, font, mx, my, contentX, contentWidth, top, panelHeight);
        } finally {
            NvgUi.end();
            g.pose().popMatrix();
            UiOpacity.restore(alpha);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        finishBinding(null);
        motion.close(System.nanoTime());
        OrbHudClient.config.save();
    }

    @Override
    public void tick() {
        long now = System.nanoTime();
        if (motion.frame(now).finished()) {
            minecraft.gui.setScreen(null);
            return;
        }
        if (dropdown.tickWindows(now)) rebuildWidgets();
    }

    @Override
    public void removed() {
        finishBinding(null);
        if (rows != null) savedScroll = rows.scrollAmount();
        dropdown.rememberWindows();
        OrbHudClient.config.save();
    }

    // --- LusDropdownController.Host ---

    @Override
    public <T extends AbstractWidget> T addWidget(T widget) {
        return addRenderableWidget(widget);
    }

    @Override
    public void rebuild() {
        rebuildWidgets();
    }

    @Override
    public void setFocusedWidget(AbstractWidget widget) {
        setFocused(widget);
    }

    @Override
    public void setDraggingState(boolean dragging) {
        setDragging(dragging);
    }

    @Override
    public void openDirect(String id) {
        openDirectFeature(id);
    }

    @Override
    public boolean tryOpenDirect(String id) {
        return openDirectFeature(id);
    }

    @Override
    public void buildWindowSection(LusDropdownController.FloatingWindow window) {
        window.list.clear();
        LusSectionRegistry.buildSection(window.section, ctx, espWorkspace);
    }

    @Override
    public void populateAll() {
        populate();
    }

    @Override
    public void closeScreen() {
        onClose();
    }

    @Override
    public boolean isScreenClosing() {
        return motion.closing();
    }

    @Override
    public boolean isMotionInteractive() {
        return motion.interactive(System.nanoTime());
    }
}

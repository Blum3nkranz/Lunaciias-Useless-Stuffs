package dev.sanctuaryorbs.itemlist;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.storage.InventoryQuery;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.storage.StorageOverlay;
import dev.sanctuaryorbs.ui.UiTheme;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Native MC 26.3 NotEnoughUpdates-style right-side sliding Item List overlay. Features: sliding
 * pane + edge arrow tab, embedded search bar with inline calculator and Search Mode inventory
 * highlight, Prev/Page/Next + scroll wheel pagination, 3 sort modes (asc/desc) x 7 category
 * filters, favourites pinning, and parent/child subgroup hover popup.
 */
public final class ItemListOverlay {
    private static final int ITEM_SIZE = 16;
    private static final long SUBGROUP_HOVER_DELAY_MS = 200L;

    private static ItemStack[] filterIcons;
    private static final NeuCatalogFilter.FilterMode[] FILTER_MODES =
            NeuCatalogFilter.FilterMode.values();
    private static final NeuCatalogFilter.SortMode[] SORT_MODES =
            NeuCatalogFilter.SortMode.values();
    private static final String[] SORT_GLYPHS = {"A", "★", "$"};

    private static ItemStack[] filterIcons() {
        if (filterIcons == null) {
            filterIcons =
                    new ItemStack[] {
                        new ItemStack(Items.COMPASS),
                        new ItemStack(Items.ZOMBIE_HEAD),
                        new ItemStack(Items.BONE),
                        new ItemStack(Items.DIAMOND_SWORD),
                        new ItemStack(Items.DIAMOND_CHESTPLATE),
                        new ItemStack(Items.NETHER_STAR),
                        new ItemStack(Items.AMETHYST_SHARD)
                    };
        }
        return filterIcons;
    }

    private static boolean temporarilyDisabled = false;
    private static boolean paneOpen = true;
    private static float paneSlide = 1f;
    private static long lastFrameNs;

    private static String query = "";
    private static String calculation = "";
    private static final ItemListSearchState searchState = new ItemListSearchState();
    private static long lastSearchBoxClickMs = 0;

    private static EditBox searchBox;
    private static Screen searchOwner;

    private static int page = 0;
    private static long lastQueryRev = -1;
    private static String lastComputedQuery = null;
    private static volatile NeuCatalogFilter.CatalogResult catalog =
            NeuCatalogFilter.CatalogResult.EMPTY;
    private static final ExecutorService SEARCH_EXECUTOR =
            Executors.newSingleThreadExecutor(r -> {
                var t = new Thread(r, "lus-itemlist-search");
                t.setDaemon(true);
                return t;
            });
    private static volatile long searchSequence = 0;

    // Subgroup hover popup state
    private static String subgroupParentId;
    private static List<String> subgroupItems;
    private static int subgroupAnchorX, subgroupAnchorY, subgroupBarX, subgroupBarY, subgroupBarW;
    private static String pendingSubgroupId;
    private static long pendingSubgroupSinceMs;

    // Hover control tooltip delay
    private static String lastControlTooltipKey = "";
    private static long controlHoverSinceMs = 0;

    // Layout geometry cache for the current frame
    private static int paneX, paneY, paneW, paneH;
    private static int settingsBtnX,
            settingsBtnY,
            searchModeBtnX,
            searchModeBtnY,
            collapseBtnX,
            collapseBtnY;
    private static int searchX, searchY, searchW, searchH;
    private static int prevBtnX, prevBtnY, prevBtnW, nextBtnX, nextBtnY, nextBtnW, navY, navH;
    private static int gridX, gridY, gridCols, gridRows, gridSpacing, gridCell;
    private static int bottomBarY, sortBtnSize, sortBtnStep;
    private static int tabArrowX, tabArrowY, tabArrowW, tabArrowH;

    // Queued tooltip for the current frame (consumed in ScreenMixin)
    private static String queuedItemTooltipId;
    private static List<Component> queuedSimpleTooltip;
    private static int queuedTipX, queuedTipY;

    private ItemListOverlay() {}

    public static boolean activeFor(Screen screen) {
        if (!ItemListFeature.config.enabled || temporarilyDisabled || screen == null) return false;
        if (screen instanceof ItemRecipeScreen || screen instanceof PriceHistoryScreen) return true;
        return screen instanceof AbstractContainerScreen<?> && !StorageOverlay.owns(screen);
    }

    public static boolean ownsSearchBar(Screen screen) {
        return activeFor(screen) && screen instanceof AbstractContainerScreen<?>;
    }

    public static boolean isTemporarilyHidden() {
        return temporarilyDisabled;
    }

    public static boolean isOpen() {
        return paneOpen;
    }

    public static int panelLeft(Screen screen) {
        if (!activeFor(screen)) return screen.width;
        return paneX;
    }

    public static boolean focused() {
        var mc = Minecraft.getInstance();
        return mc != null
                && activeFor(mc.gui.screen())
                && searchBox != null
                && searchOwner == mc.gui.screen()
                && searchBox.isFocused();
    }

    private static boolean searchModeOn() {
        return searchState.isEffectivelyOn(
                query, ItemListFeature.config.autoTurnOffSearchMode, System.currentTimeMillis());
    }

    public static boolean searchHighlightActive() {
        if (!ItemListFeature.config.enabled || temporarilyDisabled) return false;
        return searchState.isHighlightActive(
                query, ItemListFeature.config.autoTurnOffSearchMode, System.currentTimeMillis());
    }

    public static String query() {
        return query;
    }

    public static void setQuery(String value) {
        String next = value == null ? "" : value;
        if (next.equals(query)) return;
        query = next;
        calculation = InventoryQuery.calculate(query);
        page = 0;
        clearSubgroup();
        if (searchBox != null && !searchBox.getValue().equals(query)) {
            searchBox.setValue(query);
        }
        searchState.onQueryChanged(query, System.currentTimeMillis());
        scheduleSearch();
    }

    public static void selectItemForSearch(String neuId) {
        if (neuId == null || neuId.isBlank()) return;
        paneOpen = true;
        searchState.activate(System.currentTimeMillis());
        setQuery("id:" + neuId);
    }

    public static void shutdown() {
        SEARCH_EXECUTOR.shutdownNow();
    }

    public static void resetTransientState() {
        searchBox = null;
        searchOwner = null;
        clearSubgroup();
        queuedItemTooltipId = null;
        queuedSimpleTooltip = null;
    }

    public static void onScreenChanged(Screen next) {
        searchBox = null;
        searchOwner = null;
        clearSubgroup();
        queuedItemTooltipId = null;
        queuedSimpleTooltip = null;
        if (!(next instanceof AbstractContainerScreen<?>)
                && !(next instanceof ItemRecipeScreen)
                && !(next instanceof PriceHistoryScreen)) {
            ItemInfoPane.close();
            if (!ItemListFeature.config.keepOpen && !searchHighlightActive()) {
                paneOpen = false;
                paneSlide = 0f;
            }
        }
    }

    private static void clearSubgroup() {
        subgroupParentId = null;
        subgroupItems = null;
        pendingSubgroupId = null;
    }

    private static void ensureCatalogFresh() {
        long rev = ItemListFeature.catalogRevision();
        if (rev != lastQueryRev || !Objects.equals(query, lastComputedQuery)) {
            lastQueryRev = rev;
            lastComputedQuery = query;
            scheduleSearch();
        }
    }

    private static void scheduleSearch() {
        var data = ItemListFeature.data();
        var index = ItemListFeature.searchIndex();
        if (data == null || index == null) {
            catalog = NeuCatalogFilter.CatalogResult.EMPTY;
            return;
        }
        var opts = ItemListFeature.config.toFilterOptions();
        var prices = ItemListFeature.prices();
        String q = query;
        long seq = ++searchSequence;
        SEARCH_EXECUTOR.submit(() -> {
            if (seq != searchSequence) return;
            var result = NeuCatalogFilter.compute(data, index, q, opts, prices);
            if (seq == searchSequence) {
                catalog = result;
            }
        });
    }

    private static void updateGeometry(Screen screen) {
        long now = System.nanoTime();
        float dt = lastFrameNs == 0 ? 0.016f : Math.min(0.1f, (now - lastFrameNs) / 1_000_000_000f);
        lastFrameNs = now;

        if (!ItemListFeature.config.openWhenSearching && searchHighlightActive()) {
            paneOpen = false;
        }
        float target = paneOpen ? 1f : 0f;
        float speed = 11f * dt;
        paneSlide =
                paneSlide < target
                        ? Math.min(target, paneSlide + speed)
                        : Math.max(target, paneSlide - speed);

        var cfg = ItemListFeature.config;
        int pad = cfg.panePadding;
        gridSpacing = Math.clamp(cfg.itemSpacing, 0, 12);
        gridCell = ITEM_SIZE + gridSpacing;
        int maxPaneW = Math.max(148, screen.width - pad * 2);
        int maxPaneH = Math.max(140, screen.height - pad * 2);

        // Compute width: explicit gridColumns overrides paneWidthMult while respecting screen
        // limits
        if (cfg.gridColumns > 0) {
            int desiredGridW = cfg.gridColumns * gridCell - gridSpacing;
            paneW =
                    Math.clamp(
                            desiredGridW + 12,
                            136,
                            Math.min(maxPaneW, Math.max(148, (int) (screen.width * 0.68f))));
        } else {
            paneW =
                    Math.clamp(
                            Math.round(screen.width / 3f * cfg.paneWidthMult),
                            136,
                            Math.min(maxPaneW, Math.max(148, (int) (screen.width * 0.48f))));
        }

        // Fixed vertical chrome: top nav (6 + 14 + 5) + bottom sort/filter bar (16 + 5) + very
        // bottom search row (16 + 6)
        int topChrome = 6 + 14 + 6;
        int bottomChrome = 6 + 16 + 5 + 16 + 6;
        if (cfg.gridRows > 0) {
            int desiredGridH = cfg.gridRows * gridCell - gridSpacing;
            paneH = Math.clamp(topChrome + desiredGridH + bottomChrome, 140, maxPaneH);
            paneY = Math.max(pad, (screen.height - paneH) / 2);
        } else {
            paneH = maxPaneH;
            paneY = pad;
        }
        paneX = Math.round(screen.width - (paneW + pad) * paneSlide);

        // Edge open arrow tab
        tabArrowW = 14;
        tabArrowH = 44;
        tabArrowX = screen.width - tabArrowW;
        tabArrowY = (screen.height - tabArrowH) / 2;

        int innerX = paneX + 6;
        int innerW = paneW - 12;
        int btn = 16;

        // Top row: [Prev] [Page X/Y] [Next] [›]
        navY = paneY + 6;
        navH = 14;
        collapseBtnX = innerX + innerW - 14;
        collapseBtnY = navY;
        int navRight = collapseBtnX - 3;
        int navInnerW = Math.max(48, navRight - innerX);
        prevBtnW = Math.min(34, Math.max(18, navInnerW / 4));
        nextBtnW = prevBtnW;
        prevBtnX = innerX;
        prevBtnY = navY;
        nextBtnX = navRight - nextBtnW;
        nextBtnY = navY;

        // Very bottom row: [⚙] [SearchBox] [S] (anchored to bottom-right even when collapsed)
        searchH = 16;
        if (paneSlide > 0.05f) {
            searchY = paneY + paneH - searchH - 6;
            settingsBtnX = innerX;
            settingsBtnY = searchY;
            searchModeBtnX = innerX + innerW - btn;
            searchModeBtnY = searchY;
            searchX = settingsBtnX + btn + 3;
            searchW = Math.max(40, searchModeBtnX - searchX - 3);
        } else {
            int barW = Math.min(Math.max(140, paneW), screen.width - pad * 2);
            int barX = screen.width - barW - pad;
            searchY = screen.height - searchH - Math.max(4, pad);
            settingsBtnX = barX;
            settingsBtnY = searchY;
            searchModeBtnX = barX + barW - btn;
            searchModeBtnY = searchY;
            searchX = settingsBtnX + btn + 3;
            searchW = Math.max(40, searchModeBtnX - searchX - 3);
        }

        // Sort & filter bar directly above the bottom search bar
        int iconCount = SORT_MODES.length + FILTER_MODES.length; // 10 icons
        int availableBottom = innerW - 6;
        int iconGap = innerW < iconCount * 14 + 4 ? 1 : 2;
        sortBtnSize = Math.clamp((availableBottom - (iconCount - 1) * iconGap) / iconCount, 11, 16);
        sortBtnStep = sortBtnSize + iconGap;
        bottomBarY = searchY - sortBtnSize - 6;

        // Center grid between top nav bar and bottom sort/filter bar
        int availGridW = Math.max(gridCell, innerW);
        int gridAreaTop = navY + navH + 6;
        int availGridH = Math.max(gridCell, bottomBarY - gridAreaTop - 5);
        int maxFitCols = Math.max(1, (availGridW + gridSpacing) / gridCell);
        int maxFitRows = Math.max(1, (availGridH + gridSpacing) / gridCell);
        gridCols = cfg.gridColumns > 0 ? Math.min(cfg.gridColumns, maxFitCols) : maxFitCols;
        gridRows = cfg.gridRows > 0 ? Math.min(cfg.gridRows, maxFitRows) : maxFitRows;
        gridX = innerX + (availGridW - (gridCols * gridCell - gridSpacing)) / 2;
        gridY = gridAreaTop + (availGridH - (gridRows * gridCell - gridSpacing)) / 2;

        // Ensure EditBox matches current screen and geometry
        var mc = Minecraft.getInstance();
        if (searchBox == null || searchOwner != screen) {
            searchOwner = screen;
            searchBox =
                    new UiTheme.RoundedEditBox(
                            mc.font,
                            searchX,
                            searchY,
                            searchW,
                            searchH,
                            ItemListFeature.label("搜索物品…", "Search items…"));
            searchBox.setMaxLength(128);
            searchBox.setValue(query);
            searchBox.setResponder(ItemListOverlay::setQuery);
            searchBox.setHint(ItemListFeature.label("搜索物品 / 计算…", "Search / Calc…"));
        }
        searchBox.setRectangle(searchW, searchH, searchX, searchY);
    }

    private static int pageSize() {
        return Math.max(1, gridCols * gridRows);
    }

    private static int maxPages() {
        int count = catalog.visibleIds().size();
        return count == 0 ? 1 : (int) Math.ceil(count / (double) pageSize());
    }

    public static boolean hit(Screen screen, double x, double y) {
        if (ItemInfoPane.hit(screen, x, y)) return true;
        if (!activeFor(screen)) return false;
        if (subgroupItems != null
                && inside(x, y, subgroupBarX - 2, subgroupBarY - 2, subgroupBarW + 4, 22)) {
            return true;
        }
        if (paneSlide > 0.02f && inside(x, y, paneX, paneY, paneW, paneH)) return true;
        if (inside(
                x,
                y,
                settingsBtnX - 2,
                searchY - 2,
                (searchModeBtnX + 16) - settingsBtnX + 4,
                searchH + 4)) {
            return true;
        }
        if (!paneOpen
                && ItemListFeature.config.tabOpen
                && inside(x, y, tabArrowX, tabArrowY, tabArrowW, tabArrowH)) {
            return true;
        }
        return false;
    }

    public static void render(Screen screen, GuiGraphicsExtractor g, int mx, int my, float delta) {
        queuedItemTooltipId = null;
        queuedSimpleTooltip = null;
        if (!activeFor(screen)) return;

        ensureCatalogFresh();
        updateGeometry(screen);
        UiTheme.apply();

        // Left-side InfoPane (renders independently when open)
        ItemInfoPane.render(screen, g, mx, my, delta);

        var mc = Minecraft.getInstance();
        var font = mc.font;
        boolean zh = ItemListFeature.isZh();
        var cfg = ItemListFeature.config;

        // Right-edge hover arrow tab when collapsed (keep bottom search bar visible!)
        if (!paneOpen && paneSlide < 0.05f) {
            if (cfg.tabOpen) {
                boolean tabHover = inside(mx, my, tabArrowX, tabArrowY, tabArrowW, tabArrowH);
                NativeUi.rounded(
                        g,
                        tabArrowX,
                        tabArrowY,
                        tabArrowW + 4,
                        tabArrowH,
                        4,
                        tabHover ? 0xcc2a2e39 : 0x8015171d,
                        false);
                NativeUi.rounded(
                        g,
                        tabArrowX,
                        tabArrowY,
                        tabArrowW + 4,
                        tabArrowH,
                        4,
                        tabHover ? UiTheme.ACCENT : UiTheme.BORDER,
                        true);
                g.centeredText(
                        font,
                        "◀",
                        tabArrowX + tabArrowW / 2,
                        tabArrowY + (tabArrowH - 8) / 2,
                        tabHover ? UiTheme.ACCENT : UiTheme.TEXT);
                if (tabHover) paneOpen = true;
            }
            renderBottomSearchRow(g, font, mx, my, delta);
            return;
        }
        if (paneSlide <= 0.02f) return;

        // Main panel backdrop (respects backgroundOpacity)
        int bgColor = cfg.resolvedBackgroundColor();
        int borderColor = cfg.resolvedBorderColor(UiTheme.BORDER);
        if ((bgColor >>> 24) > 0)
            NativeUi.rounded(g, paneX, paneY, paneW, paneH, 6, bgColor, false);
        if ((borderColor >>> 24) > 0)
            NativeUi.rounded(g, paneX, paneY, paneW, paneH, 6, borderColor, true);

        // Top row: pagination + collapse button
        boolean hoverCollapse = inside(mx, my, collapseBtnX, collapseBtnY, 14, navH);
        int maxP = maxPages();
        if (page >= maxP) page = maxP - 1;
        if (page < 0) page = 0;

        boolean hoverPrev = inside(mx, my, prevBtnX, prevBtnY, prevBtnW, navH);
        boolean hoverNext = inside(mx, my, nextBtnX, nextBtnY, nextBtnW, navH);
        drawIconBtn(
                g, font, prevBtnX, prevBtnY, prevBtnW, navH, zh ? "上页" : "Prev", false, hoverPrev);
        drawIconBtn(
                g, font, nextBtnX, nextBtnY, nextBtnW, navH, zh ? "下页" : "Next", false, hoverNext);
        drawIconBtn(g, font, collapseBtnX, collapseBtnY, 14, navH, "›", false, hoverCollapse);

        String centerNav;
        if (ItemListFeature.busy()) {
            centerNav =
                    ItemListFeature.total() > 0
                            ? (ItemListFeature.converted() + "/" + ItemListFeature.total())
                            : (zh ? "加载中…" : "Loading…");
        } else {
            centerNav = (page + 1) + "/" + maxP;
        }
        int navMidX = (prevBtnX + prevBtnW + nextBtnX) / 2;
        int navBoxW = Math.max(20, nextBtnX - (prevBtnX + prevBtnW) - 6);
        int barFill = cfg.resolvedSlotColor();
        if ((barFill >>> 24) > 0)
            NativeUi.rounded(g, prevBtnX + prevBtnW + 3, navY, navBoxW, navH, 3, barFill, false);
        g.centeredText(font, centerNav, navMidX, navY + 3, UiTheme.TEXT);

        // Item grid
        var visibleIds = catalog.visibleIds();
        var subgroups = catalog.subgroups();
        int ps = pageSize();
        int startIndex = page * ps;
        String hoveredSlotId = null;
        int hoveredSlotX = 0, hoveredSlotY = 0;

        for (int idx = 0; idx < ps; idx++) {
            int dataIdx = startIndex + idx;
            if (dataIdx >= visibleIds.size()) break;
            String id = visibleIds.get(dataIdx);
            int col = idx % gridCols;
            int row = idx / gridCols;
            int sx = gridX + col * gridCell;
            int sy = gridY + row * gridCell;
            boolean isFav = ItemListFeature.isFavourite(id);
            boolean hasChildren = subgroups.containsKey(id);
            boolean isHover =
                    subgroupItems == null
                            && inside(mx, my, sx - 1, sy - 1, ITEM_SIZE + 2, ITEM_SIZE + 2);

            drawItemSlotBg(g, sx, sy, isFav, isHover, cfg);
            var stack = ItemListFeature.stackFor(id);
            g.item(stack, sx, sy);

            if (hasChildren) {
                // Crisp '+' corner badge indicating collapsed parent variants
                g.fill(
                        sx + ITEM_SIZE - 5,
                        sy + ITEM_SIZE - 5,
                        sx + ITEM_SIZE + 1,
                        sy + ITEM_SIZE + 1,
                        0xcc15171d);
                g.fill(
                        sx + ITEM_SIZE - 3,
                        sy + ITEM_SIZE - 4,
                        sx + ITEM_SIZE - 2,
                        sy + ITEM_SIZE,
                        0xffffcc55);
                g.fill(
                        sx + ITEM_SIZE - 5,
                        sy + ITEM_SIZE - 2,
                        sx + ITEM_SIZE,
                        sy + ITEM_SIZE - 1,
                        0xffffcc55);
            }

            if (isHover) {
                hoveredSlotId = id;
                hoveredSlotX = sx;
                hoveredSlotY = sy;
            }
        }

        // Handle subgroup popup open/dismiss lifecycle
        if (subgroupItems != null) {
            boolean overAnchor =
                    inside(
                            mx,
                            my,
                            subgroupAnchorX - 2,
                            subgroupAnchorY - 2,
                            ITEM_SIZE + 4,
                            ITEM_SIZE + 4);
            boolean overBar =
                    inside(mx, my, subgroupBarX - 2, subgroupBarY - 2, subgroupBarW + 4, 22);
            if (!overAnchor && !overBar) {
                clearSubgroup();
            }
        }
        if (subgroupItems == null) {
            if (hoveredSlotId != null && subgroups.containsKey(hoveredSlotId)) {
                if (!hoveredSlotId.equals(pendingSubgroupId)) {
                    pendingSubgroupId = hoveredSlotId;
                    pendingSubgroupSinceMs = System.currentTimeMillis();
                } else if (System.currentTimeMillis() - pendingSubgroupSinceMs
                        >= SUBGROUP_HOVER_DELAY_MS) {
                    var children = subgroups.get(hoveredSlotId);
                    var list = new ArrayList<String>(children.size() + 1);
                    list.add(hoveredSlotId);
                    list.addAll(children);
                    subgroupParentId = hoveredSlotId;
                    subgroupItems = list;
                    subgroupAnchorX = hoveredSlotX;
                    subgroupAnchorY = hoveredSlotY;
                    subgroupBarW = list.size() * 18 + 2;
                    subgroupBarX =
                            Math.clamp(
                                    hoveredSlotX, 4, Math.max(4, screen.width - subgroupBarW - 4));
                    subgroupBarY = hoveredSlotY + ITEM_SIZE + 3;
                    if (subgroupBarY + 20 > screen.height - 4) {
                        subgroupBarY = Math.max(4, hoveredSlotY - 21);
                    }
                }
            } else {
                pendingSubgroupId = null;
            }
        }

        // Render active subgroup popup bar above grid
        if (subgroupItems != null) {
            NativeUi.rounded(
                    g,
                    subgroupBarX - 2,
                    subgroupBarY - 2,
                    subgroupBarW + 4,
                    22,
                    4,
                    0xf0181b24,
                    false);
            NativeUi.rounded(
                    g,
                    subgroupBarX - 2,
                    subgroupBarY - 2,
                    subgroupBarW + 4,
                    22,
                    4,
                    UiTheme.ACCENT,
                    true);
            for (int i = 0; i < subgroupItems.size(); i++) {
                String cid = subgroupItems.get(i);
                int cx = subgroupBarX + 1 + i * 18;
                int cy = subgroupBarY + 1;
                boolean cHover = inside(mx, my, cx - 1, cy - 1, 18, 18);
                drawItemSlotBg(g, cx, cy, ItemListFeature.isFavourite(cid), cHover, cfg);
                g.item(ItemListFeature.stackFor(cid), cx, cy);
                if (cHover) {
                    queuedItemTooltipId = cid;
                    queuedTipX = mx;
                    queuedTipY = my;
                }
            }
        } else if (hoveredSlotId != null) {
            queuedItemTooltipId = hoveredSlotId;
            queuedTipX = mx;
            queuedTipY = my;
        }

        // Bottom sort (left) & filter (right) bar (above the bottom search bar)
        int innerX = paneX + 6;
        int innerRight = paneX + paneW - 6;
        if ((barFill >>> 24) > 0) {
            NativeUi.rounded(
                    g,
                    innerX - 1,
                    bottomBarY - 2,
                    innerRight - innerX + 2,
                    sortBtnSize + 4,
                    3,
                    barFill,
                    false);
        }

        var currentSort = NeuCatalogFilter.SortMode.parse(cfg.sortMode);
        var currentFilter = NeuCatalogFilter.FilterMode.parse(cfg.filterMode);
        String hoveredControlKey = "";
        List<Component> hoveredControlTip = null;

        for (int i = 0; i < SORT_MODES.length; i++) {
            var mode = SORT_MODES[i];
            int bx = innerX + i * sortBtnStep;
            int by = bottomBarY;
            boolean active = mode == currentSort;
            boolean hover = inside(mx, my, bx, by, sortBtnSize, sortBtnSize);
            boolean asc = cfg.ascendingFor(mode);
            int fill =
                    active
                            ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.38f)
                            : (hover
                                    ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.2f)
                                    : UiTheme.CARD);
            NativeUi.rounded(g, bx, by, sortBtnSize, sortBtnSize, 2, fill, false);
            if (active || hover)
                NativeUi.rounded(g, bx, by, sortBtnSize, sortBtnSize, 2, UiTheme.ACCENT, true);
            g.centeredText(
                    font,
                    SORT_GLYPHS[i],
                    bx + sortBtnSize / 2,
                    by + (sortBtnSize - 8) / 2,
                    active ? 0xffffffff : UiTheme.TEXT);
            g.text(
                    font,
                    asc ? "↑" : "↓",
                    bx + sortBtnSize - 5,
                    by - 1,
                    active ? 0xffffcc55 : UiTheme.MUTED,
                    false);
            if (hover) {
                hoveredControlKey = "sort_" + mode.name();
                hoveredControlTip =
                        List.of(
                                Component.literal(
                                                sortLabel(mode, zh)
                                                        + " ("
                                                        + (asc
                                                                ? (zh ? "升序" : "Asc")
                                                                : (zh ? "降序" : "Desc"))
                                                        + ")")
                                        .withColor(0xffffffff),
                                Component.literal(
                                                zh
                                                        ? "左键选择 / 右键切换升降序"
                                                        : "LMB: Select / RMB: Flip order")
                                        .withColor(0xffaaaaaa));
            }
        }

        for (int i = 0; i < FILTER_MODES.length; i++) {
            var mode = FILTER_MODES[i];
            int bx = innerRight - sortBtnSize - (FILTER_MODES.length - 1 - i) * sortBtnStep;
            int by = bottomBarY;
            boolean active = mode == currentFilter;
            boolean hover = inside(mx, my, bx, by, sortBtnSize, sortBtnSize);
            int fill =
                    active
                            ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.38f)
                            : (hover
                                    ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.2f)
                                    : UiTheme.CARD);
            NativeUi.rounded(g, bx, by, sortBtnSize, sortBtnSize, 2, fill, false);
            if (active || hover)
                NativeUi.rounded(g, bx, by, sortBtnSize, sortBtnSize, 2, UiTheme.ACCENT, true);
            float sc = (sortBtnSize - 2) / 16f;
            g.pose().pushMatrix();
            g.pose().translate(bx + 1, by + 1);
            g.pose().scale(sc, sc);
            g.item(filterIcons()[i], 0, 0);
            g.pose().popMatrix();
            if (hover) {
                hoveredControlKey = "filter_" + mode.name();
                hoveredControlTip =
                        List.of(Component.literal(filterLabel(mode, zh)).withColor(0xffffffff));
            }
        }

        // Very bottom search row: [⚙] [SearchBox] [S]
        renderBottomSearchRow(g, font, mx, my, delta);

        boolean hoverSettings = inside(mx, my, settingsBtnX, settingsBtnY, 16, 16);
        boolean hoverSearchMode = inside(mx, my, searchModeBtnX, searchModeBtnY, 16, 16);
        if (hoverSettings) {
            hoveredControlKey = "settings";
            hoveredControlTip =
                    List.of(Component.literal(zh ? "打开物品百科设置" : "Open Item List Settings"));
        } else if (hoverSearchMode) {
            boolean searchOn = searchModeOn();
            hoveredControlKey = "search_mode";
            hoveredControlTip =
                    List.of(
                            Component.literal(
                                            zh
                                                    ? "背包搜索高亮模式 (" + (searchOn ? "开" : "关") + ")"
                                                    : "Inventory Search Highlight ("
                                                            + (searchOn ? "ON" : "OFF")
                                                            + ")")
                                    .withColor(searchOn ? 0xffffcc55 : 0xffffffff),
                            Component.literal(
                                            zh
                                                    ? "高亮背包中匹配的物品（也可双击搜索框切换）"
                                                    : "Dims non-matching inventory slots (or"
                                                            + " double-click search bar)")
                                    .withColor(0xffaaaaaa));
        } else if (hoverCollapse) {
            hoveredControlKey = "collapse";
            hoveredControlTip = List.of(Component.literal(zh ? "收起物品百科面板" : "Collapse Item List"));
        }

        if (!hoveredControlKey.isEmpty()) {
            if (!hoveredControlKey.equals(lastControlTooltipKey)) {
                lastControlTooltipKey = hoveredControlKey;
                controlHoverSinceMs = System.currentTimeMillis();
            } else if (System.currentTimeMillis() - controlHoverSinceMs > 250
                    && queuedItemTooltipId == null) {
                queuedSimpleTooltip = hoveredControlTip;
                queuedTipX = mx;
                queuedTipY = my;
            }
        } else {
            lastControlTooltipKey = "";
        }
    }

    /** Called right before GuiGraphicsExtractor.extractDeferredElements in ScreenMixin. */
    public static void renderTooltip(Screen screen, GuiGraphicsExtractor g, int mx, int my) {
        if (!activeFor(screen)) return;
        var mc = Minecraft.getInstance();
        if (queuedItemTooltipId != null) {
            var stack = ItemListFeature.stackFor(queuedItemTooltipId);
            if (!stack.isEmpty()) {
                var lines = new ArrayList<>(Screen.getTooltipFromItem(mc, stack));
                if (ItemListFeature.config.tooltipHints) {
                    boolean zh = ItemListFeature.isZh();
                    var data = ItemListFeature.data();
                    boolean hasRecipe =
                            data != null
                                    && !data.recipesByOutput
                                            .getOrDefault(queuedItemTooltipId, List.of())
                                            .isEmpty();
                    boolean hasUsage =
                            data != null
                                    && !data.usagesByInput
                                            .getOrDefault(queuedItemTooltipId, List.of())
                                            .isEmpty();
                    lines.add(Component.empty());
                    if (ShardRecipes.useFusion(data, queuedItemTooltipId, false)) {
                        lines.add(
                                Component.literal(zh ? "左键 / R  查看融合配方" : "LMB / R  View fusion")
                                        .withColor(0xffffdd55));
                    } else if (hasRecipe) {
                        lines.add(
                                Component.literal(zh ? "左键 / R : 查看配方" : "LMB / R : View recipe")
                                        .withColor(0xffffdd55));
                    }
                    if (hasUsage) {
                        lines.add(
                                Component.literal(zh ? "U : 查看用途" : "U : View usages")
                                        .withColor(0xffffdd55));
                    }
                    if (ItemListFeature.config.shiftClickPriceTrend
                            && !"SKYBLOCK_MENU".equals(queuedItemTooltipId)) {
                        lines.add(
                                Component.literal(
                                                zh
                                                        ? "Shift + 左键 : 查看价格趋势"
                                                        : "Shift + LMB : Price trend")
                                        .withColor(0xff55e6ff));
                    }
                    lines.add(
                            Component.literal(
                                            ItemListFeature.config.rightClickWiki
                                                    ? (zh ? "右键 : 打开 Wiki" : "RMB : Open Wiki")
                                                    : (zh ? "右键 : 查看物品详情" : "RMB : View item info"))
                                    .withColor(0xffffdd55));
                    lines.add(
                            Component.literal(
                                            ItemListFeature.isFavourite(queuedItemTooltipId)
                                                    ? (zh
                                                            ? "F : 取消收藏  |  中键 : 背包定位"
                                                            : "F : Unfavourite  |  MMB : Locate in"
                                                                    + " inventory")
                                                    : (zh
                                                            ? "F : 收藏置顶  |  中键 : 背包定位"
                                                            : "F : Favourite  |  MMB : Locate in"
                                                                    + " inventory"))
                                    .withColor(0xffaaaaaa));
                }
                g.setTooltipForNextFrame(
                        mc.font,
                        lines,
                        stack.getTooltipImage(),
                        queuedTipX,
                        queuedTipY,
                        stack.get(DataComponents.TOOLTIP_STYLE));
            }
            queuedItemTooltipId = null;
            return;
        }
        if (queuedSimpleTooltip != null) {
            g.setComponentTooltipForNextFrame(mc.font, queuedSimpleTooltip, queuedTipX, queuedTipY);
            queuedSimpleTooltip = null;
        }
    }

    public static boolean click(Screen screen, MouseButtonEvent event, boolean twice) {
        if (ItemInfoPane.click(screen, event)) return true;
        if (!activeFor(screen)) return false;

        double mx = event.x(), my = event.y();
        int btn = event.button();
        var mc = Minecraft.getInstance();
        boolean shiftHeld = event.hasShiftDown() || (mc != null && mc.hasShiftDown());

        // Always allow interacting with the bottom search row even when collapsed
        boolean hitSearch = searchBox != null && inside(mx, my, searchX, searchY, searchW, searchH);
        if (searchBox != null && !hitSearch) {
            searchBox.setFocused(false);
        }
        if (hitSearch && searchBox != null) {
            if (!paneOpen && (ItemListFeature.config.openWhenSearching || !searchHighlightActive()))
                paneOpen = true;
            searchBox.setFocused(true);
            if (btn == InputConstants.MOUSE_BUTTON_RIGHT) {
                setQuery("");
                playClick();
                return true;
            }
            if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
                long now = System.currentTimeMillis();
                if (now - lastSearchBoxClickMs < 300) {
                    searchState.toggle(query, ItemListFeature.config.autoTurnOffSearchMode, now);
                    playClick();
                } else {
                    searchState.onSearchBarInteracted(query, now);
                }
                lastSearchBoxClickMs = now;
                searchBox.mouseClicked(event, twice);
                return true;
            }
            return true;
        }
        if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
            if (inside(mx, my, settingsBtnX, settingsBtnY, 16, 16)) {
                playClick();
                Minecraft.getInstance().gui.setScreen(new LusScreen("itemlist", null, false, ""));
                return true;
            }
            if (inside(mx, my, searchModeBtnX, searchModeBtnY, 16, 16)) {
                searchState.toggle(
                        query,
                        ItemListFeature.config.autoTurnOffSearchMode,
                        System.currentTimeMillis());
                playClick();
                return true;
            }
        }

        // Click on collapsed edge arrow tab
        if (!paneOpen) {
            if (ItemListFeature.config.tabOpen
                    && inside(mx, my, tabArrowX, tabArrowY, tabArrowW, tabArrowH)) {
                paneOpen = true;
                playClick();
                return true;
            }
            if (btn == InputConstants.MOUSE_BUTTON_MIDDLE) {
                String hovered = resolveHoveredItemId(screen, mx, my);
                if (hovered != null && !hovered.isEmpty()) {
                    selectItemForSearch(hovered);
                    playClick();
                    return true;
                }
            }
            return false;
        }

        // Subgroup popup click
        if (subgroupItems != null
                && inside(mx, my, subgroupBarX - 2, subgroupBarY - 2, subgroupBarW + 4, 22)) {
            for (int i = 0; i < subgroupItems.size(); i++) {
                int cx = subgroupBarX + 1 + i * 18;
                int cy = subgroupBarY + 1;
                if (inside(mx, my, cx - 1, cy - 1, 18, 18)) {
                    handleItemClick(subgroupItems.get(i), btn, shiftHeld);
                    return true;
                }
            }
            return true;
        }

        // Click outside panel: handle middle-click Select Item on container/HUD slots, else pass
        // through
        if (!inside(mx, my, paneX, paneY, paneW, paneH)) {
            if (btn == InputConstants.MOUSE_BUTTON_MIDDLE) {
                String hovered = resolveHoveredItemId(screen, mx, my);
                if (hovered != null && !hovered.isEmpty()) {
                    selectItemForSearch(hovered);
                    playClick();
                    return true;
                }
            }
            return false;
        }

        if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
            if (inside(mx, my, collapseBtnX, collapseBtnY, 14, navH)) {
                paneOpen = false;
                clearSubgroup();
                playClick();
                return true;
            }
            if (inside(mx, my, prevBtnX, prevBtnY, prevBtnW, navH)) {
                stepPage(-1);
                playClick();
                return true;
            }
            if (inside(mx, my, nextBtnX, nextBtnY, nextBtnW, navH)) {
                stepPage(1);
                playClick();
                return true;
            }
        }

        // Bottom sort/filter clicks
        int innerX = paneX + 6;
        int innerRight = paneX + paneW - 6;
        if (my >= bottomBarY && my <= bottomBarY + sortBtnSize) {
            for (int i = 0; i < SORT_MODES.length; i++) {
                int bx = innerX + i * sortBtnStep;
                if (mx >= bx && mx <= bx + sortBtnSize) {
                    var mode = SORT_MODES[i];
                    if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
                        ItemListFeature.config.sortMode = mode.name();
                    } else if (btn == InputConstants.MOUSE_BUTTON_RIGHT) {
                        ItemListFeature.config.toggleAscending(mode);
                    }
                    ItemListFeature.config.save();
                    ItemListFeature.bumpCatalog();
                    playClick();
                    return true;
                }
            }
            for (int i = 0; i < FILTER_MODES.length; i++) {
                int bx = innerRight - sortBtnSize - (FILTER_MODES.length - 1 - i) * sortBtnStep;
                if (mx >= bx && mx <= bx + sortBtnSize) {
                    ItemListFeature.config.filterMode = FILTER_MODES[i].name();
                    ItemListFeature.config.save();
                    page = 0;
                    clearSubgroup();
                    ItemListFeature.bumpCatalog();
                    playClick();
                    return true;
                }
            }
        }

        // Grid item click
        String clickedId = gridItemAt(mx, my);
        if (clickedId != null) {
            handleItemClick(clickedId, btn, shiftHeld);
            return true;
        }
        return true;
    }

    private static void handleItemClick(String neuId, int button, boolean shiftHeld) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            if (shiftHeld && ItemListFeature.config.shiftClickPriceTrend) {
                if (ItemListFeature.openPriceHistory(neuId)) playClick();
                return;
            }
            if (ItemListFeature.openItemAction(neuId)) playClick();
        } else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            ItemListFeature.openInfoOrWiki(neuId);
            playClick();
        } else if (button == InputConstants.MOUSE_BUTTON_MIDDLE) {
            selectItemForSearch(neuId);
            playClick();
        }
    }

    public static boolean drag(Screen screen, MouseButtonEvent event) {
        return focused() || hit(screen, event.x(), event.y());
    }

    public static boolean release(Screen screen, MouseButtonEvent event) {
        return focused() || hit(screen, event.x(), event.y());
    }

    public static boolean scroll(Screen screen, double x, double y, double vertical) {
        if (ItemInfoPane.scroll(screen, x, y, vertical)) return true;
        if (!activeFor(screen) || !paneOpen) return false;
        if (inside(x, y, paneX, paneY, paneW, paneH)) {
            stepPage(vertical > 0 ? -1 : 1);
            return true;
        }
        return false;
    }

    public static boolean key(Screen screen, KeyEvent event) {
        if (!ItemListFeature.config.enabled) return false;

        // Global toggle display keybind (works even when temporarily hidden)
        if (!focused()
                && ItemListFeature.keyToggle != null
                && !ItemListFeature.keyToggle.isUnbound()
                && ItemListFeature.keyToggle.matches(event)) {
            temporarilyDisabled = !temporarilyDisabled;
            if (temporarilyDisabled) {
                ItemInfoPane.close();
                clearSubgroup();
            }
            return true;
        }

        if (!activeFor(screen)) return handleGlobalHotkeys(screen, event);

        // Ctrl+F focuses search bar and opens pane
        if (event.hasControlDown() && event.key() == InputConstants.KEY_F) {
            if (!paneOpen) paneOpen = true;
            updateGeometry(screen);
            if (searchBox != null) {
                searchBox.setFocused(!searchBox.isFocused());
                return true;
            }
        }

        // While search box is focused, consume typing / Enter calculation / Escape
        if (focused() && searchBox != null) {
            if (event.key() == InputConstants.KEY_ESCAPE) {
                searchBox.setFocused(false);
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN && !calculation.isEmpty()) {
                String res = calculation;
                setQuery(res);
                Minecraft.getInstance().keyboardHandler.setClipboard(res);
                playClick();
                return true;
            }
            searchBox.keyPressed(event);
            return true;
        }

        if (ItemInfoPane.key(event)) return true;

        if (ItemListFeature.keyClosePanes != null
                && !ItemListFeature.keyClosePanes.isUnbound()
                && ItemListFeature.keyClosePanes.matches(event)) {
            paneOpen = false;
            ItemInfoPane.close();
            clearSubgroup();
            return true;
        }

        return handleGlobalHotkeys(screen, event);
    }

    /**
     * Handles R / U / F / AH-BZ / Give hotkeys on hovered items (Item List, Container slots,
     * Storage, HUD).
     */
    public static boolean handleGlobalHotkeys(Screen screen, KeyEvent event) {
        if (!ItemListFeature.config.enabled
                || focused()
                || dev.sanctuaryorbs.storage.InventorySearch.focused()) return false;
        if (screen == null || screen.getFocused() instanceof EditBox) return false;

        var mc = Minecraft.getInstance();
        double mx = mc.mouseHandler.xpos() * screen.width / mc.getWindow().getScreenWidth();
        double my = mc.mouseHandler.ypos() * screen.height / mc.getWindow().getScreenHeight();
        String hoveredId = resolveHoveredItemId(screen, mx, my);
        if (hoveredId == null || hoveredId.isEmpty()) return false;

        if (ItemListFeature.keyRecipe != null
                && !ItemListFeature.keyRecipe.isUnbound()
                && ItemListFeature.keyRecipe.matches(event)) {
            return ItemListFeature.openRecipesDebounced(hoveredId);
        }
        if (ItemListFeature.keyUsage != null
                && !ItemListFeature.keyUsage.isUnbound()
                && ItemListFeature.keyUsage.matches(event)) {
            return ItemListFeature.openUsagesDebounced(hoveredId);
        }
        if (ItemListFeature.keyFavourite != null
                && !ItemListFeature.keyFavourite.isUnbound()
                && ItemListFeature.keyFavourite.matches(event)) {
            ItemListFeature.toggleFavourite(hoveredId);
            playClick();
            return true;
        }
        if (ItemListFeature.keyAhBz != null
                && !ItemListFeature.keyAhBz.isUnbound()
                && ItemListFeature.keyAhBz.matches(event)) {
            ItemListFeature.openAhBz(hoveredId, ItemListFeature.stackFor(hoveredId));
            return true;
        }
        if (ItemListFeature.keyGive != null
                && !ItemListFeature.keyGive.isUnbound()
                && ItemListFeature.keyGive.matches(event)) {
            return ItemListFeature.giveCreative(hoveredId);
        }
        return false;
    }

    public static boolean character(Screen screen, CharacterEvent event) {
        return activeFor(screen) && focused() && searchBox != null && searchBox.charTyped(event);
    }

    private static String resolveHoveredItemId(Screen screen, double mx, double my) {
        if (activeFor(screen) && paneOpen) {
            if (subgroupItems != null
                    && inside(mx, my, subgroupBarX - 2, subgroupBarY - 2, subgroupBarW + 4, 22)) {
                for (int i = 0; i < subgroupItems.size(); i++) {
                    int cx = subgroupBarX + 1 + i * 18;
                    int cy = subgroupBarY + 1;
                    if (inside(mx, my, cx - 1, cy - 1, 18, 18)) return subgroupItems.get(i);
                }
            }
            String gridId = gridItemAt(mx, my);
            if (gridId != null) return gridId;
        }
        if (screen instanceof AbstractContainerScreen<?> container
                && !StorageOverlay.owns(screen)) {
            var slot = ((dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor) container).lus$hovered(mx, my);
            if (slot != null && slot.hasItem()) {
                String id = ItemIdentity.neuId(slot.getItem());
                if (!id.isEmpty()) return id;
            }
        }
        var hudStack = ItemListFeature.hovered(screen, mx, my);
        if (!hudStack.isEmpty()) {
            String id = ItemIdentity.neuId(hudStack);
            if (!id.isEmpty()) return id;
        }
        return null;
    }

    private static String gridItemAt(double mx, double my) {
        if (gridCell <= 0 || gridCols <= 0 || gridRows <= 0) return null;
        if (mx < gridX - 1 || my < gridY - 1) return null;
        int col = (int) Math.floor((mx - (gridX - 1)) / gridCell);
        int row = (int) Math.floor((my - (gridY - 1)) / gridCell);
        if (col < 0 || col >= gridCols || row < 0 || row >= gridRows) return null;
        int sx = gridX + col * gridCell;
        int sy = gridY + row * gridCell;
        if (!inside(mx, my, sx - 1, sy - 1, ITEM_SIZE + 2, ITEM_SIZE + 2)) return null;
        int dataIdx = page * pageSize() + row * gridCols + col;
        var visibleIds = catalog.visibleIds();
        return dataIdx >= 0 && dataIdx < visibleIds.size() ? visibleIds.get(dataIdx) : null;
    }

    private static void stepPage(int delta) {
        int maxP = maxPages();
        if (maxP <= 1) return;
        page = Math.floorMod(page + delta, maxP);
        clearSubgroup();
    }

    private static void renderBottomSearchRow(
            GuiGraphicsExtractor g,
            net.minecraft.client.gui.Font font,
            int mx,
            int my,
            float delta) {
        boolean hoverSettings = inside(mx, my, settingsBtnX, settingsBtnY, 16, 16);
        boolean hoverSearchMode = inside(mx, my, searchModeBtnX, searchModeBtnY, 16, 16);
        boolean searchOn = searchModeOn();
        drawIconBtn(g, font, settingsBtnX, settingsBtnY, 16, 16, "⚙", false, hoverSettings);
        drawIconBtn(
                g, font, searchModeBtnX, searchModeBtnY, 16, 16, "S", searchOn, hoverSearchMode);
        if (searchBox != null) {
            searchBox.extractRenderState(g, mx, my, delta);
            if (searchHighlightActive()) {
                NativeUi.rounded(
                        g, searchX - 1, searchY - 1, searchW + 2, searchH + 2, 3, 0xffffc83d, true);
            }
            if (!calculation.isEmpty()) {
                String calcLabel = "= " + calculation;
                int cw = font.width(calcLabel);
                if (cw + 8 < searchW) {
                    g.text(
                            font,
                            calcLabel,
                            searchX + searchW - cw - 4,
                            searchY + 4,
                            0xff55ff55,
                            true);
                }
            }
        }
    }

    private static void drawItemSlotBg(
            GuiGraphicsExtractor g, int x, int y, boolean fav, boolean hover, ItemListConfig cfg) {
        int radius = cfg.roundSlotStyle ? 3 : 0;
        if (fav) {
            int outer = cfg.favouriteColor;
            int inner = UiTheme.mix(outer, 0xff000000, 0.25f);
            NativeUi.rounded(g, x - 1, y - 1, ITEM_SIZE + 2, ITEM_SIZE + 2, radius, outer, false);
            NativeUi.rounded(g, x, y, ITEM_SIZE, ITEM_SIZE, Math.max(0, radius - 1), inner, false);
        } else {
            int baseSlot = cfg.resolvedSlotColor();
            if ((baseSlot >>> 24) > 0 || hover) {
                int fill =
                        hover
                                ? UiTheme.mix(
                                        baseSlot == 0 ? 0x6020232b : baseSlot,
                                        UiTheme.ACCENT,
                                        0.35f)
                                : baseSlot;
                NativeUi.rounded(
                        g, x - 1, y - 1, ITEM_SIZE + 2, ITEM_SIZE + 2, radius, fill, false);
            }
        }
        if (hover) {
            NativeUi.rounded(
                    g, x - 1, y - 1, ITEM_SIZE + 2, ITEM_SIZE + 2, radius, UiTheme.ACCENT, true);
        }
    }

    private static void drawIconBtn(
            GuiGraphicsExtractor g,
            net.minecraft.client.gui.Font font,
            int x,
            int y,
            int w,
            int h,
            String glyph,
            boolean active,
            boolean hover) {
        int fill =
                active
                        ? 0xcccca030
                        : (hover ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.32f) : UiTheme.CARD);
        int border = active ? 0xffffd860 : (hover ? UiTheme.ACCENT : UiTheme.BORDER);
        NativeUi.pillButton(
                g, font, x, y, w, h, glyph, fill, border, active ? 0xff15171d : UiTheme.TEXT);
    }

    private static String sortLabel(NeuCatalogFilter.SortMode mode, boolean zh) {
        return switch (mode) {
            case ALPHABETICAL -> zh ? "按名称排序" : "Order Alphabetically";
            case RARITY -> zh ? "按稀有度排序" : "Order by Rarity";
            case VALUE -> zh ? "按物品价值排序" : "Order by Item Worth";
        };
    }

    private static String filterLabel(NeuCatalogFilter.FilterMode mode, boolean zh) {
        return switch (mode) {
            case ALL -> zh ? "筛选: 全部" : "Filter: All";
            case MOB -> zh ? "筛选: 怪物 / NPC" : "Filter: Mobs & NPCs";
            case PET -> zh ? "筛选: 宠物" : "Filter: Pets";
            case TOOL -> zh ? "筛选: 工具与武器" : "Filter: Tools & Weapons";
            case ARMOR -> zh ? "筛选: 护甲与装备" : "Filter: Armor & Equipment";
            case ACCESSORY -> zh ? "筛选: 饰品" : "Filter: Accessories";
            case SHARD -> zh ? "筛选: 碎片 (Shard)" : "Filter: Shards";
        };
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return NativeUi.hit(mx, my, x, y, w, h);
    }

    private static void playClick() {
        NativeUi.playClick();
    }
}

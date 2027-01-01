package dev.sanctuaryorbs.itemlist;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.core.ItemTooltipBridge;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiTheme;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Native MC 26.3 Recipe & Usage viewer (NotEnoughUpdates GuiItemRecipe counterpart). Supports all 7
 * NEU recipe types: Crafting (+ Supercraft), Forge, NPC Shop, Kat Upgrade, Trade, Mob Loot (with
 * drop chances), and Essence Upgrades (Dungeonize + 1★..10★).
 */
public final class ItemRecipeScreen extends Screen {
    public record RecipeView(
            String targetId,
            boolean usages,
            List<NeuData.Recipe> recipes,
            int tabIndex,
            int pageIndex,
            boolean fusion) {
        public RecipeView(
                String targetId,
                boolean usages,
                List<NeuData.Recipe> recipes,
                int tabIndex,
                int pageIndex) {
            this(targetId, usages, recipes, tabIndex, pageIndex, false);
        }
    }

    private record RenderedSlot(
            int x,
            int y,
            ItemStack stack,
            String neuId,
            String countLabel,
            List<Component> extraTooltip,
            int ownedColor) {
        RenderedSlot(
                int x,
                int y,
                ItemStack stack,
                String neuId,
                String countLabel,
                List<Component> extraTooltip) {
            this(x, y, stack, neuId, countLabel, extraTooltip, 0);
        }
    }

    private record BuyHit(int x, int y, int w, int h, String neuId, ItemStack stack) {}

    private static final int PANEL_W = 224;
    private static final int PANEL_H = 244;
    private static final int TAB_W = 26;
    private static final int TAB_H = 28;
    private static final int TAB_STEP = 30;
    private static final int INV_Y_OFFSET = 158;

    private static Map<NeuData.Kind, ItemStack> kindIcons;
    private static ItemStack supercraftIcon;

    private static ItemStack kindIcon(NeuData.Kind kind) {
        if (kindIcons == null) {
            kindIcons =
                    Map.of(
                            NeuData.Kind.CRAFTING, new ItemStack(Items.CRAFTING_TABLE),
                            NeuData.Kind.FORGE, new ItemStack(Items.ANVIL),
                            NeuData.Kind.NPC_SHOP, new ItemStack(Items.GOLD_NUGGET),
                            NeuData.Kind.KAT, new ItemStack(Items.BONE),
                            NeuData.Kind.TRADE, new ItemStack(Items.EMERALD),
                            NeuData.Kind.MOB_LOOT, new ItemStack(Items.DIAMOND_SWORD),
                            NeuData.Kind.ESSENCE, new ItemStack(Items.NETHER_STAR));
        }
        return kindIcons.getOrDefault(kind, ItemStack.EMPTY);
    }

    private static ItemStack supercraftIcon() {
        if (supercraftIcon == null) supercraftIcon = new ItemStack(Items.GOLDEN_PICKAXE);
        return supercraftIcon;
    }

    private final Screen parent;
    private final ShardRecipePanel fusion;
    private final String targetId;
    private final boolean usages;
    private final Map<NeuData.Kind, List<NeuData.Recipe>> byKind =
            new EnumMap<>(NeuData.Kind.class);
    private final List<NeuData.Kind> tabs = new ArrayList<>();
    private int currentTab;
    private int currentPage;
    private double innerScroll;
    private int innerMaxScroll;

    private int left, top;
    private final List<RenderedSlot> activeSlots = new ArrayList<>();
    private final List<BuyHit> buyHits = new ArrayList<>();
    private int backBtnX, backBtnY, fwdBtnX, fwdBtnY;
    private int prevBtnX, prevBtnY, nextBtnX, nextBtnY;
    private int treeBtnX, treeBtnY, treeBtnW;
    private int rawToggleX, rawToggleY, rawToggleW;
    private boolean showTreeBtn;
    private boolean materialsView;
    private boolean expandRawTree = true;
    private int supercraftX, supercraftY;
    private boolean showSupercraft;
    private Map<String, Integer> ownedCounts = Map.of();

    public ItemRecipeScreen(Screen parent, RecipeView view) {
        super(Component.literal(view.targetId()));
        this.parent = parent instanceof ItemRecipeScreen rs ? rs.parent : parent;
        this.targetId = view.targetId();
        this.usages = view.usages();
        this.fusion =
                view.fusion() ? new ShardRecipePanel(targetId, !view.recipes().isEmpty()) : null;
        for (var r : view.recipes()) {
            byKind.computeIfAbsent(r.kind(), k -> new ArrayList<>()).add(r);
        }
        for (var kind : NeuData.Kind.values()) {
            if (byKind.containsKey(kind)) tabs.add(kind);
        }
        this.currentTab = Math.clamp(view.tabIndex(), 0, Math.max(0, tabs.size() - 1));
        this.currentPage = Math.clamp(view.pageIndex(), 0, Math.max(0, currentList().size() - 1));
    }

    public Screen rootParent() {
        return parent;
    }

    public RecipeView snapshotView() {
        var all = new ArrayList<NeuData.Recipe>();
        for (var k : tabs) all.addAll(byKind.getOrDefault(k, List.of()));
        return new RecipeView(
                targetId, usages, List.copyOf(all), currentTab, currentPage, fusion != null);
    }

    private List<NeuData.Recipe> currentList() {
        if (tabs.isEmpty()) return List.of();
        return byKind.getOrDefault(tabs.get(currentTab), List.of());
    }

    private NeuData.Recipe currentRecipe() {
        var list = currentList();
        if (list.isEmpty()) return null;
        currentPage = Math.clamp(currentPage, 0, list.size() - 1);
        return list.get(currentPage);
    }

    @Override
    protected void init() {
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
        this.ownedCounts = dev.sanctuaryorbs.storage.StorageOverlay.ownedCounts();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        var mc = Minecraft.getInstance();
        mc.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
        // Keep the world crisp and transparent behind the recipe window, matching the player's
        // inventory setup.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        UiTheme.apply();
        if (fusion != null) {
            fusion.render(this, g, font, mx, my);
            ItemListOverlay.render(this, g, mx, my, delta);
            return;
        }
        boolean zh = ItemListFeature.isZh();
        var font = this.font;
        var cfg = ItemListFeature.config;
        int bgColor = cfg.resolvedBackgroundColor();
        int borderColor = cfg.resolvedBorderColor(UiTheme.BORDER);
        int slotColor = cfg.resolvedSlotColor();

        // Always center on the full screen identically to the vanilla inventory screen
        this.left = (this.width - PANEL_W) / 2;
        this.top = Math.max(8, (this.height - PANEL_H) / 2);

        // Draw left category tabs
        if (tabs.size() >= 2) {
            for (int i = 0; i < tabs.size(); i++) {
                int tx = left - TAB_W + 2;
                int ty = top + 10 + i * TAB_STEP;
                boolean selected = i == currentTab;
                boolean hover = inside(mx, my, tx, ty, TAB_W, TAB_H);
                int fill =
                        selected
                                ? bgColor
                                : (hover ? UiTheme.mix(bgColor, UiTheme.ACCENT, 0.25f) : slotColor);
                if ((fill >>> 24) > 0) NativeUi.rounded(g, tx, ty, TAB_W, TAB_H, 4, fill, false);
                int tabBorder = selected ? UiTheme.ACCENT : borderColor;
                if ((tabBorder >>> 24) > 0)
                    NativeUi.rounded(g, tx, ty, TAB_W, TAB_H, 4, tabBorder, true);
                g.item(kindIcon(tabs.get(i)), tx + 5, ty + 6);
            }
        }

        // Main recipe card (inherits Item List / inventory transparent background opacity)
        if ((bgColor >>> 24) > 0)
            NativeUi.rounded(g, left, top, PANEL_W, PANEL_H, 6, bgColor, false);
        if ((borderColor >>> 24) > 0)
            NativeUi.rounded(g, left, top, PANEL_W, PANEL_H, 6, borderColor, true);

        var recipe = currentRecipe();
        if (recipe == null) {
            g.centeredText(
                    font,
                    ItemListFeature.label("无可用配方", "No recipes available"),
                    left + PANEL_W / 2,
                    top + 60,
                    UiTheme.MUTED);
            ItemListOverlay.render(this, g, mx, my, delta);
            return;
        }

        // Header bar: history back/fwd + title + pagination
        backBtnX = left + 6;
        backBtnY = top + 6;
        fwdBtnX = left + 22;
        fwdBtnY = top + 6;
        drawSmallBtn(
                g,
                backBtnX,
                backBtnY,
                14,
                14,
                "◀",
                ItemListFeature.canNavigateBack(),
                inside(mx, my, backBtnX, backBtnY, 14, 14));
        drawSmallBtn(
                g,
                fwdBtnX,
                fwdBtnY,
                14,
                14,
                "▶",
                ItemListFeature.canNavigateForward(),
                inside(mx, my, fwdBtnX, fwdBtnY, 14, 14));

        String kindTitle =
                kindLabel(recipe.kind(), zh) + (usages ? (zh ? " (用途)" : " (Uses)") : "");
        int pageCount = currentList().size();
        showTreeBtn = RecipeMaterialTree.supportsMaterials(recipe);
        int rightCursor = left + PANEL_W - 6;
        if (showTreeBtn) {
            String tLabel = materialsView ? (zh ? "配方" : "Grid") : (zh ? "原料" : "Tree");
            treeBtnW = Math.max(26, font.width(tLabel) + 8);
            treeBtnX = rightCursor - treeBtnW;
            treeBtnY = top + 6;
            drawSmallBtn(
                    g,
                    treeBtnX,
                    treeBtnY,
                    treeBtnW,
                    14,
                    tLabel,
                    true,
                    inside(mx, my, treeBtnX, treeBtnY, treeBtnW, 14));
            rightCursor = treeBtnX - 3;
        } else {
            materialsView = false;
        }
        if (pageCount > 1) {
            String pg = (currentPage + 1) + "/" + pageCount;
            nextBtnX = rightCursor - 14;
            nextBtnY = top + 6;
            prevBtnX = nextBtnX - 18 - font.width(pg) - 6;
            prevBtnY = top + 6;
            drawSmallBtn(
                    g,
                    prevBtnX,
                    prevBtnY,
                    14,
                    14,
                    "<",
                    true,
                    inside(mx, my, prevBtnX, prevBtnY, 14, 14));
            g.centeredText(font, pg, (prevBtnX + 14 + nextBtnX) / 2, top + 9, UiTheme.MUTED);
            drawSmallBtn(
                    g,
                    nextBtnX,
                    nextBtnY,
                    14,
                    14,
                    ">",
                    true,
                    inside(mx, my, nextBtnX, nextBtnY, 14, 14));
            rightCursor = prevBtnX - 4;
        }
        int titleX = left + 40;
        int titleMaxW = rightCursor - titleX;
        g.text(
                font,
                font.plainSubstrByWidth(kindTitle, Math.max(20, titleMaxW)),
                titleX,
                top + 9,
                UiTheme.TEXT,
                true);

        if ((borderColor >>> 24) > 0)
            g.fill(left + 6, top + 24, left + PANEL_W - 6, top + 25, borderColor);

        // Recipe body (top+28 .. top+148, height 120)
        activeSlots.clear();
        buyHits.clear();
        showSupercraft = false;
        int bodyTop = top + 28;
        int bodyH = 122;
        if (materialsView && showTreeBtn) {
            renderMaterialTree(g, recipe, bodyTop, bodyH, mx, my, zh);
        } else {
            innerMaxScroll = 0;
            switch (recipe.kind()) {
                case CRAFTING -> renderCrafting(g, recipe, bodyTop, bodyH, mx, my, zh);
                case FORGE -> renderForge(g, recipe, bodyTop, bodyH, zh);
                case NPC_SHOP -> renderNpcShop(g, recipe, bodyTop, bodyH, zh);
                case KAT -> renderKat(g, recipe, bodyTop, bodyH, zh);
                case TRADE -> renderTrade(g, recipe, bodyTop, bodyH, zh);
                case MOB_LOOT -> renderMobLoot(g, recipe, bodyTop, bodyH, mx, my, zh);
                case ESSENCE -> renderEssence(g, recipe, bodyTop, bodyH, mx, my, zh);
            }
        }

        // Player inventory section (bottom)
        if ((borderColor >>> 24) > 0)
            g.fill(
                    left + 6,
                    top + INV_Y_OFFSET - 6,
                    left + PANEL_W - 6,
                    top + INV_Y_OFFSET - 5,
                    borderColor);
        renderPlayerInventory(g, left + (PANEL_W - 9 * 18) / 2, top + INV_Y_OFFSET);

        // Draw all active non-scissored recipe & inventory slots
        for (var slot : activeSlots) {
            boolean hover = inside(mx, my, slot.x, slot.y, 16, 16);
            drawSlotBox(g, slot.x - 1, slot.y - 1, hover);
            if (!slot.stack.isEmpty()) {
                g.item(slot.stack, slot.x, slot.y);
                String count = slot.countLabel;
                if (count != null && !count.isEmpty()) {
                    g.itemDecorations(font, slot.stack, slot.x, slot.y, count);
                }
                if (slot.ownedColor != 0) {
                    g.fill(slot.x, slot.y, slot.x + 3, slot.y + 3, 0xcc000000);
                    g.fill(slot.x, slot.y, slot.x + 2, slot.y + 2, slot.ownedColor);
                }
            }
        }

        // Render embedded right-side ItemListOverlay & left-side InfoPane
        ItemListOverlay.render(this, g, mx, my, delta);

        // Queue tooltips if mouse isn't over ItemListOverlay or InfoPane
        if (!ItemListOverlay.hit(this, mx, my)) {
            queueRecipeTooltips(g, mx, my, zh);
        }
    }

    private void renderMaterialTree(
            GuiGraphicsExtractor g,
            NeuData.Recipe recipe,
            int bodyTop,
            int bodyH,
            int mx,
            int my,
            boolean zh) {
        var data = ItemListFeature.data();
        var prices = ItemListFeature.prices();
        var plan = RecipeMaterialTree.build(recipe, data, prices, ownedCounts, expandRawTree);

        // Mini-bar: raw vs direct toggle + missing cost summary
        String modeLabel = expandRawTree ? (zh ? "展开原料" : "Raw Tree") : (zh ? "直接材料" : "Direct");
        rawToggleX = left + 8;
        rawToggleY = bodyTop + 1;
        rawToggleW = Math.max(46, font.width(modeLabel) + 10);
        drawSmallBtn(
                g,
                rawToggleX,
                rawToggleY,
                rawToggleW,
                13,
                modeLabel,
                true,
                inside(mx, my, rawToggleX, rawToggleY, rawToggleW, 13));

        String status;
        int statusColor;
        if (plan.isSatisfied() && plan.directCoins() <= 0) {
            status = zh ? "库存已齐!" : "All owned!";
            statusColor = 0xff55ff55;
        } else {
            status =
                    (zh ? "缺口: " : "Missing: ") + MarketPrices.formatShort(plan.totalMissingCost());
            statusColor = 0xffffcc55;
        }
        int statusW = font.width(status);
        g.text(
                font,
                font.plainSubstrByWidth(status, PANEL_W - rawToggleW - 22),
                left + PANEL_W - 8 - Math.min(statusW, PANEL_W - rawToggleW - 22),
                bodyTop + 3,
                statusColor,
                false);

        int listTop = bodyTop + 18;
        int listBottom = bodyTop + bodyH - 16;
        int listH = Math.max(20, listBottom - listTop);
        int rowH = 20;
        var rows = plan.rows();
        innerMaxScroll = Math.max(0, rows.size() * rowH - listH);
        innerScroll = Math.clamp(innerScroll, 0, innerMaxScroll);
        int scrollY = (int) Math.round(innerScroll);

        for (int i = 0; i < rows.size(); i++) {
            int ry = listTop + i * rowH - scrollY;
            if (ry < listTop - 2 || ry + rowH > listBottom + 2) continue;
            var row = rows.get(i);
            int rowBg = ItemListFeature.config.resolvedSlotColor();
            if ((rowBg >>> 24) > 0) {
                int shaded = (i % 2 == 0) ? rowBg : UiTheme.mix(rowBg, 0x00000000, 0.25f);
                NativeUi.rounded(g, left + 8, ry, PANEL_W - 16, rowH - 2, 3, shaded, false);
            }
            var stack = ItemListFeature.stackFor(row.neuId());
            int reqInt = (int) Math.ceil(row.required() - 1e-9);
            int statusCol =
                    dev.sanctuaryorbs.storage.StorageValuation.ownedStatusColor(
                            row.owned(), reqInt);
            var tip = new ArrayList<Component>();
            tip.add(
                    Component.literal(
                                    (zh ? "需要: " : "Required: ")
                                            + reqInt
                                            + (zh ? "  已有: " : "  Owned: ")
                                            + row.owned())
                            .withColor(statusCol));
            if (row.missing() > 0 && row.missingCost() > 0) {
                tip.add(
                        Component.literal(
                                        (zh ? "补齐花费: " : "Missing Cost: ")
                                                + MarketPrices.formatCoins(row.missingCost()))
                                .withColor(0xffffcc55));
            }
            activeSlots.add(
                    new RenderedSlot(left + 10, ry + 1, stack, row.neuId(), "", tip, statusCol));

            int rightX = left + PANEL_W - 11;
            if (row.missing() > 0) {
                String buyLabel = row.bazaar() ? "BZ" : "AH";
                int bw = 18;
                int bx = rightX - bw;
                int by = ry + 3;
                boolean bh = inside(mx, my, bx, by, bw, 12);
                drawSmallBtn(g, bx, by, bw, 12, buyLabel, true, bh);
                buyHits.add(new BuyHit(bx, by, bw, 12, row.neuId(), stack));
                rightX = bx - 3;
            }
            String countStr = row.owned() + "/" + reqInt;
            if (row.missing() > 0 && row.missingCost() > 0) {
                countStr = countStr + " " + MarketPrices.formatShort(row.missingCost());
            }
            int cw = font.width(countStr);
            g.text(font, countStr, Math.max(left + 30, rightX - cw), ry + 5, statusCol, false);

            var meta = data != null ? data.items.get(row.neuId()) : null;
            String name =
                    meta != null
                            ? meta.cleanName()
                            : NeuData.stripFormatting(stack.getHoverName().getString());
            int nameMaxW = Math.max(20, rightX - cw - (left + 30) - 4);
            g.text(
                    font,
                    font.plainSubstrByWidth(name, nameMaxW),
                    left + 30,
                    ry + 5,
                    UiTheme.TEXT,
                    false);
        }

        // Bottom economics footer
        int footerY = bodyTop + bodyH - 12;
        if (plan.outputMarketValue() > 0 && plan.totalCost() > 0) {
            String line =
                    (zh ? "缺口 " : "Miss ")
                            + MarketPrices.formatShort(plan.totalMissingCost())
                            + (zh ? " · 利润 " : " · Profit ")
                            + dev.sanctuaryorbs.storage.StorageValuation.formatProfit(
                                    plan.profit(), plan.marginPct());
            int color = plan.profit() >= 0 ? 0xff55ff55 : 0xffff6666;
            g.centeredText(
                    font,
                    font.plainSubstrByWidth(line, PANEL_W - 12),
                    left + PANEL_W / 2,
                    footerY,
                    color);
        } else if (plan.totalCost() > 0) {
            String line =
                    (zh ? "总成本 " : "Total Cost ")
                            + MarketPrices.formatShort(plan.totalCost())
                            + (zh ? " · 缺口 " : " · Miss ")
                            + MarketPrices.formatShort(plan.totalMissingCost());
            g.centeredText(
                    font,
                    font.plainSubstrByWidth(line, PANEL_W - 12),
                    left + PANEL_W / 2,
                    footerY,
                    0xffffcc55);
        }
    }

    private void renderCrafting(
            GuiGraphicsExtractor g,
            NeuData.Recipe recipe,
            int bodyTop,
            int bodyH,
            int mx,
            int my,
            boolean zh) {
        int gridX = left + 26;
        int gridY = bodyTop + 18;
        for (int i = 0; i < 9; i++) {
            var ing =
                    i < recipe.inputs().size()
                            ? recipe.inputs().get(i)
                            : new NeuData.Ingredient("", 0);
            addInputSlot(gridX + (i % 3) * 18, gridY + (i / 3) * 18, ing, List.of(), zh);
        }
        int arrowX = gridX + 64;
        int arrowY = gridY + 22;
        g.text(font, "➜", arrowX, arrowY, UiTheme.ACCENT, false);

        int outX = arrowX + 26;
        int outY = gridY + 18;
        addIngredientSlot(outX, outY, recipe.output(), List.of());

        if (recipe.text() != null && !recipe.text().isBlank()) {
            g.centeredText(
                    font,
                    NeuItemBuilder.legacy(recipe.text()),
                    left + PANEL_W / 2,
                    bodyTop + 4,
                    UiTheme.TEXT);
        }

        // Supercraft button for non-vanilla SkyBlock items
        String outId = recipe.output().id();
        var data = ItemListFeature.data();
        var outItem = data != null ? data.items.get(outId) : null;
        if (!outId.isEmpty() && (outItem == null || !outItem.vanilla())) {
            showSupercraft = true;
            supercraftX = outX + 26;
            supercraftY = outY;
            boolean hover = inside(mx, my, supercraftX - 1, supercraftY - 1, 18, 18);
            NativeUi.rounded(
                    g,
                    supercraftX - 1,
                    supercraftY - 1,
                    18,
                    18,
                    3,
                    hover ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.35f) : UiTheme.CARD,
                    false);
            NativeUi.rounded(
                    g,
                    supercraftX - 1,
                    supercraftY - 1,
                    18,
                    18,
                    3,
                    hover ? UiTheme.ACCENT : UiTheme.BORDER,
                    true);
            g.item(supercraftIcon(), supercraftX, supercraftY);
        }

        renderEconomicsFooter(g, recipe, data, bodyTop + bodyH - 18, zh);
    }

    private void renderEconomicsFooter(
            GuiGraphicsExtractor g, NeuData.Recipe recipe, NeuData data, int y, boolean zh) {
        var prices = ItemListFeature.prices();
        var econ = dev.sanctuaryorbs.storage.StorageValuation.recipeEconomics(recipe, data, prices);
        if (econ != null) {
            if (econ.hasMarketValue()) {
                String line =
                        (zh ? "成本 " : "Cost ")
                                + MarketPrices.formatShort(econ.craftCost())
                                + (zh ? " · 市价 " : " · Sell ")
                                + MarketPrices.formatShort(econ.marketValue())
                                + " · "
                                + dev.sanctuaryorbs.storage.StorageValuation.formatProfit(
                                        econ.profit(), econ.marginPct());
                int color = econ.profit() >= 0 ? 0xff55ff55 : 0xffff6666;
                g.centeredText(
                        font,
                        font.plainSubstrByWidth(line, PANEL_W - 12),
                        left + PANEL_W / 2,
                        y,
                        color);
            } else {
                String lbl =
                        (zh ? "估算成本: " : "Est. Cost: ")
                                + MarketPrices.formatCoins(econ.craftCost());
                g.centeredText(font, lbl, left + PANEL_W / 2, y, 0xffffcc55);
            }
            return;
        }
        var cost = prices.craftCost(recipe.output().id(), data);
        if (cost != null && cost.cost() > 0) {
            String lbl = (zh ? "估算成本: " : "Est. Cost: ") + MarketPrices.formatCoins(cost.cost());
            g.centeredText(font, lbl, left + PANEL_W / 2, y, 0xffffcc55);
        }
    }

    private void renderForge(
            GuiGraphicsExtractor g, NeuData.Recipe recipe, int bodyTop, int bodyH, boolean zh) {
        var inputs = recipe.inputs();
        int cols = Math.min(4, Math.max(1, (int) Math.ceil(Math.sqrt(inputs.size()))));
        int rows = (int) Math.ceil(inputs.size() / (double) cols);
        int startX = left + 20 + Math.max(0, (72 - cols * 18) / 2);
        int startY = bodyTop + Math.max(14, (bodyH - 22 - rows * 18) / 2);
        for (int i = 0; i < inputs.size(); i++) {
            addInputSlot(
                    startX + (i % cols) * 18,
                    startY + (i / cols) * 18,
                    inputs.get(i),
                    List.of(),
                    zh);
        }
        int midX = left + 118;
        int midY = bodyTop + bodyH / 2 - 8;
        g.centeredText(font, "➜", midX, midY, UiTheme.ACCENT);
        if (recipe.seconds() > 0) {
            g.centeredText(font, duration(recipe.seconds()), midX, midY - 14, 0xff88ddff);
        }
        addIngredientSlot(left + 154, midY - 4, recipe.output(), List.of());
        if (recipe.text() != null && !recipe.text().isBlank()) {
            g.centeredText(
                    font,
                    NeuItemBuilder.legacy(recipe.text()),
                    left + PANEL_W / 2,
                    bodyTop + 4,
                    UiTheme.MUTED);
        }
        renderEconomicsFooter(g, recipe, ItemListFeature.data(), bodyTop + bodyH - 16, zh);
    }

    private void renderNpcShop(
            GuiGraphicsExtractor g, NeuData.Recipe recipe, int bodyTop, int bodyH, boolean zh) {
        if (!recipe.representative().isEmpty()) {
            var npc = ItemListFeature.stackFor(recipe.representative());
            activeSlots.add(
                    new RenderedSlot(
                            left + 18, bodyTop + 14, npc, recipe.representative(), "", List.of()));
            var data = ItemListFeature.data();
            var npcItem = data != null ? data.items.get(recipe.representative()) : null;
            if (npcItem != null) {
                g.text(
                        font,
                        font.plainSubstrByWidth(npcItem.cleanName(), PANEL_W - 52),
                        left + 40,
                        bodyTop + 18,
                        UiTheme.TEXT,
                        false);
            }
        }
        var inputs = recipe.inputs();
        int cols = Math.min(4, Math.max(1, inputs.size()));
        int startX = left + 24;
        int startY = bodyTop + 48;
        for (int i = 0; i < inputs.size() && i < 12; i++) {
            addInputSlot(
                    startX + (i % cols) * 18,
                    startY + (i / cols) * 18,
                    inputs.get(i),
                    List.of(),
                    zh);
        }
        int midX = left + 124;
        int midY = startY + 8;
        g.centeredText(font, "➜", midX, midY, UiTheme.ACCENT);
        addIngredientSlot(left + 158, midY - 4, recipe.output(), List.of());
        renderEconomicsFooter(g, recipe, ItemListFeature.data(), bodyTop + bodyH - 16, zh);
    }

    private void renderKat(
            GuiGraphicsExtractor g, NeuData.Recipe recipe, int bodyTop, int bodyH, boolean zh) {
        var kat = ItemListFeature.stackFor("KAT_NPC");
        activeSlots.add(new RenderedSlot(left + 18, bodyTop + 12, kat, "KAT_NPC", "", List.of()));
        g.text(
                font,
                zh ? "Kat 宠物升级" : "Kat Pet Upgrade",
                left + 40,
                bodyTop + 16,
                UiTheme.TEXT,
                false);

        var inputs = recipe.inputs();
        int startX = left + 22;
        int startY = bodyTop + 48;
        for (int i = 0; i < inputs.size() && i < 8; i++) {
            addInputSlot(
                    startX + (i % 4) * 18, startY + (i / 4) * 18, inputs.get(i), List.of(), zh);
        }
        int midX = left + 122;
        int midY = startY + 8;
        g.centeredText(font, "➜", midX, midY, UiTheme.ACCENT);
        if (recipe.seconds() > 0) {
            g.centeredText(font, duration(recipe.seconds()), midX, midY - 14, 0xff88ddff);
        }
        addIngredientSlot(left + 158, midY - 4, recipe.output(), List.of());
        renderEconomicsFooter(g, recipe, ItemListFeature.data(), bodyTop + bodyH - 16, zh);
    }

    private void renderTrade(
            GuiGraphicsExtractor g, NeuData.Recipe recipe, int bodyTop, int bodyH, boolean zh) {
        int y = bodyTop + bodyH / 2 - 12;
        if (!recipe.inputs().isEmpty()) {
            addInputSlot(left + 58, y, recipe.inputs().getFirst(), List.of(), zh);
        }
        g.centeredText(font, "➜", left + PANEL_W / 2, y + 4, UiTheme.ACCENT);
        addIngredientSlot(left + 148, y, recipe.output(), List.of());
        if (recipe.hasVariableCost()) {
            String range =
                    (zh ? "消耗范围: " : "Variable Cost: ")
                            + recipe.minCost()
                            + " - "
                            + recipe.maxCost();
            g.centeredText(font, range, left + PANEL_W / 2, y + 26, UiTheme.MUTED);
        } else {
            renderEconomicsFooter(g, recipe, ItemListFeature.data(), bodyTop + bodyH - 16, zh);
        }
    }

    private void renderMobLoot(
            GuiGraphicsExtractor g,
            NeuData.Recipe recipe,
            int bodyTop,
            int bodyH,
            int mx,
            int my,
            boolean zh) {
        var info = recipe.mobLoot();
        if (info == null) return;

        // Left mob info card
        int cardX = left + 8;
        int cardW = 86;
        int cardBg = ItemListFeature.config.resolvedSlotColor();
        if ((cardBg >>> 24) > 0)
            NativeUi.rounded(g, cardX, bodyTop + 2, cardW, bodyH - 6, 4, cardBg, false);
        var mobStack = ItemListFeature.stackFor(recipe.representative());
        activeSlots.add(
                new RenderedSlot(
                        cardX + (cardW - 16) / 2,
                        bodyTop + 8,
                        mobStack,
                        recipe.representative(),
                        "",
                        List.of()));

        int iy = bodyTop + 28;
        String mobTitle = NeuData.stripFormatting(info.mobName());
        g.centeredText(
                font,
                font.plainSubstrByWidth(mobTitle, cardW - 6),
                cardX + cardW / 2,
                iy,
                UiTheme.TEXT);
        iy += 11;
        if (info.level() > 0) {
            g.text(font, "Lv." + info.level(), cardX + 5, iy, 0xff88ff88, false);
            iy += 10;
        }
        if (info.coins() > 0) {
            g.text(font, "Coins: " + info.coins(), cardX + 5, iy, 0xffffcc55, false);
            iy += 10;
        }
        if (info.combatXp() > 0) {
            g.text(font, "Combat: " + info.combatXp(), cardX + 5, iy, 0xff55ccff, false);
            iy += 10;
        }
        if (info.fishingXp() > 0) {
            g.text(font, "Fishing: " + info.fishingXp(), cardX + 5, iy, 0xff55ccff, false);
            iy += 10;
        }
        if (info.xp() > 0) {
            g.text(font, "XP: " + info.xp(), cardX + 5, iy, 0xffaaffaa, false);
            iy += 10;
        }
        for (int i = 0; i < info.extra().size() && iy + 10 < bodyTop + bodyH - 4; i++) {
            String ex = NeuData.stripFormatting(info.extra().get(i));
            g.text(
                    font,
                    font.plainSubstrByWidth(ex, cardW - 8),
                    cardX + 4,
                    iy,
                    UiTheme.MUTED,
                    false);
            iy += 9;
        }

        // Right drops grid (scrollable if > 24 drops)
        int dropX = cardX + cardW + 8;
        int dropW = PANEL_W - (dropX - left) - 8;
        int cols = Math.max(1, dropW / 20);
        var drops = info.drops();
        int totalRows = (int) Math.ceil(drops.size() / (double) cols);
        int visibleH = bodyH - 8;
        innerMaxScroll = Math.max(0, totalRows * 20 - visibleH);
        innerScroll = Math.clamp(innerScroll, 0, innerMaxScroll);

        int scrollY = (int) Math.round(innerScroll);
        for (int i = 0; i < drops.size(); i++) {
            int dx = dropX + (i % cols) * 20;
            int dy = bodyTop + 6 + (i / cols) * 20 - scrollY;
            if (dy < bodyTop + 2 || dy + 16 > bodyTop + bodyH - 4) continue;
            var d = drops.get(i);
            var extraTip = new ArrayList<Component>();
            for (String ex : d.extra()) extraTip.add(NeuItemBuilder.legacy(ex));
            String ch = d.formattedChance();
            if (!ch.isEmpty()) {
                extraTip.add(
                        Component.literal((zh ? "掉落率: " : "Drop Chance: ") + ch)
                                .withColor(0xffffcc55));
            }
            addIngredientSlot(dx, dy, d.item(), extraTip);
        }
    }

    private void renderEssence(
            GuiGraphicsExtractor g,
            NeuData.Recipe recipe,
            int bodyTop,
            int bodyH,
            int mx,
            int my,
            boolean zh) {
        var info = recipe.essence();
        if (info == null) return;
        var target = ItemListFeature.stackFor(recipe.output().id());
        activeSlots.add(
                new RenderedSlot(
                        left + 12, bodyTop + 2, target, recipe.output().id(), "", List.of()));
        String essId = info.essenceItemId();
        var essStack = ItemListFeature.stackFor(essId);
        activeSlots.add(
                new RenderedSlot(left + PANEL_W - 28, bodyTop + 2, essStack, essId, "", List.of()));
        g.centeredText(
                font,
                info.essenceType() + (zh ? " 精华升星" : " Essence Upgrades"),
                left + PANEL_W / 2,
                bodyTop + 6,
                UiTheme.ACCENT);

        int listTop = bodyTop + 24;
        int listH = bodyH - 28;
        int rowH = 20;
        var tiers = info.tiers();
        innerMaxScroll = Math.max(0, tiers.size() * rowH - listH);
        innerScroll = Math.clamp(innerScroll, 0, innerMaxScroll);
        int scrollY = (int) Math.round(innerScroll);

        for (int i = 0; i < tiers.size(); i++) {
            int ry = listTop + i * rowH - scrollY;
            if (ry < listTop - 2 || ry + rowH > listTop + listH + 2) continue;
            var tier = tiers.get(i);
            int rowBg = ItemListFeature.config.resolvedSlotColor();
            if ((rowBg >>> 24) > 0) {
                int shaded = (i % 2 == 0) ? rowBg : UiTheme.mix(rowBg, 0x00000000, 0.25f);
                NativeUi.rounded(g, left + 10, ry, PANEL_W - 20, rowH - 2, 3, shaded, false);
            }
            g.text(font, tier.label(), left + 16, ry + 5, 0xffffcc55, false);
            int cx = left + 74;
            if (tier.essenceCost() > 0) {
                g.text(
                        font,
                        tier.essenceCost() + "x " + info.essenceType(),
                        cx,
                        ry + 5,
                        UiTheme.TEXT,
                        false);
                cx += font.width(tier.essenceCost() + "x " + info.essenceType()) + 8;
            }
            for (var extra : tier.extraItems()) {
                if (cx + 18 > left + PANEL_W - 14) break;
                addIngredientSlot(cx, ry + 1, extra, List.of());
                cx += 20;
            }
        }
    }

    private void renderPlayerInventory(GuiGraphicsExtractor g, int startX, int startY) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var inv = mc.player.getInventory();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int idx = 9 + row * 9 + col;
                var stack = inv.getItem(idx);
                activeSlots.add(
                        new RenderedSlot(
                                startX + col * 18,
                                startY + row * 18,
                                stack,
                                ItemIdentity.neuId(stack),
                                stack.getCount() > 1 ? Integer.toString(stack.getCount()) : "",
                                List.of()));
            }
        }
        int hotbarY = startY + 58;
        for (int col = 0; col < 9; col++) {
            var stack = inv.getItem(col);
            activeSlots.add(
                    new RenderedSlot(
                            startX + col * 18,
                            hotbarY,
                            stack,
                            ItemIdentity.neuId(stack),
                            stack.getCount() > 1 ? Integer.toString(stack.getCount()) : "",
                            List.of()));
        }
    }

    private void addIngredientSlot(int x, int y, NeuData.Ingredient ing, List<Component> extraTip) {
        if (ing == null || ing.id().isEmpty()) {
            activeSlots.add(new RenderedSlot(x, y, ItemStack.EMPTY, "", "", List.of()));
            return;
        }
        var stack = ItemListFeature.ingredientStack(ing);
        String countLbl = formatCount(ing.amount());
        activeSlots.add(new RenderedSlot(x, y, stack, ing.id(), countLbl, extraTip));
    }

    private void addInputSlot(
            int x, int y, NeuData.Ingredient ing, List<Component> extraTip, boolean zh) {
        if (ing == null || ing.id().isEmpty() || "SKYBLOCK_COIN".equals(ing.id())) {
            addIngredientSlot(x, y, ing, extraTip);
            return;
        }
        int needed = Math.max(1, (int) Math.ceil(ing.amount()));
        int owned = ownedCounts.getOrDefault(ing.id(), 0);
        int statusColor =
                dev.sanctuaryorbs.storage.StorageValuation.ownedStatusColor(owned, needed);
        var tip = new ArrayList<Component>(extraTip.size() + 1);
        tip.addAll(extraTip);
        tip.add(
                Component.literal(
                                (zh ? "已有库存: " : "Owned: ")
                                        + owned
                                        + " / "
                                        + needed
                                        + (zh ? " (背包+仓库)" : " (Inv+Storage)"))
                        .withColor(statusColor));
        var stack = ItemListFeature.ingredientStack(ing);
        String countLbl = formatCount(ing.amount());
        activeSlots.add(new RenderedSlot(x, y, stack, ing.id(), countLbl, tip, statusColor));
    }

    private static String formatCount(double amount) {
        if (amount <= 1) return "";
        if (amount >= 10_000) return MarketPrices.formatShort(amount);
        return amount == Math.rint(amount)
                ? Integer.toString((int) Math.rint(amount))
                : MarketPrices.formatShort(amount);
    }

    private void queueRecipeTooltips(GuiGraphicsExtractor g, int mx, int my, boolean zh) {
        // Tab hover tooltip
        if (tabs.size() >= 2) {
            for (int i = 0; i < tabs.size(); i++) {
                int tx = left - TAB_W + 2;
                int ty = top + 10 + i * TAB_STEP;
                if (inside(mx, my, tx, ty, TAB_W, TAB_H)) {
                    var kind = tabs.get(i);
                    int count = byKind.getOrDefault(kind, List.of()).size();
                    g.setComponentTooltipForNextFrame(
                            font,
                            List.of(
                                    Component.literal(kindLabel(kind, zh)).withColor(0xff55ff55),
                                    Component.literal(count + (zh ? " 个配方" : " Recipes"))
                                            .withColor(0xffaaaaaa)),
                            mx,
                            my);
                    return;
                }
            }
        }
        if (showSupercraft && inside(mx, my, supercraftX - 1, supercraftY - 1, 18, 18)) {
            g.setComponentTooltipForNextFrame(
                    font,
                    List.of(
                            Component.literal(
                                            zh
                                                    ? "点击执行 Supercraft (/viewrecipe)"
                                                    : "Click for Supercraft (/viewrecipe)")
                                    .withColor(0xff55ff55)),
                    mx,
                    my);
            return;
        }
        if (showTreeBtn && inside(mx, my, treeBtnX, treeBtnY, treeBtnW, 14)) {
            g.setComponentTooltipForNextFrame(
                    font,
                    List.of(
                            Component.literal(
                                            materialsView
                                                    ? (zh
                                                            ? "切换回配方视图"
                                                            : "Switch back to recipe grid")
                                                    : (zh
                                                            ? "展开原料缺口与采购清单"
                                                            : "Show material tree & shopping list"))
                                    .withColor(0xff55ff55)),
                    mx,
                    my);
            return;
        }
        for (var slot : activeSlots) {
            if (!slot.stack.isEmpty() && inside(mx, my, slot.x, slot.y, 16, 16)) {
                var mc = Minecraft.getInstance();
                var lines = new ArrayList<>(Screen.getTooltipFromItem(mc, slot.stack));
                if (!slot.extraTooltip.isEmpty()) {
                    lines.add(Component.empty());
                    lines.addAll(slot.extraTooltip);
                }
                g.setTooltipForNextFrame(
                        font,
                        lines,
                        slot.stack.getTooltipImage(),
                        mx,
                        my,
                        slot.stack.get(DataComponents.TOOLTIP_STYLE));
                return;
            }
        }
    }

    private RenderedSlot hoveredSlot(double mx, double my) {
        for (var slot : activeSlots) {
            if (!slot.stack.isEmpty() && inside(mx, my, slot.x, slot.y, 16, 16)) return slot;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (ItemListOverlay.click(this, event, twice)) return true;
        double mx = event.x(), my = event.y();
        int btn = event.button();

        if (btn == InputConstants.MOUSE_BUTTON_4) {
            if (ItemListFeature.navigateBack()) playClick();
            return true;
        }
        if (btn == InputConstants.MOUSE_BUTTON_5) {
            if (ItemListFeature.navigateForward()) playClick();
            return true;
        }

        if (fusion != null) return fusion.click(this, event);
        if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
            if (inside(mx, my, backBtnX, backBtnY, 14, 14) && ItemListFeature.canNavigateBack()) {
                playClick();
                ItemListFeature.navigateBack();
                return true;
            }
            if (inside(mx, my, fwdBtnX, fwdBtnY, 14, 14) && ItemListFeature.canNavigateForward()) {
                playClick();
                ItemListFeature.navigateForward();
                return true;
            }
            if (currentList().size() > 1) {
                if (inside(mx, my, prevBtnX, prevBtnY, 14, 14)) {
                    playClick();
                    stepPage(-1);
                    return true;
                }
                if (inside(mx, my, nextBtnX, nextBtnY, 14, 14)) {
                    playClick();
                    stepPage(1);
                    return true;
                }
            }
            if (showTreeBtn && inside(mx, my, treeBtnX, treeBtnY, treeBtnW, 14)) {
                playClick();
                materialsView = !materialsView;
                innerScroll = 0;
                return true;
            }
            if (materialsView && showTreeBtn) {
                if (inside(mx, my, rawToggleX, rawToggleY, rawToggleW, 13)) {
                    playClick();
                    expandRawTree = !expandRawTree;
                    innerScroll = 0;
                    return true;
                }
                for (var hit : buyHits) {
                    if (inside(mx, my, hit.x, hit.y, hit.w, hit.h)) {
                        playClick();
                        ItemListFeature.openAhBz(hit.neuId, hit.stack);
                        return true;
                    }
                }
            }
            if (tabs.size() >= 2) {
                for (int i = 0; i < tabs.size(); i++) {
                    int tx = left - TAB_W + 2;
                    int ty = top + 10 + i * TAB_STEP;
                    if (inside(mx, my, tx, ty, TAB_W, TAB_H)) {
                        playClick();
                        currentTab = i;
                        currentPage = 0;
                        innerScroll = 0;
                        if (!RecipeMaterialTree.supportsMaterials(currentRecipe()))
                            materialsView = false;
                        return true;
                    }
                }
            }
            if (showSupercraft && inside(mx, my, supercraftX - 1, supercraftY - 1, 18, 18)) {
                var r = currentRecipe();
                var mc = Minecraft.getInstance();
                if (r != null && mc.getConnection() != null) {
                    String id = r.output().id();
                    if (id.matches("[A-Z0-9_:;-]+")) {
                        playClick();
                        mc.getConnection().sendCommand("viewrecipe " + id);
                        return true;
                    }
                }
            }
        }

        var slot = hoveredSlot(mx, my);
        if (slot != null && !slot.neuId.isEmpty() && !"SKYBLOCK_COIN".equals(slot.neuId)) {
            if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
                boolean shiftHeld =
                        event.hasShiftDown() || Minecraft.getInstance().hasShiftDown();
                if (shiftHeld && ItemListFeature.config.shiftClickPriceTrend) {
                    if (ItemListFeature.openPriceHistory(slot.neuId)) playClick();
                    return true;
                }
                if (ItemListFeature.openRecipes(slot.neuId)) playClick();
                return true;
            }
            if (btn == InputConstants.MOUSE_BUTTON_RIGHT) {
                if (ItemListFeature.openUsages(slot.neuId)) playClick();
                return true;
            }
            if (btn == InputConstants.MOUSE_BUTTON_MIDDLE) {
                ItemListOverlay.selectItemForSearch(slot.neuId);
                playClick();
                return true;
            }
        }
        return super.mouseClicked(event, twice);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return ItemListOverlay.release(this, event) || super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return ItemListOverlay.drag(this, event) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (ItemListOverlay.scroll(this, x, y, vertical)) return true;
        if (fusion != null) return fusion.scroll(x, y, vertical);
        if (inside(x, y, left, top, PANEL_W, PANEL_H)) {
            if (innerMaxScroll > 0 && y >= top + 26 && y <= top + 150) {
                innerScroll = Math.clamp(innerScroll - vertical * 18.0, 0, innerMaxScroll);
                return true;
            }
            if (currentList().size() > 1) {
                stepPage(vertical > 0 ? -1 : 1);
                return true;
            }
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (ItemListOverlay.key(this, event)) return true;
        if (event.key() == InputConstants.KEY_LEFT) {
            stepPage(-1);
            return true;
        }
        if (event.key() == InputConstants.KEY_RIGHT) {
            stepPage(1);
            return true;
        }
        if (ItemListFeature.keyPrevRecipe != null && ItemListFeature.keyPrevRecipe.matches(event)) {
            if (ItemListFeature.navigateBack()) playClick();
            return true;
        }
        if (ItemListFeature.keyNextRecipe != null && ItemListFeature.keyNextRecipe.matches(event)) {
            if (ItemListFeature.navigateForward()) playClick();
            return true;
        }

        // Hover slot hotkeys inside recipe screen
        var mc = Minecraft.getInstance();
        double mx = mc.mouseHandler.xpos() * this.width / mc.getWindow().getScreenWidth();
        double my = mc.mouseHandler.ypos() * this.height / mc.getWindow().getScreenHeight();
        if (fusion != null
                && ItemListFeature.keyRecipe != null
                && ItemListFeature.keyRecipe.matches(event)
                && fusion.openIngredient(mx, my)) return true;
        var slot = hoveredSlot(mx, my);
        if (slot != null && !slot.neuId.isEmpty() && !"SKYBLOCK_COIN".equals(slot.neuId)) {
            if (ItemListFeature.keyRecipe != null && ItemListFeature.keyRecipe.matches(event)) {
                ItemListFeature.openRecipes(slot.neuId);
                return true;
            }
            if (ItemListFeature.keyUsage != null && ItemListFeature.keyUsage.matches(event)) {
                ItemListFeature.openUsages(slot.neuId);
                return true;
            }
            if (ItemListFeature.keyFavourite != null
                    && ItemListFeature.keyFavourite.matches(event)) {
                ItemListFeature.toggleFavourite(slot.neuId);
                return true;
            }
            if (ItemListFeature.keyAhBz != null && ItemListFeature.keyAhBz.matches(event)) {
                ItemListFeature.openAhBz(slot.neuId, slot.stack);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return ItemListOverlay.character(this, event) || super.charTyped(event);
    }

    private void stepPage(int delta) {
        int size = currentList().size();
        if (size <= 1) return;
        currentPage = Math.floorMod(currentPage + delta, size);
        innerScroll = 0;
        if (!RecipeMaterialTree.supportsMaterials(currentRecipe())) materialsView = false;
    }

    private void drawSlotBox(GuiGraphicsExtractor g, int x, int y, boolean hover) {
        var cfg = ItemListFeature.config;
        int base = cfg.resolvedSlotColor();
        int radius = cfg.roundSlotStyle ? 2 : 0;
        if ((base >>> 24) > 0 || hover) {
            int fill =
                    hover
                            ? UiTheme.mix(base == 0 ? 0x6020232b : base, UiTheme.ACCENT, 0.35f)
                            : base;
            NativeUi.rounded(g, x, y, 18, 18, radius, fill, false);
        }
        int border = hover ? UiTheme.ACCENT : cfg.resolvedBorderColor(UiTheme.BORDER);
        if ((border >>> 24) > 0) NativeUi.rounded(g, x, y, 18, 18, radius, border, true);
    }

    private void drawSmallBtn(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            int h,
            String label,
            boolean enabled,
            boolean hover) {
        int fill =
                !enabled
                        ? 0x55181a22
                        : (hover ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.35f) : UiTheme.CARD);
        int border = hover && enabled ? UiTheme.ACCENT : UiTheme.BORDER;
        NativeUi.pillButton(
                g, font, x, y, w, h, label, fill, border, enabled ? UiTheme.TEXT : 0xff555864);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return NativeUi.hit(mx, my, x, y, w, h);
    }

    private static void playClick() {
        NativeUi.playClick();
    }

    public static String kindLabel(NeuData.Kind kind, boolean zh) {
        return switch (kind) {
            case CRAFTING -> zh ? "SkyBlock 合成" : "Crafting";
            case FORGE -> zh ? "矮人锻造" : "The Forge";
            case NPC_SHOP -> zh ? "NPC 商店" : "NPC Shop";
            case KAT -> zh ? "Kat 宠物升级" : "Kat Upgrade";
            case TRADE -> zh ? "SkyBlock 交易" : "Trading";
            case MOB_LOOT -> zh ? "怪物掉落" : "Mob Loot";
            case ESSENCE -> zh ? "精华升星" : "Essence Upgrades";
        };
    }

    public static String duration(int seconds) {
        int d = seconds / 86400, h = seconds / 3600 % 24, m = seconds / 60 % 60, s = seconds % 60;
        var sb = new StringBuilder();
        if (d > 0) sb.append(d).append("d ");
        if (h > 0) sb.append(h).append("h ");
        if (m > 0) sb.append(m).append("m ");
        if (s > 0 || sb.isEmpty()) sb.append(s).append("s");
        return sb.toString().trim();
    }
}

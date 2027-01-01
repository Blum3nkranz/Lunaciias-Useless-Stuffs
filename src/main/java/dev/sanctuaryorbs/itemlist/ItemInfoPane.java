package dev.sanctuaryorbs.itemlist;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiTheme;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Left-side sliding in-game item information pane (NEU InfoPane counterpart). Displays item
 * identity, rarity, market prices, lore, repo info notes/Wiki URL, and quick action buttons (Open
 * Wiki, View Recipes, View Usages, Copy ID).
 */
public final class ItemInfoPane {
    private static String itemId;
    private static float slide = 0f;
    private static long lastFrameNs;
    private static double scrollOffset = 0;
    private static int maxScroll = 0;

    private static int paneX, paneY, paneW, paneH;
    private static int closeX, closeY, closeSize;
    private static int wikiBtnX, wikiBtnY, wikiBtnW, wikiBtnH;
    private static int recipeBtnX, recipeBtnY, recipeBtnW, recipeBtnH;
    private static int usageBtnX, usageBtnY, usageBtnW, usageBtnH;
    private static int marketBtnX, marketBtnY, marketBtnW, marketBtnH;
    private static int trendBtnX, trendBtnY, trendBtnW, trendBtnH;
    private static int copyIdX, copyIdY, copyIdW, copyIdH;
    private static boolean hasRecipeBtn, hasUsageBtn, hasWikiBtn, hasMarketBtn, hasTrendBtn;

    private static String cachedItemId;
    private static int cachedContentW = -1;
    private static long cachedPriceRev = -1;
    private static long cachedFontRev = -1;
    private static long cachedShardSummaryRev = -1;
    private static int cachedShardCroc = -1;
    private static boolean cachedZh, cachedCompact, cachedShardBuyOrder;
    private static List<FormattedCharSequence> cachedLines = List.of();

    private ItemInfoPane() {}

    public static void open(String neuId) {
        if (neuId == null || neuId.isBlank()) return;
        itemId = neuId;
        scrollOffset = 0;
        cachedItemId = null;
    }

    public static void close() {
        itemId = null;
        scrollOffset = 0;
        cachedItemId = null;
        cachedLines = List.of();
    }

    public static boolean isOpen() {
        return itemId != null;
    }

    public static String currentItemId() {
        return itemId;
    }

    public static boolean visible() {
        return itemId != null || slide > 0.01f;
    }

    private static void updateGeometry(Screen screen) {
        long now = System.nanoTime();
        float dt = lastFrameNs == 0 ? 0.016f : Math.min(0.1f, (now - lastFrameNs) / 1_000_000_000f);
        lastFrameNs = now;
        float target = itemId != null ? 1f : 0f;
        float speed = 11f * dt;
        slide = slide < target ? Math.min(target, slide + speed) : Math.max(target, slide - speed);

        int pad = ItemListFeature.config.panePadding;
        paneW =
                Math.clamp(
                        Math.round(screen.width / 3f * ItemListFeature.config.paneWidthMult),
                        140,
                        Math.max(150, (int) (screen.width * 0.45f)));
        paneH = Math.max(120, screen.height - pad * 2);
        paneY = pad;
        paneX = Math.round(-paneW + (paneW + pad) * slide);
        closeSize = 14;
        closeX = paneX + paneW - closeSize - 6;
        closeY = paneY + 6;
    }

    public static boolean hit(Screen screen, double x, double y) {
        if (screen == null || !visible()) return false;
        return x >= paneX && x <= paneX + paneW && y >= paneY && y <= paneY + paneH;
    }

    public static void render(Screen screen, GuiGraphicsExtractor g, int mx, int my, float delta) {
        updateGeometry(screen);
        if (slide <= 0.01f) return;
        var data = ItemListFeature.data();
        if (data == null || itemId == null) return;
        var entry = data.items.get(itemId);
        if (entry == null) {
            close();
            return;
        }

        UiTheme.apply();
        var mc = Minecraft.getInstance();
        var font = mc.font;
        boolean zh = ItemListFeature.isZh();
        var cfg = ItemListFeature.config;
        int bg = cfg.resolvedBackgroundColor();
        int border = cfg.resolvedBorderColor(UiTheme.BORDER);

        if ((bg >>> 24) > 0) NativeUi.rounded(g, paneX, paneY, paneW, paneH, 6, bg, false);
        if ((border >>> 24) > 0) NativeUi.rounded(g, paneX, paneY, paneW, paneH, 6, border, true);

        // Close button
        boolean closeHover = inside(mx, my, closeX, closeY, closeSize, closeSize);
        NativeUi.rounded(
                g,
                closeX,
                closeY,
                closeSize,
                closeSize,
                3,
                closeHover ? 0xccaa3344 : 0x802a2e39,
                false);
        g.centeredText(font, "×", closeX + closeSize / 2, closeY + 3, 0xffffffff);

        // Header: icon + name + ID
        var stack = ItemListFeature.stackFor(itemId);
        int contentX = paneX + 8;
        int contentW = paneW - 16;
        int y = paneY + 8;

        g.item(stack, contentX, y);
        String title = entry.cleanName();
        String clippedTitle = font.plainSubstrByWidth(title, Math.max(20, contentW - 40));
        g.text(
                font,
                Component.literal(clippedTitle).withColor(NeuData.rarityColor(entry.rarity())),
                contentX + 20,
                y + 1,
                0xffffffff,
                true);

        String idLabel = itemId;
        copyIdX = contentX + 20;
        copyIdY = y + 11;
        copyIdW = Math.min(contentW - 24, font.width(idLabel) + 6);
        copyIdH = 10;
        boolean idHover = inside(mx, my, copyIdX, copyIdY, copyIdW, copyIdH);
        g.text(
                font,
                font.plainSubstrByWidth(idLabel, Math.max(20, contentW - 26)),
                copyIdX,
                copyIdY,
                idHover ? UiTheme.ACCENT : UiTheme.MUTED,
                false);

        y += 26;

        // Action buttons row
        int btnY = y;
        int btnH = 16;
        int gap = 4;
        String wikiUrl = ItemListFeature.wikiUrl(itemId, entry.displayName(), data);
        hasWikiBtn = !wikiUrl.isEmpty();
        int recipeCount = data.recipesByOutput.getOrDefault(itemId, List.of()).size();
        int usageCount = data.usagesByInput.getOrDefault(itemId, List.of()).size();
        boolean fusion = ShardRecipes.useFusion(data, itemId, false);
        hasRecipeBtn = recipeCount > 0 || fusion;
        hasUsageBtn = usageCount > 0;

        int bx = contentX;
        if (hasWikiBtn) {
            String lbl = zh ? "打开 Wiki" : "Open Wiki";
            wikiBtnX = bx;
            wikiBtnY = btnY;
            wikiBtnW = Math.min(contentW, font.width(lbl) + 12);
            wikiBtnH = btnH;
            drawButton(
                    g,
                    font,
                    wikiBtnX,
                    wikiBtnY,
                    wikiBtnW,
                    wikiBtnH,
                    lbl,
                    inside(mx, my, wikiBtnX, wikiBtnY, wikiBtnW, wikiBtnH),
                    UiTheme.ACCENT);
            bx += wikiBtnW + gap;
        }
        if (hasRecipeBtn) {
            String lbl =
                    fusion
                            ? (zh ? "融合配方" : "Fusion")
                            : (zh ? "配方 " : "Recipes ") + "(" + recipeCount + ")";
            int w = font.width(lbl) + 10;
            if (bx + w > paneX + paneW - 8) {
                bx = contentX;
                btnY += btnH + 3;
            }
            recipeBtnX = bx;
            recipeBtnY = btnY;
            recipeBtnW = Math.min(contentW, w);
            recipeBtnH = btnH;
            drawButton(
                    g,
                    font,
                    recipeBtnX,
                    recipeBtnY,
                    recipeBtnW,
                    recipeBtnH,
                    lbl,
                    inside(mx, my, recipeBtnX, recipeBtnY, recipeBtnW, recipeBtnH),
                    UiTheme.CARD);
            bx += recipeBtnW + gap;
        }
        if (hasUsageBtn) {
            String lbl = (zh ? "用途 " : "Usages ") + "(" + usageCount + ")";
            int w = font.width(lbl) + 10;
            if (bx + w > paneX + paneW - 8) {
                bx = contentX;
                btnY += btnH + 3;
            }
            usageBtnX = bx;
            usageBtnY = btnY;
            usageBtnW = Math.min(contentW, w);
            usageBtnH = btnH;
            drawButton(
                    g,
                    font,
                    usageBtnX,
                    usageBtnY,
                    usageBtnW,
                    usageBtnH,
                    lbl,
                    inside(mx, my, usageBtnX, usageBtnY, usageBtnW, usageBtnH),
                    UiTheme.CARD);
            bx += usageBtnW + gap;
        }
        hasMarketBtn = !"SKYBLOCK_MENU".equals(itemId);
        if (hasMarketBtn) {
            String lbl = zh ? "查市价" : "AH/BZ";
            int w = font.width(lbl) + 10;
            if (bx + w > paneX + paneW - 8) {
                bx = contentX;
                btnY += btnH + 3;
            }
            marketBtnX = bx;
            marketBtnY = btnY;
            marketBtnW = Math.min(contentW, w);
            marketBtnH = btnH;
            drawButton(
                    g,
                    font,
                    marketBtnX,
                    marketBtnY,
                    marketBtnW,
                    marketBtnH,
                    lbl,
                    inside(mx, my, marketBtnX, marketBtnY, marketBtnW, marketBtnH),
                    UiTheme.CARD);
            bx += marketBtnW + gap;
        }
        hasTrendBtn = !"SKYBLOCK_MENU".equals(itemId);
        if (hasTrendBtn) {
            String lbl = zh ? "趋势" : "Trend";
            int w = font.width(lbl) + 10;
            if (bx + w > paneX + paneW - 8) {
                bx = contentX;
                btnY += btnH + 3;
            }
            trendBtnX = bx;
            trendBtnY = btnY;
            trendBtnW = Math.min(contentW, w);
            trendBtnH = btnH;
            drawButton(
                    g,
                    font,
                    trendBtnX,
                    trendBtnY,
                    trendBtnW,
                    trendBtnH,
                    lbl,
                    inside(mx, my, trendBtnX, trendBtnY, trendBtnW, trendBtnH),
                    UiTheme.CARD);
        }

        int bodyTop = btnY + btnH + 6;
        int bodyBottom = paneY + paneH - 8;
        int bodyHeight = Math.max(20, bodyBottom - bodyTop);
        g.fill(contentX, bodyTop - 3, paneX + paneW - 8, bodyTop - 2, UiTheme.BORDER);

        // Cache wrapped lines unless item, width, prices, locale, font, compact, or shard flags
        // changed
        long priceRev = MarketPriceService.revision();
        long fontRev = dev.sanctuaryorbs.ui.FontSizing.revision();
        long shardSummaryRev = ShardRecipes.summaryRevision();
        int shardCroc = cfg.shardCrocodileLevel;
        boolean shardBuyOrder = cfg.shardBuyOrder;
        boolean compact = cfg.compactTooltipPrices;
        if (!itemId.equals(cachedItemId)
                || contentW != cachedContentW
                || priceRev != cachedPriceRev
                || zh != cachedZh
                || fontRev != cachedFontRev
                || compact != cachedCompact
                || shardSummaryRev != cachedShardSummaryRev
                || shardCroc != cachedShardCroc
                || shardBuyOrder != cachedShardBuyOrder) {
            var lines = new ArrayList<FormattedCharSequence>();
            String rarity = NeuData.rarityLabel(entry.rarity());
            if (!rarity.isEmpty()) {
                addWrapped(
                        lines,
                        font,
                        Component.literal((zh ? "稀有度: " : "Rarity: ") + rarity)
                                .withColor(NeuData.rarityColor(entry.rarity())),
                        contentW - 6);
            }

            // Market prices section
            var priceLines =
                    ItemListFeature.prices()
                            .formatTooltipLines(itemId, data, 1, false, zh, compact);
            String fusionLine = "";
            if (ShardRecipes.useFusion(data, itemId, false)) {
                double fusionUnit = ShardRecipes.cheapestFusionCost(data, itemId);
                if (Double.isFinite(fusionUnit) && fusionUnit > 0.0) {
                    fusionLine =
                            ShardRecipes.formatFusionPriceLine(
                                    fusionUnit, 1, shardCroc, shardBuyOrder);
                }
            }
            if (!priceLines.isEmpty() || !fusionLine.isEmpty()) {
                addWrapped(
                        lines,
                        font,
                        Component.literal(zh ? "── 市场参考价 ──" : "── Market Prices ──")
                                .withColor(UiTheme.ACCENT),
                        contentW - 6);
                for (String pl : priceLines) {
                    if (pl.isEmpty()) continue;
                    addWrapped(lines, font, NeuItemBuilder.legacy(pl), contentW - 6);
                }
                if (!fusionLine.isEmpty()) {
                    addWrapped(lines, font, NeuItemBuilder.legacy(fusionLine), contentW - 6);
                }
                lines.add(FormattedCharSequence.EMPTY);
            }

            // Extra info section (NEU info text or wiki URL)
            if (!entry.info().isEmpty()) {
                addWrapped(
                        lines,
                        font,
                        Component.literal(zh ? "── 百科信息 ──" : "── Information ──")
                                .withColor(UiTheme.ACCENT),
                        contentW - 6);
                for (String line : entry.info()) {
                    addWrapped(lines, font, NeuItemBuilder.legacy(line), contentW - 6);
                }
                lines.add(FormattedCharSequence.EMPTY);
            }

            // Lore section
            if (!entry.lore().isEmpty()) {
                addWrapped(
                        lines,
                        font,
                        Component.literal(zh ? "── 物品描述 ──" : "── Item Lore ──")
                                .withColor(UiTheme.ACCENT),
                        contentW - 6);
                for (String line : entry.lore()) {
                    addWrapped(lines, font, NeuItemBuilder.legacy(line), contentW - 6);
                }
            }
            cachedItemId = itemId;
            cachedContentW = contentW;
            cachedPriceRev = priceRev;
            cachedFontRev = fontRev;
            cachedZh = zh;
            cachedCompact = compact;
            cachedShardSummaryRev = shardSummaryRev;
            cachedShardCroc = shardCroc;
            cachedShardBuyOrder = shardBuyOrder;
            cachedLines = List.copyOf(lines);
        }
        var lines = cachedLines;

        int lineHeight = 10;
        int totalHeight = lines.size() * lineHeight;
        maxScroll = Math.max(0, totalHeight - bodyHeight);
        scrollOffset = Math.clamp(scrollOffset, 0, maxScroll);

        g.enableScissor(paneX + 4, bodyTop, paneX + paneW - 4, bodyBottom);
        int drawY = bodyTop - (int) Math.round(scrollOffset);
        for (var seq : lines) {
            if (drawY + lineHeight >= bodyTop && drawY <= bodyBottom) {
                g.text(font, seq, contentX, drawY, UiTheme.TEXT, false);
            }
            drawY += lineHeight;
        }
        g.disableScissor();

        if (maxScroll > 0) {
            int trackH = bodyHeight;
            int thumbH = Math.max(16, (int) (trackH * (bodyHeight / (double) totalHeight)));
            int thumbY = bodyTop + (int) Math.round((trackH - thumbH) * (scrollOffset / maxScroll));
            NativeUi.scrollbar(
                    g,
                    paneX + paneW - 7,
                    bodyTop,
                    trackH,
                    thumbY,
                    thumbH,
                    mx >= paneX + paneW - 10);
        }
    }

    private static void addWrapped(
            List<FormattedCharSequence> out,
            net.minecraft.client.gui.Font font,
            Component comp,
            int maxWidth) {
        var split = font.split(comp, Math.max(40, maxWidth));
        if (split.isEmpty()) out.add(FormattedCharSequence.EMPTY);
        else out.addAll(split);
    }

    private static void drawButton(
            GuiGraphicsExtractor g,
            net.minecraft.client.gui.Font font,
            int x,
            int y,
            int w,
            int h,
            String label,
            boolean hover,
            int base) {
        int fill = hover ? UiTheme.mix(base, 0xffffffff, 0.2f) : base;
        int textColor = base == UiTheme.ACCENT ? 0xff15171d : UiTheme.TEXT;
        NativeUi.pillButton(g, font, x, y, w, h, label, fill, UiTheme.BORDER, textColor);
    }

    public static boolean click(Screen screen, MouseButtonEvent event) {
        if (!hit(screen, event.x(), event.y())) return false;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
        double mx = event.x(), my = event.y();
        if (inside(mx, my, closeX, closeY, closeSize, closeSize)) {
            playClick();
            close();
            return true;
        }
        if (hasWikiBtn && inside(mx, my, wikiBtnX, wikiBtnY, wikiBtnW, wikiBtnH)) {
            ItemListFeature.openWikiById(itemId);
            return true;
        }
        if (hasRecipeBtn && inside(mx, my, recipeBtnX, recipeBtnY, recipeBtnW, recipeBtnH)) {
            playClick();
            ItemListFeature.openRecipes(itemId);
            return true;
        }
        if (hasUsageBtn && inside(mx, my, usageBtnX, usageBtnY, usageBtnW, usageBtnH)) {
            playClick();
            ItemListFeature.openUsages(itemId);
            return true;
        }
        if (hasMarketBtn && inside(mx, my, marketBtnX, marketBtnY, marketBtnW, marketBtnH)) {
            playClick();
            ItemListFeature.openAhBz(itemId, ItemListFeature.stackFor(itemId));
            return true;
        }
        if (hasTrendBtn && inside(mx, my, trendBtnX, trendBtnY, trendBtnW, trendBtnH)) {
            playClick();
            ItemListFeature.openPriceHistory(itemId);
            return true;
        }
        if (inside(mx, my, copyIdX, copyIdY, copyIdW, copyIdH) && itemId != null) {
            playClick();
            var mc = Minecraft.getInstance();
            mc.keyboardHandler.setClipboard(itemId);
            if (mc.player != null) {
                mc.player.sendSystemMessage(
                        Component.literal("[Selene] ")
                                .append(
                                        ItemListFeature.label(
                                                "已复制物品 ID: " + itemId,
                                                "Copied item ID: " + itemId)));
            }
            return true;
        }
        return true;
    }

    public static boolean scroll(Screen screen, double x, double y, double vertical) {
        if (!hit(screen, x, y)) return false;
        scrollOffset = Math.clamp(scrollOffset - vertical * 18.0, 0, maxScroll);
        return true;
    }

    public static boolean key(KeyEvent event) {
        if (itemId == null) return false;
        if (event.key() == InputConstants.KEY_ESCAPE) {
            close();
            return true;
        }
        return false;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return NativeUi.hit(mx, my, x, y, w, h);
    }

    private static void playClick() {
        NativeUi.playClick();
    }
}

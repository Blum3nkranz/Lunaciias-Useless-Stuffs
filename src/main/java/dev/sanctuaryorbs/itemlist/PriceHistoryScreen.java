package dev.sanctuaryorbs.itemlist;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.MarketKind;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Point;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Range;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Series;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Summary;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.Target;
import dev.sanctuaryorbs.itemlist.PriceHistoryData.YAxis;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiTheme;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Interactive multi-day price trend viewer triggered via Shift+Left-Click in ItemList / Recipes or
 * the InfoPane Trend button. Data sourced from SkyCoflnet public history API; layout and legend
 * interactions inspired by Skysoft (LGPL-3.0, behavioral reference only).
 */
public final class PriceHistoryScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return NativeUi.hit(mx, my, x, y, w, h);
        }
    }

    private static final int CARD_W = 396;
    private static final int CARD_H = 272;
    private static final int PLOT_X = 48;
    private static final int PLOT_Y = 101;
    private static final int PLOT_W = CARD_W - PLOT_X - 12;
    private static final int PLOT_H = CARD_H - PLOT_Y - 38;

    private static final int COL_PRIMARY = 0xff55e6ff;
    private static final int COL_BZ_SELL = 0xffffb84d;
    private static final int COL_AH_MIN = 0xff55e68a;
    private static final int COL_AH_MAX = 0xffff6b81;
    private static final int COL_BAND = 0x2688aaff;
    private static final int COL_BAND_SWATCH = 0xff88aaff;
    private static final int COL_VOL_BAR = 0x2c55aaff;
    private static final int COL_UP = 0xff55e68a;
    private static final int COL_DOWN = 0xffff6b81;
    private static final int COL_BZ_BADGE = 0xff3ec6e0;
    private static final int COL_AH_BADGE = 0xffe5b243;

    private static final DateTimeFormatter FMT_DATE =
            DateTimeFormatter.ofPattern("MM-dd").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter FMT_HOUR =
            DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter FMT_TIP_DAY =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter FMT_TIP_SEC =
            DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final Screen parent;
    private final String neuId;
    private Range selectedRange;
    private boolean stepLine;
    private int petLevelFilter;
    private boolean showPrimary = true;
    private boolean showSecondary = true;
    private boolean showHigh = false;
    private boolean showBand = false;
    private boolean forceNextPoll = false;

    private int left, top;
    private float scale = 1f;
    private final List<Hit> hits = new ArrayList<>();

    public PriceHistoryScreen(Screen parent, String neuId) {
        super(Component.literal(neuId == null ? "" : neuId));
        this.parent = parent instanceof PriceHistoryScreen ps ? ps.parent : parent;
        this.neuId = neuId == null ? "" : neuId;
        this.selectedRange = Range.parse(ItemListFeature.config.priceTrendRange);
        this.stepLine = ItemListFeature.config.priceTrendStepLine;
        this.petLevelFilter = 0;
    }

    public Screen rootParent() {
        return parent;
    }

    public String itemId() {
        return neuId;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
        // Keep transparent world background matching ItemRecipeScreen
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        UiTheme.apply();
        boolean zh = ItemListFeature.isZh();
        var cfg = ItemListFeature.config;
        var data = ItemListFeature.data();
        var prices = ItemListFeature.prices();
        var resolvedTarget = PriceHistoryLogic.resolveTarget(neuId, data, prices, petLevelFilter);

        boolean force = forceNextPoll;
        forceNextPoll = false;
        Range requestRange =
                selectedRange.supports(resolvedTarget.primaryMarket()) ? selectedRange : Range.D7;
        var fetch = PriceHistoryService.poll(neuId, requestRange, petLevelFilter, force);
        Series series = fetch.series();
        MarketKind activeMarket = series != null ? series.market() : resolvedTarget.primaryMarket();
        Range activeRange =
                series != null
                        ? series.range()
                        : (selectedRange.supports(activeMarket) ? selectedRange : Range.D7);
        Target activeTarget = series != null ? series.target() : resolvedTarget;

        int right = ItemListOverlay.panelLeft(this);
        if (right <= 0) right = this.width;
        int availW = Math.max(120, right - 12);
        int availH = Math.max(120, this.height - 14);
        scale = Math.min(1f, Math.min(availW / (float) CARD_W, availH / (float) CARD_H));
        left = (right - Math.round(CARD_W * scale)) / 2;
        top = (this.height - Math.round(CARD_H * scale)) / 2;

        double lx = (mx - left) / scale;
        double ly = (my - top) / scale;
        if (ItemListOverlay.hit(this, mx, my)) {
            lx = -1;
            ly = -1;
        }
        hits.clear();

        int bgColor = cfg.resolvedBackgroundColor();
        int borderColor = cfg.resolvedBorderColor(UiTheme.BORDER);
        int slotColor = cfg.resolvedSlotColor();

        g.pose().pushMatrix();
        g.pose().translate((float) left, (float) top);
        g.pose().scale(scale, scale);

        // Main card backdrop
        if ((bgColor >>> 24) > 0) NativeUi.rounded(g, 0, 0, CARD_W, CARD_H, 6, bgColor, false);
        if ((borderColor >>> 24) > 0) NativeUi.rounded(g, 0, 0, CARD_W, CARD_H, 6, borderColor, true);

        renderHeader(g, lx, ly, zh, data, activeMarket);
        renderKpiStrip(g, zh, activeMarket, series, prices, slotColor, borderColor);
        renderToolbar(g, lx, ly, zh, activeMarket, activeRange, activeTarget);
        renderLegend(g, lx, ly, zh, activeMarket);
        renderPlotArea(g, lx, ly, zh, fetch, activeMarket, activeRange);
        renderFooter(g, lx, ly, zh, fetch, activeTarget, data);

        g.pose().popMatrix();

        // Keep right-side ItemList overlay interactive
        ItemListOverlay.render(this, g, mx, my, delta);
    }

    private void renderHeader(
            GuiGraphicsExtractor g,
            double lx,
            double ly,
            boolean zh,
            NeuData data,
            MarketKind market) {
        boolean canBack = ItemListFeature.canPriceHistoryBack();
        boolean canFwd = ItemListFeature.canPriceHistoryForward();
        drawSmallBtn(
                g, 8, 8, 14, 14, "◀", canBack, NativeUi.hit(lx, ly, 8, 8, 14, 14),
                canBack ? () -> ItemListFeature.priceHistoryBack() : null);
        drawSmallBtn(
                g, 24, 8, 14, 14, "▶", canFwd, NativeUi.hit(lx, ly, 24, 8, 14, 14),
                canFwd ? () -> ItemListFeature.priceHistoryForward() : null);

        var stack = ItemListFeature.stackFor(neuId);
        g.item(stack, 42, 7);

        var entry = data != null ? data.items.get(neuId) : null;
        String displayName = entry != null ? entry.cleanName() : neuId;
        int nameColor = entry != null ? NeuData.rarityColor(entry.rarity()) : UiTheme.TEXT;

        String badge = market == MarketKind.BAZAAR ? "Bazaar" : "AH";
        int badgeColor = market == MarketKind.BAZAAR ? COL_BZ_BADGE : COL_AH_BADGE;
        int badgeW = font.width(badge) + 8;

        int rightCursor = CARD_W - 8;
        drawSmallBtn(
                g, rightCursor - 14, 8, 14, 14, "×", true,
                NativeUi.hit(lx, ly, rightCursor - 14, 8, 14, 14), this::onClose);
        rightCursor -= 18;
        drawSmallBtn(
                g, rightCursor - 14, 8, 14, 14, "↻", true,
                NativeUi.hit(lx, ly, rightCursor - 14, 8, 14, 14),
                () -> forceNextPoll = true);
        rightCursor -= 18;

        int maxNameW = Math.max(40, rightCursor - badgeW - 68);
        String clipped = font.plainSubstrByWidth(displayName, maxNameW);
        int nameW = font.width(clipped);
        g.text(font, clipped, 62, 11, nameColor, true);

        int bx = 62 + nameW + 6;
        NativeUi.rounded(g, bx, 9, badgeW, 12, 3, (0x33 << 24) | (badgeColor & 0xffffff), false);
        NativeUi.rounded(g, bx, 9, badgeW, 12, 3, badgeColor, true);
        g.centeredText(font, badge, bx + badgeW / 2, 11, badgeColor);
    }

    private void renderKpiStrip(
            GuiGraphicsExtractor g,
            boolean zh,
            MarketKind market,
            Series series,
            MarketPrices prices,
            int slotColor,
            int borderColor) {
        int cardGap = 6;
        int totalW = CARD_W - 16;
        int kpiW = (totalW - cardGap * 3) / 4;
        int kpiY = 29;
        int kpiH = 31;
        Summary s = series != null ? series.summary() : null;

        if (market == MarketKind.BAZAAR) {
            String v1 = s != null && s.latestPrimary() > 0 ? MarketPrices.formatShort(s.latestPrimary()) : "—";
            String v2 = s != null && s.latestSecondary() > 0 ? MarketPrices.formatShort(s.latestSecondary()) : "—";
            String v3 = s != null ? formatSignedPct(s.changePercent()) : "—";
            int c3 = s == null ? UiTheme.MUTED : (s.changePercent() >= 0 ? COL_UP : COL_DOWN);
            String sub3 = s != null ? (zh ? "价差 " : "Spread ") + String.format(Locale.US, "%.1f%%", s.spreadPercent()) : "";
            String v4 =
                    s != null
                            ? MarketPrices.formatShort(s.periodHigh())
                                    + " / "
                                    + MarketPrices.formatShort(s.periodLow())
                            : "—";

            drawKpiCard(g, 8, kpiY, kpiW, kpiH, zh ? "即买价" : "Instant Buy", v1, COL_PRIMARY, "", slotColor, borderColor);
            drawKpiCard(g, 8 + (kpiW + cardGap), kpiY, kpiW, kpiH, zh ? "即卖价" : "Instant Sell", v2, COL_BZ_SELL, "", slotColor, borderColor);
            drawKpiCard(g, 8 + 2 * (kpiW + cardGap), kpiY, kpiW, kpiH, zh ? "区间涨跌" : "Change", v3, c3, sub3, slotColor, borderColor);
            drawKpiCard(g, 8 + 3 * (kpiW + cardGap), kpiY, kpiW, kpiH, zh ? "区间高 / 低" : "High / Low", v4, UiTheme.TEXT, "", slotColor, borderColor);
        } else {
            long lbin = prices != null ? prices.lowestBin(neuId) : -1L;
            String v1 = s != null && s.latestPrimary() > 0 ? MarketPrices.formatShort(s.latestPrimary()) : "—";
            String sub1 = lbin > 0 ? "LBIN " + MarketPrices.formatShort(lbin) : "";
            String v2 = s != null ? formatSignedPct(s.changePercent()) : "—";
            int c2 = s == null ? UiTheme.MUTED : (s.changePercent() >= 0 ? COL_UP : COL_DOWN);
            String v3 =
                    s != null
                            ? MarketPrices.formatShort(s.periodHigh())
                                    + " / "
                                    + MarketPrices.formatShort(s.periodLow())
                            : "—";
            String v4 = s != null ? MarketPrices.formatShort(s.totalVolume()) : "—";
            String sub4 = s != null ? MarketPrices.formatShort(s.avgDailyVolume()) + "/d" : "";

            drawKpiCard(g, 8, kpiY, kpiW, kpiH, zh ? "最新均价" : "Latest Avg", v1, COL_PRIMARY, sub1, slotColor, borderColor);
            drawKpiCard(g, 8 + (kpiW + cardGap), kpiY, kpiW, kpiH, zh ? "区间涨跌" : "Change", v2, c2, "", slotColor, borderColor);
            drawKpiCard(g, 8 + 2 * (kpiW + cardGap), kpiY, kpiW, kpiH, zh ? "区间高 / 低" : "High / Low", v3, UiTheme.TEXT, "", slotColor, borderColor);
            drawKpiCard(g, 8 + 3 * (kpiW + cardGap), kpiY, kpiW, kpiH, zh ? "成交总量" : "Volume", v4, COL_AH_BADGE, sub4, slotColor, borderColor);
        }
    }

    private void drawKpiCard(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            int h,
            String title,
            String value,
            int valueColor,
            String sub,
            int fill,
            int border) {
        NativeUi.rounded(g, x, y, w, h, 3, fill == 0 ? 0x801a1e28 : fill, false);
        if ((border >>> 24) > 0) NativeUi.rounded(g, x, y, w, h, 3, border, true);
        g.text(font, font.plainSubstrByWidth(title, w - 8), x + 5, y + 4, UiTheme.MUTED, false);
        if (sub.isEmpty()) {
            g.text(font, font.plainSubstrByWidth(value, w - 8), x + 5, y + 16, valueColor, true);
        } else {
            g.text(font, font.plainSubstrByWidth(value, w - 8), x + 5, y + 13, valueColor, true);
            g.text(font, font.plainSubstrByWidth(sub, w - 8), x + 5, y + 22, 0xff9aa3b2, false);
        }
    }

    private void renderToolbar(
            GuiGraphicsExtractor g,
            double lx,
            double ly,
            boolean zh,
            MarketKind market,
            Range activeRange,
            Target target) {
        int y = 65;
        int x = 8;
        for (var r : Range.forMarket(market)) {
            String lbl = r.label();
            int w = Math.max(24, font.width(lbl) + 10);
            boolean active = r == activeRange;
            boolean hover = NativeUi.hit(lx, ly, x, y, w, 15);
            drawPill(g, x, y, w, 15, lbl, active, hover, () -> {
                selectedRange = r;
                ItemListFeature.config.priceTrendRange = r.label();
                ItemListFeature.config.save();
            });
            x += w + 3;
        }

        if (target.isPet()) {
            x += 4;
            String lvLabel = petLevelFilter == 0 ? (zh ? "全部等级" : "All Lv") : ("Lv." + petLevelFilter);
            int w = Math.max(38, font.width(lvLabel) + 10);
            boolean hover = NativeUi.hit(lx, ly, x, y, w, 15);
            drawPill(g, x, y, w, 15, lvLabel, petLevelFilter > 0, hover, () -> {
                if (petLevelFilter == 0) petLevelFilter = 100;
                else if (petLevelFilter == 100 && target.supportsLv200()) petLevelFilter = 200;
                else petLevelFilter = 0;
            });
        }

        String lineLbl = stepLine ? (zh ? "阶梯" : "Step") : (zh ? "折线" : "Line");
        int lw = Math.max(34, font.width(lineLbl) + 10);
        int lxBtn = CARD_W - 8 - lw;
        boolean lHover = NativeUi.hit(lx, ly, lxBtn, y, lw, 15);
        drawPill(g, lxBtn, y, lw, 15, lineLbl, stepLine, lHover, () -> {
            stepLine = !stepLine;
            ItemListFeature.config.priceTrendStepLine = stepLine;
            ItemListFeature.config.save();
        });
    }

    private void renderLegend(
            GuiGraphicsExtractor g, double lx, double ly, boolean zh, MarketKind market) {
        int x = 8;
        int y = 85;
        if (market == MarketKind.BAZAAR) {
            x = drawLegendToggle(
                    g, lx, ly, x, y, zh ? "即买" : "Instant Buy", COL_PRIMARY, showPrimary,
                    () -> showPrimary = !showPrimary);
            x = drawLegendToggle(
                    g, lx, ly, x, y, zh ? "即卖" : "Instant Sell", COL_BZ_SELL, showSecondary,
                    () -> showSecondary = !showSecondary);
            drawLegendToggle(
                    g, lx, ly, x, y, zh ? "波动带" : "Range Band", COL_BAND_SWATCH, showBand,
                    () -> showBand = !showBand);
        } else {
            x = drawLegendToggle(
                    g, lx, ly, x, y, zh ? "均价" : "Average", COL_PRIMARY, showPrimary,
                    () -> showPrimary = !showPrimary);
            x = drawLegendToggle(
                    g, lx, ly, x, y, zh ? "最低" : "Min", COL_AH_MIN, showSecondary,
                    () -> showSecondary = !showSecondary);
            drawLegendToggle(
                    g, lx, ly, x, y, zh ? "最高" : "Max", COL_AH_MAX, showHigh,
                    () -> showHigh = !showHigh);
        }
    }

    private int drawLegendToggle(
            GuiGraphicsExtractor g,
            double lx,
            double ly,
            int x,
            int y,
            String label,
            int color,
            boolean enabled,
            Runnable toggle) {
        int w = 10 + font.width(label) + 4;
        boolean hover = NativeUi.hit(lx, ly, x, y - 1, w, 12);
        int swatch = enabled ? color : 0xff525866;
        int textColor = enabled ? (hover ? 0xffffffff : UiTheme.TEXT) : 0xff666d7c;
        g.fill(x + 1, y + 2, x + 7, y + 8, swatch);
        if (!enabled) {
            g.fill(x + 2, y + 3, x + 6, y + 7, 0xff161922);
        }
        g.text(font, label, x + 10, y + 1, textColor, false);
        hits.add(new Hit(x, y - 1, w, 12, toggle));
        return x + w + 8;
    }

    private void renderPlotArea(
            GuiGraphicsExtractor g,
            double lx,
            double ly,
            boolean zh,
            PriceHistoryService.FetchState fetch,
            MarketKind market,
            Range range) {
        NativeUi.rounded(g, PLOT_X, PLOT_Y, PLOT_W, PLOT_H, 3, 0xaa0f1218, false);
        NativeUi.rounded(g, PLOT_X, PLOT_Y, PLOT_W, PLOT_H, 3, UiTheme.BORDER, true);

        switch (fetch.status()) {
            case LOADING -> {
                g.centeredText(
                        font,
                        zh ? "正在从 SkyCoflnet 获取行情…" : "Loading SkyCoflnet history…",
                        PLOT_X + PLOT_W / 2,
                        PLOT_Y + PLOT_H / 2 - 4,
                        UiTheme.MUTED);
                return;
            }
            case EMPTY -> {
                g.centeredText(
                        font,
                        zh
                                ? "暂无市场交易记录（可能为灵魂绑定或非交易物品）"
                                : "No market history (may be soulbound or untradable)",
                        PLOT_X + PLOT_W / 2,
                        PLOT_Y + PLOT_H / 2 - 4,
                        UiTheme.MUTED);
                return;
            }
            case RATE_LIMITED, ERROR -> {
                String msg =
                        fetch.status() == PriceHistoryService.Status.RATE_LIMITED
                                ? (zh ? "请求过于频繁，请稍后重试" : "Rate limited — please retry shortly")
                                : (zh ? "行情加载失败: " : "Failed to load: ") + fetch.message();
                g.centeredText(
                        font,
                        font.plainSubstrByWidth(msg, PLOT_W - 20),
                        PLOT_X + PLOT_W / 2,
                        PLOT_Y + PLOT_H / 2 - 14,
                        COL_DOWN);
                String retryLbl = zh ? "重试" : "Retry";
                int rw = Math.max(44, font.width(retryLbl) + 16);
                int rx = PLOT_X + (PLOT_W - rw) / 2;
                int ry = PLOT_Y + PLOT_H / 2 + 2;
                drawPill(
                        g, rx, ry, rw, 16, retryLbl, false,
                        NativeUi.hit(lx, ly, rx, ry, rw, 16),
                        () -> forceNextPoll = true);
                return;
            }
            case READY -> {}
        }

        var series = fetch.series();
        if (series == null || series.points().isEmpty()) return;
        var points = series.points();

        boolean effHigh = market == MarketKind.AUCTION && showHigh;
        boolean effBand = market == MarketKind.BAZAAR && showBand;
        boolean hasVisibleSeries = showPrimary || showSecondary || effHigh || effBand;
        if (!hasVisibleSeries) {
            g.centeredText(
                    font,
                    zh ? "请至少开启一条曲线" : "Select at least one series above",
                    PLOT_X + PLOT_W / 2,
                    PLOT_Y + PLOT_H / 2 - 4,
                    UiTheme.MUTED);
            return;
        }

        YAxis axis =
                PriceHistoryLogic.computeYAxis(points, showPrimary, showSecondary, effHigh, effBand);

        // Horizontal gridlines & Y-axis labels
        int innerTop = PLOT_Y + 6;
        int innerBot = PLOT_Y + PLOT_H - 6;
        int innerH = Math.max(10, innerBot - innerTop);
        int innerLeft = PLOT_X + 4;
        int innerRight = PLOT_X + PLOT_W - 4;
        int innerW = Math.max(10, innerRight - innerLeft);

        for (double tick : axis.ticks()) {
            int ty = Math.round(mapY(tick, axis, innerTop, innerH));
            g.fill(PLOT_X + 1, ty, PLOT_X + PLOT_W - 1, ty + 1, 0x22ffffff);
            String label = MarketPrices.formatShort(tick);
            int lw = font.width(label);
            g.text(font, label, PLOT_X - lw - 4, ty - 4, 0xff9aa3b2, false);
        }

        // Time axis labels
        long tFirst = points.getFirst().epochMillis();
        long tLast = points.getLast().epochMillis();
        DateTimeFormatter xFmt =
                (range == Range.H1 || range == Range.H24) ? FMT_HOUR : FMT_DATE;
        int labelCount = Math.min(5, Math.max(2, points.size()));
        for (int i = 0; i < labelCount; i++) {
            double frac = labelCount == 1 ? 0.0 : i / (double) (labelCount - 1);
            long t = tFirst + Math.round((tLast - tFirst) * frac);
            String lbl = xFmt.format(Instant.ofEpochMilli(t));
            int lw = font.width(lbl);
            int tx =
                    Math.clamp(
                            (int) Math.round(innerLeft + frac * innerW - lw / 2.0),
                            PLOT_X,
                            PLOT_X + PLOT_W - lw);
            g.text(font, lbl, tx, PLOT_Y + PLOT_H + 3, 0xff9aa3b2, false);
        }

        // Build batched geometry
        var bars = new ArrayList<PriceChartCanvasState.BarRect>();
        var bands = new ArrayList<PriceChartCanvasState.BandQuad>();
        var areas = new ArrayList<PriceChartCanvasState.AreaQuad>();
        var lines = new ArrayList<PriceChartCanvasState.LineSeg>();

        int n = points.size();
        double maxVol = PriceHistoryLogic.maxVolume(points, market);
        float maxBarH = innerH * 0.18f;
        if (maxVol > 0) {
            float barW = Math.max(1.2f, Math.min(6f, innerW / (float) Math.max(1, n) * 0.65f));
            for (int i = 0; i < n; i++) {
                var p = points.get(i);
                double vol = market == MarketKind.BAZAAR ? p.volume() + p.secondaryVolume() : p.volume();
                if (vol <= 0) continue;
                float cx = mapX(p.epochMillis(), tFirst, tLast, i, n, innerLeft, innerW);
                float bh = (float) (vol / maxVol) * maxBarH;
                bars.add(
                        new PriceChartCanvasState.BarRect(
                                cx - barW * 0.5f,
                                PLOT_Y + PLOT_H - 1 - bh,
                                cx + barW * 0.5f,
                                PLOT_Y + PLOT_H - 1,
                                COL_VOL_BAR));
            }
        }

        int secColor = market == MarketKind.BAZAAR ? COL_BZ_SELL : COL_AH_MIN;
        for (int i = 0; i < n - 1; i++) {
            var a = points.get(i);
            var b = points.get(i + 1);
            float xa = mapX(a.epochMillis(), tFirst, tLast, i, n, innerLeft, innerW);
            float xb = mapX(b.epochMillis(), tFirst, tLast, i + 1, n, innerLeft, innerW);

            if (effBand && a.high() > 0 && a.low() > 0 && b.high() > 0 && b.low() > 0) {
                float yaHi = mapY(a.high(), axis, innerTop, innerH);
                float yaLo = mapY(a.low(), axis, innerTop, innerH);
                float ybHi = mapY(b.high(), axis, innerTop, innerH);
                float ybLo = mapY(b.low(), axis, innerTop, innerH);
                if (stepLine) {
                    bands.add(new PriceChartCanvasState.BandQuad(xa, yaHi, yaLo, xb, yaHi, yaLo, COL_BAND));
                } else {
                    bands.add(new PriceChartCanvasState.BandQuad(xa, yaHi, yaLo, xb, ybHi, ybLo, COL_BAND));
                }
            }
            if (showPrimary && a.primary() > 0 && b.primary() > 0) {
                float ya = mapY(a.primary(), axis, innerTop, innerH);
                float yb = mapY(b.primary(), axis, innerTop, innerH);
                float baseY = PLOT_Y + PLOT_H - 1;
                if (stepLine) {
                    areas.add(
                            new PriceChartCanvasState.AreaQuad(
                                    xa, ya, xb, ya, baseY, 0x3055e6ff, 0x0455e6ff));
                } else {
                    areas.add(
                            new PriceChartCanvasState.AreaQuad(
                                    xa, ya, xb, yb, baseY, 0x3055e6ff, 0x0455e6ff));
                }
            }
            if (effHigh && a.high() > 0 && b.high() > 0) {
                addSegment(
                        lines,
                        xa, mapY(a.high(), axis, innerTop, innerH),
                        xb, mapY(b.high(), axis, innerTop, innerH),
                        0.65f, COL_AH_MAX);
            }
            if (showSecondary && a.secondary() > 0 && b.secondary() > 0) {
                addSegment(
                        lines,
                        xa, mapY(a.secondary(), axis, innerTop, innerH),
                        xb, mapY(b.secondary(), axis, innerTop, innerH),
                        0.75f, secColor);
            }
            if (showPrimary && a.primary() > 0 && b.primary() > 0) {
                addSegment(
                        lines,
                        xa, mapY(a.primary(), axis, innerTop, innerH),
                        xb, mapY(b.primary(), axis, innerTop, innerH),
                        0.9f, COL_PRIMARY);
            }
        }

        g.enableScissor(PLOT_X + 1, PLOT_Y + 1, PLOT_X + PLOT_W - 1, PLOT_Y + PLOT_H - 1);
        g.guiRenderState.addGuiElement(
                new PriceChartCanvasState(
                        g.pose(),
                        PLOT_X + 1,
                        PLOT_Y + 1,
                        PLOT_X + PLOT_W - 1,
                        PLOT_Y + PLOT_H - 1,
                        g.scissorStack.peek(),
                        bars,
                        bands,
                        areas,
                        lines));
        g.disableScissor();

        // Single-point fallback dot
        if (n == 1) {
            var p = points.getFirst();
            int cx = Math.round(innerLeft + innerW * 0.5f);
            if (showPrimary && p.primary() > 0) {
                int cy = Math.round(mapY(p.primary(), axis, innerTop, innerH));
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, COL_PRIMARY);
            }
            if (showSecondary && p.secondary() > 0) {
                int cy = Math.round(mapY(p.secondary(), axis, innerTop, innerH));
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, secColor);
            }
        }

        // Hover crosshair & floating detail card
        if (NativeUi.hit(lx, ly, PLOT_X, PLOT_Y, PLOT_W, PLOT_H)) {
            double normX = (lx - innerLeft) / (double) Math.max(1, innerW);
            int idx = PriceHistoryLogic.nearestIndex(points, normX);
            if (idx >= 0 && idx < n) {
                var p = points.get(idx);
                int sx = Math.round(mapX(p.epochMillis(), tFirst, tLast, idx, n, innerLeft, innerW));
                g.fill(sx, PLOT_Y + 1, sx + 1, PLOT_Y + PLOT_H - 1, 0x88ffffff);
                if (showPrimary && p.primary() > 0) {
                    int py = Math.round(mapY(p.primary(), axis, innerTop, innerH));
                    g.fill(sx - 2, py - 2, sx + 3, py + 3, 0xffffffff);
                    g.fill(sx - 1, py - 1, sx + 2, py + 2, COL_PRIMARY);
                }
                if (showSecondary && p.secondary() > 0) {
                    int sy = Math.round(mapY(p.secondary(), axis, innerTop, innerH));
                    g.fill(sx - 2, sy - 2, sx + 3, sy + 3, 0xffffffff);
                    g.fill(sx - 1, sy - 1, sx + 2, sy + 2, secColor);
                }
                if (effHigh && p.high() > 0) {
                    int hy = Math.round(mapY(p.high(), axis, innerTop, innerH));
                    g.fill(sx - 2, hy - 2, sx + 3, hy + 3, 0xffffffff);
                    g.fill(sx - 1, hy - 1, sx + 2, hy + 2, COL_AH_MAX);
                }
                renderHoverCard(g, sx, (int) Math.round(ly), zh, market, range, p);
            }
        }
    }

    private void addSegment(
            List<PriceChartCanvasState.LineSeg> lines,
            float x0,
            float y0,
            float x1,
            float y1,
            float halfW,
            int color) {
        if (stepLine) {
            lines.add(new PriceChartCanvasState.LineSeg(x0, y0, x1, y0, halfW, color));
            if (Math.abs(y1 - y0) > 0.25f) {
                lines.add(new PriceChartCanvasState.LineSeg(x1, y0, x1, y1, halfW, color));
            }
        } else {
            lines.add(new PriceChartCanvasState.LineSeg(x0, y0, x1, y1, halfW, color));
        }
    }

    private void renderHoverCard(
            GuiGraphicsExtractor g,
            int anchorX,
            int anchorY,
            boolean zh,
            MarketKind market,
            Range range,
            Point p) {
        var rows = new ArrayList<Component>(6);
        DateTimeFormatter fmt = range == Range.H1 ? FMT_TIP_SEC : FMT_TIP_DAY;
        rows.add(Component.literal(fmt.format(Instant.ofEpochMilli(p.epochMillis()))).withColor(0xffffffff));
        if (market == MarketKind.BAZAAR) {
            if (p.primary() > 0) {
                rows.add(
                        Component.literal(
                                        (zh ? "即买: " : "Instant Buy: ")
                                                + MarketPrices.formatCoins(p.primary()))
                                .withColor(COL_PRIMARY));
            }
            if (p.secondary() > 0) {
                rows.add(
                        Component.literal(
                                        (zh ? "即卖: " : "Instant Sell: ")
                                                + MarketPrices.formatCoins(p.secondary()))
                                .withColor(COL_BZ_SELL));
            }
            if (p.primary() > 0 && p.secondary() > 0) {
                double spread = p.primary() - p.secondary();
                double pct = (spread / p.primary()) * 100.0;
                rows.add(
                        Component.literal(
                                        (zh ? "价差: " : "Spread: ")
                                                + MarketPrices.formatShort(spread)
                                                + String.format(Locale.US, " (%.1f%%)", pct))
                                .withColor(0xffc0c8d6));
            }
            if (p.volume() > 0 || p.secondaryVolume() > 0) {
                rows.add(
                        Component.literal(
                                        (zh ? "买/卖单量: " : "Vol B/S: ")
                                                + MarketPrices.formatShort(p.volume())
                                                + " / "
                                                + MarketPrices.formatShort(p.secondaryVolume()))
                                .withColor(0xff9aa3b2));
            }
        } else {
            if (p.primary() > 0) {
                rows.add(
                        Component.literal(
                                        (zh ? "均价: " : "Avg: ")
                                                + MarketPrices.formatCoins(p.primary()))
                                .withColor(COL_PRIMARY));
            }
            if (p.secondary() > 0) {
                rows.add(
                        Component.literal(
                                        (zh ? "最低: " : "Min: ")
                                                + MarketPrices.formatCoins(p.secondary()))
                                .withColor(COL_AH_MIN));
            }
            if (p.high() > 0) {
                rows.add(
                        Component.literal(
                                        (zh ? "最高: " : "Max: ")
                                                + MarketPrices.formatCoins(p.high()))
                                .withColor(COL_AH_MAX));
            }
            rows.add(
                    Component.literal(
                                    (zh ? "成交量: " : "Volume: ")
                                            + MarketPrices.formatShort(p.volume()))
                            .withColor(0xff9aa3b2));
        }

        int maxW = 0;
        for (var r : rows) {
            maxW = Math.max(maxW, font.width(r));
        }
        int cardW = maxW + 12;
        int cardH = rows.size() * 10 + 8;
        int tx = anchorX + 8;
        if (tx + cardW > PLOT_X + PLOT_W - 2) {
            tx = anchorX - cardW - 8;
        }
        tx = Math.clamp(tx, 6, CARD_W - cardW - 6);
        int ty = Math.clamp(anchorY - cardH / 2, PLOT_Y + 4, PLOT_Y + PLOT_H - cardH - 4);

        NativeUi.rounded(g, tx, ty, cardW, cardH, 3, 0xf210131c, false);
        NativeUi.rounded(g, tx, ty, cardW, cardH, 3, UiTheme.ACCENT, true);
        int ry = ty + 4;
        for (var r : rows) {
            g.text(font, r, tx + 6, ry, 0xffffffff, false);
            ry += 10;
        }
    }

    private void renderFooter(
            GuiGraphicsExtractor g,
            double lx,
            double ly,
            boolean zh,
            PriceHistoryService.FetchState fetch,
            Target target,
            NeuData data) {
        int fy = CARD_H - 22;
        String srcText = "SkyCoflnet";
        if (fetch.updatedAtMillis() > 0 && fetch.status() == PriceHistoryService.Status.READY) {
            long ageSec = Math.max(0L, (System.currentTimeMillis() - fetch.updatedAtMillis()) / 1000L);
            srcText += " · " + formatAge(ageSec, zh);
        }
        g.text(font, srcText, 10, fy + 4, UiTheme.MUTED, false);

        int rx = CARD_W - 8;
        String webLbl = "SkyCoflnet ↗";
        int ww = Math.max(58, font.width(webLbl) + 12);
        rx -= ww;
        drawPill(
                g, rx, fy, ww, 16, webLbl, false, NativeUi.hit(lx, ly, rx, fy, ww, 16),
                () -> ItemListFeature.openExternalUrl(PriceHistoryLogic.webUrl(target)));
        rx -= 4;

        if (!"SKYBLOCK_MENU".equals(neuId)) {
            String ahLbl = zh ? "查市价" : "AH/BZ";
            int aw = Math.max(36, font.width(ahLbl) + 12);
            rx -= aw;
            drawPill(
                    g, rx, fy, aw, 16, ahLbl, false, NativeUi.hit(lx, ly, rx, fy, aw, 16),
                    () -> ItemListFeature.openAhBz(neuId, ItemListFeature.stackFor(neuId)));
            rx -= 4;
        }

        boolean hasRecipe =
                data != null
                        && (!data.recipesByOutput.getOrDefault(neuId, List.of()).isEmpty()
                                || ShardRecipes.useFusion(data, neuId, false));
        if (hasRecipe) {
            String recLbl = zh ? "配方" : "Recipes";
            int rw = Math.max(36, font.width(recLbl) + 12);
            rx -= rw;
            drawPill(
                    g, rx, fy, rw, 16, recLbl, false, NativeUi.hit(lx, ly, rx, fy, rw, 16),
                    () -> ItemListFeature.openRecipes(neuId));
        }
    }

    private void drawSmallBtn(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            int h,
            String glyph,
            boolean enabled,
            boolean hover,
            Runnable action) {
        int fill =
                enabled
                        ? (hover ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.35f) : UiTheme.CARD)
                        : 0x55222630;
        int border = enabled && hover ? UiTheme.ACCENT : UiTheme.BORDER;
        int text = enabled ? UiTheme.TEXT : 0xff666b78;
        NativeUi.pillButton(g, font, x, y, w, h, glyph, fill, border, text);
        if (enabled && action != null) {
            hits.add(new Hit(x, y, w, h, action));
        }
    }

    private void drawPill(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            int h,
            String label,
            boolean active,
            boolean hover,
            Runnable action) {
        int fill =
                active
                        ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.42f)
                        : (hover ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.22f) : UiTheme.CARD);
        int border = active || hover ? UiTheme.ACCENT : UiTheme.BORDER;
        int text = active ? 0xffffffff : UiTheme.TEXT;
        NativeUi.pillButton(g, font, x, y, w, h, label, fill, border, text);
        if (action != null) {
            hits.add(new Hit(x, y, w, h, action));
        }
    }

    private static float mapX(
            long millis, long tFirst, long tLast, int index, int total, int left, int width) {
        if (total <= 1 || tLast <= tFirst) return left + width * 0.5f;
        double frac = (millis - tFirst) / (double) (tLast - tFirst);
        return left + (float) (Math.clamp(frac, 0.0, 1.0) * width);
    }

    private static float mapY(double value, YAxis axis, int top, int height) {
        double span = Math.max(1e-9, axis.max() - axis.min());
        double frac = Math.clamp((value - axis.min()) / span, 0.0, 1.0);
        return top + (float) ((1.0 - frac) * height);
    }

    private static String formatSignedPct(double pct) {
        if (!Double.isFinite(pct)) return "0.0%";
        String sign = pct > 0 ? "+" : "";
        return sign + String.format(Locale.US, "%.1f%%", pct);
    }

    private static String formatAge(long seconds, boolean zh) {
        if (seconds < 5) return zh ? "刚刚更新" : "just now";
        if (seconds < 60) return zh ? (seconds + "秒前") : (seconds + "s ago");
        long minutes = seconds / 60;
        if (minutes < 60) return zh ? (minutes + "分钟前") : (minutes + "m ago");
        return zh ? ((minutes / 60) + "小时前") : ((minutes / 60) + "h ago");
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (ItemListOverlay.click(this, event, twice)) return true;
        int btn = event.button();
        if (btn == InputConstants.MOUSE_BUTTON_4) {
            if (ItemListFeature.priceHistoryBack()) NativeUi.playClick();
            return true;
        }
        if (btn == InputConstants.MOUSE_BUTTON_5) {
            if (ItemListFeature.priceHistoryForward()) NativeUi.playClick();
            return true;
        }
        if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
            double lx = (event.x() - left) / scale;
            double ly = (event.y() - top) / scale;
            for (var h : hits) {
                if (h.contains(lx, ly)) {
                    NativeUi.playClick();
                    h.action().run();
                    return true;
                }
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
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (ItemListOverlay.key(this, event)) return true;
        if (ItemListFeature.keyPrevRecipe != null && ItemListFeature.keyPrevRecipe.matches(event)) {
            if (ItemListFeature.priceHistoryBack()) NativeUi.playClick();
            return true;
        }
        if (ItemListFeature.keyNextRecipe != null && ItemListFeature.keyNextRecipe.matches(event)) {
            if (ItemListFeature.priceHistoryForward()) NativeUi.playClick();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return ItemListOverlay.character(this, event) || super.charTyped(event);
    }
}

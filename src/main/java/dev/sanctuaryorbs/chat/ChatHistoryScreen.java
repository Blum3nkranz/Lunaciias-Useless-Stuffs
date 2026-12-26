package dev.sanctuaryorbs.chat;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.NvgUi;
import dev.sanctuaryorbs.ui.UiTheme;

/** Dedicated local archive browser; entry actions never execute archived chat commands. */
public final class ChatHistoryScreen extends Screen {
    private final Screen parent;
    private UiTheme.RoundedEditBox content, account, server, minDropValue;
    private ChatRows rows;
    private LocalDate fromDate, untilDate;
    private int x,
            y,
            w,
            h,
            controlHeight,
            page,
            sourceIndex,
            lastSelected = -1,
            debounce = -1,
            generation,
            contextRadius = 20;
    private boolean favorites, ledgerMode;
    private int ledgerRange; // 0=session, 1=today, 2=7d, 3=all
    private String status = "";
    private List<ChatHistoryStore.Message> messages = List.of();
    private DropLedger.Summary ledgerSummary = DropLedger.Summary.EMPTY;
    private final Set<Long> selected = new LinkedHashSet<>();
    private String[] draft = {"", "", "", "", ""};
    private static final String[] SOURCES = {
        "", "PLAYER", "SYSTEM_SERVER", "SYSTEM_CLIENT", "IMPORTED"
    };
    private static final DateTimeFormatter TIME_ONLY = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private ChatHistoryStore.Message context;
    private UiTheme.FlatButton pauseButton,
            sourceButton,
            starButton,
            autoDropButton,
            ledgerButton,
            rangeButton;

    public ChatHistoryScreen(Screen parent) {
        super(Component.literal("Chat History"));
        this.parent = parent;
    }

    private static String tr(String zh, String en) {
        var c = OrbHudClient.config;
        return c != null
                        && c.language
                                .resolve(
                                        net.minecraft.client.Minecraft.getInstance()
                                                .options
                                                .languageCode)
                                .equals("zh_cn")
                ? zh
                : en;
    }

    private static Component text(String zh, String en) {
        return Component.literal(tr(zh, en));
    }

    @Override
    protected void init() {
        if (content != null)
            draft =
                    new String[] {
                        content.getValue(), "", "", account.getValue(), server.getValue()
                    };
        UiTheme.apply();
        w = Math.min(850, width - 16);
        h = height - 16;
        x = (width - w) / 2;
        y = 8;
        controlHeight = FontSizing.height(20);
        int left = x + 10, right = x + w - 10, gap = 4, t = y + 26;
        content = field(left, t, w - 198, draft[0], tr("查找聊天内容…", "Search chat…"));
        ledgerButton =
                button(
                        tr("掉落账本", "Drop Ledger"),
                        right - 174,
                        t,
                        84,
                        () -> {
                            ledgerMode = !ledgerMode;
                            ledgerButton.selected = ledgerMode;
                            if (rangeButton != null) rangeButton.visible = ledgerMode;
                            page = 0;
                            context = null;
                            refresh();
                        });
        ledgerButton.selected = ledgerMode;
        button(
                tr("查询", "Search"),
                right - 86,
                t,
                86,
                () -> {
                    context = null;
                    page = 0;
                    refresh();
                });
        t += controlHeight + gap;
        int third = (w - 28) / 3;
        button(
                dateLabel(fromDate, true),
                left,
                t,
                third,
                () ->
                        minecraft.gui.setScreen(
                                new ChatDateScreen(
                                        this,
                                        text("起始日期", "From date"),
                                        fromDate,
                                        value -> {
                                            fromDate = value;
                                            page = 0;
                                        })));
        button(
                dateLabel(untilDate, false),
                left + third + gap,
                t,
                third,
                () ->
                        minecraft.gui.setScreen(
                                new ChatDateScreen(
                                        this,
                                        text("结束日期", "To date"),
                                        untilDate,
                                        value -> {
                                            untilDate = value;
                                            page = 0;
                                        })));
        sourceButton =
                button(
                        sourceLabel(),
                        left + (third + gap) * 2,
                        t,
                        third,
                        () -> {
                            sourceIndex = (sourceIndex + 1) % SOURCES.length;
                            sourceButton.setMessage(Component.literal(sourceLabel()));
                            page = 0;
                            refresh();
                        });
        t += controlHeight + gap;
        int half = (w - 24) / 2;
        account = field(left, t, half, draft[3], tr("账号筛选", "Account filter"));
        server =
                field(
                        left + half + gap,
                        t,
                        half,
                        draft[4],
                        tr("服务器 / 单人世界筛选", "Server / singleplayer filter"));
        t += controlHeight + gap;
        int unit = (w - 48) / 8;
        pauseButton =
                button(
                        pauseLabel(),
                        left,
                        t,
                        unit,
                        () -> {
                            ChatHistory.paused(!ChatHistory.paused());
                            pauseButton.setMessage(Component.literal(pauseLabel()));
                        });
        starButton =
                button(
                        tr("仅收藏", "Favorites only"),
                        left + (unit + gap),
                        t,
                        unit,
                        () -> {
                            favorites = !favorites;
                            starButton.selected = favorites;
                            page = 0;
                            refresh();
                        });
        starButton.selected = favorites;
        autoDropButton =
                button(
                        tr("自动星标掉落", "Auto-star drops"),
                        left + 2 * (unit + gap),
                        t,
                        unit,
                        () -> {
                            if (OrbHudClient.config != null) {
                                OrbHudClient.config.chatAutoFavoriteDrops =
                                        !OrbHudClient.config.chatAutoFavoriteDrops;
                                OrbHudClient.config.save();
                                autoDropButton.selected = OrbHudClient.config.chatAutoFavoriteDrops;
                            }
                        });
        autoDropButton.selected =
                OrbHudClient.config != null && OrbHudClient.config.chatAutoFavoriteDrops;
        long initThresh =
                OrbHudClient.config == null ? 0L : OrbHudClient.config.chatAutoFavoriteMinValue;
        minDropValue =
                field(
                        left + 3 * (unit + gap),
                        t,
                        unit,
                        initThresh <= 0
                                ? "0"
                                : dev.sanctuaryorbs.itemlist.MarketPrices.formatShort(initThresh),
                        tr("星标阈值(0/500k/1m)", "Min value (0/1m)"));
        minDropValue.setTooltip(
                Tooltip.create(
                        text(
                                "自动星标掉落最低价格阈值（如 0、500k、1m、10m）",
                                "Minimum coin value for auto-starring drops (e.g. 0, 500k, 1m,"
                                    + " 10m)")));
        minDropValue.setResponder(v -> {
            long parsed = ChatHistory.parseCoinThreshold(v);
            boolean ok = parsed >= 0;
            minDropValue.setTextColor(ok ? UiTheme.TEXT : 0xffff8888);
            if (ok && OrbHudClient.config != null) {
                OrbHudClient.config.chatAutoFavoriteMinValue = parsed;
                OrbHudClient.config.save();
            }
        });
        rangeButton =
                button(
                        rangeLabel(),
                        left + 4 * (unit + gap),
                        t,
                        unit,
                        () -> {
                            ledgerRange = (ledgerRange + 1) % 4;
                            rangeButton.setMessage(Component.literal(rangeLabel()));
                            refresh();
                        });
        rangeButton.visible = ledgerMode;
        button(
                tr("收藏 / 取消", "Favorite / remove"),
                left + 5 * (unit + gap),
                t,
                unit,
                this::favorite);
        button(tr("前后文", "Context"), left + 6 * (unit + gap), t, unit, this::context);
        button(
                tr("刷新", "Refresh"),
                left + 7 * (unit + gap),
                t,
                unit,
                () -> {
                    context = null;
                    refresh();
                });
        t += controlHeight + 7;
        rows =
                addRenderableWidget(
                        new ChatRows(w - 20, Math.max(25, y + h - controlHeight - 42 - t), t));
        rows.setX(left);
        int bottom = y + h - controlHeight - 24, bw = (w - 36) / 5;
        button(
                tr("更早一页", "Older"),
                left,
                bottom,
                bw,
                () -> {
                    if (messages.size() == 100) {
                        context = null;
                        page++;
                        refresh();
                    }
                });
        button(
                tr("更新一页", "Newer"),
                left + (bw + gap),
                bottom,
                bw,
                () -> {
                    if (page > 0) {
                        context = null;
                        page--;
                        refresh();
                    }
                });
        button(tr("复制选中", "Copy selected"), left + 2 * (bw + gap), bottom, bw, this::copy);
        button(tr("导出 TXT", "Export TXT"), left + 3 * (bw + gap), bottom, bw, this::export)
                .setTooltip(
                        Tooltip.create(
                                text(
                                        "导出选中消息；未选择时导出全部筛选结果",
                                        "Export selected messages, or all filtered results when"
                                            + " none are selected")));
        button(tr("返回", "Back"), left + 4 * (bw + gap), bottom, bw, this::onClose);
        for (var box : List.of(content, account, server))
            box.setResponder(value -> {
                page = 0;
                context = null;
                debounce = 3;
            });
        refresh();
    }

    private UiTheme.RoundedEditBox field(int x, int y, int width, String value, String hint) {
        var box =
                new UiTheme.RoundedEditBox(
                        font, x, y, Math.max(20, width), controlHeight, Component.literal(hint));
        box.setMaxLength(512);
        box.setHint(Component.literal(hint));
        box.setValue(value);
        return addRenderableWidget(box);
    }

    private UiTheme.FlatButton button(String label, int x, int y, int width, Runnable action) {
        var b = new UiTheme.FlatButton(Component.literal(label), action);
        b.setRectangle(Math.max(20, width), controlHeight, x, y);
        b.setTooltip(Tooltip.create(Component.literal(label)));
        return addRenderableWidget(b);
    }

    private String dateLabel(LocalDate date, boolean from) {
        return (from ? tr("起始：", "From: ") : tr("结束：", "To: "))
                + (date == null ? tr("不限", "Any") : date.toString());
    }

    private String pauseLabel() {
        return ChatHistory.paused()
                ? tr("恢复记录", "Resume recording")
                : tr("暂停记录", "Pause recording");
    }

    private String rangeLabel() {
        return switch (ledgerRange) {
            case 0 -> tr("范围:会话", "Range:Session");
            case 1 -> tr("范围:今日", "Range:Today");
            case 2 -> tr("范围:7天", "Range:7d");
            default -> tr("范围:全部", "Range:All");
        };
    }

    private String sourceLabel() {
        return switch (SOURCES[sourceIndex]) {
            case "PLAYER" -> tr("玩家消息", "Player messages");
            case "SYSTEM_SERVER" -> tr("服务器消息", "Server messages");
            case "SYSTEM_CLIENT" -> tr("本地消息", "Local messages");
            case "IMPORTED" -> tr("旧日志", "Imported logs");
            default -> tr("所有来源", "All sources");
        };
    }

    private ChatHistoryStore.Filter filter() {
        var zone = ZoneId.systemDefault();
        Long start =
                fromDate == null ? null : fromDate.atStartOfDay(zone).toInstant().toEpochMilli();
        Long end =
                untilDate == null
                        ? null
                        : untilDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        if (start != null && end != null && start >= end)
            throw new IllegalArgumentException("date order");
        return new ChatHistoryStore.Filter(
                content.getValue(),
                start,
                end,
                account.getValue(),
                server.getValue(),
                SOURCES[sourceIndex],
                favorites);
    }

    private ChatHistoryStore.Filter ledgerFilter() {
        var base = filter();
        var zone = ZoneId.systemDefault();
        Long from = base.from();
        if (ledgerRange == 1) {
            long today = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli();
            from = from == null ? today : Math.max(from, today);
        } else if (ledgerRange == 2) {
            long week =
                    LocalDate.now(zone).minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli();
            from = from == null ? week : Math.max(from, week);
        }
        return new ChatHistoryStore.Filter(
                base.text(),
                from,
                base.until(),
                base.account(),
                base.server(),
                base.source(),
                base.favorites());
    }

    private void refresh() {
        if (rows == null) return;
        context = null;
        int token = ++generation;
        if (ledgerMode) {
            try {
                var query = ledgerFilter();
                status = tr("正在统计掉落…", "Loading drop ledger…");
                ChatHistory.queryDrops(query, 2000)
                        .whenComplete((result, error) ->
                                minecraft.execute(() -> {
                                    if (token != generation
                                            || minecraft.gui.screen() != this
                                            || !ledgerMode) return;
                                    if (error != null) {
                                        status = tr("查询失败：", "Search failed: ") + error.getCause();
                                        return;
                                    }
                                    String currentRun = ChatHistory.currentRunId();
                                    var scoped =
                                            ledgerRange == 0
                                                    ? result.stream()
                                                            .filter(m ->
                                                                    DropLedger.runIdOf(m.session())
                                                                            .equals(currentRun))
                                                            .toList()
                                                    : result;
                                    ledgerSummary =
                                            DropLedger.summarize(
                                                    scoped,
                                                    dev.sanctuaryorbs.itemlist.ItemListFeature
                                                            .data(),
                                                    dev.sanctuaryorbs.itemlist.ItemListFeature
                                                            .prices());
                                    messages = List.of();
                                    selected.clear();
                                    lastSelected = -1;
                                    rows.populateLedger();
                                    status =
                                            tr("掉落 ", "Drops: ")
                                                    + ledgerSummary.totalDrops()
                                                    + tr(" 次 · 已估值 ", " · Priced: ")
                                                    + ledgerSummary.pricedDrops()
                                                    + tr(" 条 · 预计总收益 ", " · Est. Total: ")
                                                    + dev.sanctuaryorbs.itemlist.MarketPrices
                                                            .formatCoins(
                                                                    ledgerSummary.totalValue());
                                }));
            } catch (DateTimeException | IllegalArgumentException ex) {
                status = tr("结束日期不得早于开始日期", "End date must not precede start date");
            }
            return;
        }
        try {
            var query = filter();
            status = tr("正在查询…", "Searching…");
            ChatHistory.query(query, page)
                    .whenComplete((result, error) ->
                            minecraft.execute(() -> {
                                if (token != generation || minecraft.gui.screen() != this) return;
                                if (error != null) {
                                    status = tr("查询失败：", "Search failed: ") + error.getCause();
                                    return;
                                }
                                show(result, true, true);
                                status =
                                        tr("第 ", "Page ")
                                                + (page + 1)
                                                + " · "
                                                + messages.size()
                                                + tr(
                                                        " 条（最下为最新）· Ctrl 多选，Shift 连选",
                                                        " messages (newest at bottom) · Ctrl"
                                                            + " select, Shift range");
                            }));
        } catch (DateTimeException | IllegalArgumentException ex) {
            status = tr("结束日期不得早于开始日期", "End date must not precede start date");
        }
    }

    private void show(
            List<ChatHistoryStore.Message> values, boolean reverseChrono, boolean scrollToBottom) {
        var list = new ArrayList<>(values);
        if (reverseChrono) Collections.reverse(list);
        messages = List.copyOf(list);
        selected.clear();
        lastSelected = -1;
        rows.populate(scrollToBottom);
    }

    private List<ChatHistoryStore.Message> selection() {
        return messages.stream()
                .filter(m -> selected.contains(m.id()))
                .sorted(
                        Comparator.comparingLong(ChatHistoryStore.Message::time)
                                .thenComparingLong(ChatHistoryStore.Message::id))
                .toList();
    }

    private void copy() {
        var values = selection();
        if (values.isEmpty()) {
            status = tr("请先选择消息", "Select messages first");
            return;
        }
        minecraft.keyboardHandler.setClipboard(ChatHistory.copied(values));
        status = tr("已复制 ", "Copied ") + values.size();
    }

    private void favorite() {
        var values = selection();
        if (values.isEmpty()) return;
        boolean next = values.stream().anyMatch(m -> !m.favorite());
        int token = generation;
        ChatHistory.favorite(List.copyOf(selected), next)
                .whenComplete((ok, error) ->
                        minecraft.execute(() -> {
                            if (minecraft.gui.screen() != this || token != generation) return;
                            if (error == null) refresh();
                            else status = tr("保存失败：", "Save failed: ") + error.getCause();
                        }));
    }

    private void context() {
        if (context == null) {
            var values = selection();
            if (values.isEmpty()) {
                status = tr("请先选择消息", "Select a message first");
                return;
            }
            context = values.getFirst();
            contextRadius = 20;
        } else contextRadius += 20;
        int token = ++generation;
        ChatHistory.context(context, contextRadius)
                .whenComplete((result, error) ->
                        minecraft.execute(() -> {
                            if (token != generation || minecraft.gui.screen() != this) return;
                            if (error == null) {
                                show(result, false, false);
                                status =
                                        tr(
                                                "前后文 · 再次点击以展开更多",
                                                "Context · click Context again for more");
                            } else status = tr("查询失败：", "Search failed: ") + error.getCause();
                        }));
    }

    private void export() {
        try {
            status = tr("正在导出…", "Exporting…");
            ChatHistory.export(filter(), selection())
                    .whenComplete((path, error) ->
                            minecraft.execute(() ->
                                    status =
                                            error == null
                                                    ? tr("已导出：", "Exported: ") + path
                                                    : tr("导出失败：", "Export failed: ")
                                                            + error.getCause()));
        } catch (Exception ex) {
            status = tr("请检查日期", "Check dates");
        }
    }

    @Override
    public void tick() {
        if (debounce > 0 && --debounce == 0) refresh();
        if (pauseButton != null) pauseButton.setMessage(Component.literal(pauseLabel()));
    }

    @Override
    public boolean keyPressed(KeyEvent key) {
        if (key.hasControlDown()
                && key.key() == com.mojang.blaze3d.platform.InputConstants.KEY_C
                && !anyInputFocused()) {
            copy();
            return true;
        }
        if (key.hasControlDown()
                && key.key() == com.mojang.blaze3d.platform.InputConstants.KEY_A
                && !anyInputFocused()) {
            messages.forEach(m -> selected.add(m.id()));
            return true;
        }
        return super.keyPressed(key);
    }

    private boolean anyInputFocused() {
        return (minDropValue != null && minDropValue.isFocused())
                || List.of(content, account, server).stream().anyMatch(EditBox::isFocused);
    }

    @Override
    public void removed() {
        generation++;
        ChatHistory.cancelSearch();
        if (content != null)
            draft =
                    new String[] {
                        content.getValue(), "", "", account.getValue(), server.getValue()
                    };
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        NvgUi.begin(g);
        try {
            NvgUi.rounded(g, 0, 0, width, height, 0, 0xd0080a0f);
            NativeUi.panel(g, x, y, w, h, false);
            g.text(
                    font,
                    ledgerMode ? text("掉落账本", "Drop Ledger") : text("聊天历史", "Chat History"),
                    x + 11,
                    y + 9,
                    UiTheme.TEXT,
                    false);
            for (var child : children())
                if (child instanceof Renderable r) r.extractRenderState(g, mx, my, delta);
            String footer =
                    ChatHistory.status().isBlank()
                            ? status
                            : tr("日志：", "Logs: ") + ChatHistory.status();
            g.text(
                    font,
                    font.plainSubstrByWidth(footer, w - 22),
                    x + 11,
                    y + h - 17,
                    ledgerMode && ChatHistory.status().isBlank() ? 0xffffd54f : UiTheme.MUTED,
                    false);
            if (my >= y + h - 23 && !footer.isBlank())
                g.setTooltipForNextFrame(
                        font, font.split(Component.literal(footer), tooltipWidth()), mx, my);
        } finally {
            NvgUi.end();
        }
    }

    private int tooltipWidth() {
        return Math.max(40, Math.min(260, width - 24));
    }

    private abstract static class BaseRow extends ContainerObjectSelectionList.Entry<BaseRow> {}

    private final class ChatRows extends ContainerObjectSelectionList<BaseRow> {
        ChatRows(int width, int height, int top) {
            super(ChatHistoryScreen.this.minecraft, width, height, top, FontSizing.height(30));
            centerListVertically = false;
        }

        public int getRowWidth() {
            return getWidth() - 10;
        }

        protected int scrollBarX() {
            return getRight() - 6;
        }

        protected void extractScrollbar(GuiGraphicsExtractor g, int mx, int my) {
            if (scrollable())
                NativeUi.scrollbar(
                        g,
                        scrollBarX(),
                        getY(),
                        getHeight(),
                        scrollBarY(),
                        scrollerHeight(),
                        isOverScrollbar(mx, my));
        }

        protected void extractListBackground(GuiGraphicsExtractor g) {}

        protected void extractListSeparators(GuiGraphicsExtractor g) {}

        void populate(boolean scrollToBottom) {
            clearEntries();
            for (int i = 0; i < messages.size(); i++) {
                var row = new ChatRow(messages.get(i), i, getRowWidth() - 12);
                addEntry(row, row.lines.size() * FontSizing.height(10) + 12);
            }
            setScrollAmount(scrollToBottom ? maxScrollAmount() : 0);
        }

        void populateLedger() {
            clearEntries();
            for (var entry : ledgerSummary.entries()) {
                addEntry(new LedgerRow(entry), 24);
            }
            setScrollAmount(0);
        }
    }

    private final class LedgerRow extends BaseRow {
        final DropLedger.Entry entry;
        final net.minecraft.world.item.ItemStack icon;
        final String timeText, nameText, valueText;
        final List<FormattedCharSequence> tooltip;

        LedgerRow(DropLedger.Entry entry) {
            this.entry = entry;
            this.icon =
                    entry.neuId().isEmpty()
                            ? net.minecraft.world.item.ItemStack.EMPTY
                            : dev.sanctuaryorbs.itemlist.ItemListFeature.stackFor(entry.neuId());
            this.timeText =
                    DateTimeFormatter.ofPattern("MM-dd HH:mm")
                            .format(
                                    Instant.ofEpochMilli(entry.time())
                                            .atOffset(ZoneOffset.ofTotalSeconds(entry.offset())));
            this.nameText = entry.itemName() + (entry.count() > 1 ? " ×" + entry.count() : "");
            this.valueText =
                    entry.value() > 0
                            ? dev.sanctuaryorbs.itemlist.MarketPrices.formatShort(entry.value())
                            : tr("未知价格", "Unpriced");
            String hint =
                    entry.neuId().isEmpty()
                            ? tr("左键复制掉落文本", "LMB: Copy drop text")
                            : tr("左键查看配方/详情 · 右键打开 Wiki", "LMB: Recipe/Info · RMB: Wiki");
            this.tooltip =
                    font.split(
                            Component.literal(
                                    entry.rawText()
                                            + "\n"
                                            + tr("会话: ", "Session: ")
                                            + entry.session()
                                                    .substring(
                                                            0,
                                                            Math.min(8, entry.session().length()))
                                            + "\n"
                                            + hint),
                            tooltipWidth());
        }

        public void extractContent(
                GuiGraphicsExtractor g, int mx, int my, boolean hovered, float delta) {
            int rx = getContentX(), ry = getContentY(), rw = getContentWidth();
            NvgUi.rounded(
                    g,
                    rx,
                    ry,
                    rw,
                    getHeight() - 3,
                    4,
                    hovered ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, .18f) : UiTheme.CARD);
            int tx = rx + 6;
            if (!icon.isEmpty()) {
                g.item(icon, tx, ry + 2);
                tx += 20;
            }
            int valW = font.width(valueText);
            g.text(
                    font,
                    valueText,
                    rx + rw - valW - 8,
                    ry + 6,
                    entry.value() > 0 ? 0xffffd54f : UiTheme.MUTED,
                    false);
            g.text(font, timeText, tx, ry + 6, UiTheme.MUTED, false);
            int nameX = tx + font.width(timeText) + 8;
            int maxNameW = Math.max(20, rx + rw - valW - 16 - nameX);
            g.text(
                    font,
                    font.plainSubstrByWidth(nameText, maxNameW),
                    nameX,
                    ry + 6,
                    UiTheme.TEXT,
                    false);
            if (hovered) g.setTooltipForNextFrame(font, tooltip, mx, my);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
            if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
                if (!entry.neuId().isEmpty()) {
                    if (!dev.sanctuaryorbs.itemlist.ItemListFeature.openRecipes(entry.neuId())
                            && !dev.sanctuaryorbs.itemlist.ItemListFeature.openUsages(
                                    entry.neuId())) {
                        dev.sanctuaryorbs.itemlist.ItemListFeature.openWikiById(entry.neuId());
                    }
                } else {
                    minecraft.keyboardHandler.setClipboard(entry.rawText());
                    status = tr("已复制掉落文本", "Copied drop text");
                }
                return true;
            }
            if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) {
                if (!entry.neuId().isEmpty()) {
                    dev.sanctuaryorbs.itemlist.ItemListFeature.openWikiById(entry.neuId());
                } else {
                    minecraft.keyboardHandler.setClipboard(entry.rawText());
                }
                return true;
            }
            return false;
        }

        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    static String formatRowTimestamp(ChatHistoryStore.Message message) {
        var formatter = message.favorite() ? DATE_TIME : TIME_ONLY;
        return "["
                + formatter.format(
                        Instant.ofEpochMilli(message.time())
                                .atOffset(ZoneOffset.ofTotalSeconds(message.offset())))
                + "]";
    }

    private final class ChatRow extends BaseRow {
        final ChatHistoryStore.Message message;
        final int index;
        final List<FormattedCharSequence> lines, tooltip;
        final String metadata;

        ChatRow(ChatHistoryStore.Message message, int index, int available) {
            this.message = message;
            this.index = index;
            lines =
                    font.split(
                            Component.empty()
                                    .append(
                                            Component.literal(formatRowTimestamp(message))
                                                    .withColor(UiTheme.MUTED))
                                    .append(message.favorite() ? "★ " : "")
                                    .append(
                                            highlight(
                                                    ChatHistory.component(message),
                                                    content.getValue())),
                            Math.max(20, available));
            metadata =
                    (message.favorite() ? "★ " : "")
                            + DATE_TIME.format(
                                    Instant.ofEpochMilli(message.time())
                                            .atOffset(ZoneOffset.ofTotalSeconds(message.offset())))
                            + (message.estimated() ? tr("（日期推定）", " (estimated date)") : "")
                            + " · "
                            + (message.server().isBlank()
                                    ? tr("来源未知", "Unknown origin")
                                    : message.server())
                            + " · "
                            + message.source();
            tooltip =
                    font.split(
                            Component.literal(metadata + "\n" + message.account()), tooltipWidth());
        }

        public void extractContent(
                GuiGraphicsExtractor g, int mx, int my, boolean hovered, float delta) {
            int x = getContentX(), y = getContentY(), w = getContentWidth();
            boolean chosen = selected.contains(message.id());
            NvgUi.rounded(
                    g,
                    x,
                    y,
                    w,
                    getHeight() - 3,
                    4,
                    chosen
                            ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, .35f)
                            : hovered
                                    ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, .12f)
                                    : UiTheme.CARD);
            int lineY = y + 5;
            for (var line : lines) {
                g.text(font, line, x + 5, lineY, UiTheme.TEXT, false);
                lineY += FontSizing.height(10);
            }
            if (hovered) g.setTooltipForNextFrame(font, tooltip, mx, my);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
            if (e.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT)
                return false;
            if (e.hasShiftDown() && lastSelected >= 0) {
                if (!e.hasControlDown()) selected.clear();
                for (int i = Math.min(lastSelected, index); i <= Math.max(lastSelected, index); i++)
                    selected.add(messages.get(i).id());
            } else if (e.hasControlDown()) {
                if (!selected.remove(message.id())) selected.add(message.id());
                lastSelected = index;
            } else {
                selected.clear();
                selected.add(message.id());
                lastSelected = index;
            }
            setFocused(null);
            return true;
        }

        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    static Component highlight(Component original, String query) {
        String needle = query.strip();
        if (needle.isEmpty()) return original;
        var matches = new ArrayList<int[]>();
        var matcher =
                java.util.regex.Pattern.compile(
                                java.util.regex.Pattern.quote(needle),
                                java.util.regex.Pattern.CASE_INSENSITIVE
                                        | java.util.regex.Pattern.UNICODE_CASE)
                        .matcher(original.getString());
        while (matcher.find()) matches.add(new int[] {matcher.start(), matcher.end()});
        if (matches.isEmpty()) return original;
        var result = Component.empty();
        int[] offset = {0};
        original.visit(
                (style, value) -> {
                    int start = offset[0], end = start + value.length(), position = 0;
                    for (var range : matches) {
                        int a = Math.max(start, range[0]) - start,
                                b = Math.min(end, range[1]) - start;
                        if (a >= b) continue;
                        if (a > position)
                            result.append(
                                    Component.literal(value.substring(position, a))
                                            .withStyle(style));
                        result.append(
                                Component.literal(value.substring(a, b))
                                        .withStyle(
                                                style.withColor(UiTheme.ACCENT)
                                                        .withBold(true)
                                                        .withUnderlined(true)));
                        position = b;
                    }
                    if (position < value.length())
                        result.append(
                                Component.literal(value.substring(position)).withStyle(style));
                    offset[0] = end;
                    return Optional.empty();
                },
                net.minecraft.network.chat.Style.EMPTY);
        return result;
    }
}

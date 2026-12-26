package dev.sanctuaryorbs.input;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.itemlist.ItemListFeature;
import dev.sanctuaryorbs.itemlist.MarketPriceService;
import dev.sanctuaryorbs.itemlist.NeuItemBuilder;
import java.math.BigDecimal;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.NvgUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

/**
 * Custom input screen replacing Hypixel SkyBlock Auction House / Bazaar sign prompts. Supports
 * compact number parsing, AUCTION_PRICE undercut mode with Lowest BIN lookup, two-line search
 * splitting, NEU item matching for AH/Bazaar searches, and independent per-kind input history (max
 * 10 entries, left-click fill+confirm, shift+left-click fill only, right-click delete).
 */
public final class BetterInputScreen extends Screen {
    private static final int ROW_H = 19;
    private static final int MATCH_ROW_H = 22;
    private static final int MAX_MATCHES = 8;
    private static final int NUMERIC_PANEL_W = 280;
    private static final int SEARCH_PANEL_W = 468;

    private final BetterInputLogic.InputKind kind;
    private final boolean twoLineSearch;
    private final boolean isSearch;
    private final SignBlockEntity sign;
    private final String[] originalLines;
    private final SignTextSlot slot;
    private final ItemStack previewItem;
    private final long lowestBin;
    private final long purseCoins;
    private final String promptSubtitle;
    private final boolean hasBazaarQuick;
    private final boolean hasBankKeep;
    private final boolean hasPromptSubtitle;

    private BetterInputLogic.InputMode mode;
    private EditBox inputBox;
    private UiTheme.FlatButton doneButton;
    private UiTheme.FlatButton modeButton;
    private BigDecimal parsedValue;
    private boolean submitted;

    private List<BetterInputSearch.Suggestion> suggestions = List.of();
    private int selectedMatch = -1;
    private long lastCatalogRevision = -1;
    private long lastPriceRevision = -1;

    private int panelX, panelY, panelW, panelH;
    private int matchX, matchY, matchW, matchBottom;
    private int historyX, historyY, historyW, historyBottom;
    private int iconX, iconY;

    public BetterInputScreen(
            BetterInputLogic.InputKind kind,
            boolean twoLineSearch,
            SignBlockEntity sign,
            String[] originalLines,
            SignTextSlot slot,
            ItemStack previewItem,
            long lowestBin) {
        this(kind, twoLineSearch, sign, originalLines, slot, previewItem, lowestBin, -1L);
    }

    public BetterInputScreen(
            BetterInputLogic.InputKind kind,
            boolean twoLineSearch,
            SignBlockEntity sign,
            String[] originalLines,
            SignTextSlot slot,
            ItemStack previewItem,
            long lowestBin,
            long purseCoins) {
        super(UiText.of("betterinput.kind." + kind.langId));
        this.kind = kind;
        this.twoLineSearch = twoLineSearch;
        this.isSearch =
                kind == BetterInputLogic.InputKind.AUCTION_SEARCH
                        || kind == BetterInputLogic.InputKind.BAZAAR_SEARCH;
        this.sign = sign;
        this.originalLines = originalLines.clone();
        this.slot = slot == null ? SignTextSlot.FRONT : slot;
        this.previewItem = previewItem == null ? ItemStack.EMPTY : previewItem;
        this.lowestBin = lowestBin;
        this.purseCoins = purseCoins;
        this.hasBazaarQuick = kind == BetterInputLogic.InputKind.BAZAAR_AMOUNT;
        this.hasBankKeep = kind == BetterInputLogic.InputKind.BANK_DEPOSIT;
        this.promptSubtitle =
                (kind == BetterInputLogic.InputKind.GENERIC_NUMBER
                                || kind == BetterInputLogic.InputKind.GENERIC_TEXT)
                        ? BetterInputLogic.extractPromptSubtitle(originalLines, twoLineSearch)
                        : "";
        this.hasPromptSubtitle = !this.promptSubtitle.isEmpty();
        this.mode = BetterInput.initialMode(kind);
    }

    @Override
    protected void init() {
        super.init();
        UiTheme.apply();

        panelW =
                isSearch
                        ? Math.min(SEARCH_PANEL_W, width - 16)
                        : Math.min(NUMERIC_PANEL_W, width - 16);
        int maxHistRows =
                BetterInput.config() == null
                        ? BetterInputLogic.MAX_HISTORY
                        : BetterInput.config().maxHistory;
        int visibleRows = Math.max(1, Math.min(maxHistRows, BetterInputLogic.MAX_HISTORY));
        boolean hasHeaderItem = !previewItem.isEmpty();
        int topSection =
                hasHeaderItem
                        ? 78
                        : ((kind.supportsUndercut || hasBankKeep)
                                ? 60
                                : (kind.numeric
                                        ? (hasPromptSubtitle ? 58 : 46)
                                        : (hasPromptSubtitle ? 44 : 32)));
        int controlsSection =
                (kind.supportsUndercut || hasBazaarQuick || hasBankKeep)
                        ? 76
                        : (isSearch ? 32 : 52);
        int bodyHeight =
                isSearch
                        ? Math.max(visibleRows * ROW_H, MAX_MATCHES * MATCH_ROW_H)
                        : visibleRows * ROW_H;
        int historySection = 26 + bodyHeight + 18;

        panelH = Math.min(height - 16, topSection + controlsSection + historySection);
        panelX = (width - panelW) / 2;
        panelY = Math.max(8, (height - panelH) / 2);
        iconX = width / 2 - 8;
        iconY = panelY + 10;

        int innerW = panelW - 24;
        int fieldX = panelX + 12;
        int fieldY = panelY + topSection;
        int fieldW = isSearch ? innerW - 76 : innerW;

        String prev = inputBox != null ? inputBox.getValue() : BetterInput.initialText(kind);
        inputBox = new UiTheme.RoundedEditBox(font, fieldX, fieldY, fieldW, 22, title);
        inputBox.setMaxLength(kind.maxLength);
        inputBox.setValue(prev);
        inputBox.setHint(
                UiText.of(kind.numeric ? "betterinput.hint.number" : "betterinput.hint.text"));
        inputBox.moveCursorToEnd(false);
        inputBox.setHighlightPos(0);
        inputBox.setResponder(s -> {
            BetterInput.rememberText(kind, s);
            recalculate();
            if (isSearch) {
                selectedMatch = -1;
                refreshSuggestions();
            }
        });
        addRenderableWidget(inputBox);
        setInitialFocus(inputBox);

        if (isSearch) {
            doneButton = new UiTheme.FlatButton(UiText.of("betterinput.done"), this::submit);
            doneButton.setRectangle(70, 22, fieldX + fieldW + 6, fieldY);
            addRenderableWidget(doneButton);
            modeButton = null;

            int gap = 10;
            matchW = (int) ((innerW - gap) * 0.58);
            matchX = fieldX;
            matchY = fieldY + controlsSection + 18;
            matchBottom = panelY + panelH - 18;

            historyX = matchX + matchW + gap;
            historyW = innerW - matchW - gap;
            historyY = matchY;
            historyBottom = matchBottom;
        } else {
            int btnY = fieldY + 27;
            if (hasBazaarQuick) {
                int[] amounts = BetterInputLogic.BAZAAR_QUICK_AMOUNTS;
                int gap = 4;
                int eachW = (innerW - gap * (amounts.length - 1)) / amounts.length;
                for (int i = 0; i < amounts.length; i++) {
                    int qty = amounts[i];
                    int bw = i == amounts.length - 1 ? innerW - (eachW + gap) * i : eachW;
                    var quickBtn =
                            new UiTheme.FlatButton(
                                    Component.literal(String.valueOf(qty)),
                                    () -> applyText(String.valueOf(qty), !isShiftDown()));
                    quickBtn.setTooltip(Tooltip.create(UiText.of("betterinput.quick_amount.hint")));
                    quickBtn.setRectangle(bw, 20, fieldX + i * (eachW + gap), btnY);
                    addRenderableWidget(quickBtn);
                }
                btnY += 24;
            }
            doneButton = new UiTheme.FlatButton(UiText.of("betterinput.done"), this::submit);
            doneButton.setRectangle(innerW, 20, fieldX, btnY);
            addRenderableWidget(doneButton);

            if (hasBankKeep) {
                long deposit =
                        BetterInputLogic.computeKeepReserveDeposit(
                                purseCoins, BetterInputLogic.KEEP_1B_RESERVE);
                Component keepLabel =
                        deposit > 0
                                ? UiText.of(
                                        "betterinput.keep_1b_amount",
                                        BetterInputLogic.formatCompact(deposit))
                                : UiText.of("betterinput.keep_1b_insufficient");
                var keepBtn =
                        new UiTheme.FlatButton(
                                keepLabel,
                                () -> {
                                    if (deposit > 0)
                                        applyText(String.valueOf(deposit), !isShiftDown());
                                });
                keepBtn.active = deposit > 0;
                if (deposit > 0) {
                    keepBtn.setTooltip(Tooltip.create(UiText.of("betterinput.quick_amount.hint")));
                }
                keepBtn.setRectangle(innerW, 20, fieldX, btnY + 24);
                addRenderableWidget(keepBtn);
                modeButton = null;
            } else if (kind.supportsUndercut) {
                modeButton =
                        new UiTheme.FlatButton(
                                modeLabel(),
                                () -> {
                                    mode =
                                            mode == BetterInputLogic.InputMode.NORMAL
                                                    ? BetterInputLogic.InputMode.UNDERCUT
                                                    : BetterInputLogic.InputMode.NORMAL;
                                    BetterInput.rememberMode(mode);
                                    modeButton.setMessage(modeLabel());
                                    recalculate();
                                });
                modeButton.setRectangle(innerW, 20, fieldX, btnY + 24);
                addRenderableWidget(modeButton);
            } else {
                modeButton = null;
            }

            historyX = fieldX;
            historyW = innerW;
            historyY = fieldY + controlsSection + 18;
            historyBottom = panelY + panelH - 18;
        }

        recalculate();
        if (isSearch) {
            refreshSuggestions();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (isSearch) {
            long catRev = ItemListFeature.catalogRevision();
            long priceRev = MarketPriceService.revision();
            if (catRev != lastCatalogRevision || priceRev != lastPriceRevision) {
                refreshSuggestions();
            }
        }
    }

    private void refreshSuggestions() {
        lastCatalogRevision = ItemListFeature.catalogRevision();
        lastPriceRevision = MarketPriceService.revision();
        String query = inputBox == null ? "" : inputBox.getValue();
        suggestions =
                BetterInputSearch.match(
                        kind,
                        query,
                        ItemListFeature.data(),
                        ItemListFeature.searchIndex(),
                        MarketPriceService.snapshot(),
                        MAX_MATCHES);
        if (selectedMatch >= suggestions.size()) {
            selectedMatch = suggestions.isEmpty() ? -1 : suggestions.size() - 1;
        }
    }

    private boolean isShiftDown() {
        return minecraft != null && minecraft.hasShiftDown();
    }

    private Component modeLabel() {
        return UiText.of(
                mode == BetterInputLogic.InputMode.UNDERCUT
                        ? "betterinput.mode.undercut"
                        : "betterinput.mode.normal");
    }

    private void recalculate() {
        String raw = inputBox == null ? "" : inputBox.getValue();
        if (kind.numeric) {
            parsedValue = BetterInputLogic.resolveValue(raw, kind, mode, lowestBin);
            if (doneButton != null) doneButton.active = parsedValue != null;
        } else {
            parsedValue = null;
            if (doneButton != null) doneButton.active = true;
        }
    }

    private void applyText(String value, boolean confirm) {
        if (inputBox != null) {
            inputBox.setValue(value);
            inputBox.moveCursorToEnd(false);
            inputBox.setHighlightPos(inputBox.getCursorPosition());
            setFocused(inputBox);
        }
        BetterInput.rememberText(kind, value);
        recalculate();
        if (confirm) {
            submit();
        }
    }

    private void submit() {
        if (submitted || minecraft == null || minecraft.getConnection() == null) return;
        String raw = inputBox == null ? "" : inputBox.getValue().trim();
        String signLine;

        if (kind.numeric) {
            recalculate();
            if (parsedValue == null) return;
            signLine = BetterInputLogic.formatForSign(parsedValue, kind.allowDecimal);
        } else {
            signLine = raw;
        }

        if (!raw.isEmpty() && BetterInput.config() != null) {
            BetterInput.config().record(kind, raw);
            OrbHudClient.config.save();
        }
        BetterInput.rememberText(kind, raw);

        submitted = true;
        minecraft
                .getConnection()
                .send(
                        new ServerboundSignUpdatePacket(
                                sign.getBlockPos(),
                                BetterInputLogic.buildSignLines(
                                        originalLines, signLine, twoLineSearch),
                                slot));
        onClose();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (isSearch && !suggestions.isEmpty()) {
            if (key == InputConstants.KEY_DOWN) {
                selectedMatch = (selectedMatch + 1) % suggestions.size();
                return true;
            }
            if (key == InputConstants.KEY_UP) {
                selectedMatch = selectedMatch <= 0 ? suggestions.size() - 1 : selectedMatch - 1;
                return true;
            }
            if (key == InputConstants.KEY_TAB
                    && selectedMatch >= 0
                    && selectedMatch < suggestions.size()) {
                applyText(suggestions.get(selectedMatch).searchText(), false);
                return true;
            }
        }
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
            if (isSearch && selectedMatch >= 0 && selectedMatch < suggestions.size()) {
                applyText(suggestions.get(selectedMatch).searchText(), true);
                return true;
            }
            submit();
            return true;
        }
        if (key == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;

        if (isSearch) {
            int matchIdx = hoveredMatchIndex(event.x(), event.y());
            if (matchIdx >= 0 && matchIdx < suggestions.size()) {
                if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                    String text = suggestions.get(matchIdx).searchText();
                    applyText(text, !event.hasShiftDown());
                    return true;
                }
            }
        }

        int idx = hoveredHistoryIndex(event.x(), event.y());
        if (idx >= 0) {
            var config = BetterInput.config();
            if (config == null) return true;
            var list = config.historyFor(kind);
            if (idx >= list.size()) return true;
            String value = list.get(idx);

            if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                config.remove(kind, idx);
                OrbHudClient.config.save();
                return true;
            }
            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                applyText(value, !event.hasShiftDown());
                return true;
            }
        }
        return false;
    }

    private int hoveredMatchIndex(double mx, double my) {
        if (!isSearch || mx < matchX || mx > matchX + matchW || my < matchY || my > matchBottom)
            return -1;
        int idx = (int) ((my - matchY) / MATCH_ROW_H);
        int maxRows = Math.max(0, (matchBottom - matchY) / MATCH_ROW_H);
        return idx >= 0 && idx < Math.min(suggestions.size(), maxRows) ? idx : -1;
    }

    private int hoveredHistoryIndex(double mx, double my) {
        if (mx < historyX || mx > historyX + historyW || my < historyY || my > historyBottom)
            return -1;
        int idx = (int) ((my - historyY) / ROW_H);
        var config = BetterInput.config();
        int count = config == null ? 0 : config.historyFor(kind).size();
        int maxRows = Math.max(0, (historyBottom - historyY) / ROW_H);
        return idx >= 0 && idx < Math.min(count, maxRows) ? idx : -1;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        int cx = width / 2;
        ItemStack hoveredMatchStack = ItemStack.EMPTY;

        NvgUi.begin(g);
        try {
            NvgUi.rounded(g, 0, 0, width, height, 0, 0x99000000);
            NativeUi.panel(g, panelX, panelY, panelW, panelH, false);

            int textY = panelY + 11;
            if (!previewItem.isEmpty()) {
                g.item(previewItem, iconX, iconY);
                g.itemDecorations(font, previewItem, iconX, iconY);
                textY = iconY + 21;
            }

            // Header title
            String header =
                    kind.supportsUndercut && mode == BetterInputLogic.InputMode.UNDERCUT
                            ? UiText.of("betterinput.mode.undercut_title").getString()
                            : title.getString();
            g.centeredText(font, header, cx, textY, UiTheme.ACCENT);
            textY += 12;

            // Prompt subtitle for generic SkyBlock signs
            if (hasPromptSubtitle) {
                g.centeredText(
                        font,
                        font.plainSubstrByWidth(promptSubtitle, panelW - 24),
                        cx,
                        textY,
                        UiTheme.MUTED);
                textY += 12;
            }

            // Lowest BIN display for Auction Price
            if (kind.supportsUndercut) {
                String lbinText =
                        lowestBin > 0
                                ? UiText.of(
                                                "betterinput.lowest_bin",
                                                BetterInputLogic.formatCompact(lowestBin))
                                        .getString()
                                : UiText.of("betterinput.lowest_bin_unknown").getString();
                g.centeredText(
                        font, lbinText, cx, textY, lowestBin > 0 ? 0xffffb84d : UiTheme.MUTED);
                textY += 12;
            }

            // Purse balance display for Bank Deposit
            if (hasBankKeep) {
                String purseText =
                        purseCoins >= 0
                                ? UiText.of(
                                                "betterinput.purse",
                                                BetterInputLogic.formatCompact(purseCoins))
                                        .getString()
                                : UiText.of("betterinput.purse_unknown").getString();
                g.centeredText(
                        font, purseText, cx, textY, purseCoins >= 0 ? 0xffffd86b : UiTheme.MUTED);
                textY += 12;
            }

            // Live parsed value preview for numeric inputs
            if (kind.numeric) {
                String raw = inputBox == null ? "" : inputBox.getValue().trim();
                String preview;
                int color;
                if (parsedValue != null) {
                    preview = "= " + BetterInputLogic.formatComma(parsedValue, kind.allowDecimal);
                    color = 0xff7ce89d;
                } else if (raw.isEmpty()) {
                    preview = UiText.of("betterinput.hint.number").getString();
                    color = UiTheme.MUTED;
                } else if (kind.supportsUndercut
                        && mode == BetterInputLogic.InputMode.UNDERCUT
                        && lowestBin <= 0) {
                    preview = UiText.of("betterinput.lowest_bin_unknown").getString();
                    color = 0xffff8080;
                } else {
                    preview = UiText.of("betterinput.invalid").getString();
                    color = 0xffff8080;
                }
                g.centeredText(font, preview, cx, textY, color);
            }

            // NEU Item Matches column for search inputs
            if (isSearch) {
                int matchHeaderY = matchY - 13;
                NvgUi.rect(
                        g,
                        matchX,
                        matchHeaderY - 3,
                        matchX + matchW,
                        matchHeaderY - 2,
                        UiTheme.BORDER);
                g.text(
                        font,
                        UiText.of("betterinput.matches"),
                        matchX,
                        matchHeaderY,
                        UiTheme.MUTED,
                        false);

                String rawQuery = inputBox == null ? "" : inputBox.getValue().trim();
                if (ItemListFeature.data() == null) {
                    String msg = UiText.of("betterinput.matches.loading").getString();
                    g.centeredText(
                            font,
                            font.plainSubstrByWidth(msg, matchW - 8),
                            matchX + matchW / 2,
                            matchY + 14,
                            UiTheme.MUTED);
                } else if (rawQuery.isEmpty()) {
                    String msg = UiText.of("betterinput.matches.prompt").getString();
                    g.centeredText(
                            font,
                            font.plainSubstrByWidth(msg, matchW - 8),
                            matchX + matchW / 2,
                            matchY + 14,
                            UiTheme.MUTED);
                } else if (suggestions.isEmpty()) {
                    String msg = UiText.of("betterinput.matches.empty").getString();
                    g.centeredText(
                            font,
                            font.plainSubstrByWidth(msg, matchW - 8),
                            matchX + matchW / 2,
                            matchY + 14,
                            UiTheme.MUTED);
                } else {
                    int maxRows = Math.max(0, (matchBottom - matchY) / MATCH_ROW_H);
                    int hoveredMatch = hoveredMatchIndex(mx, my);
                    var stacks = ItemListFeature.stacks();
                    for (int i = 0; i < Math.min(suggestions.size(), maxRows); i++) {
                        var s = suggestions.get(i);
                        int ry = matchY + i * MATCH_ROW_H;
                        boolean active = i == hoveredMatch || i == selectedMatch;
                        NvgUi.rounded(
                                g,
                                matchX,
                                ry + 1,
                                matchW,
                                MATCH_ROW_H - 2,
                                Math.min(4, UiTheme.rounding),
                                active
                                        ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.28f)
                                        : UiTheme.CARD);
                        if (active) {
                            NvgUi.rect(
                                    g,
                                    matchX + 1,
                                    ry + 4,
                                    matchX + 3,
                                    ry + MATCH_ROW_H - 4,
                                    UiTheme.ACCENT);
                        }

                        ItemStack stack = stacks.getOrDefault(s.neuId(), ItemStack.EMPTY);
                        int labelX = matchX + 6;
                        if (!stack.isEmpty()) {
                            g.item(stack, matchX + 5, ry + 3);
                            labelX = matchX + 24;
                            if (i == hoveredMatch) {
                                hoveredMatchStack = stack;
                            }
                        }

                        String priceText =
                                s.price() > 0 ? BetterInputLogic.formatCompact(s.price()) : "";
                        int priceW = priceText.isEmpty() ? 0 : font.width(priceText) + 8;
                        int maxLabelW = Math.max(24, matchX + matchW - labelX - 6 - priceW);
                        Component label = NeuItemBuilder.legacy(s.displayName());
                        if (font.width(label) > maxLabelW) {
                            String trimmed = font.plainSubstrByWidth(s.searchText(), maxLabelW);
                            g.text(
                                    font,
                                    trimmed,
                                    labelX,
                                    FontSizing.centeredY(ry, MATCH_ROW_H),
                                    UiTheme.TEXT,
                                    false);
                        } else {
                            g.text(
                                    font,
                                    label,
                                    labelX,
                                    FontSizing.centeredY(ry, MATCH_ROW_H),
                                    UiTheme.TEXT,
                                    false);
                        }

                        if (!priceText.isEmpty()) {
                            g.text(
                                    font,
                                    priceText,
                                    matchX + matchW - font.width(priceText) - 6,
                                    FontSizing.centeredY(ry, MATCH_ROW_H),
                                    0xffffb84d,
                                    false);
                        }
                    }
                }
            }

            // History section header
            int headerY = historyY - 13;
            NvgUi.rect(g, historyX, headerY - 3, historyX + historyW, headerY - 2, UiTheme.BORDER);
            g.text(font, UiText.of("betterinput.history"), historyX, headerY, UiTheme.MUTED, false);

            var config = BetterInput.config();
            List<String> list = config == null ? List.of() : config.historyFor(kind);
            if (list.isEmpty()) {
                g.centeredText(
                        font,
                        UiText.of("betterinput.history.empty"),
                        historyX + historyW / 2,
                        historyY + 12,
                        UiTheme.MUTED);
            } else {
                int maxRows = Math.max(0, (historyBottom - historyY) / ROW_H);
                int hovered = hoveredHistoryIndex(mx, my);
                for (int i = 0; i < Math.min(list.size(), maxRows); i++) {
                    String entry = list.get(i);
                    int ry = historyY + i * ROW_H;
                    boolean isHover = i == hovered;
                    NvgUi.rounded(
                            g,
                            historyX,
                            ry + 1,
                            historyW,
                            ROW_H - 2,
                            Math.min(4, UiTheme.rounding),
                            isHover
                                    ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.28f)
                                    : UiTheme.CARD);
                    if (isHover) {
                        NvgUi.rect(
                                g,
                                historyX + 1,
                                ry + 4,
                                historyX + 3,
                                ry + ROW_H - 4,
                                UiTheme.ACCENT);
                    }
                    String rightHint = "";
                    if (kind.numeric) {
                        BigDecimal val =
                                BetterInputLogic.resolveValue(entry, kind, mode, lowestBin);
                        if (val != null) {
                            String formatted = BetterInputLogic.formatComma(val, kind.allowDecimal);
                            if (!formatted.equals(entry)) {
                                rightHint = formatted;
                            }
                        }
                    }
                    int rightW = rightHint.isEmpty() ? 0 : font.width(rightHint) + 8;
                    String display =
                            font.plainSubstrByWidth(entry, Math.max(24, historyW - 14 - rightW));
                    g.text(
                            font,
                            display,
                            historyX + 7,
                            FontSizing.centeredY(ry, ROW_H),
                            UiTheme.TEXT,
                            false);
                    if (!rightHint.isEmpty()) {
                        g.text(
                                font,
                                rightHint,
                                historyX + historyW - font.width(rightHint) - 6,
                                FontSizing.centeredY(ry, ROW_H),
                                UiTheme.MUTED,
                                false);
                    }
                }
            }

            // Legend footer
            String legend =
                    isSearch
                            ? UiText.of("betterinput.matches.legend").getString()
                                    + "  |  "
                                    + UiText.of("betterinput.history.legend").getString()
                            : UiText.of("betterinput.history.legend").getString();
            g.centeredText(
                    font,
                    font.plainSubstrByWidth(legend, panelW - 12),
                    cx,
                    panelY + panelH - 13,
                    UiTheme.MUTED);

            super.extractRenderState(g, mx, my, delta);
        } finally {
            NvgUi.end();
        }

        // Hover tooltip for matched NEU item
        if (!hoveredMatchStack.isEmpty()) {
            var lore =
                    hoveredMatchStack
                            .getOrDefault(DataComponents.LORE, ItemLore.EMPTY)
                            .styledLines();
            var lines = new java.util.ArrayList<Component>();
            lines.add(hoveredMatchStack.getHoverName());
            lines.addAll(lore);
            g.setTooltipForNextFrame(
                    font,
                    lines,
                    hoveredMatchStack.getTooltipImage(),
                    mx,
                    my,
                    hoveredMatchStack.get(DataComponents.TOOLTIP_STYLE));
        } else if (!previewItem.isEmpty()
                && mx >= iconX
                && mx <= iconX + 16
                && my >= iconY
                && my <= iconY + 16) {
            var lore = previewItem.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).styledLines();
            g.setTooltipForNextFrame(
                    font,
                    lore.isEmpty() ? List.of(previewItem.getHoverName()) : lore,
                    previewItem.getTooltipImage(),
                    mx,
                    my,
                    previewItem.get(DataComponents.TOOLTIP_STYLE));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }

    @Override
    public void removed() {
        super.removed();
        // Only submit() sends ServerboundSignUpdatePacket; ESC cancels silently.
    }
}

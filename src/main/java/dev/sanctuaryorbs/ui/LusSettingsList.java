package dev.sanctuaryorbs.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.esp.EspCondition;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Reusable settings row list, block-editor container rows, and styled slider widget. */
final class LusSettingsList extends ContainerObjectSelectionList<LusSettingsList.Row> {
    interface BlockHost {
        boolean isSelected(EspCondition block);

        boolean isMoving();

        void recordNodeHit(
                int x, int y, int w, int h, EspCondition node, EspCondition parent, boolean slot);
    }

    private final Font font;
    private final BlockHost blockHost;

    LusSettingsList(
            Minecraft minecraft, Font font, int x, int y, int w, int h, BlockHost blockHost) {
        super(minecraft, w, h, y, 32);
        this.font = font;
        this.blockHost = blockHost;
        setX(x);
        centerListVertically = false;
    }

    static String fitLabel(Font font, String text, int width) {
        return font.width(text) <= width
                ? text
                : font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    @Override
    public int getRowWidth() {
        return getWidth() - 10;
    }

    @Override
    protected int scrollBarX() {
        return getRight() - 6;
    }

    @Override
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

    @Override
    protected void extractListBackground(GuiGraphicsExtractor g) {}

    @Override
    protected void extractListSeparators(GuiGraphicsExtractor g) {}

    @Override
    protected void extractListItems(GuiGraphicsExtractor g, int mx, int my, float delta) {
        var all = children();
        for (int i = 0; i < all.size(); i++) {
            var row = all.get(i);
            if (row.heading
                    && i + 1 < all.size()
                    && !all.get(i + 1).heading
                    && !all.get(i + 1).tabStrip) {
                int end = i + 1;
                while (end + 1 < all.size()
                        && !all.get(end + 1).heading
                        && !all.get(end + 1).tabStrip) end++;
                int x = getRowLeft() + 3,
                        y = all.get(i + 1).getContentY(),
                        w = getRowWidth() - 6,
                        bottom = all.get(end).getY() + all.get(end).getHeight() - 3;
                NvgUi.rounded(g, x, y, w, bottom - y, UiTheme.rounding, UiTheme.CARD);
                NvgUi.border(g, x, y, w, bottom - y, UiTheme.BORDER);
            }
            if (row.containerEnd != null) {
                int w = getRowWidth() - 6,
                        indent = Math.min(row.depth * 20, Math.max(0, w - 180));
                int x = getRowLeft() + 3 + indent,
                        y = row.getContentY() + 2,
                        h = row.containerEnd.getY() + row.containerEnd.getHeight() - y - 2;
                if (y + h > getY() && y < getBottom()) {
                    int color = LusEspWorkspace.blockColor(row.block.type);
                    NvgUi.rounded(
                            g,
                            x - 4,
                            y - 2,
                            w - indent + 4,
                            h + 2,
                            6,
                            UiTheme.mix(UiTheme.BG, color, .20f));
                    NvgUi.border(
                            g,
                            x - 4,
                            y - 2,
                            w - indent + 4,
                            h + 2,
                            UiTheme.mix(UiTheme.MUTED, color, .55f));
                }
            }
        }
        super.extractListItems(g, mx, my, delta);
    }

    void heading(String key) {
        var row = new Row(this, key, UiText.of(key), List.of());
        row.heading = true;
        addEntry(row, FontSizing.height(27));
    }

    void collapsibleHeading(String key, boolean expanded, Runnable onToggle) {
        var btn = new UiTheme.FlatButton(Component.literal(expanded ? "▾" : "▸"), onToggle);
        btn.setTooltip(Tooltip.create(UiText.of(expanded ? "ui.collapse" : "ui.expand")));
        var row = new Row(this, key, UiText.of(key), List.of(btn));
        row.heading = true;
        row.collapsibleHeading = true;
        row.expanded = expanded;
        addEntry(row, FontSizing.height(27));
    }

    void tabBar(List<UiTheme.FlatButton> tabs) {
        if (getRowWidth() >= 260 || tabs.size() <= 2) {
            var row = new Row(this, "", null, new ArrayList<>(tabs));
            row.tabStrip = true;
            addEntry(row, FontSizing.height(26));
        } else {
            for (int i = 0; i < tabs.size(); i += 2) {
                var row =
                        new Row(
                                this,
                                "",
                                null,
                                new ArrayList<>(tabs.subList(i, Math.min(i + 2, tabs.size()))));
                row.tabStrip = true;
                addEntry(row, FontSizing.height(25));
            }
        }
    }

    void actionPair(String keyA, UiTheme.FlatButton a, String keyB, UiTheme.FlatButton b) {
        var row = new Row(this, keyA, null, List.of(a, b));
        row.secondaryKey = keyB;
        row.actionPair = true;
        addEntry(row, FontSizing.height(28));
    }

    void clear() {
        clearEntries();
    }

    Row add(String key, Component label, List<AbstractWidget> widgets) {
        if (label != null && !widgets.isEmpty())
            widgets.getFirst().setTooltip(Tooltip.create(label));
        var row = new Row(this, key, label, widgets);
        row.alternate = children().size() % 2 == 0;
        row.stacked =
                label != null
                        && !widgets.isEmpty()
                        && (getRowWidth() < 210
                                || font.width(label)
                                        > getRowWidth() - Math.min(160, getRowWidth() / 2) - 22);
        row.labelHeight =
                label == null
                        ? 0
                        : font.split(label, Math.max(40, getRowWidth() - 26)).size()
                                * FontSizing.height(11);
        addEntry(
                row,
                row.stacked
                        ? row.labelHeight + FontSizing.height(22) + 16
                        : FontSizing.height(32));
        return row;
    }

    void addBlock(Row row, int height) {
        addEntry(row, height + FontSizing.extraHeight() * (height > 40 ? 2 : 1));
    }

    void warning(String key) {
        var label = UiText.of(key).copy().withStyle(ChatFormatting.YELLOW);
        addEntry(
                new Row(this, key, label, List.of()),
                font.split(label, getRowWidth() - 26).size() * FontSizing.height(11) + 12);
    }

    void note(String key) {
        // Keep empty/error feedback; explanatory gray descriptions are deliberately omitted.
        if (key.endsWith(".hint")
                || key.contains("_hint")
                || key.equals("leap.trigger.hint")
                || key.startsWith("esp.condition.")) return;
        var label = UiText.of(key);
        addEntry(
                new Row(this, "", label, List.of()),
                font.split(label, getRowWidth() - 26).size() * FontSizing.height(11) + 12);
    }

    void reveal(String key) {
        for (var row : children())
            if (row.key.equals(key) || key.equals(row.secondaryKey)) {
                scrollToEntry(row);
                row.highlight = true;
                return;
            }
    }

    final class Row extends ContainerObjectSelectionList.Entry<Row> {
        final LusSettingsList owner;
        final String key;
        String secondaryKey;
        final Component label;
        final List<AbstractWidget> widgets;
        EspCondition block, original, parent;
        int depth, labelHeight;
        boolean slot,
                group,
                negated,
                highlight,
                rootSlot,
                heading,
                collapsibleHeading,
                expanded,
                tabStrip,
                actionPair,
                stacked,
                alternate;
        Row containerEnd;
        Supplier<String> liveLabel;
        private int wrapWidth = -1;
        private long wrapRevision = -1;
        private List<FormattedCharSequence> wrapped = List.of();

        Row(LusSettingsList owner, String key, Component label, List<AbstractWidget> widgets) {
            this.owner = owner;
            this.key = key;
            this.label = label;
            this.widgets = widgets;
        }

        private List<FormattedCharSequence> wrapped(int width) {
            long revision = FontSizing.revision();
            if (wrapWidth != width || wrapRevision != revision) {
                wrapped = owner.font.split(label, width);
                wrapWidth = width;
                wrapRevision = revision;
            }
            return wrapped;
        }

        @Override
        public void extractContent(
                GuiGraphicsExtractor g, int mx, int my, boolean hovered, float delta) {
            Font font = owner.font;
            BlockHost host = owner.blockHost;
            int x = getContentX() + 3,
                    y = getContentY() + 2,
                    w = getContentWidth() - 6,
                    h = getContentHeight() - 4;
            if (liveLabel != null) {
                String text = liveLabel.get();
                g.text(font, fitLabel(font, text, w - 8), x + 4, y + 4, UiTheme.TEXT, false);
                if (hovered) g.setTooltipForNextFrame(font, Component.literal(text), mx, my);
                return;
            }
            if (heading) {
                NvgUi.rect(g, x, y + 5, x + 3, y + h - 3, UiTheme.ACCENT);
                g.text(
                        font,
                        label.copy().withStyle(ChatFormatting.BOLD),
                        x + 9,
                        y + 7,
                        UiTheme.TEXT,
                        false);
                if (collapsibleHeading && !widgets.isEmpty()) {
                    widgets.getFirst().setRectangle(22, Math.max(16, h - 4), x + w - 24, y + 2);
                    widgets.getFirst().extractRenderState(g, mx, my, delta);
                }
                return;
            } else if (tabStrip) {
                int n = widgets.size();
                if (n > 0) {
                    int gap = 4, each = (w - 6 - gap * (n - 1)) / n;
                    for (int i = 0; i < n; i++)
                        widgets.get(i)
                                .setRectangle(
                                        Math.max(20, each),
                                        FontSizing.height(21),
                                        x + 3 + i * (each + gap),
                                        y + 1);
                }
            } else if (actionPair) {
                int gap = 4, each = (w - 6 - gap) / 2;
                widgets.get(0)
                        .setRectangle(Math.max(20, each), FontSizing.height(22), x + 3, y + 2);
                widgets.get(1)
                        .setRectangle(
                                Math.max(20, w - 6 - gap - each),
                                FontSizing.height(22),
                                x + 3 + each + gap,
                                y + 2);
                if (highlight) NvgUi.rect(g, x + 2, y + 2, x + 5, y + h - 2, UiTheme.ACCENT);
            } else if (rootSlot) {
                NvgUi.rect(g, x, y, x + w, y + h, UiTheme.CARD);
                UiTheme.border(g, x, y, w, h, UiTheme.ACCENT);
                int yy = y + 6;
                for (var line : wrapped(w - 12)) {
                    g.text(font, line, x + 6, yy, UiTheme.TEXT, false);
                    yy += FontSizing.height(11);
                }
                if (host != null && y + h > owner.getY() && y < owner.getBottom())
                    host.recordNodeHit(
                            x,
                            Math.max(y, owner.getY()),
                            w,
                            Math.min(y + h, owner.getBottom()) - Math.max(y, owner.getY()),
                            null,
                            null,
                            true);
                return;
            } else if (block != null) {
                int indent = Math.min(depth * 20, Math.max(0, w - 180));
                for (int offset = 0; offset < indent; offset += 20) {
                    NvgUi.rect(g, x + offset - 3, y - 2, x + offset - 1, y + h + 2, 0xff766888);
                }
                if (indent > 0)
                    NvgUi.rect(g, x + indent - 22, y + 11, x + indent - 4, y + 13, 0xff766888);
                x += indent;
                w -= indent;
                int color = LusEspWorkspace.blockColor(negated ? EspCondition.Type.NOT : block.type);
                NvgUi.rect(g, x, y, x + w, y + h, slot ? UiTheme.CARD : color);
                if (group || slot) UiTheme.border(g, x, y, w, h, 0xff766888);
                // Double-width indentation and visible connector rails expose containment.
                NvgUi.rect(g, x - 3, y, x - 1, y + h, color);
                NvgUi.rect(g, x + 10, y - 2, x + 20, y, color);
                boolean selected = host != null && host.isSelected(block);
                boolean moving = host != null && host.isMoving();
                if (selected || highlight) UiTheme.border(g, x, y, w, h, UiTheme.ACCENT);
                if (moving && (slot || group) && NativeUi.hit(mx, my, x, y, w, h))
                    UiTheme.border(g, x, y, w, h, 0xff8ee8be);
                if (host != null && y + h > owner.getY() && y < owner.getBottom())
                    host.recordNodeHit(
                            x,
                            Math.max(y, owner.getY()),
                            w,
                            Math.min(y + h, owner.getBottom()) - Math.max(y, owner.getY()),
                            slot ? block : original,
                            parent,
                            slot);
                if (slot && moving) {
                    NvgUi.rounded(g, x + 8, y + h - 4, w - 16, 2, 1, 0xff8ee8be);
                }
                if (slot) {
                    g.text(
                            font,
                            font.plainSubstrByWidth(label.getString(), w - 12),
                            x + 6,
                            y + 5,
                            UiTheme.MUTED,
                            false);
                    return;
                }
                g.text(font, parent == null ? "◆" : "≡", x + 4, y + 6, UiTheme.TEXT, false);
                String name =
                        (negated ? UiText.of("ui.not").getString() + " · " : "")
                                + label.getString();
                boolean inline = group && getHeight() < FontSizing.height(40);
                int controlWidth = group ? 170 : 142;
                g.text(
                        font,
                        font.plainSubstrByWidth(name, inline ? w - controlWidth - 24 : w - 24),
                        x + 18,
                        y + (inline ? 8 : 5),
                        UiTheme.TEXT,
                        false);
                int controlY = y + (inline ? 2 : FontSizing.height(20));
                int start = inline ? x + w - controlWidth - 4 : x + 6,
                        available = inline ? controlWidth : w - 12;
                if (!widgets.isEmpty()) {
                    int trailing = 54;
                    int primary = widgets.size() - 2;
                    if (primary > 0) {
                        int each = (available - trailing - (primary - 1) * 4) / primary;
                        for (int i = 0; i < primary; i++)
                            widgets.get(i)
                                    .setRectangle(
                                            Math.max(24, each),
                                            FontSizing.height(20),
                                            start + i * (each + 4),
                                            controlY);
                    }
                    widgets.get(widgets.size() - 2)
                            .setRectangle(28, FontSizing.height(20), x + w - 56, controlY);
                    widgets.getLast().setRectangle(22, FontSizing.height(20), x + w - 24, controlY);
                }
            } else if (widgets.isEmpty()) {
                int yy = y + 4;
                for (var line : wrapped(w - 8)) {
                    g.text(font, line, x + 4, yy, UiTheme.MUTED, false);
                    yy += FontSizing.height(11);
                }
                return;
            } else {
                int background = UiTheme.mix(UiTheme.CARD, UiTheme.TEXT, alternate ? .025f : .055f);
                if (hovered) background = UiTheme.mix(background, UiTheme.ACCENT, .16f);
                NvgUi.rounded(g, x + 2, y, w - 4, h, Math.min(3, UiTheme.rounding), background);
                NvgUi.rect(g, x + 6, y + h - 1, x + w - 6, y + h, UiTheme.BORDER);
                if (highlight) NvgUi.rect(g, x + 2, y + 2, x + 5, y + h - 2, UiTheme.ACCENT);
                if (label != null) {
                    int control = stacked ? w - 12 : Math.min(160, w / 2);
                    if (stacked) {
                        int yy = y + 5;
                        for (var line : wrapped(w - 12)) {
                            g.text(font, line, x + 6, yy, UiTheme.TEXT, false);
                            yy += FontSizing.height(11);
                        }
                    } else
                        g.text(
                                font,
                                label,
                                x + 6,
                                FontSizing.centeredY(y + 2, FontSizing.height(22)),
                                UiTheme.TEXT,
                                false);
                    int start = stacked ? x + 6 : x + w - control - 4,
                            cy = y + (stacked ? labelHeight + 9 : 2);
                    widgets.getFirst()
                            .setRectangle(
                                    control - (widgets.size() == 2 ? 28 : 0),
                                    FontSizing.height(22),
                                    start,
                                    cy);
                    if (widgets.size() == 2)
                        widgets.get(1)
                                .setRectangle(24, FontSizing.height(22), start + control - 24, cy);
                } else if (widgets.size() == 4) {
                    // Filter-level priority controls live exclusively in the ESP overview.
                    int toggle = 44, small = 22, first = w - toggle - small * 2 - 20;
                    widgets.get(0)
                            .setRectangle(Math.max(40, first), FontSizing.height(22), x + 3, y + 2);
                    widgets.get(1)
                            .setRectangle(toggle, FontSizing.height(22), x + first + 6, y + 2);
                    widgets.get(2).setRectangle(small, FontSizing.height(22), x + w - 50, y + 2);
                    widgets.get(3).setRectangle(small, FontSizing.height(22), x + w - 25, y + 2);
                } else widgets.getFirst().setRectangle(w - 6, FontSizing.height(22), x + 3, y + 2);
            }
            for (var widget : widgets) widget.extractRenderState(g, mx, my, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return widgets;
        }
    }

    static final class Slider extends AbstractSliderButton {
        private final Font font;
        final double min, max;
        final DoubleSupplier getter;
        final DoubleConsumer setter;
        final DoubleFunction<String> format;
        double keyboardStep;
        Runnable onChange = () -> {};

        Slider(
                Font font,
                double min,
                double max,
                DoubleSupplier getter,
                DoubleConsumer setter,
                DoubleFunction<String> format) {
            super(0, 0, 140, 22, Component.empty(), (getter.getAsDouble() - min) / (max - min));
            this.font = font;
            this.min = min;
            this.max = max;
            this.getter = getter;
            this.setter = setter;
            this.format = format;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            if (getter != null) setMessage(Component.literal(format.apply(getter.getAsDouble())));
        }

        @Override
        protected void applyValue() {
            setter.accept(min + value * (max - min));
            onChange.run();
        }

        @Override
        public boolean keyPressed(KeyEvent key) {
            if (active
                    && keyboardStep > 0
                    && canChangeValue
                    && (key.key() == InputConstants.KEY_LEFT
                            || key.key() == InputConstants.KEY_RIGHT)) {
                setValue(
                        (Math.clamp(
                                                getter.getAsDouble()
                                                        + (key.key() == InputConstants.KEY_RIGHT
                                                                ? keyboardStep
                                                                : -keyboardStep),
                                                min,
                                                max)
                                        - min)
                                / (max - min));
                return true;
            }
            return super.keyPressed(key);
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            NvgUi.rect(g, getX(), getY(), getRight(), getBottom(), UiTheme.CARD);
            NvgUi.rect(
                    g,
                    getX(),
                    getBottom() - 2,
                    getX() + (int) (value * getWidth()),
                    getBottom(),
                    UiTheme.ACCENT);
            g.centeredText(
                    font,
                    getMessage(),
                    getX() + getWidth() / 2,
                    FontSizing.centeredY(getY(), getHeight()),
                    UiTheme.TEXT);
            if (isFocused())
                UiTheme.border(g, getX(), getY(), getWidth(), getHeight(), UiTheme.ACCENT);
        }
    }
}

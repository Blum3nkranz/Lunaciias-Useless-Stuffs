package dev.sanctuaryorbs.itemlist;

import static dev.sanctuaryorbs.itemlist.ItemListFeature.text;

import com.mojang.blaze3d.platform.InputConstants;

import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiTheme;
import dev.sanctuaryorbs.itemlist.ShardPlanner.Plan;
import dev.sanctuaryorbs.itemlist.ShardRecipes.Result;
import dev.sanctuaryorbs.shards.ShardDefinition;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Read-only content pane hosted by the normal recipe screen and its history. */
final class ShardRecipePanel {
    private static final int BODY = 94, FOOT = 21, STEP = 28, ROW = 20;
    private static final int GREEN = 0xff85edba, GOLD = 0xffffd588;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private final DecimalFormat coins =
            new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));
    private final DecimalFormat qtyFmt =
            new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US));
    private final String id;
    private final boolean hasSources;
    private final List<Hit> hits = new ArrayList<>();
    private final ItemStack fallback = new ItemStack(Items.AMETHYST_SHARD);
    private boolean batch, toggle;
    private int left, top, w, h, offset, maxScroll;
    private int crocX, crocW, orderX, orderW;
    private int preferredHeight = 194;
    private float scale = 1;
    private String tooltip;

    private record Hit(int x, int y, int width, ShardDefinition shard) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + 17;
        }
    }

    ShardRecipePanel(String id, boolean hasSources) {
        this.id = id;
        this.hasSources = hasSources;
    }

    void render(ItemRecipeScreen screen, GuiGraphicsExtractor g, Font font, int mx, int my) {
        Result result = null;
        boolean failed = false;
        try {
            result = ShardRecipes.poll(id);
        } catch (IllegalStateException | java.util.concurrent.CompletionException e) {
            failed = true;
        }

        if (result != null) {
            var routes = result.routes();
            preferredHeight =
                    BODY
                            + FOOT
                            + 4
                            + Math.max(
                                    contentHeight(routes.single()), contentHeight(routes.batch()));
        }
        int right = ItemListOverlay.panelLeft(screen);
        if (right <= 0) right = screen.width;
        int available = Math.max(90, right - 12);
        scale = Math.min(1f, available / 288f);
        w = Math.min(378, Math.round(available / scale));
        h = Math.clamp(preferredHeight, 174, Math.max(174, (int) ((screen.height - 14) / scale)));
        left = (right - Math.round(w * scale)) / 2;
        top = (screen.height - Math.round(h * scale)) / 2;
        int x = (int) ((mx - left) / scale);
        int y = (int) ((my - top) / scale);
        if (ItemListOverlay.hit(screen, mx, my)) x = -1;
        hits.clear();
        toggle = false;
        crocW = 0;
        orderW = 0;
        tooltip = null;

        g.pose().pushMatrix();
        g.pose().translate((float) left, (float) top);
        g.pose().scale(scale, scale);
        NativeUi.panel(g, 0, 0, w, h, true);
        button(g, font, 7, 15, "◀", ItemListFeature.canNavigateBack(), x, y);
        button(g, font, 24, 15, "▶", ItemListFeature.canNavigateForward(), x, y);
        button(g, font, w - 23, 16, "×", true, x, y);
        if (hasSources) {
            button(g, font, w - 73, 46, text("来源", "Sources"), true, x, y);
            if (over(x, y, w - 73, 46))
                tooltip = text("查看 NEU 收录的其他获取方式", "View original NEU sources");
        }
        if (result == null) {
            g.centeredText(
                    font,
                    failed
                            ? text("无法读取融合配方", "Cannot load fusion recipes")
                            : text("正在计算融合路径…", "Calculating fusion routes…"),
                    w / 2,
                    h / 2,
                    UiTheme.TEXT);
        } else {
            var routes = result.routes();
            toggle = routes.batch() != null && !routes.batch().equals(routes.single());
            if (toggle) {
                button(
                        g,
                        font,
                        batchButton(),
                        57,
                        batch ? text("切到单次", "One craft") : text("最低单价", "Best unit"),
                        true,
                        x,
                        y);
                if (over(x, y, batchButton(), 57))
                    tooltip =
                            batch
                                    ? text(
                                            "按目标碎片融合一次，材料按整次计算",
                                            "Run the last fusion once, with whole inputs")
                                    : text(
                                            "凑齐整批，避免中间产物剩余",
                                            "Scale up to avoid leftover intermediate shards");
            }
            var plan = batch && toggle ? routes.batch() : routes.single();
            var icon = ItemListFeature.stacks().getOrDefault(id, fallback);
            g.item(icon, 46, 7);
            String code = result.target() == null ? "" : "  " + result.target().id();
            fitted(
                    g,
                    font,
                    result.name() + code,
                    67,
                    11,
                    w - (toggle ? 155 : 94) - (hasSources ? 50 : 0),
                    UiTheme.TEXT);
            summary(g, font, result, plan);
            if (plan != null) body(g, font, plan, x, y);
            else {
                g.centeredText(
                        font,
                        result.target() == null
                                ? text("SkyShards 尚未收录此碎片", "Not listed by SkyShards")
                                : text("此碎片没有可用的融合配方", "No fusion recipe for this shard"),
                        w / 2,
                        BODY + (h - FOOT - BODY) / 2 - 4,
                        UiTheme.MUTED);
            }
            footer(g, font, result, x, y);
        }
        g.pose().popMatrix();
        if (tooltip != null) g.setTooltipForNextFrame(font, Component.literal(tooltip), mx, my);
    }

    private int batchButton() {
        return w - (hasSources ? 134 : 84);
    }

    private String amount(double value) {
        return Double.isFinite(value) ? coins.format(value) : text("缺价", "No quote");
    }

    private String qtyText(long base, double expected) {
        return Math.abs(expected - base) > 1e-6 ? qtyFmt.format(expected) : Long.toString(base);
    }

    private void summary(GuiGraphicsExtractor g, Font f, Result r, Plan p) {
        double count = p == null ? 1 : p.expectedOutput();
        double direct = r.direct() * count;
        double cost = p == null ? ShardPlanner.UNKNOWN : p.total();
        boolean comparable = Double.isFinite(direct) && Double.isFinite(cost);
        int half = (w - 20) / 2;
        String qty = " ×" + (p == null ? "1" : qtyText(p.output(), p.expectedOutput()));
        priceCard(
                g,
                f,
                8,
                half,
                text("融合", "Fuse") + qty,
                cost,
                count,
                comparable && cost < direct,
                p != null
                        ? null
                        : r.target() == null ? text("未收录", "Unlisted") : text("无配方", "No recipe"));
        priceCard(
                g,
                f,
                12 + half,
                half,
                (r.buyOrder() ? text("BZ 买单", "BZ order") : text("BZ 直购", "BZ buy")) + qty,
                direct,
                count,
                comparable && direct < cost,
                null);
        String label;
        int color = GOLD;
        if (r.market() == ShardRecipes.Market.OFF) {
            label = text("行情已关闭", "Prices off");
        } else if (r.market() == ShardRecipes.Market.WAITING) {
            label = text("等待 BZ 行情", "Waiting for BZ prices");
        } else if (p == null) {
            label =
                    Double.isFinite(direct)
                            ? text("仅有直购报价", "Direct quote only")
                            : r.buyOrder()
                                    ? text("暂无买单报价", "No buy order quote")
                                    : text("暂无即买报价", "No instant buy quote");
        } else if (!Double.isFinite(cost)) {
            label = text("材料缺价，无法比较", "Missing material prices");
        } else if (!Double.isFinite(direct)) {
            label = text("成品缺价，仅显示融合成本", "No direct quote for target");
        } else {
            color = GREEN;
            label =
                    Math.abs(cost - direct) < .001
                            ? text("直购与融合价格相同", "Same price")
                            : (cost < direct
                                            ? text("融合省 ", "Save by fusing  ")
                                            : text("直购省 ", "Save by buying  "))
                                    + amount(Math.abs(direct - cost));
        }
        if (p != null && !Double.isFinite(cost)) label += text(" · 仅示例", " · Example only");
        if (r.crocodileLevel() > 0)
            label +=
                    text(
                            " · +" + (r.crocodileLevel() * 2) + "% 爬虫",
                            " · +" + (r.crocodileLevel() * 2) + "% Reptile");
        if (toggle) label = (batch ? text("整批", "Batch") : text("单次", "Single")) + "  /  " + label;
        g.centeredText(f, label, w / 2, 78, color);
    }

    private void priceCard(
            GuiGraphicsExtractor g,
            Font f,
            int x,
            int width,
            String label,
            double total,
            double count,
            boolean winner,
            String unavailable) {
        NativeUi.rounded(
                g,
                x,
                30,
                width,
                42,
                4,
                winner ? UiTheme.mix(UiTheme.CARD, GREEN, .12f) : UiTheme.CARD,
                false);
        if (winner)
            NativeUi.rounded(g, x, 30, width, 42, 4, UiTheme.mix(UiTheme.CARD, GREEN, .6f), true);
        fitted(g, f, label, x + 7, 35, width - 12, winner ? GREEN : UiTheme.MUTED);
        fitted(
                g,
                f,
                unavailable != null
                        ? unavailable
                        : amount(total) + (Double.isFinite(total) ? " coins" : ""),
                x + 7,
                47,
                width - 12,
                winner ? GREEN : UiTheme.TEXT);
        if (Double.isFinite(total))
            fitted(
                    g,
                    f,
                    amount(total / count) + text(" / 片", " / shard"),
                    x + 7,
                    59,
                    width - 12,
                    UiTheme.MUTED);
    }

    private static int contentHeight(Plan p) {
        return p == null ? 0 : 34 + STEP * p.steps().size() + ROW * p.purchases().size();
    }

    private void body(GuiGraphicsExtractor g, Font f, Plan p, int mx, int my) {
        int end = h - FOOT;
        int visible = end - BODY;
        int content = contentHeight(p);
        maxScroll = Math.max(0, content - visible);
        offset = Math.clamp(offset, 0, maxScroll);
        g.enableScissor(4, BODY, w - 5, end);
        int y = BODY - offset;
        section(
                g,
                f,
                y,
                text("融合顺序", "Fusion order")
                        + "  ·  "
                        + p.steps().size()
                        + text(" 步", p.steps().size() == 1 ? " step" : " steps"),
                text("点击材料查看配方", "Click materials for recipes"));
        y += 16;
        int i = 0;
        for (var step : p.steps()) {
            i++;
            if (y + STEP > BODY && y < end) {
                NativeUi.rounded(g, 8, y, w - 20, STEP - 2, 3, UiTheme.CARD, false);
                g.text(f, Integer.toString(i), 14, y + 9, UiTheme.ACCENT, false);
                g.item(stack(step.item()), 28, y + 5);
                String runs = step.runs() + text(" 次", step.runs() == 1 ? " run" : " runs");
                if (step.surplus() > 0) runs += text("  余 ", "  Extra ") + step.surplus();
                g.text(f, runs, w - 19 - f.width(runs), y + 4, UiTheme.MUTED, false);
                fitted(
                        g,
                        f,
                        step.item().name() + " ×" + qtyText(step.output(), step.expectedOutput()),
                        49,
                        y + 4,
                        w - 74 - f.width(runs),
                        UiTheme.TEXT);
                var a = step.first();
                var b = step.second();
                String first = a.name() + " ×" + step.firstCount();
                String second = b.name() + " ×" + step.secondCount();
                int space = w - 82;
                int aw = Math.min(f.width(first), Math.max(space / 2, space - f.width(second)));
                ingredient(g, f, 49, y + 15, aw, first, a, mx, my);
                g.text(f, "+", 54 + aw, y + 15, UiTheme.MUTED, false);
                ingredient(g, f, 65 + aw, y + 15, space - aw, second, b, mx, my);
            }
            y += STEP;
        }
        section(
                g,
                f,
                y,
                text("BZ 采购清单", "BZ shopping list"),
                text("单价  /  小计", "Each  /  Subtotal"));
        y += 16;
        for (var line : p.purchases()) {
            if (y + ROW > BODY && y < end) {
                g.item(stack(line.item()), 10, y + 1);
                String prices =
                        Double.isFinite(line.price())
                                ? amount(line.price()) + "  /  " + amount(line.total())
                                : text("缺价", "No quote");
                int pw = Math.min(f.width(prices), (w - 48) / 2);
                fitted(g, f, prices, w - 16 - pw, y + 5, pw, GOLD);
                ingredient(
                        g,
                        f,
                        31,
                        y + 5,
                        w - pw - 52,
                        line.item().name() + " ×" + line.count(),
                        line.item(),
                        mx,
                        my);
            }
            y += ROW;
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int thumb = Math.max(14, visible * visible / content);
            NativeUi.scrollbar(
                    g,
                    w - 9,
                    BODY,
                    visible,
                    BODY + (visible - thumb) * offset / maxScroll,
                    thumb,
                    false);
        }
    }

    private void section(GuiGraphicsExtractor g, Font f, int y, String label, String detail) {
        g.text(f, label, 11, y + 3, UiTheme.ACCENT, false);
        g.text(f, detail, w - 16 - f.width(detail), y + 3, UiTheme.MUTED, false);
    }

    private ItemStack stack(ShardDefinition item) {
        return ItemListFeature.stacks()
                .getOrDefault(ShardRecipes.neuId(ItemListFeature.data(), item), fallback);
    }

    private void ingredient(
            GuiGraphicsExtractor g,
            Font f,
            int x,
            int y,
            int width,
            String label,
            ShardDefinition item,
            int mx,
            int my) {
        var hit = new Hit(x, y - 4, Math.min(width, f.width(label)), item);
        hits.add(hit);
        boolean hover = my >= BODY && my < h - FOOT && hit.contains(mx, my);
        if (hover) tooltip = label + text("  ·  左键 / R 查看配方", "  ·  LMB / R for recipe");
        fitted(g, f, label, x, y, width, hover ? UiTheme.ACCENT : UiTheme.TEXT);
    }

    private void footer(GuiGraphicsExtractor g, Font f, Result result, int mx, int my) {
        String time =
                result.updatedAt() > 0
                        ? "  " + TIME.format(Instant.ofEpochMilli(result.updatedAt()))
                        : "";
        String source =
                "SkyShards"
                        + (result.target() == null
                                ? ""
                                : "  ·  "
                                        + result.pairs()
                                        + text(" 种组合", result.pairs() == 1 ? " pair" : " pairs"));
        g.fill(9, h - 20, w - 9, h - 19, UiTheme.BORDER);
        String orderLabel = result.buyOrder() ? text("买单", "Order") : text("即买", "Instant");
        String crocLabel =
                text("鳄鱼 Lv." + result.crocodileLevel(), "Croc " + result.crocodileLevel());
        orderW = Math.max(38, f.width(orderLabel) + 10);
        orderX = w - 9 - orderW;
        crocW = Math.max(46, f.width(crocLabel) + 10);
        crocX = orderX - 4 - crocW;
        int btnY = h - 17;
        boolean crocHover = overFooter(mx, my, crocX, crocW);
        boolean orderHover = overFooter(mx, my, orderX, orderW);
        miniButton(g, f, crocX, btnY, crocW, crocLabel, result.crocodileLevel() > 0, crocHover);
        miniButton(g, f, orderX, btnY, orderW, orderLabel, result.buyOrder(), orderHover);
        if (crocHover)
            tooltip =
                    text(
                            "Pure Reptile: +2%/级 爬虫系双倍产出期望 (左键+1 / 右键-1)",
                            "Pure Reptile: +2%/lvl reptile double-output expectation (LMB +1 / RMB"
                                + " -1)");
        if (orderHover)
            tooltip = text("切换 Bazaar 即买价 / 挂买单价", "Toggle Bazaar instant buy / buy order pricing");
        fitted(g, f, source + time, 11, h - 14, crocX - 15, UiTheme.MUTED);
    }

    private boolean overFooter(double x, double y, int start, int width) {
        return width > 0 && x >= start && x < start + width && y >= h - 17 && y < h - 3;
    }

    private static void miniButton(
            GuiGraphicsExtractor g,
            Font font,
            int x,
            int y,
            int width,
            String label,
            boolean active,
            boolean hover) {
        int bg =
                hover
                        ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, .3f)
                        : active ? UiTheme.mix(UiTheme.CARD, GREEN, .14f) : UiTheme.CARD;
        NativeUi.rounded(g, x, y, width, 14, 3, bg, false);
        if (active)
            NativeUi.rounded(g, x, y, width, 14, 3, UiTheme.mix(UiTheme.CARD, GREEN, .55f), true);
        g.centeredText(font, label, x + width / 2, y + 3, active ? GREEN : UiTheme.ACCENT);
    }

    private static void fitted(
            GuiGraphicsExtractor g, Font font, String s, int x, int y, int width, int color) {
        if (width <= 0) return;
        float factor = Math.min(1f, width / (float) Math.max(1, font.width(s)));
        g.pose().pushMatrix();
        g.pose().translate((float) x, y + (1 - factor) * 4);
        g.pose().scale(factor, factor);
        g.text(font, s, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private static boolean over(double x, double y, int start, int width) {
        return x >= start && x < start + width && y >= 7 && y < 23;
    }

    private static void button(
            GuiGraphicsExtractor g,
            Font font,
            int start,
            int width,
            String label,
            boolean enabled,
            int x,
            int y) {
        boolean hover = enabled && over(x, y, start, width);
        NativeUi.rounded(
                g,
                start,
                7,
                width,
                16,
                3,
                hover ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, .3f) : UiTheme.CARD,
                false);
        g.centeredText(
                font, label, start + width / 2, 11, enabled ? UiTheme.ACCENT : UiTheme.MUTED);
    }

    boolean openIngredient(double mx, double my) {
        double x = (mx - left) / scale, y = (my - top) / scale;
        if (y < BODY || y >= h - FOOT || ItemListFeature.data() == null) return false;
        for (var hit : hits) {
            if (hit.contains(x, y))
                return ItemListFeature.openRecipes(
                        ShardRecipes.neuId(ItemListFeature.data(), hit.shard));
        }
        return false;
    }

    boolean click(ItemRecipeScreen screen, MouseButtonEvent event) {
        int btn = event.button();
        double x = (event.x() - left) / scale, y = (event.y() - top) / scale;
        if (btn == InputConstants.MOUSE_BUTTON_RIGHT) {
            if (overFooter(x, y, crocX, crocW)) {
                ItemListFeature.config.shardCrocodileLevel =
                        (ItemListFeature.config.shardCrocodileLevel + 10) % 11;
                ItemListFeature.config.save();
                offset = 0;
                return true;
            }
            return false;
        }
        if (btn != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (over(x, y, 7, 15)) return ItemListFeature.navigateBack();
        if (over(x, y, 24, 15)) return ItemListFeature.navigateForward();
        if (over(x, y, w - 23, 16)) {
            screen.onClose();
            return true;
        }
        if (hasSources && over(x, y, w - 73, 46)) return ItemListFeature.openShardSources(id);
        if (toggle && over(x, y, batchButton(), 57)) {
            batch = !batch;
            offset = 0;
            return true;
        }
        if (overFooter(x, y, crocX, crocW)) {
            ItemListFeature.config.shardCrocodileLevel =
                    (ItemListFeature.config.shardCrocodileLevel + 1) % 11;
            ItemListFeature.config.save();
            offset = 0;
            return true;
        }
        if (overFooter(x, y, orderX, orderW)) {
            ItemListFeature.config.shardBuyOrder = !ItemListFeature.config.shardBuyOrder;
            ItemListFeature.config.save();
            offset = 0;
            return true;
        }
        return openIngredient(event.x(), event.y());
    }

    boolean scroll(double x, double y, double vertical) {
        if (x < left || x >= left + w * scale || y < top || y >= top + h * scale) return false;
        offset = Math.clamp(offset - (int) Math.round(vertical * STEP), 0, maxScroll);
        return true;
    }
}

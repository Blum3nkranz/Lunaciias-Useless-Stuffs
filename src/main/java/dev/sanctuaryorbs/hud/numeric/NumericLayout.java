package dev.sanctuaryorbs.hud.numeric;

import dev.sanctuaryorbs.hud.ActionBarParser.Resource;
import dev.sanctuaryorbs.hud.HudPainter.Data;
import dev.sanctuaryorbs.hud.ResourceMath;
import dev.sanctuaryorbs.hud.numeric.NumericConfig.*;

import java.text.NumberFormat;
import java.util.*;
import java.util.function.ToIntFunction;

/** Shared by the game, both editor views and the headless layout tests. */
public final class NumericLayout {
    private NumericLayout() {}

    private static final ThreadLocal<NumberFormat> INTS =
            ThreadLocal.withInitial(() -> NumberFormat.getIntegerInstance(Locale.US));

    private static String number(double n) {
        return INTS.get().format(Math.round(n));
    }

    public static Data demo(int hp) {
        return new Data(
                new Resource(hp, 6000),
                1200,
                new Resource(620, 800),
                300,
                new Resource(124, 124),
                1150,
                398,
                .67);
    }

    public record Reading(String text, String reserve, int band, double progress, boolean known) {}

    public static Reading read(Entry e, Data d) {
        Stat s = e.stat;
        Resource r =
                switch (s) {
                    case HP, SHIELD -> d.life();
                    case MANA, OVERFLOW -> d.mana();
                    case VITALITY -> d.vitality();
                    default -> null;
                };
        boolean valid =
                r != null
                        && Double.isFinite(r.max())
                        && r.max() > 0
                        && Double.isFinite(r.current());
        double value =
                switch (s) {
                    case DEF -> d.defense();
                    case DR ->
                            Double.isFinite(d.defense())
                                    ? ResourceMath.reduction(d.defense())
                                    : Double.NaN;
                    case SHIELD -> valid ? d.shield() : Double.NaN;
                    case OVERFLOW -> valid ? d.overflow() : Double.NaN;
                    case XP -> d.xp() * 100;
                    default -> valid ? r.ratio() * 100 : Double.NaN;
                };
        boolean known = Double.isFinite(value);
        double max = valid ? r.max() : 0;
        String n = number(valid && s.percent ? r.current() : value);
        String maxStr = number(max);
        String pc =
                s == Stat.DR
                        ? String.format(Locale.ROOT, "%.1f%%", value)
                        : Math.round(value) + "%";
        String reserve = valid && s.percent ? maxStr : "9,999";
        String text =
                switch (e.format) {
                    case FULL -> n + " / " + maxStr;
                    case VALUE -> n;
                    case PERCENT -> pc;
                    case BOTH -> n + " · " + pc;
                    case BONUS -> "+" + n;
                    case LEVEL -> "Lv." + d.level();
                    case LEVEL_PROGRESS -> "Lv." + d.level() + " · " + pc;
                };
        String slot =
                switch (e.format) {
                    case FULL -> reserve + " / " + maxStr;
                    case VALUE -> reserve;
                    case PERCENT -> s == Stat.DR ? "100.0%" : "100%";
                    case BOTH -> reserve + " · 100%";
                    case BONUS -> "+9,999";
                    case LEVEL -> "Lv.999";
                    case LEVEL_PROGRESS -> "Lv.999 · 100%";
                };
        int band = !known || !e.adaptive ? 0 : value <= e.low ? 2 : value <= e.warn ? 1 : 0;
        return new Reading(
                known ? text : "—",
                slot,
                band,
                known && s.percent ? Math.clamp(value / 100, 0, 1) : -1,
                known);
    }

    public record Box(
            Entry entry,
            Reading reading,
            double x,
            double y,
            int width,
            int height,
            double scale,
            double travelX,
            double travelY) {
        public boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + width * scale && py < y + height * scale;
        }

        public void drag(NumericConfig c, double startX, double startY, double dx, double dy) {
            double nx = travelX > 0 ? NumericConfig.bound(startX + dx / travelX) : startX;
            double ny = travelY > 0 ? NumericConfig.bound(startY + dy / travelY) : startY;
            if (c.layout == Layout.FREE) {
                entry.x = nx;
                entry.y = ny;
            } else {
                c.x = nx;
                c.y = ny;
            }
        }
    }

    private record Size(Entry entry, Reading reading, int width) {}

    public static List<Box> arrange(
            NumericConfig c, Data d, int w, int h, ToIntFunction<String> measure) {
        var items = new ArrayList<Size>();
        for (var e : c.entries)
            if (e.visible) {
                var r = read(e, d);
                int label = c.labels ? measure.applyAsInt(e.stat.label) + 4 : 0;
                int width =
                        Math.max(measure.applyAsInt(r.text), measure.applyAsInt(r.reserve))
                                + 2 * c.padX
                                + 2
                                + (e.adaptive ? 3 : 0)
                                + label
                                + (c.showIcon(e) ? 12 : 0);
                items.add(new Size(e, r, width));
            }
        int count = items.size();
        if (count == 0) return List.of();
        boolean anyBar = items.stream().anyMatch(item -> c.showBar(item.entry));
        int height = (anyBar ? 12 : 9) + 2 * c.padY, gap = c.gap;
        int cols =
                switch (c.layout) {
                    case COLUMN, FREE -> 1;
                    case TWO -> (count + 1) / 2;
                    case ROW -> count;
                };
        int rows = (count + cols - 1) / cols;
        int[] widths = new int[rows];
        for (int i = 0; i < count; i++)
            widths[i / cols] += items.get(i).width + (i % cols == 0 ? 0 : gap);
        int totalW = Arrays.stream(widths).max().orElseThrow(),
                totalH = rows * (height + gap) - gap;
        boolean free = c.layout == Layout.FREE;
        double zoom = c.zoom / 100d;
        if (!free) zoom = Math.min(zoom, Math.min((double) w / totalW, (double) h / totalH));
        var result = new ArrayList<Box>(count);
        double left = 0;
        for (int i = 0; i < count; i++) {
            var a = items.get(i);
            int row = i / cols;
            double z =
                    free
                            ? Math.min(zoom, Math.min((double) w / a.width, (double) h / height))
                            : zoom;
            double tx = Math.max(0, w - (free ? a.width : totalW) * z),
                    ty = Math.max(0, h - (free ? height : totalH) * z);
            if (i % cols == 0) left = (totalW - widths[row]) / 2d;
            double x = free ? tx * a.entry.x : tx * c.x + left * z;
            double y = free ? ty * a.entry.y : ty * c.y + row * (height + gap) * z;
            result.add(new Box(a.entry, a.reading, x, y, a.width, height, z, tx, ty));
            left += a.width + gap;
        }
        return result;
    }
}

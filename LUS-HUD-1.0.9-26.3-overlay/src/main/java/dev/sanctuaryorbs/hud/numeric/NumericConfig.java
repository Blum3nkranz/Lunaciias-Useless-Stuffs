package dev.sanctuaryorbs.hud.numeric;

import java.util.*;

/** A separate layout. Switching modes never rewrites the old orb settings. */
public final class NumericConfig {
    public enum Layout {
        ROW,
        TWO,
        COLUMN,
        FREE
    }

    public enum Format {
        FULL,
        VALUE,
        PERCENT,
        BOTH,
        BONUS,
        LEVEL,
        LEVEL_PROGRESS
    }

    public enum Stat {
        HP("HP", 0xffff8589, 50, 25, true, Format.FULL, Format.VALUE, Format.PERCENT, Format.BOTH),
        DEF("DEF", 0xff81e9ac, 700, 300, false, Format.VALUE),
        DR("DR", 0xff9ceac8, 85, 70, true, Format.PERCENT),
        MANA(
                "MP",
                0xff81c6ff,
                40,
                15,
                true,
                Format.FULL,
                Format.VALUE,
                Format.PERCENT,
                Format.BOTH),
        SHIELD("Shield", 0xffffda7c, 500, 200, false, Format.BONUS, Format.VALUE),
        OVERFLOW("Overflow", 0xff9ae9f7, 200, 50, false, Format.BONUS, Format.VALUE),
        VITALITY(
                "VIT",
                0xffdcb2ff,
                50,
                20,
                true,
                Format.FULL,
                Format.VALUE,
                Format.PERCENT,
                Format.BOTH),
        XP("XP", 0xffbcf383, 30, 10, true, Format.LEVEL_PROGRESS, Format.LEVEL, Format.PERCENT);

        public final String label;
        final int color, warn, low;
        public final boolean percent;
        public final List<Format> formats;

        Stat(String label, int color, int warn, int low, boolean percent, Format... formats) {
            this.label = label;
            this.color = color;
            this.warn = warn;
            this.low = low;
            this.percent = percent;
            this.formats = List.of(formats);
        }

        public int ceiling() {
            return percent ? 100 : 99999999;
        }
    }

    public static final class Entry {
        public Stat stat;
        public boolean visible, adaptive;
        public boolean icon = true, bar = true;
        public Format format;
        public int normal, warning = 0xffffca63, danger = 0xffff444f, warn, low;
        public double x, y;

        private Entry() {}

        public Entry(Stat s) {
            stat = s;
            visible = s != Stat.VITALITY && s != Stat.XP;
            adaptive = s == Stat.HP || s == Stat.MANA || s == Stat.VITALITY;
            format = s.formats.getFirst();
            normal = s.color;
            warn = s.warn;
            low = s.low;
            resetPosition();
        }

        public void resetPosition() {
            x = stat.ordinal() % 2 == 0 ? .045 : .955;
            y = .12 + .21 * (stat.ordinal() / 2);
        }

        public int tint(int band) {
            return switch (band) {
                case 2 -> danger;
                case 1 -> warning;
                default -> normal;
            };
        }

        public boolean valid() {
            return 0 <= low && low < warn && warn <= stat.ceiling();
        }

        void normalize() {
            if (format == null || !stat.formats.contains(format)) format = stat.formats.getFirst();
            if (!valid()) {
                warn = stat.warn;
                low = stat.low;
            }
            normal |= 0xff000000;
            warning |= 0xff000000;
            danger |= 0xff000000;
            if (!Double.isFinite(x) || !Double.isFinite(y)) resetPosition();
            x = bound(x);
            y = bound(y);
        }
    }

    public boolean enabled = false, icons = true, labels = false, bars = true;
    public Layout layout = Layout.TWO;
    public int zoom = 100, opacity = 85;
    public int padX = 5, padY = 4, gap = 2;

    public boolean showIcon(Entry e) {
        return icons && e.icon;
    }

    public boolean showBar(Entry e) {
        return bars && e.bar && e.stat.percent;
    }

    public double x = .5, y = .78;
    public List<Entry> entries = new ArrayList<>();

    public NumericConfig() {
        for (Stat stat : Stat.values()) entries.add(new Entry(stat));
    }

    static double bound(double v) {
        return Math.clamp(v, 0, 1);
    }

    public void normalize() {
        if (layout == null) layout = Layout.TWO;
        zoom = Math.clamp(zoom, 60, 160);
        opacity = Math.clamp(opacity, 0, 100);
        padX = Math.clamp(padX, 0, 32);
        padY = Math.clamp(padY, 0, 16);
        gap = Math.clamp(gap, 0, 20);
        x = Double.isFinite(x) ? bound(x) : .5;
        y = Double.isFinite(y) ? bound(y) : .78;
        var seen = EnumSet.noneOf(Stat.class);
        var cleaned = new ArrayList<Entry>();
        if (entries != null)
            for (Entry e : entries)
                if (e != null && e.stat != null && seen.add(e.stat)) {
                    e.normalize();
                    cleaned.add(e);
                }
        for (Stat s : Stat.values()) if (!seen.contains(s)) cleaned.add(new Entry(s));
        entries = cleaned;
    }

    public void move(int from, int to) {
        entries.add(to, entries.remove(from));
    }

    public void resetPosition() {
        if (layout == Layout.FREE) entries.forEach(Entry::resetPosition);
        else {
            x = .5;
            y = .78;
        }
    }
}

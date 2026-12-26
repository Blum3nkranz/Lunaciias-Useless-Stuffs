package dev.sanctuaryorbs.hud;

import java.text.NumberFormat;
import java.util.Locale;

/** Same layout and text used by the game and the offline preview. Coordinates are GUI pixels. */
public final class HudPainter {
    @FunctionalInterface
    public interface Text {
        void draw(String text, double x, double y, double scale, double maxWidth, int color);

        default double width(String text) {
            return text.codePointCount(0, text.length()) * 6d;
        }

        default double height() {
            return 9;
        }

        default double centerOffset() {
            return 4.5;
        }
    }

    public record Data(
            ActionBarParser.Resource life,
            double shield,
            ActionBarParser.Resource mana,
            double overflow,
            ActionBarParser.Resource vitality,
            double defense,
            int level,
            double xp) {}

    public record Fills(
            double life, double lifeTotal, double mana, double manaTotal, double vitality) {
        public static Fills of(Data d) {
            return of(d, HudOptions.DEFAULT);
        }

        public static Fills of(Data d, HudOptions options) {
            var h =
                    d.life == null
                            ? new ResourceMath.Layers(0, 0)
                            : ResourceMath.layers(d.life.current(), d.life.max(), d.shield);
            var m =
                    d.mana == null
                            ? new ResourceMath.Layers(0, 0)
                            : ResourceMath.layers(
                                    d.mana.current(),
                                    d.mana.max(),
                                    options.overflow() ? d.overflow : 0);
            return new Fills(
                    h.base(),
                    h.total(),
                    m.base(),
                    m.total(),
                    !options.vitality() || d.vitality == null ? 0 : d.vitality.ratio());
        }
    }

    private static final NumberFormat NUM = NumberFormat.getIntegerInstance(Locale.US);
    private static final HudTextSettings DEFAULT_TEXT = new HudTextSettings();

    public static double scale(int width, double requested) {
        return scale(width, requested, HudOptions.DEFAULT);
    }

    public static double scale(int width, double requested, HudOptions options) {
        return Math.min(
                requested, Math.max(.35, (width / 2d - 96) / (84 + options.layout().gap())));
    }

    public static double orbOffset(double scale) {
        return orbOffset(scale, HudOptions.DEFAULT);
    }

    public static double orbOffset(double scale, HudOptions options) {
        return 94 + (42 + options.layout().gap()) * scale;
    }

    public static int bottomInset(HudStyle style) {
        return 41;
    }

    public static double centerY(int height, double scale) {
        return height - bottomInset(HudStyle.GOTHIC) * scale;
    }

    public static void paint(
            PixelArt.Canvas c,
            Text text,
            int width,
            int height,
            double requested,
            boolean numbers,
            double phase,
            Data d,
            Fills f) {
        paintArtwork(c, width, height, requested, numbers, phase, d.xp, f);
        paintText(text, width, height, requested, numbers, d);
    }

    /** Artwork is rasterised only when the texture cache needs a new frame. */
    public static void paintArtwork(
            PixelArt.Canvas c,
            int width,
            int height,
            double requested,
            boolean numbers,
            double phase,
            double xp,
            Fills f) {
        paintArtwork(c, width, height, requested, numbers, phase, xp, f, HudStyle.GOTHIC);
    }

    public static void paintArtwork(
            PixelArt.Canvas c,
            int width,
            int height,
            double requested,
            boolean numbers,
            double phase,
            double xp,
            Fills f,
            HudStyle style) {
        HdHudArt.paint(c, width, height, 1, requested, phase, xp, f, style);
    }

    public static void paintArtwork(
            PixelArt.Canvas c,
            int width,
            int height,
            int density,
            double requested,
            boolean numbers,
            double phase,
            double xp,
            Fills f,
            HudStyle style) {
        HdHudArt.paint(c, width, height, density, requested, phase, xp, f, style);
    }

    /** Cheap text-only path: never evaluates PixelArt or submits pixel rectangles. */
    public static void paintText(
            Text text, int width, int height, double requested, boolean numbers, Data d) {
        paintText(text, width, height, requested, numbers, d, HudStyle.GOTHIC);
    }

    public static void paintText(
            Text text,
            int width,
            int height,
            double requested,
            boolean numbers,
            Data d,
            HudStyle style) {
        paintText(text, width, height, requested, numbers, d, style, HudOptions.DEFAULT);
    }

    public static void paintText(
            Text text,
            int width,
            int height,
            double requested,
            boolean numbers,
            Data d,
            HudStyle style,
            HudOptions options) {
        paintText(text, width, height, requested, numbers, d, style, options, DEFAULT_TEXT);
    }

    public static void paintText(
            Text text,
            int width,
            int height,
            double requested,
            boolean numbers,
            Data d,
            HudStyle style,
            HudOptions options,
            HudTextSettings sizes) {
        double s = scale(width, requested, options),
                offset = orbOffset(s, options),
                cy = height - bottomInset(style) * s;
        double left = width / 2 - offset, right = width / 2 + offset;
        if (options.life() && d.life != null) defenseText(text, left, cy, s, d.defense, sizes);
        if (numbers && options.life() && d.life != null) {
            valueText(
                    text,
                    left,
                    cy,
                    s,
                    d.life,
                    0xffffe5dc,
                    0xffb6b3bd,
                    sizes.life,
                    sizes.lifeMax,
                    true,
                    43,
                    39);
            // Always show shield, including zero, so its meaning and exhaustion are unambiguous.
            scaledText(
                    text,
                    "+" + NUM.format(d.shield),
                    left,
                    cy - 9 * s,
                    .65 * s,
                    37 * s,
                    sizes.shield,
                    0xffffffff);
        }
        if (numbers && options.mana() && d.mana != null) {
            double manaX = options.vitality() ? right - 13 * s : right;
            valueText(
                    text,
                    manaX,
                    cy,
                    s,
                    d.mana,
                    0xffb2cfff,
                    0xffc2bcc5,
                    sizes.mana,
                    sizes.manaMax,
                    false,
                    options.vitality() ? 21 : 43,
                    options.vitality() ? 21 : 39);
            if (options.vitality())
                valueText(
                        text,
                        right + 13 * s,
                        cy,
                        s,
                        d.vitality,
                        0xffd7a09e,
                        0xffc2bcc5,
                        sizes.vitality,
                        sizes.vitalityMax,
                        false,
                        21,
                        21);
            if (options.overflow())
                scaledText(
                        text,
                        "+" + NUM.format(d.overflow),
                        manaX,
                        cy - 9 * s,
                        .6 * s,
                        (options.vitality() ? 21 : 37) * s,
                        sizes.overflow,
                        0xff4cf3ed);
        }
        // Keep the level centred in its compact tab when its font size changes.
        if (options.experience())
            scaledText(
                    text,
                    Integer.toString(d.level),
                    width / 2 - 81,
                    height - 29,
                    .7,
                    18,
                    sizes.level,
                    0xffefdbb4);
    }

    /** The movable path keeps the original glyph metrics; only component origins change. */
    public static void paintText(
            Text text,
            boolean numbers,
            Data d,
            HudOptions options,
            HudTextSettings sizes,
            HudLayout layout) {
        double s = layout.orbScale();
        if (layout.enabled(HudComponent.HEALTH) && options.life() && d.life != null) {
            var r = layout.bounds(HudComponent.HEALTH);
            double x = r.x() + 42 * s, cy = r.y() + layout.defensePadding() + 42 * s;
            defenseText(text, x, cy, s, d.defense, sizes);
            if (numbers) {
                valueText(
                        text,
                        x,
                        cy,
                        s,
                        d.life,
                        0xffffe5dc,
                        0xffb6b3bd,
                        sizes.life,
                        sizes.lifeMax,
                        true,
                        43,
                        39);
                scaledText(
                        text,
                        "+" + NUM.format(d.shield),
                        x,
                        cy - 9 * s,
                        .65 * s,
                        37 * s,
                        sizes.shield,
                        0xffffffff);
            }
        }
        if (numbers && layout.enabled(HudComponent.MANA) && options.mana() && d.mana != null) {
            var r = layout.bounds(HudComponent.MANA);
            double x = r.x() + 42 * s,
                    cy = r.y() + 42 * s,
                    manaX = options.vitality() ? x - 13 * s : x;
            valueText(
                    text,
                    manaX,
                    cy,
                    s,
                    d.mana,
                    0xffb2cfff,
                    0xffc2bcc5,
                    sizes.mana,
                    sizes.manaMax,
                    false,
                    options.vitality() ? 21 : 43,
                    options.vitality() ? 21 : 39);
            if (options.vitality())
                valueText(
                        text,
                        x + 13 * s,
                        cy,
                        s,
                        d.vitality,
                        0xffd7a09e,
                        0xffc2bcc5,
                        sizes.vitality,
                        sizes.vitalityMax,
                        false,
                        21,
                        21);
            if (options.overflow())
                scaledText(
                        text,
                        "+" + NUM.format(d.overflow),
                        manaX,
                        cy - 9 * s,
                        .6 * s,
                        (options.vitality() ? 21 : 37) * s,
                        sizes.overflow,
                        0xff4cf3ed);
        }
        if (layout.enabled(HudComponent.EXPERIENCE)) {
            var r = layout.bounds(HudComponent.EXPERIENCE);
            scaledText(
                    text,
                    Integer.toString(d.level),
                    r.x() + 13,
                    r.y() + 3,
                    .7,
                    18,
                    sizes.level,
                    0xffefdbb4);
        }
    }

    private static void defenseText(
            Text text, double x, double cy, double s, double defense, HudTextSettings sizes) {
        if (!sizes.showDefense && !sizes.showReduction) return;
        String value = sizes.showDefense ? NUM.format(defense) + " DEF" : "";
        String reduction =
                sizes.showReduction
                        ? String.format(Locale.ROOT, "%.1f%%", ResourceMath.reduction(defense))
                        : "";
        if (!sizes.showDefense || !sizes.showReduction || sizes.defense == sizes.reduction) {
            String label =
                    sizes.showDefense
                            ? (sizes.showReduction ? value + " · " + reduction : value)
                            : reduction;
            double size = .7 * s * (sizes.showDefense ? sizes.defense : sizes.reduction);
            size = Math.min(size, 78 * s / Math.max(1, text.width(label)));
            text.draw(
                    label,
                    x,
                    cy - 44.7 * s - (text.centerOffset() + text.height() / 2) * size,
                    size,
                    78 * s,
                    0xffbfd0c5);
            return;
        }
        // Measure with the active game font, so independent sizes still form one centred row.
        double a = .7 * s * sizes.defense,
                b = .7 * s * sizes.reduction,
                separator = .7 * s * Math.min(sizes.defense, sizes.reduction);
        double wa = text.width(value) * a,
                wb = text.width(reduction) * b,
                gap = text.width(" · ") * separator;
        double fit = Math.min(1, 78 * s / Math.max(1, wa + gap + wb));
        wa *= fit;
        wb *= fit;
        gap *= fit;
        a *= fit;
        b *= fit;
        separator *= fit;
        double start = x - (wa + gap + wb) / 2, bottom = cy - 44.7 * s;
        double down = text.centerOffset() + text.height() / 2;
        text.draw(value, start + wa / 2, bottom - down * a, a, wa + .01, 0xffbfd0c5);
        text.draw(
                " · ",
                start + wa + gap / 2,
                bottom - down * separator,
                separator,
                gap + .01,
                0xffbfd0c5);
        text.draw(reduction, start + wa + gap + wb / 2, bottom - down * b, b, wb + .01, 0xffbfd0c5);
    }

    private static void valueText(
            Text text,
            double x,
            double y,
            double s,
            ActionBarParser.Resource value,
            int color,
            int maxColor,
            double currentSize,
            double maxSize,
            boolean life,
            double currentWidth,
            double maxWidth) {
        double currentBase = (life ? .8 : .68) * s, maxBase = (life ? .6 : .5) * s;
        double currentCenter = y + (life ? 7 : 6) * s + 4.5 * currentBase,
                maxCenter = y + (life ? 17 : 15) * s + 4.5 * maxBase;
        String current = value == null ? "--" : NUM.format(value.current()),
                max = value == null ? "--" : (life ? "/ " : "/") + NUM.format(value.max());
        double a =
                Math.min(
                        currentBase * currentSize,
                        currentWidth * s / Math.max(1, text.width(current)));
        double b = Math.min(maxBase * maxSize, maxWidth * s / Math.max(1, text.width(max)));
        double extra =
                Math.max(0, (a + b) * text.height() / 2 + 2 * s - (maxCenter - currentCenter)) / 2;
        text.draw(
                current,
                x,
                currentCenter - extra - text.centerOffset() * a,
                a,
                currentWidth * s,
                color);
        text.draw(max, x, maxCenter + extra - text.centerOffset() * b, b, maxWidth * s, maxColor);
    }

    private static void scaledText(
            Text text,
            String label,
            double x,
            double y,
            double baseSize,
            double maxWidth,
            double multiplier,
            int color) {
        double size = Math.min(baseSize * multiplier, maxWidth / Math.max(1, text.width(label)));
        text.draw(label, x, y + baseSize * 4.5 - size * text.centerOffset(), size, maxWidth, color);
    }
}

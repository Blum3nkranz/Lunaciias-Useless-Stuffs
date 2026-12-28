package dev.sanctuaryorbs.hud.numeric;

import static dev.sanctuaryorbs.hud.numeric.NumericLayout.*;

import dev.sanctuaryorbs.hud.HudPainter.Data;
import dev.sanctuaryorbs.ui.FontSizing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

public final class NumericRenderer {
    private NumericRenderer() {}

    // Runtime settings are replaced atomically on save. Edits use the uncached draft.
    private record Key(NumericConfig config, Data data, int w, int h, Font font, long revision) {}

    private static Key previous;
    private static List<Box> cached;

    public static void invalidate() {
        previous = null;
        cached = null;
    }

    public static List<Box> current(NumericConfig c) {
        return previous != null && previous.config == c ? cached : List.of();
    }

    public static void render(GuiGraphicsExtractor g, NumericConfig c, Data d) {
        draw(g, c, layout(c, d, g.guiWidth(), g.guiHeight()));
    }

    public static List<Box> layout(NumericConfig c, Data d, int w, int h) {
        Font font = Minecraft.getInstance().font;
        Key key = new Key(c, d, w, h, font, FontSizing.revision());
        if (!key.equals(previous)) {
            cached = arrange(c, d, key.w, key.h, font::width);
            previous = key;
        }
        return cached;
    }

    public static void draw(GuiGraphicsExtractor g, NumericConfig c, List<Box> boxes) {
        var font = Minecraft.getInstance().font;
        for (Box b : boxes) {
            var e = b.entry();
            var r = b.reading();
            int color = r.known() ? e.tint(r.band()) : 0xffbac3d1;
            g.pose().pushMatrix();
            g.pose().translate((float) b.x(), (float) b.y());
            g.pose().scale((float) b.scale());
            if (c.opacity > 0)
                g.fill(0, 0, b.width(), b.height(), (c.opacity * 255 / 100 << 24) | 0x0a0e19);
            int x = c.padX + 1, y = c.padY;
            if (c.showIcon(e)) {
                icon(g, e.stat, x, y, color);
                x += 12;
            }
            if (c.labels) {
                g.text(font, e.stat.label, x, y, 0xffe3e7f2, true);
                x += font.width(e.stat.label) + 4;
            }
            int start =
                    x
                            + (b.width()
                                            - x
                                            - c.padX
                                            - 1
                                            - (e.adaptive ? 3 : 0)
                                            - font.width(r.text()))
                                    / 2;
            g.text(font, r.text(), start, y, color, true);
            if (r.band() == 2) g.text(font, "!", b.width() - c.padX - 3, y, color, true);
            if (c.showBar(e) && r.progress() >= 0) {
                int left = Math.max(1, c.padX - 1), top = y + 10;
                g.fill(left, top, b.width() - left, top + 2, 0x50ffffff);
                int px = (int) Math.round((b.width() - 2 * left) * r.progress());
                if (px > 0) g.fill(left, top, left + px, top + 2, color);
            }
            g.pose().popMatrix();
        }
    }

    // Eight rows per glyph, one byte per row. Draw horizontal runs, independent of font packs.
    private static void icon(
            GuiGraphicsExtractor g, NumericConfig.Stat stat, int x, int y, int color) {
        long bits =
                switch (stat) {
                    case HP -> 0x66ffffff7e3c1800L;
                    case DEF -> 0x7ef9f9f9f97e3c18L;
                    case DR -> 0x63a6cc183066c600L;
                    case MANA -> 0x183c66c3663c1800L;
                    case SHIELD -> 0x7e665a425a7e3c18L;
                    case OVERFLOW -> 0x0e1c387e1c387060L;
                    case VITALITY -> 0x181818ffff181818L;
                    case XP -> 0x1818ff7e3c7e6600L;
                };
        for (int row = 0; row < 8; row++, bits <<= 8) {
            int mask = (int) (bits >>> 56);
            for (int col = 0; col < 8; ) {
                if ((mask & (128 >> col)) == 0) {
                    col++;
                    continue;
                }
                int start = col++;
                while (col < 8 && (mask & (128 >> col)) != 0) col++;
                g.fill(x + start, y + row, x + col, y + row + 1, color);
            }
        }
    }
}

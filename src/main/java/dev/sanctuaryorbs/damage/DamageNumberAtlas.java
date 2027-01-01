package dev.sanctuaryorbs.damage;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure UV and glyph-quad layout helper for the shared 10×4 (1280×512, 128px cell) damage number
 * sprite atlases.
 *
 * <pre>
 * Row 0 (Normal): 0 1 2 3 4 5 6 7 8 9
 * Row 1 (Normal): . , - k m b t !
 * Row 2 (Crit):   0 1 2 3 4 5 6 7 8 9
 * Row 3 (Crit):   . , - k m b t !
 * </pre>
 */
public final class DamageNumberAtlas {
    public static final int COLS = 10;
    public static final int ROWS = 4;
    public static final int CELL = 128;
    public static final float ATLAS_WIDTH = COLS * CELL; // 1280f
    public static final float ATLAS_HEIGHT = ROWS * CELL; // 512f

    public record GlyphQuad(
            float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1) {}

    private DamageNumberAtlas() {}

    public static int glyphIndex(char ch) {
        if (ch >= '0' && ch <= '9') return ch - '0';
        return switch (Character.toLowerCase(ch)) {
            case '.' -> 10;
            case ',' -> 11;
            case '-' -> 12;
            case 'k' -> 13;
            case 'm' -> 14;
            case 'b' -> 15;
            case 't' -> 16;
            case '!' -> 17;
            default -> -1;
        };
    }

    public static boolean isSupported(String text) {
        if (text == null || text.isEmpty()) return false;
        for (int i = 0; i < text.length(); i++) {
            if (glyphIndex(text.charAt(i)) < 0) return false;
        }
        return true;
    }

    private static float glyphAdvance(
            char ch, float height, float digitAdvanceRatio, float spacingMultiplier) {
        float base;
        if (ch == '1') {
            base = height * digitAdvanceRatio * 0.82f;
        } else if (ch >= '0' && ch <= '9') {
            base = height * digitAdvanceRatio;
        } else {
            base =
                    switch (Character.toLowerCase(ch)) {
                        case '.', ',' -> height * 0.26f;
                        case '-' -> height * 0.42f;
                        case '!' -> height * 0.34f;
                        case 'm' -> height * digitAdvanceRatio * 1.24f;
                        case 'k', 'b', 't' -> height * digitAdvanceRatio * 0.96f;
                        default -> height * digitAdvanceRatio;
                    };
        }
        return base * spacingMultiplier;
    }

    /**
     * Produces billboard-space glyph quads centered at (0, 0). {@code y0} is top and {@code y1} is
     * bottom (positive down, matching camera right/down basis vectors).
     */
    public static List<GlyphQuad> layout(
            String text,
            float glyphHeight,
            boolean crit,
            boolean showExclamation,
            float digitAdvanceRatio) {
        return layout(text, glyphHeight, crit, showExclamation, digitAdvanceRatio, 1.0f);
    }

    public static List<GlyphQuad> layout(
            String text,
            float glyphHeight,
            boolean crit,
            boolean showExclamation,
            float digitAdvanceRatio,
            float spacingMultiplier) {
        if (text == null || text.isEmpty()) return List.of();
        float spacing = Math.clamp(spacingMultiplier, 0.4f, 2.0f);
        boolean addBang = crit && showExclamation && !text.endsWith("!");
        String render = addBang ? text + "!" : text;
        int len = render.length();

        float totalAdvance = 0f;
        for (int i = 0; i < len; i++) {
            char c = render.charAt(i);
            totalAdvance += glyphAdvance(c, glyphHeight, digitAdvanceRatio, spacing);
        }
        float cursorX = -totalAdvance * 0.5f;
        float topY = -glyphHeight * 0.5f;
        int rowOffset = crit ? 2 : 0;

        var quads = new ArrayList<GlyphQuad>(len);
        for (int i = 0; i < len; i++) {
            char c = render.charAt(i);
            int idx = glyphIndex(c);
            if (idx < 0) continue;

            boolean isBang = (c == '!');
            float cellDrawH = isBang ? glyphHeight * 1.08f : glyphHeight;
            float cellDrawW = cellDrawH; // square 128×128 cell
            float adv = glyphAdvance(c, glyphHeight, digitAdvanceRatio, spacing);
            float centerX = cursorX + adv * 0.5f - (isBang ? glyphHeight * 0.06f : 0f);

            float x0 = centerX - cellDrawW * 0.5f;
            float x1 = centerX + cellDrawW * 0.5f;
            float y0 = isBang ? topY - glyphHeight * 0.04f : topY;
            float y1 = y0 + cellDrawH;

            int col = idx % COLS;
            int row = rowOffset + (idx / COLS);
            float u0 = (col * CELL) / ATLAS_WIDTH;
            float u1 = ((col + 1) * CELL) / ATLAS_WIDTH;
            float v0 = (row * CELL) / ATLAS_HEIGHT;
            float v1 = ((row + 1) * CELL) / ATLAS_HEIGHT;

            quads.add(new GlyphQuad(x0, y0, x1, y1, u0, v0, u1, v1));
            cursorX += adv;
        }
        return quads;
    }
}

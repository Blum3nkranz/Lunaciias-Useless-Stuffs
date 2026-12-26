package dev.sanctuaryorbs.hud;

import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.ClickGuiConfig;

/** Immutable display settings form part of the artwork cache key. */
public record HudOptions(
        boolean life,
        boolean mana,
        boolean overflow,
        boolean vitality,
        boolean experience,
        int experienceColor,
        Palette colors,
        FrameTheme frame,
        Layout layout) {
    public record Layout(double gap, double borderWidth, int borderColor) {
        public static final Layout DEFAULT = new Layout(39, 3, 0);
    }

    public HudOptions(
            boolean life,
            boolean mana,
            boolean overflow,
            boolean vitality,
            boolean experience,
            int experienceColor,
            Palette colors,
            FrameTheme frame) {
        this(
                life,
                mana,
                overflow,
                vitality,
                experience,
                experienceColor,
                colors,
                frame,
                Layout.DEFAULT);
    }

    public HudOptions(
            boolean life,
            boolean mana,
            boolean overflow,
            boolean vitality,
            boolean experience,
            int experienceColor,
            Palette colors) {
        this(
                life,
                mana,
                overflow,
                vitality,
                experience,
                experienceColor,
                colors,
                FrameTheme.DEFAULT);
    }

    public HudOptions(
            boolean life, boolean mana, boolean overflow, boolean vitality, Palette colors) {
        this(life, mana, overflow, vitality, true, 0, colors);
    }

    /** Shared ClickGUI colors are immutable parts of the HUD cache key. */
    public record FrameTheme(int background, int panel, int accent, int text, double opacity) {
        public static final FrameTheme DEFAULT = of(new ClickGuiConfig());

        public static FrameTheme of(ClickGuiConfig c) {
            return new FrameTheme(c.background, c.panel, c.accent, c.text, c.opacity);
        }
    }

    public record Palette(int life, int shield, int mana, int overflow, int vitality) {
        public Palette {
            life |= 0xff000000;
            shield |= 0xff000000;
            mana |= 0xff000000;
            overflow |= 0xff000000;
            vitality |= 0xff000000;
        }

        public int[] atlasColors() {
            return new int[] {life, mana, overflow, shield, vitality};
        }
    }

    public static final Palette DEFAULT_COLORS =
            new Palette(0xffe92743, 0xffebf4fa, 0xff347be7, 0xff20ddd7, 0xff700f24);
    public static final HudOptions DEFAULT = new HudOptions(true, true, true, true, DEFAULT_COLORS);

    public static HudOptions of(OrbConfig c) {
        return new HudOptions(
                c.lifeOrb,
                c.manaOrb,
                c.showOverflow,
                c.showVitality,
                c.experienceBar,
                c.experienceColor,
                new Palette(
                        c.lifeColor, c.shieldColor, c.manaColor, c.overflowColor, c.vitalityColor),
                FrameTheme.of(c.clickGui),
                new Layout(Layout.DEFAULT.gap(), c.orbBorderWidth, c.orbBorderColor));
    }
}

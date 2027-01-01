package dev.sanctuaryorbs.damage;

/** Configuration and pure state checks for Better Damage Number. */
public final class DamageNumberConfig {
    public static final int MIN_DECIMALS = 0;
    public static final int MAX_DECIMALS = 2;
    public static final double MIN_TIMEOUT_SECONDS = 0.5;
    public static final double MAX_TIMEOUT_SECONDS = 5.0;
    public static final double MIN_SCALE = 0.25;
    public static final double MAX_SCALE = 3.0;
    public static final double MIN_OPACITY = 0.10;
    public static final double MAX_OPACITY = 1.0;
    public static final double MIN_Y_OFFSET = -1.5;
    public static final double MAX_Y_OFFSET = 2.5;
    public static final double MIN_SIDE_OFFSET = -2.0;
    public static final double MAX_SIDE_OFFSET = 2.0;
    public static final double MIN_BG_OPACITY = 0.0;
    public static final double MAX_BG_OPACITY = 1.0;
    public static final double MIN_LETTER_SPACING = 0.50;
    public static final double MAX_LETTER_SPACING = 1.60;
    public static final double MIN_BOUNCE_STRENGTH = 0.25;
    public static final double MAX_BOUNCE_STRENGTH = 2.0;

    public enum TextureStyle {
        ARCADE("damagenumber.style.1", "textures/hud/damage_numbers_arcade.png", 0.58f),
        DIABLO4("damagenumber.style.2", "textures/hud/damage_numbers_diablo4.png", 0.52f),
        GENSHIN("damagenumber.style.3", "textures/hud/damage_numbers_genshin.png", 0.56f),
        CONDENSED("damagenumber.style.4", "textures/hud/damage_numbers_condensed.png", 0.48f),
        PIXEL("damagenumber.style.5", "textures/hud/damage_numbers_pixel.png", 0.56f),
        MINIMAL("damagenumber.style.6", "textures/hud/damage_numbers_minimal.png", 0.52f);

        private final String langKey;
        private final String texturePath;
        private final float digitAdvanceRatio;

        TextureStyle(String langKey, String texturePath, float digitAdvanceRatio) {
            this.langKey = langKey;
            this.texturePath = texturePath;
            this.digitAdvanceRatio = digitAdvanceRatio;
        }

        public String langKey() {
            return langKey;
        }

        public String texturePath() {
            return texturePath;
        }

        public float digitAdvanceRatio() {
            return digitAdvanceRatio;
        }

        public TextureStyle next() {
            TextureStyle[] values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }

    public boolean enabled = false;
    public boolean compactNumbers = true;
    public int decimalPlaces = 1;
    public boolean mergeDamage = false;
    public double mergeTimeoutSeconds = 2.0;
    public boolean useTexture = false;
    public TextureStyle textureStyle = TextureStyle.ARCADE;
    public double letterSpacing = 1.0;
    public double scale = 1.0;
    public double opacity = 1.0;
    public boolean seeThrough = true;
    public boolean punchAnimation = true;
    public double bounceStrength = 1.0;
    public double yOffset = 0.35;
    public double sideOffset = 0.45;
    public boolean hideNametagBackground = false;
    public double nametagBackgroundOpacity = 0.25;

    public DamageNumberConfig() {
        normalize();
    }

    public void normalize() {
        decimalPlaces = Math.clamp(decimalPlaces, MIN_DECIMALS, MAX_DECIMALS);
        mergeTimeoutSeconds =
                Double.isFinite(mergeTimeoutSeconds)
                        ? Math.clamp(mergeTimeoutSeconds, MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS)
                        : 2.0;
        if (textureStyle == null) textureStyle = TextureStyle.ARCADE;
        letterSpacing =
                Double.isFinite(letterSpacing)
                        ? Math.clamp(letterSpacing, MIN_LETTER_SPACING, MAX_LETTER_SPACING)
                        : 1.0;
        scale =
                Double.isFinite(scale)
                        ? Math.clamp(scale, MIN_SCALE, MAX_SCALE)
                        : 1.0;
        opacity =
                Double.isFinite(opacity)
                        ? Math.clamp(opacity, MIN_OPACITY, MAX_OPACITY)
                        : 1.0;
        bounceStrength =
                Double.isFinite(bounceStrength)
                        ? Math.clamp(bounceStrength, MIN_BOUNCE_STRENGTH, MAX_BOUNCE_STRENGTH)
                        : 1.0;
        yOffset =
                Double.isFinite(yOffset)
                        ? Math.clamp(yOffset, MIN_Y_OFFSET, MAX_Y_OFFSET)
                        : 0.35;
        sideOffset =
                Double.isFinite(sideOffset)
                        ? Math.clamp(sideOffset, MIN_SIDE_OFFSET, MAX_SIDE_OFFSET)
                        : 0.45;
        nametagBackgroundOpacity =
                Double.isFinite(nametagBackgroundOpacity)
                        ? Math.clamp(nametagBackgroundOpacity, MIN_BG_OPACITY, MAX_BG_OPACITY)
                        : 0.25;
    }

    public boolean isCompactActive() {
        return enabled && compactNumbers;
    }

    public boolean isMergeActive() {
        return enabled && mergeDamage;
    }

    /** Texture sprite mode strictly requires Feature 2 (mergeDamage). */
    public boolean isTextureActive() {
        return enabled && mergeDamage && useTexture;
    }

    public long mergeTimeoutMs() {
        double secs =
                Double.isFinite(mergeTimeoutSeconds)
                        ? Math.clamp(mergeTimeoutSeconds, MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS)
                        : 2.0;
        return Math.round(secs * 1000.0);
    }

    public int resolvedNametagBackgroundArgb() {
        if (hideNametagBackground) return 0;
        double op =
                Double.isFinite(nametagBackgroundOpacity)
                        ? Math.clamp(nametagBackgroundOpacity, MIN_BG_OPACITY, MAX_BG_OPACITY)
                        : 0.25;
        int alpha = Math.clamp((int) Math.round(op * 255.0), 0, 255);
        return alpha == 0 ? 0 : (alpha << 24);
    }
}

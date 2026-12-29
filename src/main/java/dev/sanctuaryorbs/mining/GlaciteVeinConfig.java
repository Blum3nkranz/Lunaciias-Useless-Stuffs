package dev.sanctuaryorbs.mining;

/** Configuration for Glacite Tunnels / Mineshaft Umber & Tungsten priority highlighting. */
public final class GlaciteVeinConfig {
    public enum RenderStyle {
        FILL_AND_OUTLINE("glacitevein.style.both"),
        FILL_ONLY("glacitevein.style.fill"),
        OUTLINE_ONLY("glacitevein.style.outline");

        private final String key;

        RenderStyle(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        public RenderStyle next() {
            var values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }

    public enum LightTerracottaMode {
        HIDDEN("glacitevein.light_mode.hidden"),
        DIM("glacitevein.light_mode.dim"),
        HIGHLIGHT("glacitevein.light_mode.highlight");

        private final String key;

        LightTerracottaMode(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        public LightTerracottaMode next() {
            var values = values();
            return values[(ordinal() + 1) % values.length];
        }
    }

    public boolean enabled = false;
    public boolean glaciteOnly = true;
    public int radius = 16;
    public boolean exposedFacesOnly = true;
    public boolean depthCheck = true;
    public RenderStyle style = RenderStyle.FILL_AND_OUTLINE;
    public double fillAlpha = 0.35;
    public boolean msbDynamic = true;

    // Umber vein rules
    public boolean umberEnabled = true;
    public LightTerracottaMode lightOutsideMsb = LightTerracottaMode.HIDDEN;
    public LightTerracottaMode lightDuringMsb = LightTerracottaMode.HIDDEN;
    public int redSandstoneColor = 0xff22e568;
    public int brownTerracottaColor = 0xffffd43b;
    public int lightTerracottaColor = 0xffff4242;

    // Tungsten vein rules
    public boolean tungstenEnabled = true;
    public boolean tungstenCobbleInShaftMsb = true;
    public int clayColor = 0xff22e568;
    public int cobblestoneColor = 0xffffd43b;

    public void normalize() {
        radius = Math.clamp(radius, 6, 32);
        fillAlpha = Double.isFinite(fillAlpha) ? Math.clamp(fillAlpha, 0.05, 0.85) : 0.35;
        if (style == null) style = RenderStyle.FILL_AND_OUTLINE;
        if (lightOutsideMsb == null) lightOutsideMsb = LightTerracottaMode.HIDDEN;
        if (lightDuringMsb == null) lightDuringMsb = LightTerracottaMode.HIDDEN;
    }
}

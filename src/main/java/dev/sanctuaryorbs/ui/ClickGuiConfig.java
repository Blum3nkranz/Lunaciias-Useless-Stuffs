package dev.sanctuaryorbs.ui;

public final class ClickGuiConfig {
    public enum Style {
        SIDEBAR,
        @com.google.gson.annotations.SerializedName(
                value = "DROPDOWN",
                alternate = {"NOAMM"})
        DROPDOWN;

        public String key() {
            return "clickgui.style." + name().toLowerCase(java.util.Locale.ROOT);
        }

        public Style next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public Style style = Style.SIDEBAR;
    public int accent = 0xffc4b5fd, background = 0xff15171d, panel = 0xff20232b, text = 0xffeeedf4;
    public double opacity = .95, rounding = 5;

    public void normalize() {
        if (style == null) style = Style.SIDEBAR;
        opacity = Double.isFinite(opacity) ? Math.clamp(opacity, .35, 1) : .95;
        rounding = Double.isFinite(rounding) ? Math.clamp(rounding, 0, 10) : 5;
    }
}

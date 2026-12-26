package dev.sanctuaryorbs.hud;

import java.util.EnumMap;
import java.util.Map;

/**
 * Missing placements use automatic layout. Saved positions are fractions of available GUI space.
 */
public final class HudPlacementConfig {
    public static final class Placement {
        public double x, y;

        public Placement() {}

        public Placement(double x, double y) {
            this.x = x;
            this.y = y;
        }
    }

    public Map<HudComponent, Placement> positions = new EnumMap<>(HudComponent.class);

    public void normalize() {
        if (positions == null) positions = new EnumMap<>(HudComponent.class);
        positions
                .entrySet()
                .removeIf(e ->
                        e.getKey() == null
                                || e.getValue() == null
                                || !Double.isFinite(e.getValue().x)
                                || !Double.isFinite(e.getValue().y));
        for (var p : positions.values()) {
            p.x = Math.clamp(p.x, 0, 1);
            p.y = Math.clamp(p.y, 0, 1);
        }
    }

    public boolean automatic(HudComponent component) {
        return !positions.containsKey(component);
    }

    public void place(HudComponent component, HudLayout.Rect rect, int width, int height) {
        positions.put(
                component,
                new Placement(
                        fraction(rect.x(), width - rect.width()),
                        fraction(rect.y(), height - rect.height())));
    }

    private static double fraction(double value, double available) {
        return available <= 0 ? 0 : Math.clamp(value / available, 0, 1);
    }

    HudLayout.Rect resolve(HudComponent component, HudLayout.Rect fallback, int width, int height) {
        var p = positions.get(component);
        return p == null
                ? fallback
                : new HudLayout.Rect(
                        p.x * Math.max(0, width - fallback.width()),
                        p.y * Math.max(0, height - fallback.height()),
                        fallback.width(),
                        fallback.height());
    }

    public void reset(HudComponent component) {
        positions.remove(component);
    }

    public void resetAll() {
        positions.clear();
    }
}

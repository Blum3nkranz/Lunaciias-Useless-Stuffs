package dev.sanctuaryorbs.hud;

import java.util.*;

/** Pure selection and group motion, shared by mouse dragging and keyboard nudging. */
public final class HudSelection {
    private final EnumSet<HudComponent> selected = EnumSet.noneOf(HudComponent.class);

    public Set<HudComponent> selected() {
        return Collections.unmodifiableSet(selected);
    }

    public void clear() {
        selected.clear();
    }

    public void click(HudComponent component, boolean control) {
        if (component == null) {
            if (!control) clear();
            return;
        }
        if (control) {
            if (!selected.remove(component)) selected.add(component);
        } else if (!selected.contains(component)) {
            selected.clear();
            selected.add(component);
        }
    }

    public void marquee(
            HudLayout layout, HudLayout.Rect rect, boolean append, Set<HudComponent> original) {
        selected.clear();
        if (append) selected.addAll(original);
        for (var c : HudComponent.values())
            if (layout.enabled(c) && layout.hitBounds(c).intersects(rect)) selected.add(c);
    }

    public void move(
            HudPlacementConfig config,
            HudLayout start,
            double dx,
            double dy,
            int width,
            int height) {
        HudLayout.Rect union = null;
        for (var c : selected) {
            var r = start.hitBounds(c);
            union = union == null ? r : union.union(r);
        }
        if (union == null) return;
        dx = Math.clamp(dx, -union.x(), Math.max(-union.x(), width - union.right()));
        dy = Math.clamp(dy, -union.y(), Math.max(-union.y(), height - union.bottom()));
        for (var c : selected) config.place(c, start.bounds(c).move(dx, dy), width, height);
    }
}

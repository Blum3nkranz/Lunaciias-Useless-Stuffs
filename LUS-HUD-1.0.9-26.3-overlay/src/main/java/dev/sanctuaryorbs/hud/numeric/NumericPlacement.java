package dev.sanctuaryorbs.hud.numeric;

import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.*;
import dev.sanctuaryorbs.hud.HudPlacementConfig.Placement;

import java.util.*;

/** One editor-local snapshot keeps the original numeric.1 coordinates authoritative on disk. */
public final class NumericPlacement {
    private NumericPlacement() {}

    public static HudComponent component(NumericConfig.Stat s) {
        return HudComponent.valueOf("NUMERIC_" + s.name());
    }

    public static HudPlacementConfig begin(OrbConfig config) {
        var n = config.numericHud;
        if (!n.enabled) return config.hudPositions;
        var local = new HudPlacementConfig();
        local.positions.putAll(HudUndoStack.snapshot(config.hudPositions));
        local.positions.put(HudComponent.NUMERIC, new Placement(n.x, n.y));
        for (var e : n.entries) local.positions.put(component(e.stat), new Placement(e.x, e.y));
        return local;
    }

    public static void apply(OrbConfig config, HudPlacementConfig local) {
        if (local == config.hudPositions) return;
        var n = config.numericHud;
        var map = local.positions;
        config.hudPositions.positions.clear();
        map.forEach(
                (id, p) -> {
                    if (!id.numeric()) config.hudPositions.positions.put(id, p);
                });
        var group = map.get(HudComponent.NUMERIC);
        n.x = group == null ? .5 : group.x;
        n.y = group == null ? .78 : group.y;
        for (var e : n.entries) {
            var p = map.get(component(e.stat));
            if (p == null) e.resetPosition();
            else {
                e.x = p.x;
                e.y = p.y;
            }
        }
    }

    public static Map<HudComponent, HudLayout.Rect> bounds(
            NumericConfig c, List<NumericLayout.Box> boxes) {
        var result = new EnumMap<HudComponent, HudLayout.Rect>(HudComponent.class);
        if (c.enabled)
            for (var b : boxes) {
                var rect =
                        new HudLayout.Rect(
                                b.x(), b.y(), b.width() * b.scale(), b.height() * b.scale());
                var id =
                        c.layout == NumericConfig.Layout.FREE
                                ? component(b.entry().stat)
                                : HudComponent.NUMERIC;
                result.merge(id, rect, HudLayout.Rect::union);
            }
        return result;
    }
}

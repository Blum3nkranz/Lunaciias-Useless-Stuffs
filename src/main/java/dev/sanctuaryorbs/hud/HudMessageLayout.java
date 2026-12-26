package dev.sanctuaryorbs.hud;

import dev.sanctuaryorbs.core.OrbConfig;

/** Placement for vanilla hotbar labels; content, timing and fading remain vanilla. */
public final class HudMessageLayout {
    private static final HudComponent[] CONTENT = {
        HudComponent.HEALTH,
        HudComponent.MANA,
        HudComponent.EXPERIENCE,
        HudComponent.INVENTORY,
        HudComponent.EQUIPMENT,
        HudComponent.HOTBAR
    };
    private static final int GAP = 6, LINE_GAP = 4, EDGE = 2;

    public record Line(int x, int y, int width, int height, boolean visible) {}

    public record Positions(int itemY, int actionY) {}

    private HudMessageLayout() {}

    public static Positions resolve(
            OrbConfig config, int width, int height, Line item, Line action) {
        return resolve(config, HudLayout.resolve(config, width, height), item, action);
    }

    public static Positions resolve(OrbConfig config, HudLayout layout, Line item, Line action) {
        if (!config.enabled) return new Positions(item.y, action.y);
        int itemY = aboveContent(config, layout, item),
                actionY = aboveContent(config, layout, action);
        if (item.visible
                && action.visible
                && overlaps(item.x, item.width, action.x, action.width)) {
            actionY = Math.min(actionY, itemY - action.height - LINE_GAP);
            // At the top edge there may be no room above the moved HUD, but keep both labels
            // readable.
            if (actionY < EDGE) {
                actionY = EDGE;
                itemY = Math.max(itemY, actionY + action.height + LINE_GAP);
            }
        }
        return new Positions(itemY, actionY);
    }

    private static int aboveContent(OrbConfig config, HudLayout layout, Line line) {
        if (!line.visible) return line.y;
        int y = line.y;
        for (var component : CONTENT) {
            if (!layout.enabled(component)) continue;
            if ((component == HudComponent.INVENTORY || component == HudComponent.EQUIPMENT)
                    && config.inventoryHud.inventoryOverallOpacity <= 0) continue;
            var rect = layout.bounds(component);
            if (overlaps(line.x, line.width, rect.x(), rect.width()))
                y = Math.min(y, (int) Math.floor(rect.y() - line.height - GAP));
        }
        return Math.max(EDGE, y);
    }

    private static boolean overlaps(double x, double width, double otherX, double otherWidth) {
        return x - 2 < otherX + otherWidth && x + width + 2 > otherX;
    }
}

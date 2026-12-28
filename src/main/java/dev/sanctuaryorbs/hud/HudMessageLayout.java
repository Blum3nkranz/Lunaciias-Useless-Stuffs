package dev.sanctuaryorbs.hud;

import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.numeric.NumericLayout.Box;
import dev.sanctuaryorbs.hud.numeric.NumericRenderer;

import java.util.List;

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
        if (config.numericHud.enabled)
            return clearNumbers(
                    item, action, itemY, actionY, NumericRenderer.current(config.numericHud));
        return new Positions(itemY, actionY);
    }

    // Move the two labels together. A free-floating stat far above the hotbar must not pull
    // the action bar to the top merely because their horizontal spans intersect.
    static Positions clearNumbers(Line item, Line action, int itemY, int actionY, List<Box> boxes) {
        int shift = 0;
        for (int i = 0; i < boxes.size() * 2; i++) {
            int next = shift;
            for (var b : boxes) {
                next = Math.max(next, shift + clearance(item, itemY - shift, b));
                next = Math.max(next, shift + clearance(action, actionY - shift, b));
            }
            if (next == shift) break;
            shift = next;
        }
        if (item.visible) shift = Math.min(shift, Math.max(0, itemY - EDGE));
        if (action.visible) shift = Math.min(shift, Math.max(0, actionY - EDGE));
        return new Positions(
                item.visible ? itemY - shift : itemY, action.visible ? actionY - shift : actionY);
    }

    private static int clearance(Line line, int y, Box box) {
        if (!line.visible
                || !overlaps(line.x, line.width, box.x(), box.width() * box.scale())
                || y >= box.y() + box.height() * box.scale() + GAP) return 0;
        return Math.max(0, (int) Math.ceil(y + line.height + GAP - box.y()));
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

package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;

class HudMessageLayoutTest {
    private HudMessageLayout.Line line(int y, int height, boolean visible) {
        return new HudMessageLayout.Line(377, y, 100, height, visible);
    }

    private HudMessageLayout.Positions positions(OrbConfig c) {
        return HudMessageLayout.resolve(c, 854, 480, line(421, 9, true), line(408, 9, true));
    }

    @Test
    void originalPositionsRemainWithDefaultHudOrDisabledModule() {
        var c = new OrbConfig();
        assertEquals(new HudMessageLayout.Positions(421, 408), positions(c));
        c.enabled = false;
        c.inventoryHud.enabled = true;
        assertEquals(new HudMessageLayout.Positions(421, 408), positions(c));
    }

    @Test
    void bothLabelsStayAboveEveryAutomaticRowCombinationAndSize() {
        for (boolean inventory : new boolean[] {false, true})
            for (boolean equipment : new boolean[] {false, true})
                for (boolean xp : new boolean[] {false, true})
                    for (double scale : new double[] {.5, 1, 2}) {
                        var c = new OrbConfig();
                        c.inventoryHud.enabled = inventory;
                        c.inventoryHud.equipment = equipment;
                        c.experienceBar = xp;
                        c.inventoryHud.inventoryScale = c.inventoryHud.hotbarScale = scale;
                        c.inventoryHud.replaceHotbar = true;
                        var layout = HudLayout.resolve(c, 854, 480);
                        var pos = positions(c);
                        for (var component :
                                new HudComponent[] {
                                    HudComponent.INVENTORY,
                                    HudComponent.EQUIPMENT,
                                    HudComponent.EXPERIENCE,
                                    HudComponent.HOTBAR
                                })
                            if (layout.enabled(component))
                                assertTrue(
                                        pos.itemY() + 9 + 6 <= layout.bounds(component).y(),
                                        "above " + component);
                        assertTrue(pos.actionY() + 9 + 4 <= pos.itemY());
                        assertTrue(pos.itemY() <= 421 && pos.actionY() <= 408);
                    }
    }

    @Test
    void offCenterComponentsAndNotificationsDoNotRaiseCenteredLabels() {
        var c = new OrbConfig();
        c.inventoryHud.enabled = true;
        c.experienceBar = false;
        c.hudPositions.place(HudComponent.INVENTORY, new HudLayout.Rect(10, 20, 182, 62), 854, 480);
        c.hudPositions.place(
                HudComponent.NOTIFICATIONS, new HudLayout.Rect(320, 5, 220, 90), 854, 480);
        assertEquals(new HudMessageLayout.Positions(421, 408), positions(c));
        c.hudPositions.place(
                HudComponent.INVENTORY, new HudLayout.Rect(336, 200, 182, 62), 854, 480);
        assertEquals(new HudMessageLayout.Positions(185, 172), positions(c));
    }

    @Test
    void zeroOpacityInventoryIsNotAnObstacleAndResetRestoresStack() {
        var c = new OrbConfig();
        c.experienceBar = false;
        c.inventoryHud.enabled = true;
        c.inventoryHud.inventoryOverallOpacity = 0;
        assertEquals(new HudMessageLayout.Positions(421, 408), positions(c));
        c.inventoryHud.inventoryOverallOpacity = 1;
        assertTrue(positions(c).itemY() < 421);
        c.inventoryHud.enabled = false;
        assertEquals(new HudMessageLayout.Positions(421, 408), positions(c));
    }

    @Test
    void largeFontsAndTopEdgePreserveReadableLineOrder() {
        var c = new OrbConfig();
        c.inventoryHud.enabled = true;
        var large = HudMessageLayout.resolve(c, 854, 480, line(421, 18, true), line(408, 18, true));
        assertTrue(large.actionY() + 22 <= large.itemY());
        c.hudPositions.place(HudComponent.INVENTORY, new HudLayout.Rect(336, 0, 182, 62), 854, 480);
        var edge = HudMessageLayout.resolve(c, 854, 480, line(421, 18, true), line(408, 18, true));
        assertEquals(2, edge.actionY());
        assertEquals(24, edge.itemY());
        var hidden =
                HudMessageLayout.resolve(c, 854, 480, line(421, 18, false), line(408, 18, false));
        assertEquals(new HudMessageLayout.Positions(421, 408), hidden);
    }
}

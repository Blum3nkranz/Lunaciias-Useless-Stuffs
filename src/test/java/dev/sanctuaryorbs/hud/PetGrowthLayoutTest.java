package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;

class PetGrowthLayoutTest {
    @Test
    void petMovesToNinthSlotAndEquipmentToFifthThroughEighthOnlyWhenEnabled() {
        var c = new InventoryHudConfig();
        assertEquals(4, InventoryHudRenderer.petColumn(c));
        for (int n = 0; n < 4; n++) assertEquals(n, InventoryHudRenderer.equipmentIndex(n + 5, c));
        c.petProgress = true;
        assertEquals(8, InventoryHudRenderer.petColumn(c));
        for (int n = 0; n < 4; n++) assertEquals(n, InventoryHudRenderer.equipmentIndex(n + 4, c));
    }

    @Test
    void attachedFrameSpansGearInventoryAndNativeOrReplacementHotbar() {
        var c = new OrbConfig();
        c.inventoryHud.petProgress = c.inventoryHud.enabled = c.inventoryHud.equipment = true;
        for (boolean hot : new boolean[] {false, true})
            for (double scale : new double[] {.5, 1, 2}) {
                c.inventoryHud.replaceHotbar = hot;
                c.inventoryHud.inventoryScale = scale;
                c.inventoryHud.hotbarScale = scale;
                var l = HudLayout.resolve(c, 854, 480);
                var r = l.petProgressBounds();
                assertEquals(l.bounds(HudComponent.INVENTORY).right(), r.x());
                assertEquals(l.bounds(HudComponent.EQUIPMENT).y(), r.y());
                assertEquals(480, r.bottom());
                assertEquals(12 * scale, r.width());
            }
    }

    @Test
    void independentMovementAndCacheRemainStable() {
        var c = new OrbConfig();
        c.inventoryHud.petProgress = c.inventoryHud.enabled = c.inventoryHud.equipment = true;
        var before = HudLayout.resolve(c, 854, 480);
        c.hudPositions.place(
                HudComponent.INVENTORY,
                before.bounds(HudComponent.INVENTORY).move(35, -45),
                854,
                480);
        var after = HudLayout.resolve(c, 854, 480);
        assertEquals(after.bounds(HudComponent.INVENTORY).right(), after.petProgressBounds().x());
        assertEquals(before.bounds(HudComponent.EQUIPMENT), after.bounds(HudComponent.EQUIPMENT));
        assertEquals(before.bounds(HudComponent.HOTBAR), after.bounds(HudComponent.HOTBAR));
        assertSame(after, HudLayout.resolve(c, 854, 480));
        c.inventoryHud.petLevel = false;
        assertSame(after, HudLayout.resolve(c, 854, 480));
        c.inventoryHud.petProgress = false;
        assertNull(HudLayout.resolve(c, 854, 480).petProgressBounds());
    }

    @Test
    void frameFollowsAvailableRowAndDoesNotEnableHiddenFeatures() {
        var c = new OrbConfig();
        c.inventoryHud.petProgress = true;
        assertNull(HudLayout.resolve(c, 640, 360).petProgressBounds());
        c.inventoryHud.equipment = true;
        var l = HudLayout.resolve(c, 640, 360);
        assertEquals(l.bounds(HudComponent.EQUIPMENT).right(), l.petProgressBounds().x());
        assertFalse(l.enabled(HudComponent.INVENTORY));
        assertFalse(l.enabled(HudComponent.HOTBAR));
        c.inventoryHud.equipment = false;
        c.inventoryHud.enabled = true;
        l = HudLayout.resolve(c, 640, 360);
        assertEquals(l.bounds(HudComponent.INVENTORY).y(), l.petProgressBounds().y());
        c.enabled = false;
        assertNull(HudLayout.resolve(c, 640, 360).petProgressBounds());
    }

    @Test
    void narrowScreensAndRightEdgeKeepFrameVisible() {
        var c = new OrbConfig();
        c.inventoryHud.petProgress = c.inventoryHud.enabled = c.inventoryHud.equipment = true;
        c.inventoryHud.inventoryScale = 2;
        for (int width : new int[] {100, 320, 854})
            for (int height : new int[] {80, 240, 480}) {
                var l = HudLayout.resolve(c, width, height);
                c.hudPositions.place(
                        HudComponent.INVENTORY,
                        l.bounds(HudComponent.INVENTORY).move(9999, 9999),
                        width,
                        height);
                l = HudLayout.resolve(c, width, height);
                var frame = l.petProgressBounds();
                assertTrue(frame.right() <= width + 1e-9);
                assertTrue(frame.y() >= 0);
                assertTrue(frame.bottom() <= height + 1e-9);
            }
    }

    @Test
    void groupDragReservesAttachedWidthWithoutBreakingRelativeRowPositions() {
        var c = new OrbConfig();
        c.inventoryHud.petProgress = c.inventoryHud.enabled = c.inventoryHud.equipment = true;
        var start = HudLayout.resolve(c, 854, 480);
        var selection = new HudSelection();
        selection.click(HudComponent.INVENTORY, false);
        selection.click(HudComponent.EQUIPMENT, true);
        selection.move(c.hudPositions, start, 10_000, -15, 854, 480);
        var moved = HudLayout.resolve(c, 854, 480);
        assertEquals(
                moved.bounds(HudComponent.INVENTORY).x(),
                moved.bounds(HudComponent.EQUIPMENT).x(),
                1e-9);
        assertEquals(854, moved.petProgressBounds().right(), 1e-9);
        assertEquals(
                start.bounds(HudComponent.EQUIPMENT).y() - start.bounds(HudComponent.INVENTORY).y(),
                moved.bounds(HudComponent.EQUIPMENT).y() - moved.bounds(HudComponent.INVENTORY).y(),
                1e-9);
    }

    @Test
    void maximumLevelReleasesTheCompleteAttachedFrameAndItsReservedWidth() {
        var c = new OrbConfig();
        c.inventoryHud.petProgress = c.inventoryHud.enabled = c.inventoryHud.equipment = true;
        var shown = HudLayout.resolve(c, 854, 480, false, false);
        c.hudPositions.place(
                HudComponent.INVENTORY,
                shown.bounds(HudComponent.INVENTORY).move(10_000, 0),
                854,
                480);
        shown = HudLayout.resolve(c, 854, 480, false, false);
        var hidden = HudLayout.resolve(c, 854, 480, false, true);
        assertNull(hidden.petProgressBounds());
        assertEquals(
                hidden.bounds(HudComponent.INVENTORY), hidden.hitBounds(HudComponent.INVENTORY));
        assertEquals(854, hidden.bounds(HudComponent.INVENTORY).right());
        assertEquals(842, shown.bounds(HudComponent.INVENTORY).right());
        assertEquals(8, InventoryHudRenderer.petColumn(c.inventoryHud));
        for (int i = 0; i < 4; i++)
            assertEquals(i, InventoryHudRenderer.equipmentIndex(i + 4, c.inventoryHud));
        assertSame(hidden, HudLayout.resolve(c, 854, 480, false, true));
        assertEquals(
                shown.petProgressBounds(),
                HudLayout.resolve(c, 854, 480, false, false).petProgressBounds());
    }

    @Test
    void nativeInventoryOnlyHidesItemRowsAndRestoresTheirExactSavedLayout() {
        var c = new OrbConfig();
        c.inventoryHud.petProgress =
                c.inventoryHud.enabled =
                        c.inventoryHud.equipment = c.inventoryHud.replaceHotbar = true;
        c.inventoryHud.inventoryScale = 2;
        var before = HudLayout.resolve(c, 180, 240, false, false);
        c.hudPositions.place(
                HudComponent.INVENTORY,
                before.bounds(HudComponent.INVENTORY).move(3, -4),
                180,
                240);
        before = HudLayout.resolve(c, 180, 240, false, false);
        var anchors = new com.google.gson.Gson().toJson(c.hudPositions);
        var hidden = HudLayout.resolve(c, 180, 240, true, false);
        assertFalse(hidden.enabled(HudComponent.INVENTORY));
        assertFalse(hidden.enabled(HudComponent.EQUIPMENT));
        assertNull(hidden.petProgressBounds());
        for (var component :
                new HudComponent[] {HudComponent.HEALTH, HudComponent.MANA, HudComponent.HOTBAR}) {
            assertEquals(before.enabled(component), hidden.enabled(component));
            assertEquals(before.bounds(component), hidden.bounds(component), component.toString());
        }
        assertEquals(
                hidden.bounds(HudComponent.HOTBAR).y() - 13,
                hidden.bounds(HudComponent.EXPERIENCE).y(),
                1e-9);
        var selection = new HudSelection();
        selection.marquee(hidden, new HudLayout.Rect(0, 0, 180, 240), false, java.util.Set.of());
        assertFalse(selection.selected().contains(HudComponent.INVENTORY));
        assertFalse(selection.selected().contains(HudComponent.EQUIPMENT));
        assertTrue(
                c.inventoryHud.enabled && c.inventoryHud.equipment && c.inventoryHud.petProgress);
        assertEquals(anchors, new com.google.gson.Gson().toJson(c.hudPositions));
        var after = HudLayout.resolve(c, 180, 240, false, false);
        for (var component : HudComponent.values())
            assertEquals(before.bounds(component), after.bounds(component));
        assertEquals(before.petProgressBounds(), after.petProgressBounds());
    }

    @Test
    void openingInventoryTemporarilyOverridesManualXpWithoutChangingItsAnchor() {
        var c = new OrbConfig();
        c.inventoryHud.enabled = true;
        var shown = HudLayout.resolve(c, 854, 480);
        c.hudPositions.place(
                HudComponent.EXPERIENCE,
                shown.bounds(HudComponent.EXPERIENCE).move(45, -80),
                854,
                480);
        shown = HudLayout.resolve(c, 854, 480);
        var hidden = HudLayout.resolve(c, 854, 480, true, false);
        assertEquals(445, hidden.bounds(HudComponent.EXPERIENCE).y());
        assertEquals(
                shown.bounds(HudComponent.EXPERIENCE),
                HudLayout.resolve(c, 854, 480).bounds(HudComponent.EXPERIENCE));
    }
}

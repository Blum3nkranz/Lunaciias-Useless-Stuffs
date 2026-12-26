package dev.sanctuaryorbs.hud;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;

class HudPlacementTest {
    @TempDir Path temp;

    @Test
    void oldConfigurationUsesAutomaticLayoutAndIgnoresFormerGap() throws Exception {
        var file = temp.resolve("config.json");
        Files.writeString(file, "{\"orbGap\":80}");
        var c = OrbConfig.load(file);
        for (var component : HudComponent.values()) assertTrue(c.hudPositions.automatic(component));
        assertEquals(
                HudLayout.resolve(new OrbConfig(), 640, 360).bounds(HudComponent.HEALTH),
                HudLayout.resolve(c, 640, 360).bounds(HudComponent.HEALTH));
    }

    @Test
    void sevenComponentsHaveIndependentPersistentPlacements() throws Exception {
        var c = new OrbConfig();
        var layout = HudLayout.resolve(c, 854, 480);
        for (var component : HudComponent.values()) {
            var r = layout.bounds(component);
            c.hudPositions.place(
                    component,
                    new HudLayout.Rect(
                            20 + component.ordinal() * 15,
                            40 + component.ordinal() * 8,
                            r.width(),
                            r.height()),
                    854,
                    480);
        }
        var file = temp.resolve("config.json");
        c.save(file);
        var restored = OrbConfig.load(file);
        var after = HudLayout.resolve(restored, 854, 480);
        for (var component : HudComponent.values()) {
            assertFalse(restored.hudPositions.automatic(component));
            assertEquals(20 + component.ordinal() * 15, after.bounds(component).x(), 1e-9);
            assertEquals(40 + component.ordinal() * 8, after.bounds(component).y(), 1e-9);
        }
    }

    @Test
    void automaticRowsStackInventoryThenEquipmentThenExperience() {
        var c = new OrbConfig();
        c.inventoryHud.enabled = true;
        c.inventoryHud.equipment = true;
        c.inventoryHud.replaceHotbar = true;
        var l = HudLayout.resolve(c, 854, 480);
        assertEquals(480, l.bounds(HudComponent.HOTBAR).bottom());
        assertEquals(
                l.bounds(HudComponent.HOTBAR).y() - 2, l.bounds(HudComponent.INVENTORY).bottom());
        assertEquals(
                l.bounds(HudComponent.INVENTORY).y() - 2,
                l.bounds(HudComponent.EQUIPMENT).bottom());
        assertEquals(
                l.bounds(HudComponent.EQUIPMENT).y() - 2,
                l.bounds(HudComponent.EXPERIENCE).bottom());
        c.inventoryHud.equipment = false;
        var hidden = HudLayout.resolve(c, 854, 480);
        assertEquals(
                hidden.bounds(HudComponent.INVENTORY).y() - 2,
                hidden.bounds(HudComponent.EXPERIENCE).bottom());
        c.inventoryHud.enabled = false;
        hidden = HudLayout.resolve(c, 854, 480);
        assertEquals(
                hidden.bounds(HudComponent.HOTBAR).y() - 2,
                hidden.bounds(HudComponent.EXPERIENCE).bottom());
    }

    @Test
    void movingOneComponentNeverMovesAnother() {
        var c = new OrbConfig();
        c.inventoryHud.enabled = true;
        var before = HudLayout.resolve(c, 640, 360);
        c.hudPositions.place(
                HudComponent.INVENTORY,
                before.bounds(HudComponent.INVENTORY).move(45, -80),
                640,
                360);
        var after = HudLayout.resolve(c, 640, 360);
        assertEquals(
                before.bounds(HudComponent.INVENTORY).x() + 45,
                after.bounds(HudComponent.INVENTORY).x(),
                1e-9);
        for (var component : HudComponent.values())
            if (component != HudComponent.INVENTORY)
                assertEquals(before.bounds(component), after.bounds(component));
    }

    @Test
    void disabledNativeHotbarCannotBeSelectedOrMoved() {
        var c = new OrbConfig();
        c.lifeOrb = c.manaOrb = c.experienceBar = false;
        var l = HudLayout.resolve(c, 854, 480);
        var selection = new HudSelection();
        assertFalse(l.enabled(HudComponent.HOTBAR));
        selection.marquee(l, new HudLayout.Rect(0, 0, 854, 480), false, Set.of());
        assertEquals(Set.of(HudComponent.NOTIFICATIONS), selection.selected());
        c.inventoryHud.replaceHotbar = true;
        l = HudLayout.resolve(c, 854, 480);
        selection.marquee(l, new HudLayout.Rect(0, 0, 854, 480), false, Set.of());
        assertTrue(selection.selected().contains(HudComponent.HOTBAR));
    }

    @Test
    void controlClickTogglesAndPlainClickPreservesExistingGroup() {
        var s = new HudSelection();
        s.click(HudComponent.HEALTH, false);
        s.click(HudComponent.MANA, true);
        assertEquals(Set.of(HudComponent.HEALTH, HudComponent.MANA), s.selected());
        s.click(HudComponent.HEALTH, false);
        assertEquals(2, s.selected().size());
        s.click(HudComponent.HEALTH, true);
        assertEquals(Set.of(HudComponent.MANA), s.selected());
        s.click(HudComponent.EXPERIENCE, false);
        assertEquals(Set.of(HudComponent.EXPERIENCE), s.selected());
        s.click(null, false);
        assertTrue(s.selected().isEmpty());
    }

    @Test
    void marqueeWorksInBothDirectionsAndCanAppend() {
        var l = HudLayout.resolve(new OrbConfig(), 854, 480);
        var r = l.bounds(HudComponent.HEALTH);
        var s = new HudSelection();
        var box = HudLayout.Rect.between(r.right() + 1, r.bottom(), r.x() - 1, r.y());
        s.marquee(l, box, false, Set.of());
        assertEquals(Set.of(HudComponent.HEALTH), s.selected());
        s.marquee(l, box, true, Set.of(HudComponent.EXPERIENCE));
        assertEquals(Set.of(HudComponent.HEALTH, HudComponent.EXPERIENCE), s.selected());
    }

    @Test
    void groupDragPreservesOffsetsAndClampsAsOneRectangle() {
        var c = new OrbConfig();
        var start = HudLayout.resolve(c, 854, 480);
        var s = new HudSelection();
        s.click(HudComponent.HEALTH, false);
        s.click(HudComponent.MANA, true);
        s.move(c.hudPositions, start, -1000, -1000, 854, 480);
        var moved = HudLayout.resolve(c, 854, 480);
        assertEquals(0, moved.bounds(HudComponent.HEALTH).x(), 1e-9);
        assertEquals(0, moved.bounds(HudComponent.HEALTH).y(), 1e-9);
        assertEquals(
                start.bounds(HudComponent.MANA).x() - start.bounds(HudComponent.HEALTH).x(),
                moved.bounds(HudComponent.MANA).x() - moved.bounds(HudComponent.HEALTH).x(),
                1e-9);
        assertEquals(
                start.bounds(HudComponent.MANA).y() - start.bounds(HudComponent.HEALTH).y(),
                moved.bounds(HudComponent.MANA).y() - moved.bounds(HudComponent.HEALTH).y(),
                1e-9);
    }

    @Test
    void normalizedCoordinatesSurviveResizeAndReset() {
        var c = new OrbConfig();
        var l = HudLayout.resolve(c, 854, 480);
        var r = l.bounds(HudComponent.NOTIFICATIONS);
        c.hudPositions.place(
                HudComponent.NOTIFICATIONS,
                new HudLayout.Rect(
                        (854 - r.width()) * .25, (480 - r.height()) * .75, r.width(), r.height()),
                854,
                480);
        var resized = HudLayout.resolve(c, 640, 360).bounds(HudComponent.NOTIFICATIONS);
        assertEquals((640 - resized.width()) * .25, resized.x(), 1e-9);
        assertEquals((360 - resized.height()) * .75, resized.y(), 1e-9);
        c.hudPositions.reset(HudComponent.NOTIFICATIONS);
        assertEquals(
                l.bounds(HudComponent.NOTIFICATIONS),
                HudLayout.resolve(c, 854, 480).bounds(HudComponent.NOTIFICATIONS));
    }

    @Test
    void notificationRectangleIsStableAndHotbarIncludesAttackIndicatorBounds() {
        var c = new OrbConfig();
        var l = HudLayout.resolve(c, 854, 480);
        var n = l.bounds(HudComponent.NOTIFICATIONS);
        assertEquals(new HudLayout.Rect(622, 358, 220, 90), n);
        var h = l.bounds(HudComponent.HOTBAR);
        var hit = l.hitBounds(HudComponent.HOTBAR);
        assertEquals(h.width() + 24, hit.width());
        assertEquals(h.x() - 12, hit.x());
    }

    @Test
    void textAndArtworkUseSameMovedOrbCenterWhileLevelRemainsIndependent() {
        var c = new OrbConfig();
        c.showVitality = false;
        var initial = HudLayout.resolve(c, 854, 480);
        c.hudPositions.place(
                HudComponent.HEALTH, initial.bounds(HudComponent.HEALTH).move(30, -50), 854, 480);
        var l = HudLayout.resolve(c, 854, 480);
        var d =
                new HudPainter.Data(
                        new ActionBarParser.Resource(42, 100),
                        0,
                        new ActionBarParser.Resource(17, 100),
                        0,
                        null,
                        0,
                        398,
                        .5);
        var labels = new HashMap<String, Double>();
        HudPainter.paintText(
                (str, x, y, s, w, color) -> labels.put(str, x),
                true,
                d,
                HudOptions.of(c),
                c.hudText,
                l);
        assertEquals(l.bounds(HudComponent.HEALTH).x() + 42 * l.orbScale(), labels.get("42"), 1e-9);
        assertEquals(l.bounds(HudComponent.MANA).x() + 42 * l.orbScale(), labels.get("17"), 1e-9);
        assertEquals(l.bounds(HudComponent.EXPERIENCE).x() + 13, labels.get("398"), 1e-9);
    }

    @Test
    void motionAndOpacityDoNotInvalidateCachedArtwork() {
        var c = new OrbConfig();
        var cache = new HudFrameCache();
        var fills = new HudPainter.Fills(1, 1, 1, 1, 1);
        var options = HudOptions.of(c);
        assertTrue(cache.update(0, 1, true, false, .5, fills, c.style, options));
        c.orbOpacity = .25;
        c.hudPositions.place(HudComponent.HEALTH, new HudLayout.Rect(20, 30, 84, 97), 854, 480);
        assertEquals(options, HudOptions.of(c));
        assertFalse(cache.update(49_000_000, 1, true, false, .5, fills, c.style, HudOptions.of(c)));
    }
}

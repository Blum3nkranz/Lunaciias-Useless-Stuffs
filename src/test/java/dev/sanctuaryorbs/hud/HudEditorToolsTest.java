package dev.sanctuaryorbs.hud;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;

class HudEditorToolsTest {
    @Test
    void snapAlignsToScreenCenterAndNeighborEdgesWithinThreshold() {
        var cfg = new OrbConfig();
        cfg.lifeOrb = true;
        cfg.manaOrb = true;
        cfg.experienceBar = true;
        var layout = HudLayout.resolve(cfg, 854, 480);

        // Move HEALTH so its center is 3px off screen center (427.0)
        var h = layout.bounds(HudComponent.HEALTH);
        double deltaToCenter = (427.0 - (h.x() + h.width() / 2.0));
        var snapped =
                HudSnap.snap(
                        layout,
                        Set.of(HudComponent.HEALTH),
                        deltaToCenter + 3.0,
                        0.0,
                        854,
                        480,
                        5.0);
        assertEquals(deltaToCenter, snapped.dx(), 1e-6);
        assertTrue(
                snapped.guides().stream()
                        .anyMatch(g ->
                                g.vertical() && g.center() && Math.abs(g.coord() - 427.0) < 1e-6));

        // Beyond threshold on both axes should not snap
        var far =
                HudSnap.snap(
                        layout,
                        Set.of(HudComponent.HEALTH),
                        deltaToCenter + 12.0,
                        -50.0,
                        854,
                        480,
                        5.0);
        assertEquals(deltaToCenter + 12.0, far.dx(), 1e-6);
        assertEquals(-50.0, far.dy(), 1e-6);
        assertTrue(far.guides().isEmpty());

        var m = layout.bounds(HudComponent.MANA);
        // Place MANA higher up so HEALTH can move freely and snap its top edge to MANA's top edge
        cfg.hudPositions.place(
                HudComponent.MANA, new HudLayout.Rect(500, 200, m.width(), m.height()), 854, 480);
        var raisedLayout = HudLayout.resolve(cfg, 854, 480);
        var rh = raisedLayout.bounds(HudComponent.HEALTH);
        var rm = raisedLayout.bounds(HudComponent.MANA);
        double dyToManaTop = rm.y() - rh.y();
        var neighborSnap =
                HudSnap.snap(
                        raisedLayout,
                        Set.of(HudComponent.HEALTH),
                        0.0,
                        dyToManaTop + 2.0,
                        854,
                        480,
                        5.0);
        assertEquals(dyToManaTop, neighborSnap.dy(), 1e-6);
        assertTrue(neighborSnap.guides().stream().anyMatch(g -> !g.vertical() && !g.center()));
    }

    @Test
    void undoRedoStackPreservesSnapshotsAndEnforcesBounds() {
        var cfg = new HudPlacementConfig();
        var stack = new HudUndoStack();

        var s0 = HudUndoStack.snapshot(cfg);
        cfg.place(HudComponent.HEALTH, new HudLayout.Rect(10, 20, 80, 80), 854, 480);
        stack.pushIfChanged(s0, cfg);
        assertTrue(stack.canUndo());
        assertFalse(stack.canRedo());

        // No-op push is ignored
        stack.pushIfChanged(HudUndoStack.snapshot(cfg), cfg);
        assertEquals(1, stack.undoSize());

        // Undo restores empty placement
        assertTrue(stack.undo(cfg));
        assertTrue(cfg.automatic(HudComponent.HEALTH));
        assertFalse(stack.canUndo());
        assertTrue(stack.canRedo());

        // Redo reapplies move
        assertTrue(stack.redo(cfg));
        assertFalse(cfg.automatic(HudComponent.HEALTH));
        assertEquals(1, stack.undoSize());

        // New edit clears redo stack
        stack.undo(cfg);
        var beforeNew = HudUndoStack.snapshot(cfg);
        cfg.place(HudComponent.MANA, new HudLayout.Rect(30, 40, 80, 80), 854, 480);
        stack.pushIfChanged(beforeNew, cfg);
        assertFalse(stack.canRedo());

        // Capacity cap (64)
        for (int i = 0; i < 80; i++) {
            var prev = HudUndoStack.snapshot(cfg);
            cfg.place(HudComponent.MANA, new HudLayout.Rect(i, 40, 80, 80), 854, 480);
            stack.pushIfChanged(prev, cfg);
        }
        assertEquals(64, stack.undoSize());
    }
}

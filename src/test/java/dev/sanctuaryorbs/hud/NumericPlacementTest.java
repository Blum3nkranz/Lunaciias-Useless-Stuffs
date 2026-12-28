package dev.sanctuaryorbs.hud;

import static dev.sanctuaryorbs.hud.HudComponent.*;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.numeric.*;
import dev.sanctuaryorbs.hud.numeric.NumericConfig.Layout;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

class NumericPlacementTest {
    private final OrbConfig c = new OrbConfig();
    private final NumericConfig n = c.numericHud;

    private List<NumericLayout.Box> boxes() {
        return NumericLayout.arrange(n, NumericLayout.demo(4680), 800, 450, s -> s.length() * 6);
    }

    private HudLayout editor() {
        return HudLayout.resolve(c, 800, 450).withNumbers(NumericPlacement.bounds(n, boxes()));
    }

    @Test
    void groupedMovementDoesNotChangeFreePositionsOrCachedLayout() {
        assertSame(c.hudPositions, NumericPlacement.begin(c));
        n.enabled = true;
        for (var layout : List.of(Layout.TWO, Layout.ROW, Layout.COLUMN)) {
            n.layout = layout;
            var original = editor();
            assertTrue(original.enabled(NUMERIC));
            assertFalse(original.enabled(NUMERIC_HP));
            assertFalse(HudLayout.resolve(c, 800, 450).enabled(NUMERIC));
            var r = original.bounds(NUMERIC);
            for (var b : boxes()) assertTrue(r.contains(b.x() + 1, b.y() + 1));
            var local = NumericPlacement.begin(c);
            var sel = new HudSelection();
            sel.click(NUMERIC, false);
            double hp = n.entries.getFirst().x;
            sel.move(local, original, 20, -22, 800, 450);
            NumericPlacement.apply(c, local);
            assertEquals(r.x() + 20, editor().bounds(NUMERIC).x(), 1e-6);
            assertEquals(r.y() - 22, editor().bounds(NUMERIC).y(), 1e-6);
            assertEquals(hp, n.entries.getFirst().x);
            assertEquals(r, original.bounds(NUMERIC));
        }
    }

    @Test
    void freeMixedSelectionWithUndoRedoAndReset(@TempDir Path dir) {
        c.inventoryHud.replaceHotbar = true;
        n.enabled = true;
        n.layout = Layout.FREE;
        n.opacity = 0;
        n.icons = false;
        n.bars = false;
        var local = NumericPlacement.begin(c);
        var sel = new HudSelection();
        var start = editor();
        assertFalse(start.enabled(NUMERIC));
        assertFalse(start.enabled(NUMERIC_XP));
        assertTrue(start.enabled(NUMERIC_HP));
        var hp = start.bounds(NUMERIC_HP);
        var bar = start.bounds(HOTBAR);
        var undo = new HudUndoStack();
        var before = HudUndoStack.snapshot(local);
        sel.click(NUMERIC_HP, false);
        sel.click(HOTBAR, true);
        sel.move(local, start, 46, -14, 800, 450);
        NumericPlacement.apply(c, local);
        undo.pushIfChanged(before, local);
        assertEquals(bar.x() + 46, editor().bounds(HOTBAR).x(), 1e-6);
        assertEquals(hp.y() - 14, editor().bounds(NUMERIC_HP).y(), 1e-6);
        assertEquals(start.bounds(NUMERIC_DR), editor().bounds(NUMERIC_DR));
        assertTrue(undo.undo(local));
        NumericPlacement.apply(c, local);
        assertEquals(hp, editor().bounds(NUMERIC_HP));
        assertEquals(bar, editor().bounds(HOTBAR));
        assertTrue(undo.redo(local));
        NumericPlacement.apply(c, local);
        var path = dir.resolve("hud.json");
        c.save(path);
        var loaded = OrbConfig.load(path);
        assertFalse(loaded.hudPositions.positions.containsKey(NUMERIC_HP));
        assertEquals(n.entries.getFirst().x, loaded.numericHud.entries.getFirst().x);
        assertFalse(loaded.numericHud.icons);
        assertEquals(0, loaded.numericHud.opacity);
        local.reset(NUMERIC_HP);
        NumericPlacement.apply(c, local);
        assertEquals(hp, editor().bounds(NUMERIC_HP));
        assertEquals(bar.x() + 46, editor().bounds(HOTBAR).x(), 1e-6);
        local.resetAll();
        NumericPlacement.apply(c, local);
        assertEquals(bar, editor().bounds(HOTBAR));
    }

    @Test
    void paddingAndGapAreIndependentOfZoomAndText() {
        var old = boxes().getFirst();
        n.padX += 7;
        n.padY += 3;
        n.gap = 9;
        var now = boxes().getFirst();
        assertEquals(old.width() + 14, now.width());
        assertEquals(old.height() + 6, now.height());
        assertEquals(9, boxes().get(1).x() - now.x() - now.width(), 1e-6);
        assertEquals(old.scale(), now.scale());
        assertEquals(old.reading(), now.reading());
        n.padX = 100;
        n.padY = -1;
        n.gap = 400;
        n.normalize();
        assertEquals(32, n.padX);
        assertEquals(0, n.padY);
        assertEquals(20, n.gap);
    }

    @Test
    void perStatSwitchesAndGlobalGates(@TempDir Path dir) {
        var hp = n.entries.getFirst();
        var mp = n.entries.get(3);
        int width = boxes().getFirst().width();
        hp.icon = false;
        hp.bar = false;
        assertFalse(n.showBar(hp));
        assertTrue(n.showBar(mp));
        assertFalse(n.showBar(n.entries.get(1)));
        assertEquals(width - 12, boxes().getFirst().width());
        n.icons = false;
        n.bars = false;
        assertFalse(n.showIcon(mp));
        assertFalse(n.showBar(mp));
        n.icons = true;
        n.bars = true;
        assertTrue(n.showIcon(mp));
        assertTrue(n.showBar(mp));
        n.padX = 11;
        n.padY = 8;
        n.gap = 6;
        var file = dir.resolve("p.json");
        c.save(file);
        var fresh = OrbConfig.load(file).numericHud;
        assertFalse(fresh.entries.getFirst().bar);
        assertFalse(fresh.entries.getFirst().icon);
        assertEquals(11, fresh.padX);
        assertEquals(8, fresh.padY);
        assertEquals(6, fresh.gap);
    }
}

package dev.sanctuaryorbs.hud;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Map;

/** Pure bounded undo/redo history for HudPlacementConfig. Zero Minecraft client dependencies. */
public final class HudUndoStack {
    private static final int MAX_ENTRIES = 64;
    private final Deque<Map<HudComponent, HudPlacementConfig.Placement>> undoStack =
            new ArrayDeque<>();
    private final Deque<Map<HudComponent, HudPlacementConfig.Placement>> redoStack =
            new ArrayDeque<>();

    public static Map<HudComponent, HudPlacementConfig.Placement> snapshot(
            HudPlacementConfig config) {
        var copy = new EnumMap<HudComponent, HudPlacementConfig.Placement>(HudComponent.class);
        if (config != null && config.positions != null) {
            for (var e : config.positions.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    copy.put(
                            e.getKey(),
                            new HudPlacementConfig.Placement(e.getValue().x, e.getValue().y));
                }
            }
        }
        return copy;
    }

    public static void restore(
            HudPlacementConfig config, Map<HudComponent, HudPlacementConfig.Placement> snap) {
        config.positions.clear();
        if (snap != null) {
            for (var e : snap.entrySet()) {
                config.positions.put(
                        e.getKey(),
                        new HudPlacementConfig.Placement(e.getValue().x, e.getValue().y));
            }
        }
    }

    public static boolean equalsState(
            Map<HudComponent, HudPlacementConfig.Placement> a,
            Map<HudComponent, HudPlacementConfig.Placement> b) {
        if (a.size() != b.size()) return false;
        for (var e : a.entrySet()) {
            var other = b.get(e.getKey());
            if (other == null) return false;
            if (Double.doubleToLongBits(e.getValue().x) != Double.doubleToLongBits(other.x)
                    || Double.doubleToLongBits(e.getValue().y)
                            != Double.doubleToLongBits(other.y)) {
                return false;
            }
        }
        return true;
    }

    public void pushIfChanged(
            Map<HudComponent, HudPlacementConfig.Placement> before, HudPlacementConfig after) {
        if (before == null || after == null) return;
        if (equalsState(before, after.positions)) return;
        pushUndo(before);
        redoStack.clear();
    }

    public void recordBeforeChange(HudPlacementConfig config) {
        if (config == null) return;
        pushUndo(snapshot(config));
        redoStack.clear();
    }

    private void pushUndo(Map<HudComponent, HudPlacementConfig.Placement> snap) {
        undoStack.push(snap);
        while (undoStack.size() > MAX_ENTRIES) {
            undoStack.removeLast();
        }
    }

    public boolean undo(HudPlacementConfig config) {
        if (undoStack.isEmpty() || config == null) return false;
        redoStack.push(snapshot(config));
        restore(config, undoStack.pop());
        return true;
    }

    public boolean redo(HudPlacementConfig config) {
        if (redoStack.isEmpty() || config == null) return false;
        undoStack.push(snapshot(config));
        restore(config, redoStack.pop());
        return true;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public int undoSize() {
        return undoStack.size();
    }

    public int redoSize() {
        return redoStack.size();
    }
}

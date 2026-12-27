package dev.sanctuaryorbs.fishing;

import java.util.ArrayList;
import java.util.List;

/** Persisted Cheat configuration. Only a SELECT can supply the target for a click. */
public final class ReelPlan {
    public static final int MAX_STEPS = 12, MAX_DELAY = 5000;
    public boolean enabled;
    public int returnMs = 250, castMs = 150;
    public List<Step> steps = new ArrayList<>(List.of(Step.whip(100), Step.of(Action.USE, 100)));

    public enum Action {
        SELECT,
        USE,
        ATTACK,
        WAIT
    }

    /** Slots are 1..9. Zero is reserved for the first recognised whip in hotbar order. */
    public record Step(Action action, int delayMs, int slot, String itemKey, String label) {
        public static Step of(Action action, int ms) {
            return new Step(action, ms, 0, "", "");
        }

        public static Step whip(int ms) {
            return new Step(Action.SELECT, ms, 0, "whip", "");
        }

        public Step withDelay(int ms) {
            return new Step(action, ms, slot, itemKey, label);
        }

        public boolean autoWhip() {
            return action == Action.SELECT && slot == 0 && "whip".equals(itemKey);
        }

        private boolean valid() {
            if (action == null || !delay(delayMs)) return false;
            if (action != Action.SELECT) return slot == 0;
            return autoWhip()
                    || (slot >= 1
                            && slot <= 9
                            && itemKey != null
                            && !itemKey.isBlank()
                            && label != null
                            && !label.isBlank());
        }
    }

    static boolean delay(int ms) {
        return ms >= 0 && ms <= MAX_DELAY;
    }

    public boolean valid() {
        if (steps == null || steps.size() > MAX_STEPS || !delay(returnMs) || !delay(castMs))
            return false;
        boolean selected = false;
        for (Step s : steps) {
            if (s == null || !s.valid()) return false;
            if (s.action == Action.SELECT) selected = true;
            if ((s.action == Action.USE || s.action == Action.ATTACK) && !selected) return false;
        }
        return true;
    }

    public ReelPlan copy() {
        var plan = new ReelPlan();
        plan.enabled = enabled;
        plan.steps = new ArrayList<>(steps);
        plan.returnMs = returnMs;
        plan.castMs = castMs;
        return plan;
    }
}

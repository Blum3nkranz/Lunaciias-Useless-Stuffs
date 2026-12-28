package dev.sanctuaryorbs.fishing;

import java.util.ArrayList;
import java.util.List;

/** One catch, one snapshot. All hotbar operations run on client ticks, never on a timer thread. */
final class ReelSequence {
    enum Result {
        WAIT,
        CAST,
        CANCEL
    }

    enum Type {
        ROD,
        WHIP,
        OTHER
    }

    record Item(Type type, String key, String name) {}

    interface Hotbar {
        boolean available();

        int selected();

        Item item(int slot); // Empty slots return null.

        void select(int slot);

        boolean use();

        void attack();
    }

    private record Binding(int slot, String key, Type type) {
        boolean matches(Hotbar bar) {
            Item current = bar.item(slot);
            return current != null && current.type == type && current.key.equals(key);
        }
    }

    private record Command(ReelPlan.Action action, int delay, Binding target) {}

    private final Hotbar bar;
    private final List<Command> commands;
    private final Binding rod;
    private final int castDelay;
    private Binding held;
    private int cursor;
    private long due;

    private ReelSequence(Hotbar bar, Binding rod, List<Command> commands, int castDelay) {
        this.bar = bar;
        this.held = this.rod = rod;
        this.commands = commands;
        this.castDelay = castDelay;
    }

    private static Binding resolve(ReelPlan.Step step, Hotbar bar) {
        if (step.autoWhip()) {
            for (int i = 1; i <= 9; i++) {
                Item item = bar.item(i);
                if (item != null && item.type == Type.WHIP)
                    return new Binding(i, item.key, item.type);
            }
            return null;
        }
        Item item = bar.item(step.slot());
        if (item == null || item.type == Type.ROD || !item.key.equals(step.itemKey())) return null;
        return new Binding(step.slot(), item.key, item.type);
    }

    /** Check every target before changing slots. Never substitute another item for a binding. */
    static ReelSequence prepare(ReelPlan plan, Hotbar bar) {
        if (!plan.enabled || !plan.valid() || !bar.available()) return null;
        int slot = bar.selected();
        Item original = bar.item(slot);
        if (original == null || original.type != Type.ROD) return null;
        var rod = new Binding(slot, original.key, Type.ROD);
        List<Command> commands = new ArrayList<>();
        for (var step : plan.steps) {
            Binding target = null;
            if (step.action() == ReelPlan.Action.SELECT) {
                target = resolve(step, bar);
                if (target == null) return null;
            }
            commands.add(new Command(step.action(), step.delayMs(), target));
        }
        commands.add(new Command(ReelPlan.Action.SELECT, plan.returnMs, rod));
        return new ReelSequence(bar, rod, commands, plan.castMs);
    }

    boolean ready() {
        if (!bar.available() || bar.selected() != held.slot || !rod.matches(bar)) return false;
        if (held != rod && !held.matches(bar)) return false;
        for (int i = cursor; i < commands.size(); i++) {
            Binding next = commands.get(i).target;
            if (next != null && next != rod && !next.matches(bar)) return false;
        }
        return true;
    }

    void start(long now) {
        due = now + commands.getFirst().delay;
    }

    /** At most one action per tick, even with zero waits or after a short stall. */
    Result advance(long now) {
        if (now < due) return Result.WAIT;
        if (cursor == commands.size()) return held == rod ? Result.CAST : Result.CANCEL;
        Command command = commands.get(cursor++);
        switch (command.action) {
            case SELECT -> {
                held = command.target;
                if (held.slot != bar.selected()) bar.select(held.slot);
                if (bar.selected() != held.slot || !held.matches(bar)) return Result.CANCEL;
            }
            case USE -> {
                if (held == rod || !bar.use()) return Result.CANCEL;
            }
            case ATTACK -> {
                if (held == rod) return Result.CANCEL;
                bar.attack();
            }
            case WAIT -> {}
        }
        due = now + (cursor == commands.size() ? castDelay : commands.get(cursor).delay);
        return Result.WAIT;
    }
}
